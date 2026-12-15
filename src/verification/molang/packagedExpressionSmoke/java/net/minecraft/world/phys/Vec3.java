package net.minecraft.world.phys;

/** Minimal isolated-smoke signature type; Minecraft supplies the production class. */
public final class Vec3 {
    public static final Vec3 ZERO = new Vec3();
    public static final Vec3 f_82478_ = ZERO;
    public final double x;
    public final double y;
    public final double z;
    public final double f_82479_;
    public final double f_82480_;
    public final double f_82481_;

    public Vec3() {
        this(0, 0, 0);
    }

    public Vec3(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        f_82479_ = x;
        f_82480_ = y;
        f_82481_ = z;
    }

    public Vec3 subtract(Vec3 other) {
        return new Vec3(x - other.x, y - other.y, z - other.z);
    }

    public double length() {
        return Math.sqrt(x * x + y * y + z * z);
    }
}
