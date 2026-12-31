package com.elfmcys.ysm.event.bus;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Minimal Fabric-side event bus replacing MinecraftForge.EVENT_BUS. Carries YSM custom events only; vanilla/MC lifecycle events use Fabric API directly.
 */
public final class YsmEventBus {
    private static final Map<Class<?>, List<Consumer<?>>> LISTENERS = new ConcurrentHashMap<>();

    private YsmEventBus() {}

    public static <T> void register(Class<T> eventType, Consumer<T> listener) {
        LISTENERS.computeIfAbsent(eventType, k -> new CopyOnWriteArrayList<>()).add(listener);
    }

    /**
     * Register an event handler object: all public single-arg methods taking a YsmEvent subclass are registered as listeners.
     */
    public static void registerHandler(Object handler) {
        for (var method : handler.getClass().getMethods()) {
            if (method.getParameterCount() != 1 || method.isSynthetic()) {
                continue;
            }
            Class<?> param = method.getParameterTypes()[0];
            if (!YsmEvent.class.isAssignableFrom(param)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Class<YsmEvent> eventType = (Class<YsmEvent>)param;
            register(eventType, event -> {
                try {
                    method.invoke(handler, event);
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException("Failed to invoke event handler method " + method, e);
                }
            });
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> T post(T event) {
        List<Consumer<?>> listeners = LISTENERS.get(event.getClass());
        if (listeners != null) {
            for (Consumer<?> listener : listeners) {
                ((Consumer<T>)listener).accept(event);
            }
        }
        return event;
    }
}
