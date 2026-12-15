package com.elfmcys.ysm.client.compat.carryon;

import com.elfmcys.ysm.client.entity.CustomPlayerEntity;
import com.elfmcys.ysm.geckolib3.core.controller.IAnimationController;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;
import java.util.function.BiFunction;

public class CarryOnCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static Optional<BiFunction<String, CustomPlayerEntity, IAnimationController<CustomPlayerEntity>>>
        animationPredicate() {
        return Optional.empty();
    }

    public static boolean isCarryOnPrincess(Player player) {
        return false;
    }

    public static boolean isCarryOnPrincess(LivingEntity entity) {
        return false;
    }

    public static boolean carryOnPrincess(Entity entity) {
        return false;
    }
}
