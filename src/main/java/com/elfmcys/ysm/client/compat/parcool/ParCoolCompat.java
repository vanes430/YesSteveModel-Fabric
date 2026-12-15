package com.elfmcys.ysm.client.compat.parcool;

import com.elfmcys.ysm.client.entity.CustomPlayerEntity;
import com.elfmcys.ysm.geckolib3.core.controller.IAnimationController;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.apache.commons.lang3.tuple.Pair;

import java.util.Optional;
import java.util.function.BiFunction;

public class ParCoolCompat {
    public static void init() {}

    public static Optional<Pair<String, String>> getCompatibilityWarning() {
        return Optional.empty();
    }

    public static boolean isInstalled() {
        return false;
    }

    public static boolean hasAnimation(Entity entity) {
        return false;
    }

    public static boolean hasAnimation(Player player) {
        return false;
    }

    public static String animationName(Entity entity) {
        return "";
    }

    public static String getAnimation(Player player) {
        return null;
    }

    public static Optional<BiFunction<String, CustomPlayerEntity, IAnimationController<CustomPlayerEntity>>>
        animationPredicate() {
        return Optional.empty();
    }
}
