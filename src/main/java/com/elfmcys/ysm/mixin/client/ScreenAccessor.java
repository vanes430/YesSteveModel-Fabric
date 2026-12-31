package com.elfmcys.ysm.mixin.client;

import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * In 26.1.2, Screen.renderables is private with no getter; some YSM screens need to iterate renderables outside super.render (e.g. custom tooltips).
 */
@Mixin(Screen.class)
public interface ScreenAccessor {
    @Accessor("renderables")
    List<Renderable> ysm$renderables();
}
