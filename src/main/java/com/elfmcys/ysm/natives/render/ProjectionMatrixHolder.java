package com.elfmcys.ysm.natives.render;

import org.joml.Matrix4f;

/**
 * CPU-side projection matrix updated each frame in renderLevel by GameRendererProjectionMixin
 */
public final class ProjectionMatrixHolder {
    private static final Matrix4f PROJECTION = new Matrix4f();

    private ProjectionMatrixHolder() {}

    public static void set(Matrix4f matrix) {
        PROJECTION.set(matrix);
    }

    public static Matrix4f get() {
        return PROJECTION;
    }
}
