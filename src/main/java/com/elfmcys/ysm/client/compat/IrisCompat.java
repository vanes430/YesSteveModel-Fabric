package com.elfmcys.ysm.client.compat;

import com.elfmcys.ysm.client.texture.CustomPBRTextureSet;
import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.natives.render.VertexFormatType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;

/**
 * Iris compatibility layer.
 *
 * <p>
 * When shaders are enabled, entity RenderType vertex formats are swapped to Iris's extended format ({@code IrisVertexFormats.ENTITY}): appending entity_id / mid_tex_uv
 * / tangent after normal ENTITY vertices, increasing vertex byte size. The native renderer must know which layout to use when interpreting this buffer.
 *
 * <p>
 * If the format is not recognized, {@code NativeRenderer.setupVertexConsumer} falls back to {@code FALLBACK}, causing broken model rendering under shaders — which is why this class exists.
 *
 * <p>
 * Iris is an optional dependency accessed purely via reflection to avoid compile-time dependencies; when absent, {@link #isInstalled()} returns false and all call sites degrade to non-shader behavior.
 */
public class IrisCompat {
    private static final String MOD_ID = "iris";

    /**
     * Iris mod package names. Used coderbot before 1.7.0, then migrated to irisshaders.
     */
    private static final String MODERN_PACKAGE = "net.irisshaders.iris.";
    private static final String LEGACY_PACKAGE = "net.coderbot.iris.";

    /**
     * Reference vertex format for identity comparison: IrisVertexFormats.ENTITY
     */
    private static VertexFormat irisEntityFormat;

    /**
     * isRenderingShadowPass() on the IrisApi instance
     */
    private static MethodHandle shadowPassGetter;

    /**
     * The three getCurrentRendered*() methods on CapturedRenderingState.INSTANCE
     */
    private static MethodHandle renderedEntityGetter;
    private static MethodHandle renderedBlockEntityGetter;
    private static MethodHandle renderedItemGetter;

    private static boolean INSTALLED = false;

    /**
     * Report unrecognized vertex sizes only once to avoid per-frame log spam
     */
    private static boolean reportedUnknownSize = false;

    public static void init() {
        if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
            return;
        }

        var lookup = MethodHandles.lookup();
        try {
            irisEntityFormat = resolveEntityFormat();
            if (irisEntityFormat == null) {
                YesSteveModel.LOGGER.warn("Iris is present but IrisVertexFormats.ENTITY was not found; "
                    + "Iris-specific vertex layouts stay disabled");
                return;
            }

            var irisApiClass = resolveClass("api.v0.IrisApi");
            if (irisApiClass == null) {
                YesSteveModel.LOGGER
                    .warn("Iris is present but IrisApi was not found; " + "Iris-specific vertex layouts stay disabled");
                return;
            }
            var irisApi = lookup.findStatic(irisApiClass, "getInstance", MethodType.methodType(irisApiClass)).invoke();
            shadowPassGetter =
                lookup.findVirtual(irisApiClass, "isRenderingShadowPass", MethodType.methodType(boolean.class))
                    .bindTo(irisApi);

            if (!resolveCapturedRenderingState(lookup)) {
                YesSteveModel.LOGGER.warn("Iris is present but CapturedRenderingState was not usable; "
                    + "shader entity ids will be reported as 0");
            }

            // Invoke once early so signature mismatches fail here rather than on the render thread
            shadowPassGetter.invoke();
            getEntityId();

            INSTALLED = true;
            YesSteveModel.LOGGER.info("Iris compat enabled: entityFormatVertexSize={}, shadowPass={}, entityId={}",
                irisEntityFormat.getVertexSize(), shadowPassGetter.invoke(), getEntityId());
        } catch (Throwable e) {
            YesSteveModel.LOGGER.error("Failed to set up Iris compat, falling back to non-shader rendering", e);
            irisEntityFormat = null;
            shadowPassGetter = null;
            renderedEntityGetter = null;
            renderedBlockEntityGetter = null;
            renderedItemGetter = null;
            INSTALLED = false;
        }
    }

    /**
     * Map the runtime vertex format to a layout supported by the native layer.
     *
     * <p>
     * Iris appends different data to ENTITY across versions, changing byte size, so dispatch by vertex size (matching legacy YSM): 56 is entity_id + mid_tex_uv + tangent; 55 / 54 are older layouts.
     */
    public static Optional<VertexFormatType> determineVertexFormatType(VertexFormat vertexFormat) {
        if (!INSTALLED || vertexFormat != irisEntityFormat) {
            return Optional.empty();
        }

        return switch (vertexFormat.getVertexSize()) {
            case 56 -> Optional.of(ARCompat.isInstalled() ? VertexFormatType.IRIS_56_AR : VertexFormatType.IRIS_56);
            case 55 -> Optional.of(VertexFormatType.IRIS_55);
            case 54 -> Optional.of(VertexFormatType.IRIS_54);
            default -> {
                reportUnknownSize(vertexFormat);
                yield Optional.empty();
            }
        };
    }

    public static boolean isInstalled() {
        return INSTALLED;
    }

    public static void requirePbrTextures(CustomPBRTextureSet texture,
        java.util.function.Consumer<AbstractTexture> hostOwnership) {}

    public static boolean isRenderingShadow() {
        if (!INSTALLED) {
            return false;
        }
        try {
            return (boolean)shadowPassGetter.invoke();
        } catch (Throwable e) {
            YesSteveModel.LOGGER.error("Failed to read Iris shadow pass state", e);
            return false;
        }
    }

    /**
     * Iris's entity_id vertex attribute packs three 16-bit values (entity, block entity, item) in the low 6 bytes; the native layer writes vertices in the same order.
     */
    public static long getEntityId() {
        if (!INSTALLED || renderedEntityGetter == null) {
            return 0L;
        }
        try {
            long entity = (int)renderedEntityGetter.invoke() & 0xFFFFL;
            long blockEntity = (int)renderedBlockEntityGetter.invoke() & 0xFFFFL;
            long item = (int)renderedItemGetter.invoke() & 0xFFFFL;
            return entity | (blockEntity << 16) | (item << 32);
        } catch (Throwable e) {
            YesSteveModel.LOGGER.error("Failed to read Iris entity id", e);
            return 0L;
        }
    }

    /**
     * Resolve the reference vertex format. Returns null if unavailable.
     */
    private static VertexFormat resolveEntityFormat() throws Throwable {
        var formatsClass = resolveClass("vertices.IrisVertexFormats");
        if (formatsClass == null) {
            return null;
        }
        return (VertexFormat)formatsClass.getField("ENTITY").get(null);
    }

    /**
     * Resolve CapturedRenderingState.INSTANCE and its three getter methods
     */
    private static boolean resolveCapturedRenderingState(MethodHandles.Lookup lookup) {
        try {
            var stateClass = resolveClass("uniforms.CapturedRenderingState");
            if (stateClass == null) {
                return false;
            }
            var instance = stateClass.getField("INSTANCE").get(null);
            renderedEntityGetter = lookup
                .findVirtual(stateClass, "getCurrentRenderedEntity", MethodType.methodType(int.class)).bindTo(instance);
            renderedBlockEntityGetter =
                lookup.findVirtual(stateClass, "getCurrentRenderedBlockEntity", MethodType.methodType(int.class))
                    .bindTo(instance);
            renderedItemGetter = lookup
                .findVirtual(stateClass, "getCurrentRenderedItem", MethodType.methodType(int.class)).bindTo(instance);
            return true;
        } catch (Throwable e) {
            YesSteveModel.LOGGER.warn("Failed to resolve Iris CapturedRenderingState", e);
            return false;
        }
    }

    /**
     * Try new and old package names in order; returns null if neither is found (Iris absent or version mismatch)
     */
    private static Class<?> resolveClass(String suffix) {
        for (var prefix : new String[] {MODERN_PACKAGE, LEGACY_PACKAGE}) {
            try {
                return Class.forName(prefix + suffix);
            } catch (Throwable ignored) {
                // Try the next package name
            }
        }
        return null;
    }

    private static void reportUnknownSize(VertexFormat vertexFormat) {
        if (reportedUnknownSize) {
            return;
        }
        reportedUnknownSize = true;
        YesSteveModel.LOGGER.error(
            "Unsupported Iris ENTITY vertex size {} (native supports 54/55/56); "
                + "models fall back to the fallback layout under shaders. Elements: {}",
            vertexFormat.getVertexSize(), vertexFormat.getElementAttributeNames());
    }
}
