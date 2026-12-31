package com.elfmcys.ysm.client.compat.immersivemelodies;

import net.minecraft.world.entity.LivingEntity;

/**
 * Immersive Melodies does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class ImmersiveMelodiesCompat {
    public static void init() {}

    public static void updateMelodyProgress(LivingEntity entity, ImmersiveMelodiesData imData) {}

    public static boolean isLoaded() {
        return false;
    }

    public static final class ImmersiveMelodiesData {
        public float pitch = 0f;
        public float volume = 0f;
        public float current = 0f;
        public long delta = 0L;
        public long time = 0L;
    }
}
