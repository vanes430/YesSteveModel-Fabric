package com.elfmcys.ysm.client.command.sub;

import com.elfmcys.ysm.model.catalog.ReloadResult;
import com.elfmcys.ysm.model.catalog.ReloadStatus;
import com.elfmcys.ysm.model.domain.ModelScanWarning;
import com.elfmcys.ysm.model.service.ClientModelService;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.Consumer;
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
        player.sendSystemMessage(Component.literal("Reloading local model catalog..."));
        ClientModelService.instance().reloadLocalCatalog().thenAccept(result -> {
            var currentPlayer = minecraft.player;
            if (currentPlayer != null && currentPlayer.connection == connection) {
                reportReload(result, currentPlayer::sendSystemMessage);
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    public static void reportReload(ReloadResult result, Consumer<Component> feedback) {
        var committed = result.status() == ReloadStatus.COMMITTED;
        feedback.accept(Component.literal(committed
            ? "Model catalog reloaded: " + result.modelCount() + " model(s), " + result.errorCount() + " scan error(s)"
            : "Model catalog reload failed: " + result.message()));
        if (committed && result.warningCount() > 0) {
            for (var kind : ModelScanWarning.Kind.values()) {
                var count = result.warnings().stream().filter(warning -> warning.kind() == kind)
                    .mapToInt(ModelScanWarning::occurrences).sum();
                if (count > 0) {
                    var key = switch (kind) {
                        case UNKNOWN_AUDIO -> "commands.ysm.model.reload.unknown_audio";
                        case INVALID_AUDIO -> "commands.ysm.model.reload.invalid_audio";
                        case MOLANG_SYNTAX_DEGRADED -> "commands.ysm.model.reload.molang_syntax_degraded";
                    };
                    feedback.accept(Component.translatable(key, count));
                }
            }
        }
    }
}
