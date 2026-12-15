package com.elfmcys.ysm.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.network.fabric.SessionProtocolHandler;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;

public final class LoginEvent {
    private LoginEvent() {}

    public static void register() {
        ServerPlayerEvents.JOIN.register(player -> {
            if (YesSteveModel.isAvailable()) {
                SessionProtocolHandler.sendServerHello(player);
            }
        });
    }
}
