package com.elfmcys.ysm.client.compat;

import com.elfmcys.ysm.client.entity.CustomVehicleEntity;
import com.elfmcys.ysm.geckolib3.core.event.predicate.AnimationEvent;
import org.joml.Vector3f;

import java.util.Optional;

/**
 * Compatibility mod does not exist on Fabric 26.1.2; keep no-op implementation to preserve call-site structure.
 */
public class ImmersiveAircraftCompat {
    public static void init() {}

    public static boolean isInstalled() {
        return false;
    }

    public static Optional<Vector3f> getRotation(AnimationEvent<CustomVehicleEntity> event) {
        return Optional.empty();
    }
}
