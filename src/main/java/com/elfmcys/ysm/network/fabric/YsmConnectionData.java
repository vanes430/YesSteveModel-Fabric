package com.elfmcys.ysm.network.fabric;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Implemented by ConnectionAttributeMixin, replacing Connection.channel().attr() removed in 26.1.2
 */
public interface YsmConnectionData {
    ConcurrentHashMap<String, Object> ysm$attributes();

    @Nullable
    Channel ysm$channel();

    static @Nullable Channel channel(Connection connection) {
        if (connection instanceof YsmConnectionData data) {
            return data.ysm$channel();
        }
        try {
            java.lang.reflect.Method method = null;
            try {
                method = connection.getClass().getDeclaredMethod("channel");
            } catch (NoSuchMethodException ignored) {
                try {
                    method = connection.getClass().getMethod("channel");
                } catch (NoSuchMethodException unavailable) {
                    // Fall through to the vanilla field used by 26.1.2.
                }
            }
            if (method != null) {
                method.setAccessible(true);
                var channel = (Channel)method.invoke(connection);
                if (channel != null)
                    return channel;
            }
            var field = Connection.class.getDeclaredField("channel");
            field.setAccessible(true);
            return (Channel)field.get(connection);
        } catch (NoSuchFieldException | IllegalAccessException ignored) {
            return null;
        } catch (java.lang.reflect.InvocationTargetException failure) {
            if (failure.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (failure.getCause() instanceof Error error) {
                throw error;
            }
            return null;
        }
    }
}
