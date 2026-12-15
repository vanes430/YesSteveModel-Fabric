package com.elfmcys.ysm.testutil;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

public final class MinecraftTestBootstrap {
    private MinecraftTestBootstrap() {}

    public static synchronized void ensure() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try {
            Class.forName("org.apache.logging.log4j.message.ReusableParameterizedMessage", true,
                MinecraftTestBootstrap.class.getClassLoader());
        } catch (ClassNotFoundException failure) {
            throw new ExceptionInInitializerError(failure);
        }
        org.apache.logging.log4j.LogManager.getLogger(MinecraftTestBootstrap.class)
            .info("Minecraft test logging initialized: {}", "bootstrap");
    }
}
