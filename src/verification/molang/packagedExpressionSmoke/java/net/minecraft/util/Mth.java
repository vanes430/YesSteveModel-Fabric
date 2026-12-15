package net.minecraft.util;

/** Minimal scalar operations used by the packaged expression smoke. */
public final class Mth {
    private Mth() {}

    public static float sqrt(float value) {
        return (float)Math.sqrt(value);
    }

    public static float m_14116_(float value) {
        return sqrt(value);
    }

    public static double lerp(float delta, double start, double end) {
        return start + delta * (end - start);
    }

    public static float wrapDegrees(float degrees) {
        float result = degrees % 360.0f;
        if (result >= 180.0f)
            result -= 360.0f;
        if (result < -180.0f)
            result += 360.0f;
        return result;
    }

    public static float unpackDegrees(int packed) {
        return (packed % 256) * 360.0f / 256.0f;
    }
}
