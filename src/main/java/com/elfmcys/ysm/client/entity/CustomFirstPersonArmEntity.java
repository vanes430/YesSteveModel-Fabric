package com.elfmcys.ysm.client.entity;

import com.elfmcys.ysm.geckolib3.model.AnimatedGeoBone;
import com.elfmcys.ysm.capability.PlayerAnimatableCapability;
import com.elfmcys.ysm.client.animation.condition.FPArmConditionManager;
import com.elfmcys.ysm.config.ClientConfig;
import com.elfmcys.ysm.geckolib3.core.builder.Animation;
import com.elfmcys.ysm.geckolib3.core.builder.controller.AnimationControllerData;
import com.elfmcys.ysm.geckolib3.core.event.predicate.AnimationEvent;
import com.elfmcys.ysm.geckolib3.core.manager.AnimationData;
import com.elfmcys.ysm.geckolib3.geo.render.built.GeoModel;
import com.elfmcys.ysm.geckolib3.geo.RenderContext;
import com.elfmcys.ysm.model.domain.RenderTargetIds;
import com.elfmcys.ysm.model.resource.client.AnimationStore;
import com.elfmcys.ysm.model.resource.client.ModelRenderTarget;
import com.elfmcys.ysm.model.resource.client.ResourceLease;
import com.elfmcys.ysm.model.resource.client.ResourceRequest;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Objects;
import java.util.function.Supplier;

public class CustomFirstPersonArmEntity extends AnimatableEntity<LocalPlayer> {
    private final PlayerAnimatableCapability mainModelEntity;
    private final Object bodyInstallation;
    private final FirstPersonModelState firstPersonState = new FirstPersonModelState();
    private String requestedTexture;
    private GeoModel armBonesModel;
    private AnimatedGeoBone leftArmBone;
    private AnimatedGeoBone rightArmBone;

    CustomFirstPersonArmEntity(LocalPlayer player, PlayerAnimatableCapability mainModelEntity,
        Object bodyInstallation) {
        super(player, false);
        this.mainModelEntity = mainModelEntity;
        this.bodyInstallation = bodyInstallation;
    }

    /** Consumes the caller's Ready lease for the joined body's effective FULL request. */
    boolean installBodyResource(ResourceRequest request, ResourceLease lease) {
        requestedTexture = request.requestedTexture();
        if (!installIndependentReady(request, lease))
            return false;
        firstPersonState.bind(getModelRenderTarget(), getLoadedGeoModel().getModel());
        return true;
    }

    @Override
    protected void prepareAnimationControllers(ModelRenderTarget target, AnimationData animations) {
        target.playerResources().fpArmControllerFactory().accept(this, animations);
    }

    @Override
    protected boolean presentationPermission() {
        return mainModelEntity != null && isPairedWith(mainModelEntity) && !ClientConfig.DISABLE_SELF_HANDS.get();
    }

    boolean isPairedWith(PlayerAnimatableCapability body) {
        return mainModelEntity == body && !body.hasPendingUpdate() && body.canConsumeInstallation(bodyInstallation);
    }

    public boolean updateArm(float partialTick) {
        // The hand pass runs after LevelRenderer has cleared its world scope.
        var updated = updateAnimationOnly(partialTick, RenderContext.levelImmutable());
        if (!updated)
            firstPersonState.invalidateArms();
        return updated;
    }

    @Override
    protected void tickAnimation(AnimationEvent<AnimatableEntity<LocalPlayer>> event) {
        var sample = event.renderTicks;
        firstPersonState.prepareArms(sample, false);
        var completed = false;
        try {
            super.tickAnimation(event);
            firstPersonState.prepareArms(sample, lastFrameUpdated);
            completed = true;
        } finally {
            if (!completed)
                firstPersonState.invalidateArms();
        }
    }

    public boolean hasPart(FirstPersonPart part) {
        return firstPersonState.hasPart(part);
    }

    public record PreparedPart(Object installation, GeoModel model, FirstPersonPart part, long revision) {
    }

    public PreparedPart preparePart(FirstPersonPart part, float partialTick) {
        if (!hasPart(part) || !isPresentationAllowed())
            return null;
        if (part == FirstPersonPart.BACKGROUND) {
            firstPersonState.prepareBackground(entity.tickCount + (partialTick != 1f ? partialTick
                : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true)));
        } else if (!updateArm(partialTick))
            return null;
        if (!isPresentationAllowed() || getLoadedGeoModel() == null || !hasPart(part))
            return null;
        return new PreparedPart(installationIdentity(), getLoadedGeoModel().getModel(), part,
            firstPersonState.revision(part));
    }

    public boolean canPrepare(FirstPersonPart part, RenderContext context) {
        return canPrepare(context) && hasPart(part);
    }

    public BlockReason getPreparationBlockReason(FirstPersonPart part, RenderContext context) {
        var reason = getPreparationBlockReason(context);
        return reason != BlockReason.NONE ? reason : hasPart(part) ? BlockReason.NONE : BlockReason.MISSING_PART;
    }

    public boolean canConsume(PreparedPart prepared) {
        return prepared != null && canConsumeInstallation(prepared.installation()) && getLoadedGeoModel() != null
            && getLoadedGeoModel().getModel() == prepared.model()
            && firstPersonState.revision(prepared.part()) == prepared.revision() && hasPart(prepared.part());
    }

    public boolean renderPart(PreparedPart prepared, Supplier<VertexConsumer> output, PoseStack.Pose pose, int light,
        int overlay, int color) {
        return inDrawBorrow(() -> {
            if (!canConsume(prepared))
                return false;
            var consumer = output.get();
            if (consumer == null || !canConsume(prepared))
                return false;
            var attributes =
                prepared.part() == FirstPersonPart.BACKGROUND ? null : getLoadedGeoModel().getBoneAttributes();
            return firstPersonState.render(prepared.part(), attributes, consumer, pose, light, overlay, color);
        });
    }

    @Override
    protected final void onModelEnded() {
        firstPersonState.clear();
        super.onModelEnded();
    }

    @Override
    protected AnimationStore.View animationSource() {
        return getModelRenderTarget().playerResources().fpArmAnimations();
    }

    /**
     * Keep only the main hand in first-person: in models/arm.json, left and right arms are separate bones (LeftArm/RightArm each with forearm and hand) with the camera nearly between them,
     * drawing both would overlap into pillars on screen; official first-person only shows the main hand. Hide the entire offhand chain after animation is applied each frame — codeAnimation is the post-animation hook, same spot used by PlayerAnimatableCapability
     * for hiding the first-person head.
     *
     * <p>
     * Prefer exact bone name match for LeftArm/RightArm; fall back to case-insensitive substring match ("leftarm"/"rightarm") if naming varies; skip hiding only if neither matches.
     */
    @Override
    protected void codeAnimation(AnimationEvent<? extends AnimatableEntity<LocalPlayer>> animationEvent,
        boolean shouldUpdate) {
        super.codeAnimation(animationEvent, shouldUpdate);
        var model = getLoadedGeoModel();
        if (model == null) {
            return;
        }
        if (armBonesModel != model.getModel()) {
            armBonesModel = model.getModel();
            leftArmBone = null;
            rightArmBone = null;
            for (var bone : model.getSortedBones()) {
                var name = bone.getName();
                if ("LeftArm".equals(name)) {
                    leftArmBone = bone;
                } else if ("RightArm".equals(name)) {
                    rightArmBone = bone;
                }
            }
            if (leftArmBone == null || rightArmBone == null) {
                for (var bone : model.getSortedBones()) {
                    var lower = bone.getName().toLowerCase(java.util.Locale.ROOT);
                    if (leftArmBone == null && lower.contains("left") && lower.contains("arm")) {
                        leftArmBone = bone;
                    } else if (rightArmBone == null && lower.contains("right") && lower.contains("arm")) {
                        rightArmBone = bone;
                    }
                }
            }
        }
        var mainIsRight = getEntity().getMainArm() == HumanoidArm.RIGHT;
        if (offArmBone(mainIsRight) != null) {
            offArmBone(mainIsRight).setHidden(true);
        }
    }

    private AnimatedGeoBone offArmBone(boolean mainIsRight) {
        return mainIsRight ? leftArmBone : rightArmBone;
    }

    @Override
    public void checkModelUpdate() {
        // The body handoff controls installation independently of hand pose updates.
    }

    @Override
    protected String requestedTextureName() {
        return requestedTexture;
    }

    @Override
    protected String requestedRenderTargetId() {
        return RenderTargetIds.PLAYER;
    }

    @Override
    public @Nullable AnimationControllerData getAnimationControllerData(String animationControllerName) {
        return getModelRenderTarget().playerResources().fpArmAnimationControllers().get(animationControllerName);
    }

    @Override
    public Identifier getTextureLocation() {
        return getModelRenderTarget().textureId();
    }

    @Override
    public float getWidthScale() {
        return getModelRenderTarget().info().getPlayerSettings().widthScale();
    }

    @Override
    public float getHeightScale() {
        return getModelRenderTarget().info().getPlayerSettings().heightScale();
    }

    @Override
    public @Nullable Animation getAnimation(String name) {
        return readAnimation(getModelRenderTarget().playerResources().fpArmAnimations(), name);
    }

    public FPArmConditionManager getFPArmConditionManager() {
        return getModelRenderTarget().playerResources().fpArmConditionManager();
    }

    @Override
    protected GeoModel resolveGeoModel(ModelRenderTarget target, String texture) {
        var resources = Objects.requireNonNull(target.playerResources());
        var variant = resources.variants().get(texture);
        return (variant == null ? resources.defaultVariant() : variant).armModel();
    }

    @Override
    protected AnimationControllerData resolveControllerData(ModelRenderTarget target, String name) {
        return target.playerResources().fpArmAnimationControllers().get(name);
    }

    @Override
    protected AnimationStore animationStore(com.elfmcys.ysm.model.resource.client.ModelRenderTarget target) {
        return target.armAnimationStore();
    }

    @Override
    protected com.elfmcys.ysm.model.resource.client.CommonAsset
        assets(com.elfmcys.ysm.model.resource.client.ModelRenderTarget target) {
        return target.armAssets();
    }

    @Override
    protected @Nullable Runnable prepareRoleInstallation(ModelRenderTarget target,
        com.elfmcys.ysm.expression.aot.EntityExpressionRuntime.PreparedInstallation prepared) {
        prepared.connectArmTo(mainModelEntity.getExpressionRuntime());
        return null;
    }
}
