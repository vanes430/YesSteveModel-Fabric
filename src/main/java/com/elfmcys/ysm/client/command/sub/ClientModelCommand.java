package com.elfmcys.ysm.client.command.sub;

import com.elfmcys.ysm.command.sub.ModelCommand;
import com.elfmcys.ysm.model.service.ClientModelService;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

public final class ClientModelCommand {
    private ClientModelCommand() {}

    public static LiteralArgumentBuilder<FabricClientCommandSource> get() {
        return ClientCommands.literal("model").then(ClientCommands.literal("reload").executes(ctx -> reload()));
    }

    private static int reload() {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null) {
            return 0;
        }
        var connection = player.connection;
        if (connection.getConnection().isMemoryConnection()) {
            // The server command also invalidates the integrated server's previews on its own tick.
            connection.sendCommand("ysm model reload");
            return Command.SINGLE_SUCCESS;
        }

        player.sendSystemMessage(Component.literal("Reloading local model catalog..."));
        ClientModelService.instance().reloadLocalCatalog().thenAccept(result -> {
            var currentPlayer = minecraft.player;
            if (currentPlayer != null && currentPlayer.connection == connection) {
                ModelCommand.reportReload(result, currentPlayer::sendSystemMessage);
            }
        });
        return Command.SINGLE_SUCCESS;
    }
}
