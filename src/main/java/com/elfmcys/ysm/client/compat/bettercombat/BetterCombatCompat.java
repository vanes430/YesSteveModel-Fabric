package com.elfmcys.ysm.client.compat.bettercombat;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import org.apache.commons.lang3.StringUtils;

public class BetterCombatCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static String getAttackAnimation(AbstractClientPlayer player) {
        return StringUtils.EMPTY;
    }

    public static String attackAnimation(Entity entity) {
        return StringUtils.EMPTY;
    }
}
