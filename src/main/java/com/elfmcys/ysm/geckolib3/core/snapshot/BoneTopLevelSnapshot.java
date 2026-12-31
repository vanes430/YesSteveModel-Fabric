package com.elfmcys.ysm.geckolib3.core.snapshot;

import com.elfmcys.ysm.geckolib3.model.AnimatedGeoBone;
import org.joml.Vector3f;

/**
 * Each IBone has a unique BoneTopLevelSnapshot within an AnimationProcessor
 */
public class BoneTopLevelSnapshot extends BoneSnapshot {
    public final AnimatedGeoBone bone;

    // Legacy issue: parallel CodedAnimationController needs to cache rotation parameters
    @Deprecated
    public final Vector3f cachedPointData = new Vector3f();

    public boolean hasAnimation = false;
    public boolean isCurrentlyRunningRotationAnimation = true;
    public boolean isCurrentlyRunningPositionAnimation = true;
    public boolean isCurrentlyRunningScaleAnimation = true;

    public float lastRotationUpdateTime;
    public float lastPositionUpdateTime;
    public float lastScaleUpdateTime;

    public Vector3f rotationOffset;
    public Vector3f positionOffset;
    public Vector3f scaleOffset;

    public BoneTopLevelSnapshot(AnimatedGeoBone bone) {
        super(bone);
        this.bone = bone;
    }

    public void commit() {
        bone.setHidden(hidden, childrenHidden);

        bone.setRotation(rotation.x + bone.getInitialRotationX(), rotation.y + bone.getInitialRotationY(),
            rotation.z + bone.getInitialRotationZ());
        bone.setPosition(position);
        bone.setScale(scale);

        cachedPointData.set(0, 0, 0);
    }
}
