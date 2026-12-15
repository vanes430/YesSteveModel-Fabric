package com.elfmcys.ysm.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.model.service.ServerModelService;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

public class ServerStartingEvent {
    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            if (YesSteveModel.isAvailable()) {
                ServerModelService.start(server);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(ServerModelService::stop);
    }
}
