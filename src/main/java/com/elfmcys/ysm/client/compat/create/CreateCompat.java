package com.elfmcys.ysm.client.compat.create;

import net.minecraft.world.entity.player.Player;

/**
 * Create does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class CreateCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static boolean isHangingSkyhook(Player player) {
        return false;
    }

}
