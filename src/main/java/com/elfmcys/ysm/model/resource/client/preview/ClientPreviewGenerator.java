package com.elfmcys.ysm.model.resource.client.preview;

import com.elfmcys.ysm.diagnostics.ResourceTrace;
import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.diagnostics.StorageTrace;
import com.elfmcys.ysm.diagnostics.TextureTrace;
import com.elfmcys.ysm.diagnostics.TraceContext;
import com.elfmcys.ysm.model.storage.PreviewStorage;
import com.elfmcys.ysm.model.resource.client.work.ClientResourceScheduler;
import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.model.catalog.content.ModelContent;
import com.elfmcys.ysm.model.domain.RenderTargetIds;
import com.elfmcys.ysm.model.resource.client.AcquireResult;
import com.elfmcys.ysm.model.resource.client.ClientModelRenderTargetManager;
import com.elfmcys.ysm.model.resource.client.ModelResourcePurpose;
import com.elfmcys.ysm.model.resource.client.ResourceLease;
import com.elfmcys.ysm.model.resource.client.ResourceRequest;
import com.elfmcys.ysm.format.AssetLoadException;
import com.elfmcys.ysm.model.storage.PreviewStore;
import com.elfmcys.ysm.model.storage.PreviewPixels;
import com.elfmcys.ysm.buffer.SharedBuffer;
import com.elfmcys.ysm.natives.image.ImageEncoder;
import com.elfmcys.ysm.natives.image.ImageInput;
import com.elfmcys.ysm.util.Closeable;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Client-tick owner for bounded preview generation operations.
 *
 * <p>
 * Failure: admission after close completes the result with CancellationException; a full submission queue completes it
 * with RejectedExecutionException. Stage failures complete the same result exceptionally.
 *
 * <p>
 * Execution: submitters enqueue work; the client owner drives tick and close. Worker completion publishes stage facts.
 * Tick advances available facts without waiting for unfinished workers. Future callbacks can run inline on the thread
 * that completes or cancels the result, including while the owner monitor is held.
 *
 * <p>
 * Ownership: the operation owns its target lease, retained inputs and intermediate results. The resource owner
 * terminates preparation and rejected target candidates after this operation releases its lease. A successfully
 * delivered image transfers to the consumer, which must close it. Cancellation requests cleanup but does not join
 * workers; the service that owns the executors must drain them during shutdown.
 */
public final class ClientPreviewGenerator implements Closeable {
    private static final int DEFAULT_MAX_ACTIVE = 16;
    private static final int DEFAULT_PENDING_CAPACITY = 32;
    private static final int DEFAULT_ADMISSIONS_PER_TICK = 4;
    private static final AtomicLong NEXT_OPERATION_ID = new AtomicLong();

    private final TargetSource targetSource;
    private final HostRenderer hostRenderer;
    private final Encoder encoder;
    private final Executor hostExecutor;
    private final Executor workers;
    private final PreviewStorage previewStore;
    private final int maxActive;
    private final ArrayBlockingQueue<Submission> submissions = new ArrayBlockingQueue<>(DEFAULT_PENDING_CAPACITY);
    private final Map<Long, Operation> active = new LinkedHashMap<>();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final PreviewPixels.Owner pixelOwner = new PreviewPixels.Owner();

    public ClientPreviewGenerator(ClientModelRenderTargetManager targets, PreviewStorage previewStore,
        HostRenderer renderer, Executor hostExecutor, ClientResourceScheduler scheduler) {
        this(content -> new TargetUse(previewRequest(targets, content), targets.acquirePreview(content)), renderer,
            ClientPreviewGenerator::encode, hostExecutor, scheduler.backgroundExecutor(), previewStore,
            DEFAULT_MAX_ACTIVE);
    }

    private static ResourceRequest previewRequest(ClientModelRenderTargetManager targets, ModelContent content) {
        return targets.request(content.modelId(), RenderTargetIds.PLAYER, "", ModelResourcePurpose.GUI, null);
    }

    ClientPreviewGenerator(TargetSource targetSource, HostRenderer hostRenderer, Encoder encoder, Executor hostExecutor,
        Executor workers, PreviewStorage previewStore, int maxActive) {
        this.targetSource = Objects.requireNonNull(targetSource, "targetSource");
        this.hostRenderer = Objects.requireNonNull(hostRenderer, "hostRenderer");
        this.encoder = Objects.requireNonNull(encoder, "encoder");
        this.hostExecutor = Objects.requireNonNull(hostExecutor, "hostExecutor");
        this.workers = Objects.requireNonNull(workers, "workers");
        this.previewStore = previewStore;
        if (maxActive <= 0) {
            throw new IllegalArgumentException("Preview operation limits must be positive");
        }
        this.maxActive = maxActive;
    }

    /**
     * @return an existing preview source or a newly generated preview
     */
    public CompletableFuture<ImageInput> resolveLocal(ModelContent content) {
        Objects.requireNonNull(content, "content");
        var output = new CompletableFuture<ImageInput>();
        return submit(new LocalPreviewSubmission(nextId(), content, output, requestTrace()), output);
    }

    private static long nextId() {
        return NEXT_OPERATION_ID.incrementAndGet();
    }

    private static TraceContext requestTrace() {
        var current = StorageTrace.current();
        return current == null ? ClientTrace.context() : current;
    }

    private <T> CompletableFuture<T> submit(Submission submission, CompletableFuture<T> output) {
        if (closed.get()) {
            output.completeExceptionally(new CancellationException("Preview operation owner is closed"));
            return output;
        }
        if (!submissions.offer(submission)) {
            output.completeExceptionally(
                new RejectedExecutionException("Preview operation request capacity is exhausted"));
            return output;
        }
        if (closed.get() && submissions.remove(submission)) {
            output.completeExceptionally(new CancellationException("Preview operation owner is closed"));
        }
        output.whenComplete((value, failure) -> {
            if (output.isCancelled())
                cancelSubmission(submission);
        });
        return output;
    }

    private synchronized void cancelSubmission(Submission submission) {
        submissions.remove(submission);
        var operation = active.get(submission.id());
        if (operation != null) {
            finishFailure(operation, new CancellationException("Preview request ended"));
        }
    }

    /** Polls immutable stage facts and performs all operation admission and release. */
    public synchronized void tick() {
        if (closed.get()) {
            return;
        }
        for (var operation : new ArrayList<>(active.values())) {
            if (operation.output().isCancelled()) {
                operation.closeSlot();
                finishFailure(operation, new CancellationException("Preview operation cancelled"));
                continue;
            }
            if (operation.target != null) {
                advanceTarget(operation);
                continue;
            }
            var fact = operation.poll();
            if (fact != null) {
                apply(operation, fact);
            }
        }
        for (var admitted = 0; admitted < DEFAULT_ADMISSIONS_PER_TICK && active.size() < maxActive; admitted++) {
            var submission = submissions.poll();
            if (submission == null) {
                break;
            }
            if (submission.output().isDone()) {
                continue;
            }
            var operation = new Operation(submission);
            active.put(submission.id(), operation);
            start(operation);
        }
    }

    private void start(Operation operation) {
        if (operation.submission instanceof LocalPreviewSubmission local) {
            startProbe(operation, local.content());
        } else {
            finishFailure(operation, new IllegalStateException("Unsupported preview operation submission"));
        }
    }

    private void startProbe(Operation operation, ModelContent content) {
        var slot = operation.begin();
        dispatchWorker(operation, slot, () -> probe(content, operation.submission.trace()), FailureCleanup.NONE);
    }

    private Fact probe(ModelContent content, TraceContext trace) throws IOException {
        var view = content.modelFile();
        var chunk = view.thumbnailChunk();
        if (chunk != null) {
            try {
                var source = view.thumbnailSource(content.chunks());
                var pixels = pixelOwner.prepare(source);
                TextureTrace.COLD_DECODE.report(trace, content.representation().identity());
                return new DecodedFact(pixels, false, null);
            } catch (IOException | RuntimeException | Error failure) {
                TextureTrace.decodeFailed(trace, content.representation().identity(), failure);
                throw failure;
            }
        }
        if (previewStore != null) {
            var store = previewStore.forBinding(content.storageBinding());
            var containerId = content.representation().containerId();
            var version = store.observe(containerId);
            var stored = store.readEncoded(containerId);
            if (stored.isPresent()) {
                var bytes = SharedBuffer.adopt(stored.orElseThrow());
                try {
                    return new ProbeFact(
                        PreviewStore.pending(() -> PreviewStore.probeStandalone(bytes), bytes.size()).version(version),
                        true);
                } catch (IOException | RuntimeException | Error failure) {
                    if (!(failure instanceof CancellationException))
                        ResourceTrace.error(trace, "preview_cache_decode", containerId, failure);
                    if (!(failure instanceof AssetLoadException invalid)
                        || invalid.reason() != AssetLoadException.Reason.CONTENT)
                        throw failure;
                }
            }
        }
        return new ProbeFact(null, false);
    }

    private void startDecode(Operation operation, PreviewStore.PendingPreview input, boolean generated,
        boolean standalone) {
        var slot = operation.begin();
        dispatchWorker(operation, slot, () -> {
            PreviewStore.EncodedPreview preview = null;
            try (input) {
                var content = operation.content();
                var cached = standalone || !generated;
                var identity = content.representation().identity();
                try {
                    preview = input.verify(pixelOwner, true);
                    (cached ? TextureTrace.CACHE_DECODE : TextureTrace.COLD_DECODE).report(operation.submission.trace(),
                        identity);
                } catch (IOException | RuntimeException | Error failure) {
                    if (!standalone)
                        TextureTrace.decodeFailed(operation.submission.trace(), identity, failure);
                    else if (!(failure instanceof CancellationException))
                        ResourceTrace.error(operation.submission.trace(), "preview_cache_decode",
                            identity.containerId(), failure);
                    throw failure;
                }
                if (generated && operation.submission instanceof LocalPreviewSubmission && previewStore != null) {
                    previewStore.forBinding(operation.content().storageBinding())
                        .accept(operation.content().representation().containerId(), preview);
                }
                return new DecodedFact(preview, generated, null);
            } catch (Throwable failure) {
                if (preview != null)
                    preview.close();
                if (standalone && failure instanceof AssetLoadException invalid
                    && invalid.reason() == AssetLoadException.Reason.CONTENT)
                    return new DecodedFact(null, false, null);
                return new DecodedFact(null, generated, failure);
            }
        }, failure -> {
            input.close();
            return failure;
        });
    }

    private void startTarget(Operation operation, ModelContent content) {
        try (var ignored = StorageTrace.use(operation.submission.trace())) {
            operation.closeSlot();
            operation.target = targetSource.plan(content);
        } catch (Throwable failure) {
            finishFailure(operation, failure);
            return;
        }
        advanceTarget(operation);
    }

    private void advanceTarget(Operation operation) {
        try {
            var target = operation.target;
            var outcome = target.lease().poll();
            if (outcome instanceof AcquireResult.Pending)
                return;
            if (outcome instanceof AcquireResult.Ready) {
                startHost(operation, target);
            } else if (outcome instanceof AcquireResult.Failed failed) {
                finishFailure(operation, failed.failure().cause());
            } else if (outcome instanceof AcquireResult.Missing) {
                finishFailure(operation, AssetLoadException.access("Preview target is unavailable"));
            } else {
                finishFailure(operation, new CancellationException("Preview target use ended"));
            }
        } catch (Throwable failure) {
            finishFailure(operation, failure);
        }
    }

    private void startHost(Operation operation, TargetUse input) {
        var slot = operation.begin();
        var pending = new AtomicReference<>(input);
        slot.onClose(() -> {
            var owned = pending.getAndSet(null);
            if (owned != null)
                dispose(owned);
        });
        operation.target = null;
        try {
            hostExecutor.execute(() -> {
                var owned = pending.getAndSet(null);
                if (owned != null) {
                    try (var ignored = StorageTrace.use(operation.submission.trace())) {
                        renderPublished(slot, owned);
                    }
                }
            });
        } catch (Throwable failure) {
            finishFailure(operation, failure);
        }
    }

    private void renderPublished(FactSlot slot, TargetUse input) {
        NativeImage pixels = null;
        Throwable failure = null;
        try {
            if (!slot.isClosed()) {
                pixels = Objects.requireNonNull(hostRenderer.render(input.request(), input.lease()),
                    "Preview host returned null pixels");
                input.lease().recordDelivery();
            }
        } catch (Throwable renderingFailure) {
            failure = renderingFailure;
        }
        try {
            input.lease().close();
        } catch (Throwable closeFailure) {
            failure = append(failure, closeFailure);
        }
        if (failure != null) {
            failure = closePixels(pixels, failure);
            pixels = null;
        }
        slot.publish(new PixelsFact(pixels, failure));
    }

    private void startFinish(Operation operation, NativeImage pixels) {
        var slot = operation.begin();
        dispatchWorker(operation, slot, () -> {
            PreviewStore.PendingPreview encoded = null;
            Throwable failure = null;
            try {
                encoded = Objects.requireNonNull(encoder.encode(pixels), "Preview encoder returned null");
            } catch (Throwable encodingFailure) {
                failure = encodingFailure;
            } finally {
                failure = closePixels(pixels, failure);
            }
            return new EncodedFact(encoded, failure);
        }, failure -> closePixels(pixels, failure));
    }

    private void dispatchWorker(Operation operation, FactSlot slot, FactSupplier supplier, FailureCleanup cleanup) {
        var pending = new AtomicBoolean(true);
        slot.onClose(() -> {
            if (pending.compareAndSet(true, false)) {
                cleanup.apply(new CancellationException("Preview stage was cancelled before execution"));
            }
        });
        try {
            workers.execute(() -> {
                if (!pending.compareAndSet(true, false))
                    return;
                try (var ignored = StorageTrace.use(operation.submission.trace())) {
                    Fact fact;
                    try {
                        fact = Objects.requireNonNull(supplier.get(), "Preview worker returned no fact");
                    } catch (Throwable failure) {
                        fact = new FailureFact(failure);
                    }
                    slot.publish(fact);
                }
            });
        } catch (Throwable failure) {
            if (pending.compareAndSet(true, false)) {
                failure = cleanup.apply(failure);
            }
            finishFailure(operation, failure);
        }
    }

    private void apply(Operation operation, Fact fact) {
        if (operation.output().isCancelled()) {
            dispose(fact);
            finishFailure(operation, new CancellationException("Preview operation was cancelled"));
            return;
        }
        if (fact.failure() != null) {
            dispose(fact);
            finishFailure(operation, fact.failure());
            return;
        }
        if (fact instanceof ProbeFact probe) {
            if (probe.preview() == null)
                applyProbe(operation, null);
            else
                startDecode(operation, probe.preview(), false, probe.standalone());
        } else if (fact instanceof PixelsFact pixels) {
            if (pixels.pixels() == null) {
                finishFailure(operation, new NullPointerException("Preview host completed without pixels"));
            } else {
                startFinish(operation, pixels.pixels());
            }
        } else if (fact instanceof EncodedFact encoded) {
            startDecode(operation, encoded.pending(), true, false);
        } else if (fact instanceof DecodedFact preview) {
            if (preview.generated())
                finishSuccess(operation, preview.preview());
            else
                applyProbe(operation, preview.preview());
        } else {
            finishFailure(operation, new IllegalStateException("Unsupported preview operation fact"));
        }
    }

    private void applyProbe(Operation operation, ImageInput preview) {
        if (preview != null) {
            finishSuccess(operation, preview);
        } else {
            startTarget(operation, operation.content());
        }
    }

    @SuppressWarnings("unchecked")
    private void finishSuccess(Operation operation, Object result) {
        active.remove(operation.submission.id());
        operation.closeSlot();
        if (!((CompletableFuture<Object>)operation.output()).complete(result))
            closeResult(result);
    }

    private static void closeResult(Object result) {
        if (result instanceof ImageInput image)
            image.close();
    }

    private void finishFailure(Operation operation, Throwable failure) {
        failure = unwrap(failure);
        try {
            operation.closeTarget();
        } catch (Throwable closeFailure) {
            failure = append(failure, closeFailure);
        }
        active.remove(operation.submission.id());
        operation.closeSlot();
        if (!operation.output().isDone()) {
            operation.output().completeExceptionally(failure);
        }
    }

    /**
     * Seals admission and cancels pending operations. Late facts are disposed by their operation slots. Already
     * delivered results remain the consumer's responsibility. Repeated calls do nothing.
     */
    @Override
    public synchronized void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        Submission submission;
        while ((submission = submissions.poll()) != null) {
            submission.output().completeExceptionally(new CancellationException("Preview operation owner is closed"));
        }
        Throwable failure = null;
        for (var operation : new ArrayList<>(active.values())) {
            try {
                operation.closeSlot();
                operation.closeTarget();
            } catch (Throwable closeFailure) {
                failure = append(failure, closeFailure);
            }
            operation.output().cancel(false);
        }
        active.clear();
        pixelOwner.close();
        if (failure != null) {
            YesSteveModel.LOGGER.warn("Failed to close every preview operation resource", failure);
        }
    }

    private static void dispose(Fact fact) {
        Throwable failure = null;
        try {
            if (fact instanceof ProbeFact probe && probe.preview() != null) {
                probe.preview().close();
            } else if (fact instanceof DecodedFact finished && finished.preview() != null) {
                finished.preview().close();
            } else if (fact instanceof EncodedFact encoded && encoded.pending() != null) {
                encoded.pending().close();
            } else if (fact instanceof PixelsFact pixels) {
                failure = closePixels(pixels.pixels(), null);
            }
        } catch (Throwable disposeFailure) {
            failure = disposeFailure;
        }
        if (failure != null) {
            YesSteveModel.LOGGER.warn("Failed to dispose a late preview operation fact", failure);
        }
    }

    private static void dispose(TargetUse target) {
        try {
            target.lease().close();
        } catch (Throwable failure) {
            YesSteveModel.LOGGER.warn("Failed to close a queued preview target use", failure);
        }
    }

    private static Throwable closePixels(NativeImage pixels, Throwable failure) {
        if (pixels == null) {
            return failure;
        }
        try {
            pixels.close();
        } catch (Throwable closeFailure) {
            return append(failure, closeFailure);
        }
        return failure;
    }

    private static Throwable append(Throwable failure, Throwable next) {
        if (failure == null) {
            return next;
        }
        failure.addSuppressed(next);
        return failure;
    }

    private static Throwable unwrap(Throwable failure) {
        var current = failure;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static PreviewStore.PendingPreview encode(NativeImage pixels) throws IOException {
        return PreviewStore.pending(ImageEncoder.encodeLossy(pixels, pixels.getWidth(), pixels.getHeight()));
    }

    record TargetUse(ResourceRequest request, ResourceLease lease) {
        TargetUse {
            Objects.requireNonNull(request, "request");
            Objects.requireNonNull(lease, "lease");
        }
    }

    @FunctionalInterface
    interface TargetSource {
        TargetUse plan(ModelContent content);
    }

    @FunctionalInterface
    public interface HostRenderer {
        NativeImage render(ResourceRequest request, ResourceLease lease) throws Exception;
    }

    @FunctionalInterface
    interface Encoder {
        PreviewStore.PendingPreview encode(NativeImage pixels) throws Exception;
    }

    @FunctionalInterface
    private interface FactSupplier {
        Fact get() throws Exception;
    }

    @FunctionalInterface
    private interface FailureCleanup {
        FailureCleanup NONE = failure -> failure;

        Throwable apply(Throwable failure);
    }

    private sealed interface Submission permits LocalPreviewSubmission {
        long id();

        CompletableFuture<?> output();

        TraceContext trace();
    }

    private record LocalPreviewSubmission(long id, ModelContent content, CompletableFuture<ImageInput> output,
        TraceContext trace) implements Submission {
    }

    private sealed interface Fact permits ProbeFact, PixelsFact, EncodedFact, DecodedFact, FailureFact {
        Throwable failure();
    }

    private record ProbeFact(PreviewStore.PendingPreview preview, boolean standalone) implements Fact {
        @Override
        public Throwable failure() {
            return null;
        }
    }

    private record PixelsFact(NativeImage pixels, Throwable failure) implements Fact {
    }

    private record EncodedFact(PreviewStore.PendingPreview pending, Throwable failure) implements Fact {
    }

    private record DecodedFact(ImageInput preview, boolean generated, Throwable failure) implements Fact {
    }

    private record FailureFact(Throwable failure) implements Fact {
        private FailureFact {
            Objects.requireNonNull(failure, "failure");
        }
    }

    private static final class Operation {
        private final Submission submission;
        private FactSlot slot;
        private TargetUse target;

        private Operation(Submission submission) {
            this.submission = submission;
        }

        private FactSlot begin() {
            closeSlot();
            slot = new FactSlot();
            return slot;
        }

        private Fact poll() {
            return slot == null ? null : slot.poll();
        }

        private CompletableFuture<?> output() {
            return submission.output();
        }

        private ModelContent content() {
            if (submission instanceof LocalPreviewSubmission local) {
                return local.content();
            }
            throw new IllegalStateException("Preview content is unavailable");
        }

        private void closeTarget() {
            var owned = target;
            target = null;
            if (owned != null)
                owned.lease().close();
        }

        private void closeSlot() {
            if (slot != null) {
                slot.close();
                slot = null;
            }
        }
    }

    private static final class FactSlot {
        private static final Object WAITING = new Object();
        private static final Object CONSUMED = new Object();
        private static final Object CLOSED = new Object();
        private final AtomicReference<Object> state = new AtomicReference<>(WAITING);
        private final AtomicReference<Runnable> cancellation = new AtomicReference<>();

        private void onClose(Runnable cleanup) {
            cancellation.set(cleanup);
            if (isClosed())
                releasePendingHost();
        }

        private void releasePendingHost() {
            var cleanup = cancellation.getAndSet(null);
            if (cleanup != null)
                cleanup.run();
        }

        private void publish(Fact fact) {
            Objects.requireNonNull(fact, "fact");
            if (!state.compareAndSet(WAITING, fact)) {
                dispose(fact);
            }
        }

        private Fact poll() {
            var value = state.get();
            if (value instanceof Fact fact && state.compareAndSet(value, CONSUMED)) {
                return fact;
            }
            return null;
        }

        private boolean isClosed() {
            return state.get() == CLOSED;
        }

        private void close() {
            var value = state.getAndSet(CLOSED);
            releasePendingHost();
            if (value instanceof Fact fact) {
                dispose(fact);
            }
        }
    }

}
