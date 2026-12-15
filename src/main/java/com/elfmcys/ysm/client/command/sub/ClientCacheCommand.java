package com.elfmcys.ysm.client.command.sub;

import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.diagnostics.StorageTrace;
import com.elfmcys.ysm.model.domain.PublicFailure;
import com.elfmcys.ysm.model.service.ClientModelService;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class ClientCacheCommand {
    private ClientCacheCommand() {}

    public static LiteralArgumentBuilder<FabricClientCommandSource> get() {
        return ClientCommands.literal("cache").executes(context -> {
            context.getSource().sendFeedback(Component.translatable("commands.ysm.cache.help", "ysmclient"));
            return Command.SINGLE_SUCCESS;
        }).then(ClientCommands.literal("prune-next").executes(context -> execute(false))
            .then(ClientCommands.literal("all").executes(context -> execute(true))));
    }

    private static int execute(boolean all) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null) {
            return 0;
        }
        try (var ignored = StorageTrace.use(ClientTrace.context())) {
            return ClientModelService.instance().cacheCommands().schedule(all, () -> minecraft.player == player,
                player::sendSystemMessage, player::sendSystemMessage);
        } catch (RuntimeException failure) {
            if (minecraft.player == player) {
                player.sendSystemMessage(
                    Component.translatable("commands.ysm.cache.failure", "cache", PublicFailure.summary(failure)));
            }
            return 0;
        }
    }
}
