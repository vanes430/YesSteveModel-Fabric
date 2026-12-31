package com.elfmcys.ysm.model.resource.client.asset;

import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.diagnostics.ResourceTrace;
import com.elfmcys.ysm.diagnostics.StorageTrace;
import com.elfmcys.ysm.diagnostics.TextureTrace;
import com.elfmcys.ysm.diagnostics.TraceContext;

import com.elfmcys.ysm.model.domain.ModelId;
import com.elfmcys.ysm.model.storage.PreviewStorage;
import com.elfmcys.ysm.format.AssetLoadException;
import com.elfmcys.ysm.format.container.AssetContainerView;
import com.elfmcys.ysm.format.schema.file.AssetFileConstant;
import com.elfmcys.ysm.format.schema.file.ChunkDataSource;
import com.elfmcys.ysm.format.schema.file.FileImageSource;
import com.elfmcys.ysm.format.schema.model.ModelFileConstant;
import com.elfmcys.ysm.model.session.client.ClientCatalogProjection;
import com.elfmcys.ysm.model.session.client.ClientCatalogSnapshot;
import com.elfmcys.ysm.model.catalog.content.ModelContent;
import com.elfmcys.ysm.model.catalog.source.ModelCatalogSources;
import com.elfmcys.ysm.model.domain.ModelPackDescriptor;
import com.elfmcys.ysm.model.domain.ModelRepresentation;
import com.elfmcys.ysm.model.resource.RuntimeContentStore;
import com.elfmcys.ysm.model.storage.PreviewStore;
import com.elfmcys.ysm.natives.image.ImageSource;
import com.elfmcys.ysm.natives.image.ImageInput;
import com.elfmcys.ysm.model.resource.client.preview.ClientPreviewGenerator;

import com.elfmcys.ysm.proto.mixel.common.ImageProto;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/** Catalog-bound image access for local models. */
public final class ClientAssetRepository {
    private final ClientCatalogProjection catalogs;
    private final ResidentImages images = new ResidentImages();
    private final Function<ModelContent, ModelContent> exactContent;
    private final PreviewStorage previewStore;
    private final Executor workers;
    private final Function<ModelContent, CompletableFuture<ImageInput>> localPreview;

    public ClientAssetRepository(ClientCatalogProjection catalogs) {
        this(catalogs, Function.identity(), null, Runnable::run, ClientAssetRepository::missingLocalPreview);
    }

    public ClientAssetRepository(ClientCatalogProjection catalogs, RuntimeContentStore contentStore) {
        this(catalogs, Objects.requireNonNull(contentStore, "contentStore")::exact, null, Runnable::run,
            ClientAssetRepository::missingLocalPreview);
    }

    public ClientAssetRepository(ClientCatalogProjection catalogs, RuntimeContentStore contentStore,
        PreviewStorage previewStore, Executor workers) {
        this(catalogs, Objects.requireNonNull(contentStore, "contentStore")::exact,
            Objects.requireNonNull(previewStore, "previewStore"), Objects.requireNonNull(workers, "workers"),
            ClientAssetRepository::missingLocalPreview);
    }

    public ClientAssetRepository(ClientCatalogProjection catalogs, RuntimeContentStore contentStore,
        PreviewStorage previewStore, Executor workers,
        Function<ModelContent, CompletableFuture<ImageInput>> localPreview) {
        this(catalogs, Objects.requireNonNull(contentStore, "contentStore")::exact, previewStore, workers,
            localPreview);
    }

    private ClientAssetRepository(ClientCatalogProjection catalogs,
        Function<ModelContent, ModelContent> exactContent, PreviewStorage previewStore, Executor workers,
        Function<ModelContent, CompletableFuture<ImageInput>> localPreview) {
        this.catalogs = Objects.requireNonNull(catalogs, "catalogs");
        this.exactContent = Objects.requireNonNull(exactContent, "exactContent");
        this.previewStore = previewStore;
        this.workers = Objects.requireNonNull(workers, "workers");
        this.localPreview = Objects.requireNonNull(localPreview, "localPreview");
    }

    public Batch openBatch() {
        return new Batch(catalogs.snapshot(), ClientTrace.context());
    }

    private static CompletableFuture<ImageInput> missingLocalPreview(ModelContent ignored) {
        return CompletableFuture.failedFuture(new IOException("Client preview generator is unavailable"));
    }

    private static CompletableFuture<ImageSource> contentPresentation(BooleanSupplier cancelled, ModelContent content,
        ModelAssetSelector selector) {
        try {
            return CompletableFuture
                .completedFuture(imageSource(cancelled, content.representation(), content.chunks(), selector));
        } catch (AssetLoadException failure) {
            TextureTrace.decodeFailed(ResourceTrace.current(), content.representation().identity(), failure);
            return CompletableFuture.failedFuture(failure);
        } catch (IOException | RuntimeException failure) {
            return CompletableFuture.failedFuture(failure);
        }
    }

    private static ImageSource imageSource(BooleanSupplier cancelled, ModelRepresentation representation,
        ChunkDataSource chunks, ModelAssetSelector selector) throws IOException {
        var view = representation.view();
        if (selector instanceof ModelAssetSelector.ModelPreview) {
            var source = view.thumbnailSource(cancelled, chunks);
            if (source == null) {
                throw new IOException("Model contains no preview image");
            }
            return source;
        }
        if (!(selector instanceof ModelAssetSelector.ModelPresentation presentation)) {
            throw new IOException("Selector does not identify a model image");
        }
        var info = view.getManifest().info();
        return switch (presentation.asset()) {
            case MODEL_ICON -> {
                var source = view.iconSource(cancelled, chunks);
                if (source == null) {
                    throw new IOException("Model contains no icon");
                }
                yield source;
            }
            case AUTHOR_AVATAR -> {
                var metadata = info.metadataUnsafe();
                if (metadata == null || metadata.authors().isEmpty()
                    || presentation.index() >= metadata.authors().size()
                    || !metadata.authors().get(presentation.index()).hasAvatar()) {
                    throw new IOException("Model contains no requested author avatar");
                }
                yield view.getFileView().imageBlobSource(cancelled, chunks,
                    metadata.authors().get(presentation.index()).avatarUnsafe());
            }
            case GUI_FOREGROUND -> {
                var settings = info.settings();
                if (!settings.hasGuiForeground()) {
                    throw new IOException("Model contains no GUI foreground");
                }
                yield view.getFileView().imageBlobSource(cancelled, chunks, settings.guiForegroundUnsafe());
            }
            case GUI_BACKGROUND -> {
                var settings = info.settings();
                if (!settings.hasGuiBackground()) {
                    throw new IOException("Model contains no GUI background");
                }
                yield view.getFileView().imageBlobSource(cancelled, chunks, settings.guiBackgroundUnsafe());
            }
        };
    }

    private static CompletableFuture<ImageSource> localPackCover(ModelPackDescriptor pack) {
        try {
            var location = com.elfmcys.ysm.model.domain.CatalogLocation.directory(pack.hierarchy());
            var root = ModelCatalogSources.sources().stream().filter(value -> value.publicRoot() == location.root())
                .findFirst().orElseThrow(() -> new IOException("Pack root is unavailable"));
            var rootPath = root.path().toAbsolutePath().normalize();
            var file = rootPath.resolve(location.entry()).resolve("ysm-pack.png").normalize();
            if (!file.startsWith(rootPath)) {
                throw new IOException("Pack cover is unavailable");
            }
            return CompletableFuture
                .completedFuture(new FileImageSource(file, pack.coverSize(), pack.coverHash(), pack.coverFormat()));
        } catch (IOException | RuntimeException failure) {
            return CompletableFuture.failedFuture(failure);
        }
    }

    // rootKind is endpoint-local provenance and may differ for identical published content.
    static boolean samePackCoverContent(ModelPackDescriptor candidate, ModelPackDescriptor requested) {
        return candidate.hierarchy().equals(requested.hierarchy())
            && Objects.equals(candidate.coverHash(), requested.coverHash())
            && candidate.coverSize() == requested.coverSize()
            && candidate.coverFormat().equalsIgnoreCase(requested.coverFormat());
    }

    public final class Batch implements AutoCloseable {
        private final ClientCatalogSnapshot snapshot;
        private final Map<ModelId, ClientCatalogProjection.MemberIncarnation> imageMembers;
        private final TraceContext trace;
        private final AtomicBoolean closed = new AtomicBoolean();
        private final ArrayList<PendingAsset> assets = new ArrayList<>();
        private boolean submitted;
        private final java.util.concurrent.ConcurrentLinkedQueue<Runnable> completions =
            new java.util.concurrent.ConcurrentLinkedQueue<>();

        private Batch(ClientCatalogSnapshot snapshot, TraceContext trace) {
            this.snapshot = snapshot;
            this.trace = trace;
            imageMembers = new HashMap<>();
            snapshot.catalog().byModelId().keySet().forEach(id -> imageMembers.put(id, catalogs.member(id)));
        }

        Batch next() {
            if (closed.get())
                throw new IllegalStateException("Page batch is closed");
            return new Batch(snapshot, trace);
        }

        public ResidentImages images() {
            return images;
        }

        public ImageRequest imageRequest(ModelId modelId, ModelAssetSelector selector) {
            var content = snapshot.find(modelId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown model id: " + modelId)).content();
            var member = imageMembers.get(modelId);
            BooleanSupplier allowed = modelUse(content);
            var preview = selector instanceof ModelAssetSelector.ModelPreview;
            Supplier<ImageRequest.Load> acquire = () -> {
                checkRegistrationOpen();
                return registerModel(content, selector, preview);
            };
            try (var binding = StorageTrace.use(trace)) {
                var chunk = presentationChunk(content, selector);
                if (chunk != null) {
                    Object proof = chunk.hash() == null ? content.representation().identity()
                        : java.util.HexFormat.of().formatHex(chunk.hash());
                    var image = presentationImage(content, selector);
                    var interpretation =
                        image == null ? List.of() : List.of(image.format(), image.width(), image.height());
                    var identity = new ImageIdentity(modelId, selector, proof, interpretation, chunk.encoding(),
                        chunk.size(), chunk.decodeSize(), chunk.flags());
                    return new ImageRequest(ignored -> identity, allowed, ignored -> true, acquire);
                }
                if (!preview) {
                    var identity = new ImageIdentity(member, selector);
                    return new ImageRequest(ignored -> identity, allowed, ignored -> true, acquire);
                }
                var store = previewStore == null ? null : previewStore.forBinding(content.storageBinding());
                var container = content.representation().containerId();
                Object version = store == null ? member : store.observe(container);
                var reload = catalogs.previewReload();
                Function<ImageInput, Object> imageVersion =
                    source -> source instanceof PreviewStore.EncodedPreview data && data.version() != null
                        ? data.version() : version;
                Function<ImageInput, ImageIdentity> identity =
                    source -> new ImageIdentity(modelId, selector, container, imageVersion.apply(source), reload);
                return new ImageRequest(identity, allowed, source -> catalogs.previewReload() == reload
                    && (store == null || store.current(container, (PreviewStore.Version)imageVersion.apply(source))),
                    acquire);
            } catch (IOException failure) {
                throw new CompletionException(failure);
            }
        }

        private BooleanSupplier modelUse(ModelContent content) {
            var id = content.modelId();
            var incarnation = imageMembers.get(id);
            return () -> !closed.get() && incarnation != null && incarnation.current()
                && catalogs.snapshot().find(id).map(entry -> entry.content() == content).orElse(false);
        }

        public ImageRequest coverRequest(ModelPackDescriptor pack) {
            var identity = new ImageIdentity(pack.hierarchy(), pack.coverHash() == null ? pack : pack.coverHash(),
                pack.coverFormat().toUpperCase(java.util.Locale.ROOT), pack.coverSize());
            return new ImageRequest(ignored -> identity,
                () -> !closed.get()
                    && catalogs.snapshot().packs().stream().anyMatch(value -> samePackCoverContent(value, pack)),
                ignored -> true, () -> cover(pack));
        }

        private ImageRequest.Load cover(ModelPackDescriptor pack) {
            checkRegistrationOpen();
            if (pack.coverHash() == null)
                return registerEager(
                    () -> CompletableFuture.failedFuture(new IOException("Model pack contains no cover")));
            var local = catalogs.localState().packs().stream().filter(value -> samePackCoverContent(value, pack))
                .findFirst().orElse(null);
            if (local != null)
                return registerEager(() -> localPackCover(local));
            return registerEager(
                () -> CompletableFuture.failedFuture(new IOException("Model pack cover is unavailable")));
        }

        public synchronized void submit() {
            checkRegistrationOpen();
            submitted = true;
        }

        /** Consumes leaf completions on the page owner, before the next frame is forked. */
        public void advance() {
            advance(32);
        }

        int advance(int budget) {
            for (int count = 0; count < budget; count++) {
                var completion = completions.poll();
                if (completion == null)
                    return count;
                completion.run();
            }
            return budget;
        }

        private <T> void watch(CompletableFuture<T> leaf, java.util.function.BiConsumer<T, Throwable> adopt,
            java.util.function.Consumer<T> discard) {
            leaf.whenComplete((value, failure) -> {
                if (closed.get()) {
                    discard.accept(value);
                    return;
                }
                Runnable completion = () -> {
                    if (closed.get())
                        discard.accept(value);
                    else
                        adopt.accept(value, failure);
                };
                completions.add(completion);
                // Close may have drained the queue before the producer published its leaf.
                if (closed.get() && completions.remove(completion))
                    discard.accept(value);
            });
        }

        private void checkRegistrationOpen() {
            if (submitted || closed.get()) {
                throw new IllegalStateException("Asset batch is already submitted or cancelled");
            }
        }

        private boolean cancelled() {
            return closed.get();
        }

        private ImageRequest.Load registerModel(ModelContent content, ModelAssetSelector selector, boolean preview) {
            var use = modelUse(content);
            if (!use.getAsBoolean())
                return () -> PreviewResult.Discarded.INSTANCE;
            ImageRequest.Load result;
            try (var ignored = StorageTrace.use(trace)) {
                result = registerContent(content, selector, preview);
            }
            assets.get(assets.size() - 1).current = use;
            return result;
        }

        private ImageRequest.Load registerContent(ModelContent content, ModelAssetSelector selector, boolean preview) {
            var readable = exactContent.apply(content);
            if (preview) {
                return registerEager(() -> resolveLocalPreview(readable));
            }
            return registerEager(() -> contentPresentation(this::cancelled, readable, selector));
        }

        private CompletableFuture<ImageInput> resolveLocalPreview(ModelContent content) {
            try {
                return Objects.requireNonNull(localPreview.apply(content),
                    "Local preview resolver returned no operation");
            } catch (RuntimeException failure) {
                return CompletableFuture.failedFuture(failure);
            }
        }

        private ImageRequest.Load registerEager(Supplier<CompletableFuture<? extends ImageInput>> loader) {
            var asset = register();
            asset.started = true;
            try {
                var leaf = loader.get();
                asset.preparation = leaf;
                watch(leaf,
                    (source,
                        failure) -> publish(asset, new Resolved(
                            source == null ? PreviewResult.Absent.INSTANCE : new PreviewResult.Data(source), failure)),
                    ClientAssetRepository::release);
            } catch (RuntimeException failure) {
                asset.finish(null, failure);
            }
            return asset;
        }

        private PendingAsset register() {
            var pending = new PendingAsset();
            assets.add(pending);
            return pending;
        }

        private void publish(PendingAsset asset, Resolved resolved) {
            if (closed.get() || !asset.current.getAsBoolean() || !resolved.current.getAsBoolean()) {
                release(resolved.outcome);
                asset.finish(PreviewResult.Discarded.INSTANCE, null);
            } else if (resolved.failure == null) {
                if (!asset.finish(resolved.outcome, null))
                    release(resolved.outcome);
            } else {
                asset.finish(null, resolved.failure);
            }
        }

        private <T extends ImageInput> CompletableFuture<T> readImage(java.util.concurrent.Callable<T> reader) {
            var leaf = new CompletableFuture<T>();
            try {
                workers.execute(() -> {
                    if (leaf.isCancelled())
                        return;
                    try (var ignored = StorageTrace.use(trace)) {
                        var image = reader.call();
                        if (!leaf.complete(image))
                            release(image);
                    } catch (Throwable failure) {
                        leaf.completeExceptionally(failure);
                    }
                });
            } catch (RuntimeException failure) {
                leaf.completeExceptionally(failure);
            }
            return leaf;
        }

        @Override
        public synchronized void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            Throwable failure = null;
            for (var asset : assets) {
                if (asset.preparation != null)
                    failure = cleanup(failure, () -> asset.preparation.cancel(false));
                failure = cleanup(failure, () -> release(asset.outcome));
                asset.outcome = PreviewResult.Discarded.INSTANCE;
                asset.failure = null;
            }
            assets.clear();
            for (Runnable completion; (completion = completions.poll()) != null;)
                failure = cleanup(failure, completion);
            if (failure instanceof Error error)
                throw error;
            if (failure instanceof RuntimeException error)
                throw error;
        }

        private final class PendingAsset implements ImageRequest.Load {
            private PreviewResult outcome;
            private Throwable failure;

            @Override
            public PreviewResult poll() {
                if (failure != null)
                    throw new CompletionException(failure);
                return outcome;
            }

            private boolean finished() {
                return outcome != null || failure != null;
            }

            private boolean finish(PreviewResult outcome, Throwable failure) {
                if (finished())
                    return false;
                this.outcome = outcome;
                this.failure = failure;
                return true;
            }

            private CompletableFuture<?> preparation;
            private boolean started;
            private BooleanSupplier current = () -> true;
        }
    }

    private static Throwable cleanup(Throwable primary, Runnable action) {
        try {
            action.run();
        } catch (Throwable failure) {
            if (primary == null)
                return failure;
            if (primary != failure)
                primary.addSuppressed(failure);
        }
        return primary;
    }

    private static AssetContainerView.ChunkInfo presentationChunk(ModelContent content, ModelAssetSelector selector)
        throws IOException {
        var view = content.representation().view();
        if (selector instanceof ModelAssetSelector.ModelPreview) {
            return view.thumbnailChunk();
        }
        var presentation = (ModelAssetSelector.ModelPresentation)selector;
        if (presentation.asset() == ModelAssetSelector.PresentationAsset.MODEL_ICON) {
            return view.getFileView().getAssetView().getChunkInfo(ModelFileConstant.THUMB_ICON_CHUNK_NAME);
        }
        var image = presentationImage(content, selector);
        return image == null ? null
            : view.getFileView().getAssetView().getChunkInfo(AssetFileConstant.BLOB_CHUNK_PREFIX + image.blobId());
    }

    private static ImageProto presentationImage(ModelContent content, ModelAssetSelector selector) {
        if (!(selector instanceof ModelAssetSelector.ModelPresentation presentation)
            || presentation.asset() == ModelAssetSelector.PresentationAsset.MODEL_ICON)
            return null;
        var info = content.representation().view().getManifest().info();
        ImageProto image;
        if (presentation.asset() == ModelAssetSelector.PresentationAsset.AUTHOR_AVATAR) {
            var metadata = info.metadataUnsafe();
            if (metadata == null || metadata.authors().isEmpty() || presentation.index() >= metadata.authors().size()
                || !metadata.authors().get(presentation.index()).hasAvatar()) {
                return null;
            }
            image = metadata.authors().get(presentation.index()).avatarUnsafe();
        } else if (presentation.asset() == ModelAssetSelector.PresentationAsset.GUI_FOREGROUND) {
            var settings = info.settings();
            if (!settings.hasGuiForeground())
                return null;
            image = settings.guiForegroundUnsafe();
        } else {
            var settings = info.settings();
            if (!settings.hasGuiBackground())
                return null;
            image = settings.guiBackgroundUnsafe();
        }
        return image;
    }

    private static void release(ImageInput image) {
        if (image != null)
            image.close();
    }

    private static void release(PreviewResult outcome) {
        if (outcome instanceof PreviewResult.Data data)
            release(data.image());
    }

    private record Resolved(PreviewResult outcome, Throwable failure, BooleanSupplier current) {
        private Resolved(PreviewResult outcome, Throwable failure) {
            this(outcome, failure, () -> true);
        }
    }
}
