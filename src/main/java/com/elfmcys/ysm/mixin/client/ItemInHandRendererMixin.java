package com.elfmcys.ysm.mixin.client;

import com.elfmcys.ysm.client.event.RegisterEntityRenderersEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First-person arm takeover.
 *
 * <p>
 * Render custom arm model at start of {@code renderHandsWithItems} rather than {@code renderArmWithItem}, because the latter runs once per hand and the arm model
 * already contains both left and right arms.
 *
 * <p>
 * Cancel vanilla {@code renderPlayerArm} on success; keep {@code renderArmWithItem} so vanilla item transforms and drawing remain.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void ysm$renderCustomArm(float partialTick, PoseStack poseStack, SubmitNodeCollector collector,
        LocalPlayer player, int packedLight, CallbackInfo ci) {
        RegisterEntityRenderersEvent.getFirstPersonArmRenderer().renderArm(player, partialTick, poseStack, collector,
            packedLight);
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"), cancellable = true)
    private void ysm$hideVanillaArm(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
        float equippedProgress, float swingProgress, HumanoidArm arm, CallbackInfo ci) {
        if (RegisterEntityRenderersEvent.getFirstPersonArmRenderer().shouldHideVanillaArm()) {
            ci.cancel();
        }
    }
}
