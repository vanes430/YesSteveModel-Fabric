package com.elfmcys.ysm.natives.render;

import org.joml.Matrix4f;

/**
 * CPU copy of projection matrix attached to GpuBufferSlice (per official implementation). Attached during ProjectionMatrixBuffer.writeBuffer and retrieved later via
 * RenderSystem.getProjectionMatrixBuffer().
 */
public interface ProjectionMatrixCarrier {
    Matrix4f ysm$getProjectionMatrix();

    void ysm$setProjectionMatrix(Matrix4f matrix);
}
