package com.elfmcys.ysm.client.compat.backpack.sophisticated;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class SophisticatedCompat {
    public static void init() {}

    public static Optional<Pair<String, String>> getCompatibilityWarning() {
        return Optional.empty();
    }

    public static void addLayer() {}

    public static boolean isInstalled() {
        return false;
    }

    public static boolean hasBackpack(net.minecraft.world.entity.Entity entity) {
        return false;
    }

    @Nullable
    public static ItemStack getBackpackItemStack(LivingEntity livingEntity) {
        return null;
    }
}
