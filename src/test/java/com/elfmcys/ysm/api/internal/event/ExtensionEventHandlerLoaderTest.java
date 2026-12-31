package com.elfmcys.ysm.api.internal.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.event.bus.YsmCancelable;
import com.elfmcys.ysm.event.bus.YsmEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ExtensionEventHandlerLoaderTest {
    @Test
    void fabricEntrypointHandlersReceiveOnlyTheirDeclaredEventType() {
        var first = new FirstHandler();
        var second = new SecondHandler();
        ExtensionEventHandlerLoader.attach(List.of(first, second));

        YesSteveModel.postEvent(new FirstEvent());
        assertEquals(1, first.calls);
        assertEquals(0, second.calls);

        YesSteveModel.postEvent(new SecondEvent());
        assertEquals(1, first.calls);
        assertEquals(1, second.calls);
    }

    @Test
    void fabricHandlerKeepsYsmCancellationSemantics() {
        var handler = new CancellingHandler();
        ExtensionEventHandlerLoader.attach(List.of(handler));

        assertTrue(YesSteveModel.postEvent(new CancelEvent()));
        assertEquals(1, handler.calls);
        assertFalse(YesSteveModel.postEvent(new FirstEvent()));
    }

    public static final class FirstEvent extends YsmEvent {}

    public static final class SecondEvent extends YsmEvent {}

    @YsmCancelable
    public static final class CancelEvent extends YsmEvent {}

    public static final class FirstHandler {
        private int calls;

        public void onEvent(FirstEvent event) {
            calls++;
        }

        public void ignored(String value) {
            throw new AssertionError("Non-event parameters must not be registered");
        }
    }

    public static final class SecondHandler {
        private int calls;

        public void onEvent(SecondEvent event) {
            calls++;
        }
    }

    public static final class CancellingHandler {
        private int calls;

        public void onEvent(CancelEvent event) {
            calls++;
            event.setCanceled(true);
        }
    }
}
