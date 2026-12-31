/*
 * Copyright (c) 2020. Author: Bernie G. (Gecko)
 */

package com.elfmcys.ysm.geckolib3.core.manager;

import com.elfmcys.ysm.geckolib3.core.controller.IAnimationController;
import com.elfmcys.ysm.util.CleanupFailures;
import it.unimi.dsi.fastutil.objects.Object2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;

import java.util.List;

@SuppressWarnings("rawtypes")
public class AnimationData {
    public static final float DEFAULT_ENDING_TRANSITION_LENGTH = 3;

    private final List<IAnimationController> animationControllers = new ReferenceArrayList<>(0);
    private final Object2ReferenceOpenHashMap<String, IAnimationController> animationControllersMap =
        new Object2ReferenceOpenHashMap<>(0);
    // Global end transition length, must not be less than 1
    private float resetTickLength = DEFAULT_ENDING_TRANSITION_LENGTH;

    public AnimationData() {}

    public void addAnimationController(IAnimationController value) {
        animationControllers.add(value);
    }

    public float getResetSpeed() {
        return resetTickLength;
    }

    /**
     * Time needed for any unanimated bone to return to its initial pose
     *
     * @param resetTickLength ticks required to reset; must not be negative
     */
    public void setResetSpeedInTicks(float resetTickLength) {
        this.resetTickLength = resetTickLength < 0 ? 0 : resetTickLength;
    }

    public List<IAnimationController> getAnimationControllers() {
        return animationControllers;
    }

    public IAnimationController getAnimationController(String name) {
        if (animationControllersMap.isEmpty() && !animationControllers.isEmpty()) {
            for (IAnimationController value : animationControllers) {
                animationControllersMap.put(value.getName(), value);
            }
        }
        return animationControllersMap.get(name);
    }

    public void reset() {
        resetTickLength = DEFAULT_ENDING_TRANSITION_LENGTH;
        Throwable failure = null;
        for (var controller : animationControllers) {
            try {
                controller.clear();
            } catch (RuntimeException | Error next) {
                failure = CleanupFailures.merge(failure, next);
            }
        }
        animationControllers.clear();
        animationControllersMap.clear();
        if (failure instanceof RuntimeException error)
            throw error;
        if (failure instanceof Error error)
            throw error;
    }
}
