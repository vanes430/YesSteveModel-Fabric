package com.elfmcys.ysm.util;

import com.elfmcys.ysm.client.input.YsmKeyEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class InputCheckUtil {
    private static final int MOD_MASK =
        GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER;

    /**
     * Match key only; ignore modifiers.
     */
    public static boolean keyIsMatch(YsmKeyEvent event, KeyMapping keyMapping) {
        return keyMapping.matches(new KeyEvent(event.key(), event.scanCode(), event.modifiers()));
    }

    /**
     * Match key and require Alt modifier state to match (replacement for Forge KeyModifier).
     */
    public static boolean keyIsMatch(YsmKeyEvent event, KeyMapping keyMapping, boolean needAlt) {
        if (!keyMapping.matches(new KeyEvent(event.key(), event.scanCode(), event.modifiers()))) {
            return false;
        }
        boolean altDown = (event.modifiers() & MOD_MASK) == GLFW.GLFW_MOD_ALT;
        return altDown == needAlt;
    }

    public static boolean isInGame() {
        Minecraft mc = Minecraft.getInstance();
        // Cannot be a loading screen
        if (mc.getOverlay() != null) {
            return false;
        }
        // No GUI may be open
        if (mc.screen != null) {
            return false;
        }
        // Window must capture mouse input
        if (!mc.mouseHandler.isMouseGrabbed()) {
            return false;
        }
        // Window must be focused
        return mc.isWindowActive();
    }
}
