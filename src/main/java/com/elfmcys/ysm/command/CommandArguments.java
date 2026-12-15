package com.elfmcys.ysm.command;

import net.fabricmc.fabric.api.command.v2.ArgumentTypeRegistry;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.resources.Identifier;

public final class CommandArguments {
    private static boolean initialized;

    private CommandArguments() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        ArgumentTypeRegistry.registerArgumentType(Identifier.fromNamespaceAndPath("ysm", "model_selector"),
            ModelSelectorArgument.class, SingletonArgumentInfo.contextFree(ModelSelectorArgument::selector));
        initialized = true;
    }
}
