package com.elfmcys.ysm.client.compat.touhoulittlemaid.client;

import net.minecraft.world.entity.Entity;

public final class TlmClientCompat {
    private TlmClientCompat() {}

    public static void init() {}

    public static boolean isChair(Entity entity) {
        return false;
    }

    public static boolean isSit(Entity entity) {
        return false;
    }

    public static boolean hasMaidCap(Entity entity) {
        return false;
    }
}
