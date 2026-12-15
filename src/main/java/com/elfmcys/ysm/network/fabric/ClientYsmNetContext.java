package com.elfmcys.ysm.network.fabric;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public final class ClientYsmNetContext {
    private ClientYsmNetContext() {}

    public static YsmNetContext create(Minecraft client) {
        var listener = client.getConnection();
        if (listener == null) {
            throw new IllegalStateException("Client packet listener is unavailable");
        }
        return YsmNetContext.client(listener.getConnection(), client::execute);
    }
}
