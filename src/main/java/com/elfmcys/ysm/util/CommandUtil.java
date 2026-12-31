package com.elfmcys.ysm.util;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.chat.Component;
import net.fabricmc.loader.api.FabricLoader;

import org.jetbrains.annotations.Nullable;

public class CommandUtil {
    private static final String MESSAGE_HEADER = "§6§l【§aYSM§6§l】§r";

    public static Component wrapMessage(Component message) {
        return Component.literal(MESSAGE_HEADER).append(message);
    }

    // Whether singleplayer or host in multiplayer
    public static boolean isLocalPlayer(Entity player) {
        if (player == null || FabricLoader.getInstance().getEnvironmentType() != net.fabricmc.api.EnvType.CLIENT) {
            return false;
        }
        try {
            return (boolean)Class.forName("com.elfmcys.ysm.util.ClientPlayerIdentity")
                .getMethod("isLocal", Entity.class).invoke(null, player);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot query the local player identity", failure);
        }
    }

    public static boolean hasPermission(@Nullable Entity source, int level) {
        if (source == null) {
            return false;
        }
        if (source instanceof Player player
            && player.permissions().hasPermission(new net.minecraft.server.permissions.Permission.HasCommandLevel(
                net.minecraft.server.permissions.PermissionLevel.byId(level)))) {
            return true;
        }
        if (isLocalPlayer(source)) {
            return true;
        }
        return false;
    }

    public static boolean hasPermission(CommandSourceStack source, int level) {
        if (source.permissions().hasPermission(new net.minecraft.server.permissions.Permission.HasCommandLevel(
            net.minecraft.server.permissions.PermissionLevel.byId(level)))) {
            return true;
        }
        if (source.getEntity() != null && isLocalPlayer(source.getEntity())) {
            return true;
        }
        return false;
    }

    public static void sendAsyncFeedback(final CommandSourceStack oldSource, final Component feedbackMsg,
        final boolean allowLogging) {
        final MinecraftServer server = oldSource.getServer();
        server.execute(() -> {
            CommandSourceStack commandSource = null;
            if (oldSource.getEntity() instanceof ServerPlayer) {
                ServerPlayer newSender = server.getPlayerList().getPlayer(oldSource.getEntity().getUUID());
                if (newSender != null) {
                    commandSource = newSender.createCommandSourceStack();
                }
            }
            if (commandSource == null) {
                commandSource = server.createCommandSourceStack();
            }
            commandSource.sendSuccess(() -> feedbackMsg, allowLogging);
        });
    }
}
