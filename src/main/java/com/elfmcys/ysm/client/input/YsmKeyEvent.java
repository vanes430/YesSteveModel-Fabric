package com.elfmcys.ysm.client.input;

import net.minecraft.client.input.KeyEvent;

/**
 * Fabric has no Forge InputEvent.Key; use an equivalent lightweight record for raw key events.
 */
public record YsmKeyEvent(int key, int scanCode, int action, int modifiers) {
    public int getKey() {
        return key;
    }

    public int getScanCode() {
        return scanCode;
    }

    public int getAction() {
        return action;
    }

    public int getModifiers() {
        return modifiers;
    }
}
