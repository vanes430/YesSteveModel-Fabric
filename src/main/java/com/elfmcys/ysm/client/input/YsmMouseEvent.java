package com.elfmcys.ysm.client.input;

/**
 * Fabric has no Forge InputEvent.MouseButton; use an equivalent lightweight record for raw mouse events.
 */
public record YsmMouseEvent(int button, int action, int modifiers) {
    public int getButton() {
        return button;
    }

    public int getAction() {
        return action;
    }

    public int getModifiers() {
        return modifiers;
    }
}
