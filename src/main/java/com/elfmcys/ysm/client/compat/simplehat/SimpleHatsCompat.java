package com.elfmcys.ysm.client.compat.simplehat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Simple Hats does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class SimpleHatsCompat {
    public static void init() {}

    public static ItemStack getCuriosHead(LivingEntity livingEntity) {
        return ItemStack.EMPTY;
    }
}
