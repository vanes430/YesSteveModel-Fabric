package com.elfmcys.ysm.capability;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.jetbrains.annotations.Nullable;

/** Lazily creates client animatable capabilities when the first model assignment arrives. */
public class ClientLazyCapability {
    private final Entity entity;

    public ClientLazyCapability(Entity entity) {
        this.entity = entity;
    }

    public VehicleAnimatableCapability initializeVehicleAnimatable() {
        return VehicleAnimatableCapabilityProvider.initialize(entity);
    }

    public @Nullable ProjectileAnimatableCapability initializeProjectileAnimatable() {
        if (entity instanceof Projectile projectile) {
            return ProjectileAnimatableCapabilityProvider.initialize(projectile);
        }
        return null;
    }
}
