package com.elfmcys.ysm.client.renderer;

/**
 * Visual tuning parameters for first-person arm placement, adjustable live in-game via {@code /ysmclient armpose}.
 *
 * <p>
 * x/y/z are overall <b>camera-space</b> offsets (applied before official arm transform): y+ raises arm, x+ right, z+ closer/farther (negative z is forward). yaw/pitch are camera-space rotations before official transform. sx/sy/sz are model-space scale, default
 * (1,1,1), normally left unchanged.
 */
public final class ArmPoseState {
    private static volatile float x = 0.0F;
    private static volatile float y = 0.0F;
    private static volatile float z = 0.0F;
    private static volatile float sx = 1.0F;
    private static volatile float sy = 1.0F;
    private static volatile float sz = 1.0F;
    private static volatile float yaw = 0.0F;
    private static volatile float pitch = 0.0F;

    private ArmPoseState() {}

    public static float x() {
        return x;
    }

    public static float y() {
        return y;
    }

    public static float z() {
        return z;
    }

    public static float sx() {
        return sx;
    }

    public static float sy() {
        return sy;
    }

    public static float sz() {
        return sz;
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    /**
     * Set by axis name; returns false for unknown axis names
     */
    public static boolean set(String axis, float value) {
        switch (axis) {
            case "x" -> x = value;
            case "y" -> y = value;
            case "z" -> z = value;
            case "sx" -> sx = value;
            case "sy" -> sy = value;
            case "sz" -> sz = value;
            case "yaw" -> yaw = value;
            case "pitch" -> pitch = value;
            default -> {
                return false;
            }
        }
        return true;
    }

    public static String describe() {
        return String.format("x=%.3f y=%.3f z=%.3f sx=%.1f sy=%.1f sz=%.1f yaw=%.1f pitch=%.1f", x, y, z, sx, sy, sz,
            yaw, pitch);
    }
}
