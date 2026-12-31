package com.elfmcys.ysm.client.compat;

import net.minecraft.client.player.AbstractClientPlayer;

/**
 * Compatibility mod does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class PlayerAnimatorCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static boolean hasThirdPersonModelAnim(AbstractClientPlayer player) {
        return false;
    }
}
