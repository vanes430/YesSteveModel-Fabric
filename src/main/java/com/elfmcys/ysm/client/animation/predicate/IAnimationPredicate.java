package com.elfmcys.ysm.client.animation.predicate;

import com.elfmcys.ysm.format.schema.model.ModelOriginVersion;
import com.elfmcys.ysm.geckolib3.core.PlayState;
import com.elfmcys.ysm.geckolib3.core.builder.LoopType;
import com.elfmcys.ysm.geckolib3.core.event.predicate.AnimationEvent;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import org.jetbrains.annotations.NotNull;

@FunctionalInterface
public interface IAnimationPredicate<T extends AnimatableEntity<?>> {
    @NotNull
    static <T extends AnimatableEntity<?>> PlayState playAnimation(AnimationEvent<T> event, String animationName,
        LoopType loopType) {
        event.getCodedController().setAnimation(animationName, loopType);
        return PlayState.CONTINUE;
    }

    @NotNull
    static <P extends AnimatableEntity<?>> PlayState playAnimation(AnimationEvent<P> event, String animationName) {
        event.getCodedController().setAnimation(animationName);
        return PlayState.CONTINUE;
    }

    @NotNull
    static <P extends AnimatableEntity<?>> PlayState playCompatAnimation(AnimationEvent<P> event, String animationName,
        LoopType loopType) {
        var entity = event.getAnimatableEntity();
        var originVer = entity.getModelRenderTarget().info().originVer();
        var resolution = originVer < ModelOriginVersion.FILE_HAND_LOOP ? entity.resolveAnimation(animationName) : null;
        return ModelOriginVersion.usesFileHandLoop(originVer, resolution != null && resolution.fallback())
            ? playAnimation(event, animationName) : playAnimation(event, animationName, loopType);
    }

    @NotNull
    static <T extends AnimatableEntity<?>> PlayState playLoopAnimation(AnimationEvent<T> event, String animationName) {
        return playAnimation(event, animationName, LoopType.LOOP);
    }

    /**
     * Each CodedAnimationController runs AnimationPredicate once per keyframe; this is where you decide whether an animation can play
     */
    PlayState test(AnimationEvent<T> event);
}
