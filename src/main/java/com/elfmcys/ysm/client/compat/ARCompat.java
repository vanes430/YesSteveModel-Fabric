package com.elfmcys.ysm.client.compat;

/**
 * Compatibility mod does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class ARCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }
}
