package com.elfmcys.ysm.client.command.sub;

import com.elfmcys.ysm.diagnostics.RuntimeTrace;
import com.elfmcys.ysm.diagnostics.TraceCategory;
import com.elfmcys.ysm.diagnostics.TraceScope;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import static com.elfmcys.ysm.diagnostics.TraceCategory.ANIMATION;
import static com.elfmcys.ysm.diagnostics.TraceCategory.ENTITY;
import static com.elfmcys.ysm.diagnostics.TraceCategory.GUI;
import static com.elfmcys.ysm.diagnostics.TraceCategory.NETWORK;
import static com.elfmcys.ysm.diagnostics.TraceCategory.RESOURCE;
import static com.elfmcys.ysm.diagnostics.TraceCategory.STORAGE;

public final class TraceCommand {
    private TraceCommand() {}

    public static LiteralArgumentBuilder<FabricClientCommandSource> client(Supplier<String> panelTarget) {
        var root = ClientCommands.literal("trace").executes(ctx -> {
            var scope = RuntimeTrace.client();
            var values = new StringJoiner(", ");
            for (var category : new TraceCategory[] {NETWORK, STORAGE, RESOURCE, ENTITY, ANIMATION, GUI})
                values.add(setting(scope, category, panelTarget));
            return replyClient(ctx.getSource(), "client", values.toString());
        });
        for (var category : new TraceCategory[] {NETWORK, STORAGE, RESOURCE, ENTITY, ANIMATION, GUI}) {
            root.then(ClientCommands.literal(name(category)).executes(
                ctx -> replyClient(ctx.getSource(), "client", setting(RuntimeTrace.client(), category, panelTarget)))
                .then(ClientCommands.argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
                    var scope = RuntimeTrace.client();
                    scope.set(category, BoolArgumentType.getBool(ctx, "enabled"));
                    return replyClient(ctx.getSource(), "client", setting(scope, category, panelTarget));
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

    private static int replyClient(FabricClientCommandSource source, String side, String text) {
        source.sendFeedback(Component.literal("YSM " + side + " trace: " + text));
        return Command.SINGLE_SUCCESS;
    }
}
