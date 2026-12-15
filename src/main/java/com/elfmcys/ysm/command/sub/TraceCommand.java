package com.elfmcys.ysm.command.sub;

import com.elfmcys.ysm.util.CommandUtil;
import com.elfmcys.ysm.diagnostics.RuntimeTrace;
import com.elfmcys.ysm.diagnostics.TraceCategory;
import com.elfmcys.ysm.diagnostics.TraceScope;
import com.elfmcys.ysm.model.service.ServerModelService;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import static com.elfmcys.ysm.diagnostics.TraceCategory.*;

public final class TraceCommand {
    private TraceCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> server() {
        return command("server", source -> ServerModelService.traceFor(source.getServer()), null, NETWORK, STORAGE,
            RESOURCE, ENTITY).requires(source -> CommandUtil.hasPermission(source, 2));
    }

    public static LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>
        client(Supplier<String> panelTarget) {
        var root = net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("trace").executes(ctx -> {
            var scope = RuntimeTrace.client();
            var values = new StringJoiner(", ");
            for (var category : new TraceCategory[] {NETWORK, STORAGE, RESOURCE, ENTITY, ANIMATION, GUI})
                values.add(setting(scope, category, panelTarget));
            return replyClient(ctx.getSource(), "client", values.toString());
        });
        for (var category : new TraceCategory[] {NETWORK, STORAGE, RESOURCE, ENTITY, ANIMATION, GUI}) {
            root.then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal(name(category)).executes(
                ctx -> replyClient(ctx.getSource(), "client", setting(RuntimeTrace.client(), category, panelTarget)))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands
                    .argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
                        var scope = RuntimeTrace.client();
                        scope.set(category, BoolArgumentType.getBool(ctx, "enabled"));
                        return replyClient(ctx.getSource(), "client", setting(scope, category, panelTarget));
                    })));
        }
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command(String side,
        Function<CommandSourceStack, TraceScope> owner, Supplier<String> panelTarget, TraceCategory... categories) {
        var root = Commands.literal("trace").executes(ctx -> {
            var scope = owner.apply(ctx.getSource());
            var values = new StringJoiner(", ");
            for (var category : categories)
                values.add(setting(scope, category, panelTarget));
            return reply(ctx.getSource(), side, values.toString());
        });
        for (var category : categories) {
            root.then(Commands.literal(name(category)).executes(ctx -> {
                var source = ctx.getSource();
                return reply(source, side, setting(owner.apply(source), category, panelTarget));
            }).then(Commands.argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
                var source = ctx.getSource();
                var scope = owner.apply(source);
                scope.set(category, BoolArgumentType.getBool(ctx, "enabled"));
                return reply(source, side, setting(scope, category, panelTarget));
            })));
        }
        return root;
    }

    private static String setting(TraceScope scope, TraceCategory category, Supplier<String> panelTarget) {
        var value = name(category) + "=" + scope.setting(category);
        if (category != ANIMATION)
            return value;
        return value + " (effective=" + switch (scope.animationRange()) {
            case OFF -> "off";
            case TARGET -> "target " + panelTarget.get();
            case GLOBAL -> "global";
        } + ")";
    }

    private static String name(TraceCategory category) {
        return category.name().toLowerCase(Locale.ROOT);
    }

    private static int replyClient(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source,
        String side, String text) {
        source.sendFeedback(Component.literal("YSM " + side + " trace: " + text));
        return Command.SINGLE_SUCCESS;
    }

    private static int reply(CommandSourceStack source, String side, String text) {
        source.sendSystemMessage(Component.literal("YSM " + side + " trace: " + text));
        return Command.SINGLE_SUCCESS;
    }
}
