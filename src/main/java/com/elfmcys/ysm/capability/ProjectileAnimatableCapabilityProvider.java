package com.elfmcys.ysm.capability;

import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.capability.fabric.YsmCapability;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * Returns empty from getCapability before initialization packet is received
 */
@Environment(EnvType.CLIENT)
public class ProjectileAnimatableCapabilityProvider {
    public static final YsmCapability<ProjectileAnimatableCapability> CAP =
        YsmCapability.register("projectile_animatable", entity -> null);

    private ProjectileAnimatableCapabilityProvider() {}

    public static ProjectileAnimatableCapability initialize(Projectile projectile) {
        ProjectileAnimatableCapability existing = EntityCapabilityHolder.peek(projectile, CAP);
        if (existing != null && !existing.isRetired()) {
            return existing;
        }
        return EntityCapabilityHolder.put(projectile, CAP, new ProjectileAnimatableCapability(projectile));
    }
}
