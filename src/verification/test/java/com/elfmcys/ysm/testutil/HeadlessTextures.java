package com.elfmcys.ysm.testutil;

import com.elfmcys.ysm.util.UnsafeUtil;
import java.util.HashMap;
import java.util.HashSet;
import net.minecraft.client.renderer.texture.TextureManager;

public final class HeadlessTextures {
    private HeadlessTextures() {}

    public static TextureManager textureManager() {
        return allocate(HeadlessTextureManager.class);
    }

    private static final class HeadlessTextureManager extends TextureManager {
        private HeadlessTextureManager() {
            super(null);
        }

        @Override
        public net.minecraft.client.renderer.texture.AbstractTexture getTexture(net.minecraft.resources.Identifier id) {
            try {
                var field = TextureManager.class.getDeclaredField("byPath");
                @SuppressWarnings("unchecked")
                var textures = (java.util.Map<net.minecraft.resources.Identifier,
                    net.minecraft.client.renderer.texture.AbstractTexture>)UnsafeUtil.getUnsafe().getObject(this,
                        UnsafeUtil.getUnsafe().objectFieldOffset(field));
                return textures.get(id);
            } catch (NoSuchFieldException failure) {
                throw new IllegalStateException(failure);
            }
        }
    }

    public static <T extends TextureManager> T allocate(Class<T> type) {
        try {
            var manager = type.cast(UnsafeUtil.getUnsafe().allocateInstance(type));
            initialize(manager, "byPath", new HashMap<>());
            initialize(manager, "tickableTextures", new HashSet<>());
            return manager;
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private static void initialize(TextureManager manager, String name, Object value) throws NoSuchFieldException {
        var field = TextureManager.class.getDeclaredField(name);
        UnsafeUtil.getUnsafe().putObject(manager, UnsafeUtil.getUnsafe().objectFieldOffset(field), value);
    }
}
