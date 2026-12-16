package com.elfmcys.ysm.client.renderer;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.capability.PlayerAnimatableCapability;
import com.elfmcys.ysm.capability.PlayerAnimatableCapabilityProvider;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.client.entity.FirstPersonArmBinding;
import com.elfmcys.ysm.client.entity.FirstPersonPart;
import com.elfmcys.ysm.event.api.SpecialPlayerRenderEvent;
import com.elfmcys.ysm.geckolib3.core.util.Color;
import com.elfmcys.ysm.geckolib3.geo.CustomTranslucentRenderType;
import com.elfmcys.ysm.natives.render.NativeRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;

public class CustomFirstPersonArmRenderer {
    private final FirstPersonArmBinding binding;

    public CustomFirstPersonArmRenderer(FirstPersonArmBinding binding) {
        this.binding = binding;
    }

    public boolean render(LocalPlayer player, PlayerAnimatableCapability cap, HumanoidArm arm, PoseStack poseStack,
        MultiBufferSource bufferSource, int packedLight, float partialTick) {
        return render(player, cap, FirstPersonPart.forArm(arm), poseStack, bufferSource, packedLight,
            OverlayTexture.NO_OVERLAY, partialTick);
    }

    public boolean render(LocalPlayer player, PlayerAnimatableCapability cap, FirstPersonPart part, PoseStack poseStack,
        MultiBufferSource bufferSource, int packedLight, int overlay, float partialTick) {
        var owner = binding.pairedArm(player, cap);
        if (owner == null)
            return false;
        var prepared = owner.preparePart(part, partialTick);
        if (prepared == null)
            return false;
        poseStack.pushPose();
        try {
            if (part != FirstPersonPart.BACKGROUND) {
                poseStack.translate(part == FirstPersonPart.LEFT_ARM ? 0.25 : -0.25, 1.8, 0);
                poseStack.scale(-1, -1, 1);
            }
            var consumed = owner.renderPart(prepared, () -> {
                var renderEvent = new SpecialPlayerRenderEvent(player, cap, owner.getInstalledModelId());
                if (YesSteveModel.postEvent(renderEvent))
                    return null;
                if (owner != binding.pairedArm(player, cap) || !owner.canConsume(prepared))
                    return null;
                var texture = renderEvent.getTextureLocationOverride() == null ? owner.getTextureLocation()
                    : renderEvent.getTextureLocationOverride();
                return bufferSource.getBuffer(CustomTranslucentRenderType.create(texture));
            }, poseStack.last(), packedLight, overlay, Color.WHITE.getColor());
            if (consumed && part != FirstPersonPart.BACKGROUND) {
                owner.countRender();
            }
            return consumed;
        } finally {
            poseStack.popPose();
        }
    }

    private boolean hideVanillaArm;

    public boolean renderArm(LocalPlayer player, float partialTick, PoseStack poseStack, SubmitNodeCollector collector,
        int packedLight) {
        hideVanillaArm = false;
        var cap = EntityCapabilityHolder.get(player, PlayerAnimatableCapabilityProvider.CAP).orElse(null);
        if (cap == null || cap.getModelRenderTarget() == null || player.isInvisible()
            || !player.getMainHandItem().isEmpty()) {
            return false;
        }
        var owner = binding.pairedArm(player, cap);
        if (owner == null) {
            return false;
        }
        var data = owner.update(partialTick);
        if (data == null || !data.modelState.isValid()) {
            return false;
        }
        var renderType = data.modelState.hasTranslucentVertices() ? CustomTranslucentRenderType.create(data.texture)
            : RenderTypes.armorCutoutNoCull(data.texture);
        poseStack.pushPose();
        try {
            poseStack.translate(ArmPoseState.x(), ArmPoseState.y(), ArmPoseState.z());
            if (ArmPoseState.pitch() != 0.0F) {
                poseStack.mulPose(Axis.XP.rotationDegrees(ArmPoseState.pitch()));
            }
            if (ArmPoseState.yaw() != 0.0F) {
                poseStack.mulPose(Axis.YP.rotationDegrees(ArmPoseState.yaw()));
            }
            boolean mainIsRight = player.getMainArm() == HumanoidArm.RIGHT;
            float invert = mainIsRight ? 1.0F : -1.0F;
            float attackValue = player.getAttackAnim(partialTick);
            float sqrtAttack = Mth.sqrt(attackValue);
            float xSwing = -0.3F * Mth.sin(sqrtAttack * (float)Math.PI);
            float ySwing = 0.4F * Mth.sin(sqrtAttack * (float)(Math.PI * 2));
            float zSwing = -0.4F * Mth.sin(attackValue * (float)Math.PI);
            poseStack.translate(invert * (xSwing + 0.64F), ySwing - 0.6F, zSwing - 0.72F);
            poseStack.mulPose(Axis.YP.rotationDegrees(invert * 45.0F));
            float zSwingRot = Mth.sin(attackValue * attackValue * (float)Math.PI);
            float ySwingRot = Mth.sin(sqrtAttack * (float)Math.PI);
            poseStack.mulPose(Axis.YP.rotationDegrees(invert * ySwingRot * 70.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(invert * zSwingRot * -20.0F));
            poseStack.translate(invert * -1.0F, 3.6F, 3.5F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(invert * 120.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(200.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(invert * -135.0F));
            poseStack.translate(invert * 5.6F, 0.0F, 0.0F);
            poseStack.translate(mainIsRight ? -0.25F : 0.25F, 1.8F, 0.0F);
            poseStack.scale(-1.0F, -1.0F, 1.0F);
            poseStack.scale(ArmPoseState.sx(), ArmPoseState.sy(), ArmPoseState.sz());
            collector.submitCustomGeometry(poseStack, renderType,
                (pose, consumer) -> NativeRenderer.render(consumer, pose, data.modelState.getNativeState(), packedLight,
                    OverlayTexture.NO_OVERLAY, Color.WHITE.getColor(), data.ctx.nativeType()));
            owner.countRender();
        } finally {
            poseStack.popPose();
        }
        hideVanillaArm = true;
        return true;
    }

    public boolean shouldHideVanillaArm() {
        return hideVanillaArm;
    }
}
