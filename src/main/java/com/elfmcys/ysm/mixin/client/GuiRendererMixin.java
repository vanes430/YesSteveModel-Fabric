package com.elfmcys.ysm.mixin.client;

import com.elfmcys.ysm.client.renderer.pip.YsmPreviewRenderState;
import com.elfmcys.ysm.client.renderer.pip.YsmPreviewRenderer;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * NeoForge registers custom PiP renderers via RegisterPictureInPictureRenderersEvent; on Fabric, append directly to the registry Map after GuiRenderer construction.
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Shadow
    @Final
    private Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> pictureInPictureRenderers;

    @Shadow
    @Final
    private MultiBufferSource.BufferSource bufferSource;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void ysm$registerPreviewRenderer(CallbackInfo ci) {
        // One renderer instance per purpose: vanilla PiP renderer holds only one offscreen texture,
        // same-type states in one frame would overwrite each other
        for (var type : YsmPreviewRenderState.laneTypes()) {
            this.pictureInPictureRenderers.put(type, new YsmPreviewRenderer(this.bufferSource));
        }
    }
}
