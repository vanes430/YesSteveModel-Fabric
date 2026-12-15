package com.elfmcys.ysm.util;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

@Environment(EnvType.CLIENT)
public final class ClientPlayerIdentity {
    private ClientPlayerIdentity() {}

    public static boolean isLocal(Entity player) {
        return player.getUUID().equals(Minecraft.getInstance().getUser().getProfileId());
    }
}
