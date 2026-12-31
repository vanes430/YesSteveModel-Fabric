package com.elfmcys.ysm.client.command.sub;

import com.elfmcys.ysm.client.renderer.ArmPoseState;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Live tuning command for first-person arm placement.
 *
 * <p>
 * Usage: {@code /ysmclient armpose} to view current values; {@code /ysmclient armpose <axis> <value>} to set a single axis. Example:
 * {@code /ysmclient armpose y -1.2}、{@code /ysmclient armpose pitch 15}。
 */
public class ArmPoseCommand {
    private static final String NAME = "armpose";
    private static final List<String> AXES = List.of("x", "y", "z", "sx", "sy", "sz", "yaw", "pitch");

    public static LiteralArgumentBuilder<FabricClientCommandSource> get() {
        return ClientCommands.literal(NAME).executes(ArmPoseCommand::print)
            .then(ClientCommands.argument("axis", StringArgumentType.word()).suggests((ctx, builder) -> {
                AXES.forEach(builder::suggest);
                return builder.buildFuture();
            }).then(ClientCommands.argument("value", FloatArgumentType.floatArg(-1000.0F, 1000.0F))
                .executes(ArmPoseCommand::set)));
    }

    private static int print(CommandContext<FabricClientCommandSource> ctx) {
        return report(ctx, "Current arm pose: " + ArmPoseState.describe());
    }

    private static int set(CommandContext<FabricClientCommandSource> ctx) {
        var axis = StringArgumentType.getString(ctx, "axis");
        float value = FloatArgumentType.getFloat(ctx, "value");
        if (!ArmPoseState.set(axis, value)) {
            return report(ctx, "Unknown axis: " + axis + ", available: " + String.join(" / ", AXES));
        }
        return report(ctx, axis + " = " + value + ", current: " + ArmPoseState.describe());
    }

    private static int report(CommandContext<FabricClientCommandSource> ctx, String message) {
        ctx.getSource().sendFeedback(Component.literal("[YSM] " + message));
        return Command.SINGLE_SUCCESS;
    }
}
