package com.elfmcys.ysm.event;

import net.minecraft.world.entity.LivingEntity;

/**
 * Shield block cooldown query; state maintained by LivingEntityShieldMixin
 */
public final class LivingShieldBlockEvent {
    private LivingShieldBlockEvent() {}

    public static boolean inShieldBlockCooldown(LivingEntity entity) {
        return ((ShieldCooldownAccess)entity).ysm$shieldBlockCooldown() > 0;
    }
}
