package com.elfmcys.ysm.client.compat.swem;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * SWEM does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class SwemCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static String getAnimation(LivingEntity livingEntity) {
        return "";
    }

}
