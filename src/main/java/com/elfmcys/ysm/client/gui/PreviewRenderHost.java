package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.client.animation.AnimationRegister;
import com.elfmcys.ysm.client.event.RegisterEntityRenderersEvent;
import com.elfmcys.ysm.model.resource.client.AcquireResult;
import com.elfmcys.ysm.model.resource.client.ModelRenderTarget;
import com.elfmcys.ysm.model.resource.client.ModelResourcePurpose;
import com.elfmcys.ysm.model.resource.client.ResourceLease;
import com.elfmcys.ysm.model.resource.client.ResourceRequest;
import com.elfmcys.ysm.util.RenderUtil;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/** Draws one already-published player target into a private host framebuffer. */
public final class PreviewRenderHost {
    public static final int WIDTH = 156;
    public static final int HEIGHT = 270;
    private static final float GUI_SCALE = 3.0F;
    private static final int CARD_SCALE = 2;

    private PreviewRenderHost() {}

    public static NativeImage render(ResourceRequest request, ResourceLease lease) {
        RenderSystem.assertOnRenderThread();
        var acquired = lease.poll();
        if (!(acquired instanceof AcquireResult.Ready ready)) {
            throw new IllegalArgumentException("Preview rendering requires a ready target");
        }
        var target = ready.target();
        if (target.playerResources() == null) {
            throw new IllegalArgumentException("Preview rendering requires a player target");
        }
        var entity = new CustomGuiPlayerEntity();
        try {
            entity.installPreviewResource(request, new BorrowedTargetLease(request, target));
            entity.getPreviewInfo().setPreview(AnimationRegister.IDLE);
            entity.getPreviewInfo().setHover(AnimationRegister.EMPTY);
            entity.getPreviewInfo().setFocus(AnimationRegister.EMPTY);
            return capture(WIDTH, HEIGHT, GUI_SCALE, 0, targetBuffer -> {
                RenderUtil.renderModelInGui(WIDTH / GUI_SCALE / 2.0F, HEIGHT / GUI_SCALE / 2.0F + 20.0F, 30.0F,
                    Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), entity,
                    RegisterEntityRenderersEvent.getPlayerRenderer(), true);
                return readPixels(targetBuffer);
            });
        } finally {
            entity.retire();
        }
    }

    static @Nullable Image renderTextureCard(CustomGuiPlayerEntity entity, int width, int height, int background) {
        return capture(width * CARD_SCALE, height * CARD_SCALE, CARD_SCALE, background, target -> {
            var drawn = new MutableBoolean();
            RenderUtil.renderModelInGuiForCapture(width / 2.0F, height - 7.0F, 35.0F, entity,
                RegisterEntityRenderersEvent.getPlayerRenderer(), drawn::setTrue);
            return drawn.isTrue() ? copyColor(target) : null;
        });
    }

    private static <T extends AutoCloseable> T capture(int width, int height, float scale, int background,
        Function<TextureTarget, T> draw) {
        RenderSystem.assertOnRenderThread();
        var previousColor = RenderSystem.outputColorTextureOverride;
        var previousDepth = RenderSystem.outputDepthTextureOverride;
        var previousProjection = RenderSystem.getProjectionMatrixBuffer();
        var previousProjectionType = RenderSystem.getProjectionType();
        ScissorState scissor = RenderSystem.getScissorStateForRenderTypeDraws();
        boolean scissorEnabled = scissor.enabled();
        int scissorX = scissor.x();
        int scissorY = scissor.y();
        int scissorWidth = scissor.width();
        int scissorHeight = scissor.height();
        var modelView = RenderSystem.getModelViewStack();
        TextureTarget offscreen = null;
        ProjectionMatrixBuffer projection = null;
        T result = null;
        Throwable failure = null;
        modelView.pushMatrix();
        try {
            RenderSystem.disableScissorForRenderTypeDraws();
            modelView.identity();
            modelView.translate(0.0F, 0.0F, -2_000.0F);
            projection = new ProjectionMatrixBuffer("YSM preview projection");
            RenderSystem.setProjectionMatrix(
                projection
                    .getBuffer(new Matrix4f().setOrtho(0.0F, width / scale, height / scale, 0.0F, 1_000.0F, 3_000.0F)),
                ProjectionType.ORTHOGRAPHIC);
            offscreen = new TextureTarget("YSM preview", width, height, true);
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.clearColorAndDepthTextures(offscreen.getColorTexture(), background, offscreen.getDepthTexture(),
                1.0D);
            RenderSystem.outputColorTextureOverride = offscreen.getColorTextureView();
            RenderSystem.outputDepthTextureOverride = offscreen.getDepthTextureView();
            result = draw.apply(offscreen);
        } catch (RuntimeException | Error error) {
            failure = error;
        } finally {
            RenderSystem.outputColorTextureOverride = previousColor;
            RenderSystem.outputDepthTextureOverride = previousDepth;
            if (offscreen != null) {
                try {
                    offscreen.destroyBuffers();
                } catch (RuntimeException | Error error) {
                    failure = GuiFrameTasks.append(failure, error);
                }
            }
            if (projection != null) {
                projection.close();
            }
            RenderSystem.setProjectionMatrix(previousProjection, previousProjectionType);
            if (scissorEnabled) {
                RenderSystem.enableScissorForRenderTypeDraws(scissorX, scissorY, scissorWidth, scissorHeight);
            } else {
                RenderSystem.disableScissorForRenderTypeDraws();
            }
            try {
                modelView.popMatrix();
            } catch (RuntimeException | Error error) {
                failure = GuiFrameTasks.append(failure, error);
            }
            if (failure != null && result != null) {
                try {
                    result.close();
                } catch (Exception | Error error) {
                    failure = GuiFrameTasks.append(failure, error);
                }
            }
        }
        if (failure instanceof Error error) {
            throw error;
        }
        if (failure != null) {
            throw (RuntimeException)failure;
        }
        return result;
    }

    private static NativeImage readPixels(TextureTarget target) {
        GpuTexture source = target.getColorTexture();
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        GpuBuffer buffer = device.createBuffer(() -> "YSM preview readback", 9,
            (long)target.width * target.height * source.getFormat().pixelSize());
        AtomicReference<NativeImage> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        encoder.copyTextureToBuffer(source, buffer, 0L, () -> {
            try (var read = encoder.mapBuffer(buffer, true, false)) {
                NativeImage image = new NativeImage(target.width, target.height, false);
                for (int y = 0; y < target.height; y++) {
                    for (int x = 0; x < target.width; x++) {
                        int argb = read.data().getInt((x + y * target.width) * source.getFormat().pixelSize());
                        image.setPixelABGR(x, target.height - y - 1, argb | 0xFF000000);
                    }
                }
                result.set(image);
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                buffer.close();
            }
        }, 0);
        try (var fence = encoder.createFence()) {
            fence.awaitCompletion(1_000_000_000L);
        }
        RenderSystem.executePendingTasks();
        if (failure.get() != null) {
            throw new IllegalStateException("Failed to read preview pixels", failure.get());
        }
        var image = result.get();
        if (image == null) {
            buffer.close();
            throw new IllegalStateException("Preview pixel readback did not complete");
        }
        return image;
    }

    private static Image copyColor(TextureTarget target) {
        var device = RenderSystem.getDevice();
        GpuTexture texture =
            device.createTexture("YSM preview card", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8, target.width, target.height, 1, 1);
        try {
            device.createCommandEncoder().copyTextureToTexture(target.getColorTexture(), texture, 0, 0, 0, 0, 0,
                target.width, target.height);
            return new Image(texture, device.createTextureView(texture));
        } catch (RuntimeException | Error failure) {
            texture.close();
            throw failure;
        }
    }

    public static final class Image implements AutoCloseable {
        private GpuTexture texture;
        private GpuTextureView view;

        private Image(GpuTexture texture, GpuTextureView view) {
            this.texture = texture;
            this.view = view;
        }

        public void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
            var currentView = view;
            if (currentView == null) {
                return;
            }
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            ScreenRectangle bounds = new ScreenRectangle(x, y, width, height);
            ScreenRectangle scissor = RenderUtil.peekScissor(graphics);
            RenderUtil.submitGuiElement(graphics, new GuiElementRenderState() {
                @Override
                public void buildVertices(VertexConsumer consumer) {
                    consumer.addVertex(x, y, 0).setUv(0, 1).setColor(-1);
                    consumer.addVertex(x, y + height, 0).setUv(0, 0).setColor(-1);
                    consumer.addVertex(x + width, y + height, 0).setUv(1, 0).setColor(-1);
                    consumer.addVertex(x + width, y, 0).setUv(1, 1).setColor(-1);
                }

                @Override
                public RenderPipeline pipeline() {
                    return RenderPipelines.GUI_TEXTURED;
                }

                @Override
                public TextureSetup textureSetup() {
                    return TextureSetup.singleTexture(currentView, sampler);
                }

                @Override
                public @Nullable ScreenRectangle scissorArea() {
                    return scissor;
                }

                @Override
                public ScreenRectangle bounds() {
                    return bounds;
                }
            });
        }

        @Override
        public void close() {
            if (view != null) {
                view.close();
                view = null;
            }
            if (texture != null) {
                texture.close();
                texture = null;
            }
        }
    }

    private record BorrowedTargetLease(ResourceRequest request, ModelRenderTarget target) implements ResourceLease {
        @Override
        public ModelResourcePurpose purpose() {
            return request.purpose();
        }

        @Override
        public AcquireResult poll() {
            return new AcquireResult.Ready(target);
        }

        @Override
        public boolean isCurrent(ResourceRequest candidate) {
            return request.equals(candidate);
        }

        @Override
        public void cancelPending() {}

        @Override
        public void close() {}
    }
}
