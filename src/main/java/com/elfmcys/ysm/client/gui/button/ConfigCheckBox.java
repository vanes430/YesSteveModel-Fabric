package com.elfmcys.ysm.client.gui.button;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.network.chat.Component;
import com.elfmcys.ysm.config.spec.YsmConfigSpec;

/**
 * 26.1.2 port: Checkbox constructor is no longer public and onPress signature changed; use Builder + onValueChange factory method instead.
 */
public final class ConfigCheckBox {
    public static Checkbox create(int x, int y, String key, YsmConfigSpec.BooleanValue configSpec) {
        return Checkbox
            .builder(Component.translatable("gui.yes_steve_model.config." + key), Minecraft.getInstance().font)
            .pos(x, y).maxWidth(400).selected(configSpec.get())
            .onValueChange((checkbox, selected) -> configSpec.set(selected)).build();
    }
}
