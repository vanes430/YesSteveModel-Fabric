package com.elfmcys.ysm.client.texture;

import com.elfmcys.ysm.diagnostics.TraceContext;
import com.elfmcys.ysm.diagnostics.TextureTrace;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

/** Texture allocation follows the original request through host reload and render-thread release. */
public abstract class ResourceTexture extends AbstractTexture {
    final TraceContext trace;
    final Object identity;

    ResourceTexture(TraceContext trace, Object identity) {
        this.trace = trace;
        this.identity = identity;
    }

    public abstract void load(ResourceManager resourceManager) throws IOException;

    public final void register(TextureManager manager, Identifier id) {
        try {
            load(null);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
        manager.register(id, this);
    }

    public final void report(TextureTrace event) {
        event.report(trace, identity);
    }

    public final void upload(NativeImage pixels) {
        if (texture != null
            && (texture.getWidth(0) != pixels.getWidth() || texture.getHeight(0) != pixels.getHeight())) {
            super.close();
        }
        if (texture == null) {
            var device = RenderSystem.getDevice();
            texture = device.createTexture(() -> "YSM model texture", 5, TextureFormat.RGBA8, pixels.getWidth(),
                pixels.getHeight(), 1, 1);
            textureView = device.createTextureView(texture);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, pixels);
    }

    public final void releaseId() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.queueFencedTask(this::releaseId);
            report(TextureTrace.GPU_QUEUED);
        } else if (texture != null) {
            super.close();
            report(TextureTrace.GPU_RELEASED);
        }
    }
}
