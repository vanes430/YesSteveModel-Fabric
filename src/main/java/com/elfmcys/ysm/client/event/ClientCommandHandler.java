package com.elfmcys.ysm.client.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.command.ClientRootCommand;
import com.elfmcys.ysm.client.command.ResourceDebugCommand;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;

public final class ClientCommandHandler {
    private ClientCommandHandler() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            ResourceDebugCommand.register(dispatcher);
            if (YesSteveModel.isAvailable()) {
                ClientRootCommand.register(dispatcher);
            }
        });
    }
}
