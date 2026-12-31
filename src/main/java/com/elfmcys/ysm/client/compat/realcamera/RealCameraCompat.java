package com.elfmcys.ysm.client.compat.realcamera;

/**
 * RealCamera does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class RealCameraCompat {
    public static void init() {}

    public static boolean isActive() {
        return false;
    }
}
