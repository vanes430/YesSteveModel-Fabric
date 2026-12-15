package com.elfmcys.ysm.client.compat.swarfare;

import com.elfmcys.ysm.client.entity.CustomHumanoidEntity;
import com.elfmcys.ysm.geckolib3.core.PlayState;
import com.elfmcys.ysm.geckolib3.core.builder.LoopType;
import com.elfmcys.ysm.geckolib3.core.event.predicate.AnimationEvent;
import com.elfmcys.ysm.geckolib3.geo.GeoRenderData;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class SWarfareCompat {
    public static void init() {}

    public static boolean isGun(ItemStack stack) {
        return false;
    }

    public static boolean shouldHidePlayerRender(Player player) {
        return false;
    }

    public static void renderOffsetHand(ItemStack offhandItem, GeoRenderData data, LivingEntity livingEntity,
        PoseStack poseStack, SubmitNodeCollector collector, int packedLight) {}

    @Nullable
    public static PlayState playGunMainAnimation(LivingEntity livingEntity,
        AnimationEvent<? extends CustomHumanoidEntity<? extends LivingEntity>> event, String animationName,
        LoopType loopType) {
        return null;
    }

    @Nullable
    public static PlayState playGunHoldAnimation(ItemStack mainHandItem,
        AnimationEvent<? extends CustomHumanoidEntity<? extends LivingEntity>> event) {
        return null;
    }

    @Nullable
    public static PlayState playGunOnceAnimation(ItemStack mainHandItem,
        AnimationEvent<? extends CustomHumanoidEntity<? extends LivingEntity>> event) {
        return null;
    }

    public static Identifier getGunId(ItemStack stack) {
        return null;
    }

    public static boolean isInstalled() {
        return false;
    }
}
