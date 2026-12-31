package com.elfmcys.ysm.capability;

import com.elfmcys.ysm.client.animation.AnimationParallelTicker;
import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.diagnostics.TraceCategory;
import com.elfmcys.ysm.diagnostics.TraceContext;
import com.elfmcys.ysm.model.domain.ModelId;
import com.elfmcys.ysm.model.domain.PublishedModelId;
import com.elfmcys.ysm.expression.aot.EntityExpressionRuntime;
import com.elfmcys.ysm.model.selection.PlayerPreferenceSession;
import com.elfmcys.ysm.model.storage.NamedRoamingSnapshot;
import dev.semaweave.RoamingPayload;
import net.minecraft.world.entity.player.Player;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/** Owns the installed model's local roaming projection and its persisted baseline. */
final class ClientRoamingSession {
    private static final RoamingPayload EMPTY = new RoamingPayload(new short[0], new float[0]);
    private final Player player;
    private final boolean localPlayer;
    private final Supplier<Object> selectionOperation;
    private ModelId currentHash;
    private PublishedModelId currentIdentity;
    private java.util.List<String> currentFields;
    private EntityExpressionRuntime.Installation currentInstallation;
    private Object currentOperation;
    private PlayerPreferenceSession.Scope currentScope;
    private PlayerPreferenceSession preferenceSession;
    private boolean restored;

    ClientRoamingSession(Player player, boolean localPlayer, Supplier<Object> selectionOperation) {
        this.player = player;
        this.localPlayer = localPlayer;
        this.selectionOperation = selectionOperation;
    }

    void preferences(PlayerPreferenceSession session) {
        preferenceSession = session;
    }

    private PlayerPreferenceSession preferences() {
        return preferenceSession != null ? preferenceSession : com.elfmcys.ysm.model.service.ClientModelService
            .current().map(service -> service.selection()).map(owner -> owner.roaming()).orElse(null);
    }

    record LocalBaseline(PlayerPreferenceSession.Scope scope, @Nullable NamedRoamingSnapshot values) {
    }

    @Nullable
    LocalBaseline captureLocalBaseline(PublishedModelId identity) {
        var preferences = localPlayer ? preferences() : null;
        var scope = preferences == null ? null : preferences.scope();
        if (scope == null || selectionOperation.get() != scope || !scope.identity().equals(identity)
            || player != null && !scope.player().equals(player.getUUID()))
            return null;
        return new LocalBaseline(scope, preferences.snapshot(scope));
    }

    Runnable prepare(ModelId key, EntityExpressionRuntime.PreparedInstallation prepared, PublishedModelId identity,
        @Nullable TraceContext trace, @Nullable LocalBaseline localBaseline) {
        var fields = prepared.installation().roamingFields();
        var operation = selectionOperation.get();
        var baseline = localBaseline == null ? null : localBaseline.values();
        var installation = prepared.installation();
        if (localPlayer) {
            var payload = baseline == null ? EMPTY : baseline.toPayload(fields);
            prepared.initializeRoaming(payload);
            if (trace != null)
                prepared.reportRoamingAdoption(() -> reportInitial(trace, identity, baseline));
        } else {
            prepared.initializeRoaming(EMPTY);
        }
        return () -> {
            currentHash = key;
            currentIdentity = identity;
            currentFields = fields;
            currentInstallation = installation;
            currentOperation = operation;
            currentScope = localBaseline == null ? null : localBaseline.scope();
            restored = baseline != null;
        };
    }

    private void reportInitial(TraceContext trace, PublishedModelId identity, @Nullable NamedRoamingSnapshot baseline) {
        if (!trace.enabled(TraceCategory.ANIMATION))
            return;
        var values = new StringBuilder("[");
        if (baseline != null) {
            for (int i = 0; i < baseline.names().length; i++) {
                if (i != 0)
                    values.append(", ");
                values.append(baseline.names()[i]).append('=').append(baseline.values()[i]);
            }
        }
        trace.info(TraceCategory.ANIMATION,
            "Roaming installed entity=" + subjectId() + " model=" + identity + " initial=" + values.append(']'));
    }

    void modelReset() {
        currentHash = null;
        currentIdentity = null;
        currentFields = null;
        currentInstallation = null;
        currentOperation = null;
        currentScope = null;
        restored = false;
    }

    ModelId currentRoamingKey() {
        return currentFields == null ? null : currentHash;
    }

    private int subjectId() {
        return player == null ? -1 : player.getId();
    }

    private void maintainLocalChanges(RoamingPayload delta, @Nullable TraceContext trace) {
        var preferences = preferences();
        if (localPlayer && restored && preferences != null && preferences.scope() == currentScope
            && currentOperation == currentScope)
            preferences.adopt(currentScope,
                NamedRoamingSnapshot.fromPayload(currentInstallation.roamingFields(), delta), trace);
    }

    EntityExpressionRuntime.ProjectionSink prepareLocalProjection() {
        var destination = player == null ? null : AnimationParallelTicker.vehicleProjection(player);
        return prepareLocalProjection(destination);
    }

    EntityExpressionRuntime.ProjectionSink
        prepareLocalProjection(@Nullable AnimationParallelTicker.VehicleProjection destination) {
        var fields = currentFields;
        var source = currentInstallation;
        var scope = currentScope;
        var operation = currentOperation;
        var identity = currentIdentity;
        var trace = localPlayer ? ClientTrace.context() : null;
        return new EntityExpressionRuntime.ProjectionSink() {
            private boolean localApplied;

            public boolean adopt(RoamingPayload delta, boolean finalWindow) {
                if (!localPlayer || !restored || source == null || currentInstallation != source
                    || currentOperation != operation || preferences() == null || preferences().scope() != scope
                    || operation != scope)
                    return true;
                if (!localApplied) {
                    if (!source.commit(() -> {
                        maintainLocalChanges(delta, trace);
                    }))
                        return true;
                    localApplied = true;
                }
                if (destination == null)
                    return true;
                if (!finalWindow)
                    return false;
                if (destination.current(player))
                    destination.owner().adoptRoamingChanges(delta, fields, identity);
                return true;
            }
        };
    }

    PlayerAnimatableCapability.RoamingSnapshot snapshot(EntityExpressionRuntime runtime, PublishedModelId identity) {
        var preferences = localPlayer ? preferences() : null;
        var scope = preferences == null ? null : preferences.scope();
        if (!localPlayer || scope == null || !scope.identity().equals(identity) || !restored || currentScope != scope
            || currentOperation != scope || currentInstallation == null)
            return PlayerAnimatableCapability.RoamingSnapshot.unavailable(identity);
        var installation = currentInstallation;
        var operation = currentOperation;
        return runtime
            .sample(snapshot -> new PlayerAnimatableCapability.RoamingSnapshot(identity, snapshot.payload(),
                installation, operation, true))
            .orElseGet(() -> PlayerAnimatableCapability.RoamingSnapshot.unavailable(identity));
    }
}
