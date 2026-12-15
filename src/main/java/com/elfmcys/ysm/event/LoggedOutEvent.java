package com.elfmcys.ysm.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.model.service.ServerModelService;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;

public class LoggedOutEvent {
    public static void register() {
        ServerPlayerEvents.LEAVE.register(player -> {
            if (YesSteveModel.isAvailable()) {
                ServerModelService.current().ifPresent(service -> service.closeSession(player));
            }
        });
    }
}
