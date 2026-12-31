package com.elfmcys.ysm.client.texture;

import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.diagnostics.StorageTrace;
import com.elfmcys.ysm.diagnostics.TextureTrace;
import com.elfmcys.ysm.diagnostics.TraceContext;
import com.elfmcys.ysm.natives.image.ImageSource;
import com.elfmcys.ysm.model.storage.PreviewPixels;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

public class CustomTexture extends ResourceTexture {
    private final ImageSource source;
    private final Decoder decoder;
    private final Uploader uploader;
    private @Nullable Throwable failure;
    private PreviewPixels prepared;
    private final java.util.function.BiConsumer<CustomTexture, PreviewPixels> preparedUploader;
    private boolean closed;
    private Runnable invalidated = () -> {
    };
    private boolean loaded;

    public CustomTexture(ImageSource source) {
        this(source, CustomTexture::decode, CustomTexture::uploadNative);
    }

    CustomTexture(ImageSource source, Decoder decoder, Uploader uploader) {
        super(ClientTrace.context(), source);
        this.source = Objects.requireNonNull(source, "source");
        this.decoder = Objects.requireNonNull(decoder, "decoder");
        this.uploader = Objects.requireNonNull(uploader, "uploader");
        this.preparedUploader = null;
    }

    public CustomTexture(PreviewPixels pixels) {
        this(pixels, CustomTexture::uploadPrepared, ClientTrace.context(), pixels);
    }

    public CustomTexture(PreviewPixels pixels, TraceContext trace, Object identity) {
        this(pixels, CustomTexture::uploadPrepared, trace, identity);
    }

    CustomTexture(PreviewPixels pixels, java.util.function.BiConsumer<CustomTexture, PreviewPixels> uploader) {
        this(pixels, uploader, ClientTrace.context(), pixels);
    }

    private CustomTexture(PreviewPixels pixels, java.util.function.BiConsumer<CustomTexture, PreviewPixels> uploader,
        TraceContext trace, Object identity) {
        super(trace, identity);
        this.source = null;
        this.decoder = null;
        this.uploader = null;
        this.preparedUploader = Objects.requireNonNull(uploader, "uploader");
        this.prepared = pixels.acquire();
    }

    // In 26.1.2, AbstractTexture no longer has a load callback; invoked by YSM itself
    public void load(ResourceManager resourceManager) {
        RenderSystem.assertOnRenderThread();
        if (closed || failure != null) {
            return;
        }
        if (loaded && prepared == null)
            invalidated.run();
        loaded = true;
        boolean uploading = prepared != null;
        try (var ignored = StorageTrace.use(trace)) {
            if (prepared != null) {
                preparedUploader.accept(this, prepared);
            } else {
                try (var pixels = decoder.decode(source)) {
                    report(TextureTrace.COLD_DECODE);
                    uploading = true;
                    uploader.upload(this, pixels);
                }
                report(TextureTrace.IMAGE_FREED);
            }
            report(TextureTrace.UPLOADED);
        } catch (Exception | Error error) {
            failure = error;
            if (uploading)
                TextureTrace.Failure.UPLOAD.report(trace, identity, error);
            else
                TextureTrace.decodeFailed(trace, identity, error);
            try {
                invalidated.run();
            } finally {
                releasePrepared();
            }
            if (error instanceof Error fatal)
                throw fatal;
        }
    }

    private static NativeImage decode(ImageSource source) throws Exception {
        try (var image = source.open()) {
            return image.decode();
        }
    }

    private static void uploadNative(CustomTexture texture, NativeImage img) {
        prepareTexture(texture, img.getWidth(), img.getHeight());
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture.texture, img);
    }

    private static void uploadPrepared(CustomTexture texture, PreviewPixels pixels) {
        prepareTexture(texture, pixels.width(), pixels.height());
        pixels.borrow(data -> {
            try (var image = new NativeImage(NativeImage.Format.RGBA, pixels.width(), pixels.height(), false)) {
                for (int y = 0; y < pixels.height(); y++) {
                    for (int x = 0; x < pixels.width(); x++) {
                        image.setPixelABGR(x, y, data.getInt((x + y * pixels.width()) * 4));
                    }
                }
                RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture.texture, image);
            }
        });
    }

    private static void prepareTexture(CustomTexture target, int width, int height) {
        if (target.texture != null && (target.texture.getWidth(0) != width || target.texture.getHeight(0) != height)) {
            target.closeTexture();
        }
        if (target.texture == null) {
            var device = RenderSystem.getDevice();
            target.texture =
                device.createTexture(() -> "YSM model texture", 5, TextureFormat.RGBA8, width, height, 1, 1);
            target.textureView = device.createTextureView(target.texture);
            target.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
    }

    private void closeTexture() {
        if (textureView != null) {
            textureView.close();
            textureView = null;
        }
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }

    @Override
    public void close() {
        if (closed)
            return;
        closed = true;
        try {
            invalidated.run();
        } finally {
            try {
                releasePrepared();
            } finally {
                super.close();
            }
        }
    }

    private void releasePrepared() {
        var closing = prepared;
        prepared = null;
        if (closing != null)
            closing.close();
    }

    void onInvalidated(Runnable listener) {
        invalidated = Objects.requireNonNull(listener);
    }

    public Optional<Throwable> failure() {
        return Optional.ofNullable(failure);
    }

    @FunctionalInterface
    interface Decoder {
        NativeImage decode(ImageSource source) throws Exception;
    }

    @FunctionalInterface
    interface Uploader {
        void upload(CustomTexture texture, NativeImage image);
    }
}
