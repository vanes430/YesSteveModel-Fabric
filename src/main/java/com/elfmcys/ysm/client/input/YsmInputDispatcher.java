package com.elfmcys.ysm.client.input;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Raw input event dispatcher triggered by KeyboardHandlerMixin / MouseHandlerMixin, replacing Forge InputEvent.Key / InputEvent.MouseButton bus events.
 */
public final class YsmInputDispatcher {
    public static final KeyMapping.Category CATEGORY =
        KeyMapping.Category.register(Identifier.fromNamespaceAndPath("ysm", "key.category.yes_steve_model"));

    public interface KeyHandler {
        void onKey(YsmKeyEvent event);
    }

    public interface MouseHandler {
        void onMouse(YsmMouseEvent event);
    }

    private static final List<KeyHandler> KEY_HANDLERS = new CopyOnWriteArrayList<>();
    private static final List<MouseHandler> MOUSE_HANDLERS = new CopyOnWriteArrayList<>();

    private YsmInputDispatcher() {}

    public static void registerKeyHandler(KeyHandler handler) {
        KEY_HANDLERS.add(handler);
    }

    public static void registerMouseHandler(MouseHandler handler) {
        MOUSE_HANDLERS.add(handler);
    }

    public static void fireKey(int key, int scanCode, int action, int modifiers) {
        if (KEY_HANDLERS.isEmpty()) {
            return;
        }
        YsmKeyEvent event = new YsmKeyEvent(key, scanCode, action, modifiers);
        for (KeyHandler handler : KEY_HANDLERS) {
            handler.onKey(event);
        }
    }

    public static void fireMouse(int button, int action, int modifiers) {
        if (MOUSE_HANDLERS.isEmpty()) {
            return;
        }
        YsmMouseEvent event = new YsmMouseEvent(button, action, modifiers);
        for (MouseHandler handler : MOUSE_HANDLERS) {
            handler.onMouse(event);
        }
    }

    /**
     * In 26.1.2, KeyboardHandler.keyPress reads mc.screen mid-handling; calling setScreen synchronously inside a key handler makes the newly opened screen receive the same key event (PlayerModelScreen
     * would immediately close itself, making Alt+Y only open once), so screen toggles are deferred to the next tick.
     */
    public static void openScreen(@Nullable Screen screen) {
        var minecraft = Minecraft.getInstance();
        minecraft.execute(() -> minecraft.setScreen(screen));
    }

    /**
     * Defers construction to the tick that actually opens the screen, so world-bound state captured in the
     * constructor (e.g. ModelScreen's level lifetime) reflects the world current at open time — after a
     * server-side dimension/world change the press-time level may already have been replaced.
     */
    public static void openScreenLater(java.util.function.Supplier<? extends @Nullable Screen> screen) {
        var minecraft = Minecraft.getInstance();
        minecraft.execute(() -> minecraft.setScreen(screen.get()));
    }
}
