package com.elfmcys.ysm.client.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.model.service.ClientModelService;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

public class ClientLoggedEvent {
    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (!YesSteveModel.isAvailable()) {
                YesSteveModel.sendUnavailableMessage();
                return;
            }
            if (client.level != null) {
                ClientTrace.beginWorld(client.level);
            }
            ClientModelService.instance().beginConnection(handler.getConnection());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (client.level != null) {
                EntityLoadEvent.onClientLevelUnload(client.level);
            }
            ClientModelService.current().ifPresent(service -> service.disconnect(handler.getConnection()));
        });
    }
}
