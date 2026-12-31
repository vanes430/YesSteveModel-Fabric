package com.elfmcys.ysm.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Deobfuscated 26.1.2 GuiGraphicsExtractor has no public PiP submit method; use accessors for GuiRenderState and scissor stack.
 * {@link net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState}。
 */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {
    @Accessor("guiRenderState")
    GuiRenderState ysm$guiRenderState();
}
