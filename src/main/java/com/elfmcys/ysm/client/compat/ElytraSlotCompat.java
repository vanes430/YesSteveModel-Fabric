package com.elfmcys.ysm.client.compat;

/**
 * Compatibility stub: integration mod does not exist on Fabric 26.1.2; all methods return safe defaults.
 */
public class ElytraSlotCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static net.minecraft.world.item.ItemStack
        getEquippedElytraItem(net.minecraft.world.entity.LivingEntity entity) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }
}
