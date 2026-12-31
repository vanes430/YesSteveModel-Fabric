package com.elfmcys.ysm.client.compat;

/**
 * Compatibility stub: integration mod does not exist on Fabric 26.1.2; all methods return safe defaults.
 */
public class CosmeticArmorCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static java.util.Optional<net.minecraft.world.item.ItemStack> getSkinArmorItem(
        net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.EquipmentSlot slot) {
        return java.util.Optional.empty();
    }
}
