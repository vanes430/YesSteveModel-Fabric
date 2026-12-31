package com.elfmcys.ysm.client.compat;

/**
 * Compatibility stub: integration mod does not exist on Fabric 26.1.2; all methods return safe defaults. Preserves original public signatures for future reconnection.
 */
public class FirstPersonCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static boolean isRenderingPlayer() {
        return false;
    }

    public static boolean shouldHideHead() {
        return false;
    }

    public static void setHeadPos(float headPos) {}

    public static boolean isEnabled() {
        return false;
    }
}
