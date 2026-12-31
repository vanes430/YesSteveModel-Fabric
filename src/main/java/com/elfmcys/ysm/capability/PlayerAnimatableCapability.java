package com.elfmcys.ysm.capability;

import com.elfmcys.ysm.client.animation.AnimationParallelTicker;
import com.elfmcys.ysm.model.domain.ModelId;
import com.elfmcys.ysm.model.domain.PublishedModelId;
import com.elfmcys.ysm.client.compat.FirstPersonCompat;
import com.elfmcys.ysm.client.compat.bettercombat.BetterCombatCompat;
import com.elfmcys.ysm.client.entity.CustomPlayerEntity;
import com.elfmcys.ysm.model.resource.client.ModelRenderTarget;
import com.elfmcys.ysm.model.resource.client.ResourceRequest;
import com.elfmcys.ysm.expression.aot.EntityExpressionRuntime;
import com.elfmcys.ysm.geckolib3.core.event.predicate.AnimationEvent;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.geckolib3.model.AnimatedGeoModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;
import java.util.function.Supplier;

@Environment(EnvType.CLIENT)
public final class PlayerAnimatableCapability extends CustomPlayerEntity
    implements com.elfmcys.ysm.model.selection.ClientSelectionOwner.Player {
    private final ClientRoamingSession roamingSession;

    public PlayerAnimatableCapability(Player player) {
        super(player, player instanceof LocalPlayer, true);
        roamingSession = new ClientRoamingSession(player, player instanceof LocalPlayer, this::selectionOperation);
    }

    public void joined() {
        joinWorld();
    }

    @Override
    public int entityId() {
        return getEntity().getId();
    }

    @Override
    protected boolean worldSubjectSamplePublisher(Player subject) {
        return true;
    }

    @Override
    protected PlayerStateTracker createStateTracker(Player entity) {
        return new PlayerStateTracker(entity, entity instanceof LocalPlayer);
    }

    public PlayerStateTracker getStateTracker() {
        return (PlayerStateTracker)super.getStateTracker();
    }

    @Override
    protected Runnable prepareRoleInstallation(ModelRenderTarget target,
        com.elfmcys.ysm.expression.aot.EntityExpressionRuntime.PreparedInstallation prepared) {
        return preparePlayerRole(target, prepared, roamingSession.captureLocalBaseline(target.publishedId()));
    }

    @Override
    protected RoleInstallation captureWorldRole(ResourceRequest request) {
        var baseline = roamingSession.captureLocalBaseline(request.modelId());
        return (target, prepared) -> preparePlayerRole(target, prepared, baseline);
    }

    private Runnable preparePlayerRole(ModelRenderTarget target, EntityExpressionRuntime.PreparedInstallation prepared,
        @Nullable ClientRoamingSession.LocalBaseline baseline) {
        var player = super.prepareRoleInstallation(target, prepared);
        var roaming = roamingSession.prepare(target.modelHash(), prepared, target.publishedId(),
            isLocalPlayer() ? traceContext() : null, baseline);
        return () -> {
            player.run();
            roaming.run();
        };
    }

    @Override
    protected void onModelEnded() {
        super.onModelEnded();
        if (roamingSession != null && !hasInstalledModel())
            roamingSession.modelReset();
    }

    @Override
    protected void codeAnimation(AnimationEvent<? extends AnimatableEntity<Player>> animationEvent, boolean update) {
        super.codeAnimation(animationEvent, update);

        // Update first-person camera offset and head hiding
        AnimatedGeoModel model = getLoadedGeoModel();
        if (model != null && isLocalPlayer()) {
            var ctx = animationEvent.getRenderContext();
            if (ctx.firstPersonMod()) {
                if (model.getFirstPersonAllHead() != null) {
                    model.getFirstPersonAllHead().setHidden(true);
                }
                if (model.getFirstPersonViewLocator() != null) {
                    FirstPersonCompat.setHeadPos(model.getFirstPersonViewLocator().getPivot().y * getHeightScale());
                } else if (update) {
                    var head = model.getFirstPersonHead();
                    if (head != null) {
                        FirstPersonCompat.setHeadPos(head.getPivotY() * getHeightScale());
                    }
                }
            }
        }
    }

    @Override
    protected void recoverLastCodedAnimation() {
        super.recoverLastCodedAnimation();

        AnimatedGeoModel model = getLoadedGeoModel();
        if (model != null && isLocalPlayer()) {
            if ((FirstPersonCompat.isInstalled() || BetterCombatCompat.isInstalled())
                && model.getFirstPersonAllHead() != null) {
                model.getFirstPersonAllHead().setHidden(false);
            }
        }
    }

    @Override
    protected com.elfmcys.ysm.expression.aot.EntityExpressionRuntime.ProjectionSink prepareLocalProjection() {
        return roamingSession.prepareLocalProjection();
    }

    @Override
    protected Supplier<EntityExpressionRuntime.ProjectionSink> captureWorldProjection() {
        var destination = AnimationParallelTicker.vehicleProjection(getEntity());
        return () -> roamingSession.prepareLocalProjection(destination);
    }

    public RoamingSnapshot roamingSnapshot(com.elfmcys.ysm.model.domain.PublishedModelId authoritativeModelKey) {
        waitForAsyncUpdate();
        return roamingSession.snapshot(getExpressionRuntime(), authoritativeModelKey);
    }

    /** The roaming namespace of the applied model, or null before one is loaded. */
    public ModelId localRoamingKey() {
        return roamingSession.currentRoamingKey();
    }

    public record RoamingSnapshot(com.elfmcys.ysm.model.domain.PublishedModelId modelKey,
        dev.semaweave.RoamingPayload values,
        com.elfmcys.ysm.expression.aot.EntityExpressionRuntime.Installation installation, Object operation,
        boolean available) {
        public static RoamingSnapshot unavailable(com.elfmcys.ysm.model.domain.PublishedModelId key) {
            return new RoamingSnapshot(key, new dev.semaweave.RoamingPayload(new short[0], new float[0]), null, null,
                false);
        }
    }

}
