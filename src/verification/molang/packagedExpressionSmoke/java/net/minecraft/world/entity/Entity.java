package net.minecraft.world.entity;

/** Minimal isolated-smoke subject; Minecraft supplies the production class. */
public class Entity {
    public net.minecraft.world.phys.Vec3 velocity = net.minecraft.world.phys.Vec3.ZERO;
    public final net.minecraft.world.level.Level world = new net.minecraft.world.level.Level();
    public long reads;
    public long positionReads;
    public net.minecraft.world.phys.Vec3 position = net.minecraft.world.phys.Vec3.ZERO;
    public double xo;
    public double yo;
    public double zo;

    public net.minecraft.world.phys.Vec3 getDeltaMovement() {
        reads++;
        return velocity;
    }

    public net.minecraft.world.phys.Vec3 m_20184_() {
        return getDeltaMovement();
    }

    public net.minecraft.world.level.Level level() {
        return world;
    }

    public net.minecraft.world.level.Level m_9236_() {
        return level();
    }

    public void tick() {}

    public net.minecraft.world.phys.Vec3 position() {
        positionReads++;
        return position;
    }

    public net.minecraft.world.phys.Vec3 m_20182_() {
        return position();
    }

    public double getX() {
        return position.x;
    }

    public double getY() {
        return position.y;
    }

    public double getZ() {
        return position.z;
    }
}
