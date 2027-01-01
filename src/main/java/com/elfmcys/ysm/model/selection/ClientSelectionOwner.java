package com.elfmcys.ysm.model.selection;

import com.elfmcys.ysm.capability.PlayerAnimatableCapability;
import com.elfmcys.ysm.diagnostics.StorageTrace;
import com.elfmcys.ysm.diagnostics.TraceCategory;
import com.elfmcys.ysm.diagnostics.TraceContext;
import com.elfmcys.ysm.model.catalog.snapshot.CatalogSnapshot;
import com.elfmcys.ysm.model.catalog.snapshot.CatalogSnapshot.SelectionResolution;
import com.elfmcys.ysm.model.domain.ModelId;
import com.elfmcys.ysm.model.domain.PublishedModelId;
import com.elfmcys.ysm.model.domain.TextureId;
import com.elfmcys.ysm.model.roaming.RoamingDictionary;
import com.elfmcys.ysm.model.storage.NamedRoamingSnapshot;
import com.elfmcys.ysm.model.storage.PlayerPreferences;
import com.elfmcys.ysm.model.storage.StorageQuery;
import com.elfmcys.ysm.model.storage.StorageWriteBuffer;
import com.elfmcys.ysm.natives.storage.StorageDeliveryException;
import java.util.*;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/** One local session owns all intent numbers, producer scopes, install feedback and preference adoptions. */
public final class ClientSelectionOwner implements AutoCloseable {
    private static final SelectionTarget INTRINSIC = new SelectionTarget(null, "");
    // Large packs legitimately take well over 30s to first-bake all targets/animations on a laptop;
    // a short deadline produced false TIMEOUT failures for models that then installed successfully.
    private static final long WAIT_MILLIS = 180_000;
    private final Host host;
    private final PlayerPreferences store;
    private final PlayerPreferenceSession roaming;
    private final LongSupplier clock;
    private final SwitchCooldown cooldown = new SwitchCooldown();
    private final Supplier<TraceContext> trace;
    private final Set<ModelId> favourites = new HashSet<>();
    private final Set<ModelId> staging = new HashSet<>();
    private final Map<ModelId, Boolean> favouriteEdits = new HashMap<>();
    private StorageQuery<PlayerPreferences.Favourite> favouritePage;
    private PlayerPreferences.LocalSelection rememberedLocal;
    private Kind localRestoreKind;
    private CatalogSnapshot observedLocalCatalog;
    private UUID account;
    private Object authority;
    private long lastIntentId;
    private Intent pending;
    private CurrentSelection current;
    private Object committedMember;
    private Object binding;
    private Player appliedPlayer;
    private boolean installWaiting;
    private long installationStarted;
    private boolean closed;

    public record CurrentSelection(SelectionTarget target, long intentId, RoamingDictionary dictionary,
        PlayerPreferenceSession.Scope operation) {
    }

    public enum FailureStage {
        PREPARATION, REJECTED, INSTALLATION, TIMEOUT
    }

    public interface Player {
        void waitForAsyncUpdate();

        void selectModel(ModelId model, String texture, Object operation);

        boolean installedForSelection(Object operation);

        boolean matchesSelection(SelectionTarget target);

        Throwable modelLoadFailure();

        void forceWorldIntrinsic();

        void revokeAssignment();

        int entityId();

        PlayerAnimatableCapability.RoamingSnapshot roamingSnapshot(PublishedModelId model);
    }

    public interface Host {
        Object authority();

        boolean canSwitchModel();

        /** The adopted Local catalog, shared with member and field qualification. */
        CatalogSnapshot localCatalog();

        UUID account();

        Player player();

        /** Stable member identity including its container, available before remote metadata activation. */
        Object member(SelectionTarget target);

        /** Null until the published member has metadata. Rejected textures throw. */
        List<String> fields(SelectionTarget target);

        boolean fullReady(SelectionTarget target);

        boolean localContent(SelectionTarget target);

        PlayerPreferences.LocalSelection localFallback();

        void failure(FailureStage stage, Throwable failure);

        void readFailure(Throwable failure);

        void writeFailure(Throwable failure);

        void clearCompleted(boolean saved);
    }

    private enum Kind {
        USER, MODEL_CARD, CLEAR, RESTORE, RESTORE_MISSING, RESTORE_FAILED, RESTORE_UNAVAILABLE, RESTORE_REPLACEMENT;

        boolean user() {
            return this == USER || this == MODEL_CARD;
        }

        boolean restoresLocal() {
            return switch (this) {
                case RESTORE, RESTORE_MISSING, RESTORE_FAILED, RESTORE_UNAVAILABLE, RESTORE_REPLACEMENT -> true;
                default -> false;
            };
        }
    }

    private static final class Intent {
        final SelectionTarget requested;
        SelectionTarget target;
        Object member;
        final long started;
        final long id;
        Kind kind;
        final @Nullable SwitchCooldown.Base cooldownBase;
        RoamingDictionary dictionary;
        StorageQuery<String> textureRead;
        StorageWriteBuffer.Operation<NamedRoamingSnapshot> query;
        boolean preparationFailed;

        Intent(SelectionTarget target, Object member, long started, long id, Kind kind,
            @Nullable SwitchCooldown.Base cooldownBase) {
            this.requested = target;
            this.target = target;
            this.member = member;
            this.started = started;
            this.id = id;
            this.kind = kind;
            this.cooldownBase = cooldownBase;
        }

        void resetPreparation() {
            if (query != null)
                query.cancel();
            query = null;
            if (textureRead != null)
                textureRead.close();
            textureRead = null;
            dictionary = null;
            preparationFailed = false;
        }
    }

    public ClientSelectionOwner(Host host, PlayerPreferences store, LongSupplier clock) {
        this(host, store, clock, StorageTrace::current);
    }

    public ClientSelectionOwner(Host host, PlayerPreferences store, LongSupplier clock, Supplier<TraceContext> trace) {
        this.host = host;
        this.store = store;
        this.clock = clock;
        this.trace = trace;
        roaming = new PlayerPreferenceSession(store, store.writes(), host::writeFailure, host::readFailure, trace);
    }

    public @Nullable CurrentSelection currentSelection() {
        return current;
    }

    public SelectionTarget authority() {
        return current == null ? INTRINSIC : current.target();
    }

    public PlayerPreferenceSession roaming() {
        return roaming;
    }

    public boolean canSwitchModel() {
        return host.canSwitchModel();
    }

    public boolean permitsSelectionOf(SelectionTarget target) {
        return !closed && host.authority() != null && host.account() != null && host.player() != null
            && (target.identity().isIntrinsicDefault() ? target.texture().isEmpty() : canSwitchModel())
            && host.member(target) != null;
    }

    public boolean isWaitingForSelectionOrInstall() {
        return pending != null && !pending.preparationFailed || installWaiting;
    }

    public boolean waitingForInstallation() {
        return installWaiting;
    }

    public void select(SelectionTarget target) {
        bind();
        begin(target, Kind.USER);
    }

    public void selectModel(ModelId model, String defaultTexture) {
        bind();
        begin(new SelectionTarget(Objects.requireNonNull(model),
            TextureId.fitsSelection(defaultTexture) ? defaultTexture : ""), Kind.MODEL_CARD);
    }

    private void begin(SelectionTarget target, Kind kind) {
        if (closed || account == null || authority == null || !permitsSelectionOf(target))
            return;
        var member = host.member(target);
        if (kind != Kind.CLEAR) {
            if (pending != null && target.equals(pending.requested)
                && (kind == Kind.MODEL_CARD) == (pending.kind == Kind.MODEL_CARD) && pending.member == member) {
                if (kind == Kind.USER && pending.kind.restoresLocal())
                    pending.kind = Kind.USER;
                return;
            }
            if (kind != Kind.MODEL_CARD && keepInstalling(target, member, kind)) {
                cancelPending();
                rememberExplicitTexture(kind, target);
                return;
            }
        }
        boolean textureOnly = textureOnly(target, member, kind);
        if (kind != Kind.MODEL_CARD && !textureOnly && lastIntentId == Long.MAX_VALUE) {
            host.failure(FailureStage.REJECTED, new IllegalStateException("Selection intent identifiers exhausted"));
            return;
        }
        cancelPending();
        var now = clock.getAsLong();
        var cooldownBase = target.identity().isIntrinsicDefault() ? null : cooldown.request(now);
        // A model card may resolve to a texture delta and reuse the current producer.
        long id = kind == Kind.MODEL_CARD ? 0 : (textureOnly ? current.intentId() : ++lastIntentId);
        pending = new Intent(target, member, now, id, kind, cooldownBase);
        if (kind == Kind.MODEL_CARD) {
            try (var ignored = StorageTrace.use(trace.get())) {
                pending.textureRead = store.readTexture(account, target.modelId());
            }
        }
    }

    private boolean keepInstalling(SelectionTarget target, Object member, Kind kind) {
        return installWaiting && target.equals(current.target()) && committedMember == member
            && !(kind.user() && !localSelection(target).equals(rememberedLocal));
    }

    private boolean textureOnly(SelectionTarget target, Object member, Kind kind) {
        return kind.user() && current != null && committedMember == member
            && target.identity().equals(current.target().identity())
            && !target.texture().equals(current.target().texture());
    }

    public void clear(PublishedModelId identity) {
        bind();
        if (closed || account == null || authority == null)
            return;
        if (current != null && current.target().identity().equals(identity)) {
            begin(current.target(), Kind.CLEAR);
        } else {
            clearStored(identity);
        }
    }

    private void clearStored(PublishedModelId identity) {
        roaming.clearStored(account, identity, host::clearCompleted);
    }

    public void tick() {
        if (closed)
            return;
        bind();
        roaming.tick();
        if (authority == null || account == null)
            return;
        readFavourites();
        var player = host.player();
        if (player == null)
            return;
        restoreLocal();
        if (pending != null)
            advance(pending, player);
        if (current == null)
            return;
        if (appliedPlayer != player) {
            player.selectModel(current.target().modelId(), current.target().texture(), current.operation());
            appliedPlayer = player;
            if (!installWaiting)
                installationStarted = clock.getAsLong();
            installWaiting = true;
        }
        if (installWaiting) {
            if (player.installedForSelection(current.operation()) && player.matchesSelection(current.target()))
                installWaiting = false;
            else if (player.modelLoadFailure() != null) {
                installWaiting = false;
                host.failure(FailureStage.INSTALLATION, player.modelLoadFailure());
            } else if (clock.getAsLong() - installationStarted >= WAIT_MILLIS) {
                installWaiting = false;
                host.failure(FailureStage.TIMEOUT, new IllegalStateException("Selection installation timed out"));
            }
        }
    }

    private void restoreLocal() {
        if (rememberedLocal == null || pending != null && !pending.kind.restoresLocal())
            return;
        var catalog = host.localCatalog();
        if (catalog == observedLocalCatalog)
            return;
        observedLocalCatalog = catalog;
        var kind = localRestoreKind;
        var target = INTRINSIC;
        if (rememberedLocal.identity() instanceof PublishedModelId.Model saved) {
            var resolution = catalog.resolveSelection(saved.hash(), rememberedLocal.location());
            if (resolution instanceof SelectionResolution.Current)
                target = new SelectionTarget(saved.hash(), rememberedLocal.texture());
            else if (resolution instanceof SelectionResolution.Replacement replacement) {
                target = SelectionTarget.recovered(replacement.record(), rememberedLocal.texture());
                kind = Kind.RESTORE_REPLACEMENT;
            } else
                kind = Kind.RESTORE_UNAVAILABLE;
        }
        var member = host.member(target);
        if (pending != null && pending.kind == kind && pending.member == member && pending.target.equals(target))
            return;
        cancelPending();
        if (current != null && current.target().equals(target) && committedMember == member && member != null)
            return;
        if (!target.identity().isIntrinsicDefault() && !usableLocalTarget(target, member)) {
            target = INTRINSIC;
            kind = Kind.RESTORE_UNAVAILABLE;
            if (current != null && current.target().equals(INTRINSIC))
                return;
        }
        begin(target, kind);
    }

    private boolean usableLocalTarget(SelectionTarget target, @Nullable Object member) {
        if (member == null || !canSwitchModel())
            return false;
        try {
            return host.fields(target) != null;
        } catch (IllegalArgumentException missingTargetOrTexture) {
            return false;
        }
    }

    private PlayerPreferences.LocalSelection localSelection(SelectionTarget target) {
        var location =
            target.modelId() == null ? null : host.localCatalog().byModelId().get(target.modelId()).location();
        return new PlayerPreferences.LocalSelection(target.identity(), target.texture(), location);
    }

    private void advance(Intent intent, Player player) {
        if (!qualified(intent)) {
            cancelPending();
            return;
        }
        var elapsed = clock.getAsLong() - intent.started;
        if (elapsed >= WAIT_MILLIS && !intent.preparationFailed) {
            failPreparation(intent, FailureStage.TIMEOUT, new IllegalStateException("Selection preparation timed out"));
            return;
        }
        if (intent.dictionary == null) {
            try {
                // The roaming layout belongs to the model even when its requested texture cannot be used locally.
                var dictionaryTarget = intent.kind == Kind.MODEL_CARD && !intent.target.texture().isEmpty()
                    ? new SelectionTarget(intent.target.modelId(), "") : intent.target;
                var fields = host.fields(dictionaryTarget);
                if (fields == null)
                    return;
                intent.dictionary = RoamingDictionary.declarations(fields);
            } catch (RuntimeException invalid) {
                failPreparation(intent, FailureStage.PREPARATION, invalid);
                return;
            }
        }
        boolean persistable = true;
        String temporaryReason = null;
        NamedRoamingSnapshot initial = null;
        var scope = roaming.scope();
        var layout = Arrays.asList(intent.dictionary.names());
        if (intent.kind != Kind.CLEAR && (scope == null || !scope.identity().equals(intent.target.identity()))) {
            if (intent.query == null) {
                try (var ignored = StorageTrace.use(trace.get())) {
                    intent.query = store.restoreRoaming(account, intent.target.identity(), Set.copyOf(layout));
                }
            }
            try {
                var result = intent.query.poll();
                if (result == null)
                    return;
                persistable = result.succeeded() && result.rows().size() == 1;
                if (persistable)
                    initial = result.rows().get(0);
                else
                    temporaryReason = result.succeeded() ? "INVALID_RESULT" : result.failure().name();
            } catch (StorageDeliveryException failure) {
                persistable = false;
                temporaryReason = "DELIVERY_FAILED";
            }
        }
        if (!resolveTexturePreference(intent))
            return;
        if (intent.kind == Kind.MODEL_CARD && keepInstalling(intent.target, intent.member, intent.kind)) {
            cancelPending();
            return;
        }
        boolean textureOnly = textureOnly(intent.target, intent.member, intent.kind);
        if (!textureOnly && intent.id == 0 && lastIntentId == Long.MAX_VALUE) {
            failPreparation(intent, FailureStage.REJECTED,
                new IllegalStateException("Selection intent identifiers exhausted"));
            return;
        }
        // The storage read can use the time already owed to the previous switch.
        if (intent.cooldownBase != null && intent.cooldownBase.present()
            && intent.cooldownBase.waiting(clock.getAsLong(), host.localContent(intent.target))
            && !host.fullReady(intent.target))
            return;
        player.waitForAsyncUpdate();
        if (!qualified(intent) || player != host.player()) {
            if (pending == intent)
                cancelPending();
            return;
        }
        if (clock.getAsLong() - intent.started >= WAIT_MILLIS) {
            failPreparation(intent, FailureStage.TIMEOUT, new IllegalStateException("Selection preparation timed out"));
            return;
        }
        var saved = intent.kind.user() || intent.kind == Kind.RESTORE_REPLACEMENT ? localSelection(intent.target)
            : null;
        if (textureOnly) {
            current =
                new CurrentSelection(intent.target, current.intentId(), current.dictionary(), current.operation());
        } else {
            if (intent.kind == Kind.CLEAR) {
                clearStored(intent.target.identity());
            } else if (scope != null && scope.identity().equals(intent.target.identity())) {
                var memory = roaming.snapshot(scope);
                if (layout.containsAll(Arrays.asList(memory.names()))) {
                    initial = memory;
                    persistable = roaming.persistable(scope);
                } else {
                    host.readFailure(
                        new IllegalArgumentException("Previous roaming fields are absent from the new player target"));
                    persistable = false;
                    temporaryReason = "PREVIOUS_LAYOUT_INCOMPATIBLE";
                }
            }
            if (initial == null)
                initial = new NamedRoamingSnapshot(intent.dictionary.names(), new float[intent.dictionary.size()]);
            long id = intent.id == 0 ? ++lastIntentId : intent.id;
            var operation = roaming.select(account, binding, intent.target.identity(), id, initial, persistable);
            current = new CurrentSelection(intent.target, id, intent.dictionary, operation);
        }
        pending = null;
        committedMember = intent.member;
        appliedPlayer = player;
        installWaiting = true;
        installationStarted = intent.started;
        if (intent.cooldownBase != null)
            cooldown.admit(clock.getAsLong());
        player.selectModel(intent.target.modelId(), intent.target.texture(), current.operation());
        var diagnostic = trace.get();
        if (diagnostic != null) {
            if (textureOnly && diagnostic.enabled(TraceCategory.ANIMATION)) {
                diagnostic.info(TraceCategory.ANIMATION, "Selection texture entity=" + player.entityId() + " intent="
                    + current.intentId() + " texture=" + intent.target.texture() + " result=committed");
            } else if (!textureOnly && diagnostic.enabled(TraceCategory.ENTITY)) {
                diagnostic.info(TraceCategory.ENTITY,
                    "Selection entity=" + player.entityId() + " model=" + intent.target.identity() + " intent="
                        + current.intentId() + " source=" + intent.kind + " result=committed");
            }
            if (temporaryReason != null && diagnostic.enabled(TraceCategory.ANIMATION))
                diagnostic.info(TraceCategory.ANIMATION,
                    "Roaming baseline entity=" + player.entityId() + " model=" + intent.target.identity() + " intent="
                        + current.intentId() + " result=temporary_zero persistable=false reason=" + temporaryReason);
        }
        if (saved != null) {
            rememberedLocal = saved;
            localRestoreKind = Kind.RESTORE;
            observedLocalCatalog = host.localCatalog();
            roaming.writeLocalSelection(account, rememberedLocal);
        }
        rememberExplicitTexture(intent.kind, intent.target);
    }

    private boolean resolveTexturePreference(Intent intent) {
        var query = intent.textureRead;
        if (query == null)
            return true;
        var completion = query.poll();
        if (completion == null)
            return false;
        query.close();
        intent.textureRead = null;
        var result = completion.result();
        if (completion.failure() != null) {
            host.readFailure(completion.failure());
        } else if (result != null && !result.succeeded()) {
            host.readFailure(new IllegalStateException("Texture preference read failed: " + result.failure()));
        } else if (result != null && !result.rows().isEmpty()) {
            var preferred = new SelectionTarget(intent.requested.modelId(), result.rows().get(0));
            if (usableCardTexture(preferred)) {
                intent.target = preferred;
                return true;
            }
        }
        if (!intent.requested.texture().isEmpty() && !usableCardTexture(intent.requested))
            intent.target = new SelectionTarget(intent.requested.modelId(), "");
        return true;
    }

    private boolean usableCardTexture(SelectionTarget target) {
        try {
            return host.fields(target) != null;
        } catch (IllegalArgumentException missingTexture) {
            return false;
        }
    }

    private void rememberExplicitTexture(Kind kind, SelectionTarget target) {
        if (kind == Kind.USER && target.modelId() != null && !target.texture().isEmpty())
            roaming.writeTexture(account, target.modelId(), target.texture());
    }

    private void failPreparation(Intent intent, FailureStage stage, RuntimeException failure) {
        cancelPending();
        host.failure(stage, failure);
        if (intent.kind == Kind.RESTORE_REPLACEMENT && (current == null || !current.target().equals(INTRINSIC)))
            begin(INTRINSIC, Kind.RESTORE_UNAVAILABLE);
    }

    private boolean qualified(Intent intent) {
        return !closed && pending == intent && authority == host.authority() && Objects.equals(account, host.account())
            && (!intent.kind.restoresLocal() || observedLocalCatalog == host.localCatalog())
            && (intent.target.identity().isIntrinsicDefault() || canSwitchModel())
            && host.member(intent.target) == intent.member;
    }

    private void bind() {
        if (closed)
            return;
        var nextAuthority = host.authority();
        var nextAccount = host.account();
        if (authority == nextAuthority && Objects.equals(account, nextAccount))
            return;
        retireBinding();
        if (authority != nextAuthority)
            lastIntentId = 0;
        binding = new Object();
        authority = nextAuthority;
        account = nextAccount;
        if (account == null || authority == null)
            return;
        favouritePage = pageFavourites("");
        roaming.restoreLocalSelection(account, host.localFallback(), (value, source) -> {
            rememberedLocal = value;
            localRestoreKind = switch (source) {
                case RECORD -> Kind.RESTORE;
                case MISSING -> Kind.RESTORE_MISSING;
                case FAILED -> Kind.RESTORE_FAILED;
            };
        });
    }

    public boolean favourite(ModelId id) {
        return favourites.contains(id);
    }

    public void favourite(ModelId id, boolean selected) {
        bind();
        if (account == null || authority == null || closed)
            return;
        boolean changed = selected ? favourites.add(id) : favourites.remove(id);
        if (favouritePage != null)
            favouriteEdits.put(id, selected);
        roaming.writeFavourite(account, id, selected);
        if (changed) {
            var diagnostic = trace.get();
            if (diagnostic != null && diagnostic.enabled(TraceCategory.ENTITY))
                diagnostic.info(TraceCategory.ENTITY,
                    "Favourite player=" + account + " model=" + id + " selected=" + selected + " result=committed");
        }
    }

    private static void setFavourite(Set<ModelId> values, ModelId id, boolean selected) {
        if (selected)
            values.add(id);
        else
            values.remove(id);
    }

    private void readFavourites() {
        if (favouritePage == null)
            return;
        var completion = favouritePage.poll();
        if (completion == null)
            return;
        favouritePage.close();
        favouritePage = null;
        var result = completion.result();
        if (completion.failure() != null || result == null || !result.succeeded()) {
            favourites.clear();
            host.readFailure(completion.failure() != null ? completion.failure()
                : new IllegalStateException("Favourite read failed: " + result));
        } else if (!result.rows().isEmpty()) {
            for (var row : result.rows())
                setFavourite(staging, row.identity(), row.selected());
            favouritePage = pageFavourites(result.rows().get(result.rows().size() - 1).identity().toString());
            return;
        } else {
            favouriteEdits.forEach((id, selected) -> setFavourite(staging, id, selected));
            favourites.clear();
            favourites.addAll(staging);
        }
        staging.clear();
        favouriteEdits.clear();
    }

    private StorageQuery<PlayerPreferences.Favourite> pageFavourites(String afterIdentity) {
        try (var ignored = StorageTrace.use(trace.get())) {
            return store.pageFavourites(account, afterIdentity);
        }
    }

    private void cancelPending() {
        if (pending != null)
            pending.resetPreparation();
        pending = null;
    }

    private void retireBinding() {
        retireSelection();
        if (favouritePage != null)
            favouritePage.close();
        favouritePage = null;
        staging.clear();
        favourites.clear();
        favouriteEdits.clear();
        roaming.retireAccount();
        rememberedLocal = null;
        localRestoreKind = null;
        observedLocalCatalog = null;
    }

    private void retireSelection() {
        var previous = appliedPlayer;
        cancelPending();
        cooldown.reset();
        current = null;
        committedMember = null;
        appliedPlayer = null;
        installWaiting = false;
        if (previous != null)
            previous.revokeAssignment();
    }

    @Override
    public void close() {
        closed = true;
        retireBinding();
        account = null;
        authority = null;
        binding = null;
    }
}
