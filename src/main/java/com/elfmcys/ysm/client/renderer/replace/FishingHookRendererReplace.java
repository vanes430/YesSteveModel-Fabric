package com.elfmcys.ysm.client.renderer.replace;

import com.elfmcys.ysm.capability.ProjectileAnimatableCapabilityProvider;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.client.compat.IrisCompat;
import com.elfmcys.ysm.client.event.RegisterEntityRenderersEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class FishingHookRendererReplace {
    public static boolean renderInMixin(FishingHook entity, float yaw, float partialTick, PoseStack poseStack,
        SubmitNodeCollector collector, CameraRenderState cameraState, int packedLight) {
        return EntityCapabilityHolder.get(entity, ProjectileAnimatableCapabilityProvider.CAP).map(cap -> {
            if (cap.isAssigned() && cap.hasInstalledModel()) {
                // Bobber jitters vertically; force to 0 here
                entity.setXRot(0);
                entity.xRotO = 0;

                // Render bobber
                RegisterEntityRenderersEvent.getProjectRenderer().render(cap, yaw, partialTick, poseStack, collector,
                    packedLight, cameraState);

                // Render fishing line
                Player player = entity.getPlayerOwner();
                if (player != null) {
                    // 26.1.2: lineStrip render type was removed; use line list (two vertices per segment)
                    collector.submitCustomGeometry(poseStack, RenderTypes.lines(),
                        (pose, consumer) -> renderFishingLine(entity, partialTick, consumer, pose, player));
                }
                return false;
            }
            return true;
        }).orElse(true);
    }

    @SuppressWarnings("all")
    private static void renderFishingLine(FishingHook hook, float partialTicks, VertexConsumer buffer,
        PoseStack.Pose last, Player player) {
        // Determine fishing rod hand orientation
        int handDirection = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        ItemStack mainHandItem = player.getMainHandItem();
        if (!(mainHandItem.getItem() instanceof FishingRodItem)) {
            handDirection = -handDirection;
        }

        // Compute player animation parameters
        float attackAnimProgress = player.getAttackAnim(partialTicks);
        float swingAnim = Mth.sin(Mth.sqrt(attackAnimProgress) * Mth.PI);
        float bodyRot = Mth.lerp(partialTicks, player.yBodyRotO, player.yBodyRot) * (Mth.PI / 180F);
        double bodyRotSin = Mth.sin(bodyRot);
        double bodyRotCos = Mth.cos(bodyRot);
        double handOffset = handDirection * 0.35;
        double armDistance = 0.8;

        // Compute player fishing rod position
        double playerX, playerY, playerZ;
        float eyeHeightOffset;

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        Options options = dispatcher.options;
        if ((options != null && options.getCameraType().isFirstPerson()) && player == Minecraft.getInstance().player) {
            // First-person camera calculation
            double fovScale = 960.0 / options.fov().get();
            Vec3 cameraPlanePoint =
                dispatcher.camera.getNearPlane(partialTicks).getPointOnPlane((float)handDirection * 0.525F, -0.1F);
            cameraPlanePoint = cameraPlanePoint.scale(fovScale);
            cameraPlanePoint = cameraPlanePoint.yRot(swingAnim * 0.5F);
            cameraPlanePoint = cameraPlanePoint.xRot(-swingAnim * 0.7F);

            playerX = Mth.lerp(partialTicks, player.xo, player.getX()) + cameraPlanePoint.x;
            playerY = Mth.lerp(partialTicks, player.yo, player.getY()) + cameraPlanePoint.y;
            playerZ = Mth.lerp(partialTicks, player.zo, player.getZ()) + cameraPlanePoint.z;
            eyeHeightOffset = player.getEyeHeight();
        } else {
            // Third-person camera calculation
            playerX =
                Mth.lerp(partialTicks, player.xo, player.getX()) - bodyRotCos * handOffset - bodyRotSin * armDistance;
            playerY = player.yo + player.getEyeHeight() + (player.getY() - player.yo) * partialTicks - 0.45;
            playerZ =
                Mth.lerp(partialTicks, player.zo, player.getZ()) - bodyRotSin * handOffset + bodyRotCos * armDistance;
            eyeHeightOffset = player.isCrouching() ? -0.1875F : 0.0F;
        }

        // Compute hook position
        double hookX = Mth.lerp(partialTicks, hook.xo, hook.getX());
        double hookY = Mth.lerp(partialTicks, hook.yo, hook.getY()) + 0.25;
        double hookZ = Mth.lerp(partialTicks, hook.zo, hook.getZ());

        // Compute fishing line vector
        float x = (float)(playerX - hookX);
        float y = (float)(playerY - hookY) + eyeHeightOffset;
        float z = (float)(playerZ - hookZ);

        // Get fishing line color
        float[] color = getLineColor(hook);

        // Render fishing line (line list: start and end vertex per segment)
        for (int i = 0; i < 16; ++i) {
            stringVertex(x, y, z, buffer, last, fraction(i), fraction(i + 1), color[0], color[1], color[2]);
            stringVertex(x, y, z, buffer, last, fraction(i + 1), fraction(Math.min(i + 2, 16)), color[0], color[1],
                color[2]);
        }

        // Iris compatibility handling
        if (IrisCompat.isInstalled()) {
            buffer.addVertex(0.0F, 0.0F, 0.0F).setColor(0, 0, 0, 255).setNormal(0.0F, 0.0F, 0.0F);
        }
    }

    private static float[] getLineColor(FishingHook fishingHook) {
        return new float[] {0f, 0f, 0f};
    }

    private static float fraction(int numerator) {
        return (float)numerator / (float)16;
    }

    private static void stringVertex(float pX, float pY, float pZ, VertexConsumer consumer, PoseStack.Pose pose,
        float fraction1, float fraction2, float r, float g, float b) {
        float x = pX * fraction1;
        float y = pY * (fraction1 * fraction1 + fraction1) * 0.5F + 0.25F;
        float z = pZ * fraction1;

        float nx = pX * fraction2 - x;
        float ny = pY * (fraction2 * fraction2 + fraction2) * 0.5F + 0.25F - y;
        float nz = pZ * fraction2 - z;
        float sqrt = Mth.sqrt(nx * nx + ny * ny + nz * nz);

        nx /= sqrt;
        ny /= sqrt;
        nz /= sqrt;

        consumer.addVertex(pose, x, y, z).setColor(r, g, b, 1.0F).setNormal(pose, nx, ny, nz);
    }
}
