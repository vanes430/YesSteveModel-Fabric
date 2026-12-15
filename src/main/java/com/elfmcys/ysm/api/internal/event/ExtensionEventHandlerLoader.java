package com.elfmcys.ysm.api.internal.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.api.annotation.YsmEventHandler;
import com.elfmcys.ysm.event.bus.YsmEventBus;
import net.fabricmc.loader.api.FabricLoader;

/** Fabric entry point bridge for YSM event handlers. */
public final class ExtensionEventHandlerLoader {
    public static final String ENTRYPOINT = "ysm:event_handler";

    private ExtensionEventHandlerLoader() {}

    public static void attach() {
        attach(FabricLoader.getInstance().getEntrypoints(ENTRYPOINT, Object.class));
    }

    static void attach(Iterable<?> handlers) {
        for (Object handler : handlers) {
            try {
                YsmEventBus.registerHandler(handler);
                YesSteveModel.LOGGER.info("Registered @YsmEventHandler {}", handler.getClass().getName());
            } catch (RuntimeException | LinkageError error) {
                YesSteveModel.LOGGER.error("Failed to register @YsmEventHandler {}", handler.getClass().getName(),
                    error);
            }
        }
    }
}
