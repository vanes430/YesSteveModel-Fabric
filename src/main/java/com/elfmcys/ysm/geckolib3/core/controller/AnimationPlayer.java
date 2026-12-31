/*
 * Copyright (c) 2020. Author: Bernie G. (Gecko)
 */

package com.elfmcys.ysm.geckolib3.core.controller;

import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.client.animation.AnimationExecutionTrace.Event;
import com.elfmcys.ysm.geckolib3.core.AnimationState;
import com.elfmcys.ysm.geckolib3.core.builder.Animation;
import com.elfmcys.ysm.geckolib3.core.builder.LoopType;
import com.elfmcys.ysm.geckolib3.core.controller.transition.IBlendTransition;
import com.elfmcys.ysm.geckolib3.core.controller.transition.LinearBlendTransition;
import com.elfmcys.ysm.geckolib3.core.event.InstructionKeyFrameExecutor;
import com.elfmcys.ysm.geckolib3.core.event.SoundKeyframeExecutor;
import com.elfmcys.ysm.geckolib3.core.keyframe.*;
import com.elfmcys.ysm.geckolib3.core.keyframe.bone.BoneKeyFrame;
import com.elfmcys.ysm.geckolib3.core.keyframe.bone.TransitionKeyFrame;
import com.elfmcys.ysm.geckolib3.core.keyframe.point.*;
import com.elfmcys.ysm.geckolib3.core.manager.AnimationData;
import com.elfmcys.ysm.expression.host.AnimationExecutionState;
import com.elfmcys.ysm.expression.aot.EntityExpressionRuntime;
import com.elfmcys.ysm.geckolib3.core.snapshot.BoneSnapshot;
import com.elfmcys.ysm.geckolib3.core.snapshot.BoneTopLevelSnapshot;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.geckolib3.util.SegmentCursor;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.ints.Int2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.*;

/**
 * Owns one playback timeline, its keyframe cursors, and its mutable pose queues.
 *
 * <p>
 * Execution: confined to the owning entity's serial execution window. A shared resolution cache does not grant
 * permission to share this player's timeline or queues.
 *
 * <p>
 * Ownership: animation definitions are borrowed from the resource window. Queue getters expose live mutable state for
 * immediate pose consumption.
 *
 * <p>
 * Seam: implements [playback state](docs/architecture/animation/controllers-and-playback.md#playback-state) and depends on
 * [resolution and playback lifetimes](docs/architecture/animation/controllers-and-playback.md#resolution-cache-and-playback-lifetime).
 */
public class AnimationPlayer {
    /**
     * All bones in the model
     */
    private final Int2ReferenceOpenHashMap<BoneAnimationQueue> boneAnimQueues = new Int2ReferenceOpenHashMap<>();
    /**
     * Currently animated bones
     */
    private final ReferenceArrayList<BoneAnimationQueue> activeBoneAnimQueues = new ReferenceArrayList<>();
    /**
     * Molang context associated with animation playback
     */
    private final AnimationExecutionState animationContext = new AnimationExecutionState();
    /**
     * Entity object
     */
    private final AnimatableEntity<?> animatableEntity;
    private final ControllerAnimationCache animationCache;
    /**
     * Whether to disable beginning transition for scale keyframes
     */
    private boolean disableBeginningTransitionScale;
    /**
     * End transition animation length
     * <p>
     * Must not be less than 1
     */
    private final float endingTransitionLength = AnimationData.DEFAULT_ENDING_TRANSITION_LENGTH;

    private AnimationState state = AnimationState.IDLE;
    private float animTickOffset;
    private IBlendTransition beginningTransition;
    private float endingTransitionSrcTick;

    private Pair<@Nullable LoopType, String> lastSetAnim = null;
    private boolean stableRequest;
    private Animation lastResolvedAnimation;
    private Pair<LoopType, Animation> nextAnim = null;

    private Animation currentAnim;
    private LoopType currentLoopType;
    private InstructionKeyFrameExecutor instructionKeyFrameExecutor;
    private SoundKeyframeExecutor soundKeyFrameExecutor;
    private boolean currentAnimFinished = true;

    /**
     * Instantiate an animation player; each player can play only one animation at a time
     *
     * @param animatableEntity entity
     * @param transitionLengthTicks animation transition duration (ticks)
     */
    AnimationPlayer(AnimatableEntity<?> animatableEntity, float transitionLengthTicks,
        ControllerAnimationCache animationCache) {
        this(animatableEntity, transitionLengthTicks, false, animationCache);
    }

    /**
     * Instantiate an animation player; each player can play only one animation at a time
     *
     * @param animatableEntity entity
     * @param transitionLengthTicks animation transition duration (ticks)
     * @param disableBeginningTransitionScale whether to disable beginning transition for scale keyframes
     */
    AnimationPlayer(AnimatableEntity<?> animatableEntity, float transitionLengthTicks,
        boolean disableBeginningTransitionScale, ControllerAnimationCache animationCache) {
        this.animatableEntity = animatableEntity;
        this.animationCache = animationCache;
        this.beginningTransition = new LinearBlendTransition(transitionLengthTicks);
        this.disableBeginningTransitionScale = disableBeginningTransitionScale;
        this.animTickOffset = 0.0f;
    }

    /**
     * Switch model and reset all state
     */
    public void updateModel(List<BoneTopLevelSnapshot> boneList) {
        clear();
        for (BoneTopLevelSnapshot bone : boneList) {
            this.boneAnimQueues.put(bone.name, new BoneAnimationQueue(bone));
        }
    }

    public void setAnimation(@Nullable String animationName) {
        setAnimation(animationName, null);
    }

    /**
     * Selects a playback request without restarting an unchanged stable request.
     *
     * <p>
     * Ensures: an unstable request is resolved again. The same resolved animation preserves its timeline; a different
     * result resets the old playback before scheduling the new animation. A stable absence remains idle until source
     * invalidation or an explicit reload.
     *
     * @param animationName the requested name, or null to reset playback
     * @param loopTypeOverride the loop override, or null to use the animation's declared loop type
     */
    public void setAnimation(@Nullable String animationName, @Nullable LoopType loopTypeOverride) {
        if (animationName == null) {
            reset();
            return;
        }

        var sameRequest = lastSetAnim != null && lastSetAnim.getSecond().equals(animationName)
            && lastSetAnim.getFirst() == loopTypeOverride;
        if (sameRequest && stableRequest) {
            return;
        }

        var resolution = animationCache.resolve(animationName);
        var animation = resolution.animation();
        this.lastSetAnim = new Pair<>(loopTypeOverride, animationName);
        this.stableRequest = resolution.cacheable();
        if (sameRequest && animation != null && animation == lastResolvedAnimation)
            return;
        this.lastResolvedAnimation = animation;
        this.nextAnim = null;
        resetToIdle("replaced");
        if (animation == null) {
            return;
        }

        this.nextAnim = new Pair<>(loopTypeOverride != null ? loopTypeOverride : animation.loop, animation);
    }

    /**
     * Advances the timeline and fills pose queues inside the caller's open evaluation.
     *
     * <p>
     * Requires: the borrowed evaluation belongs to this player's current owner and installation. The caller consumes
     * the queues before another update, reset, or model replacement.
     *
     * <p>
     * Execution: installs the animation context only for this call and clears that context on every exit. Keyframe
     * cursors advance with the timeline so reopening the action window cannot replay muted frames.
     *
     * @param renderTicks the owner's animation time in ticks, including the interpolation fraction
     * @param evaluation the current owner evaluation, borrowed for this call
     * @param allowEmitting whether to emit sound keyframes and preserve the evaluation's instruction ACTION permission
     */
    public void process(final float renderTicks, EntityExpressionRuntime.Evaluation evaluation, boolean allowEmitting) {
        retryAnimation();
        evaluation.setAnimationContext(animationContext);
        try {
            var animTicks = getAnimTicks(renderTicks);

            // Return to idle after end transition finishes
            if (this.state == AnimationState.ENDING_TRANSITION && animTicks >= endingTransitionLength) {
                resetToIdle("transition-ended");
            }

            /*  Enter end transition after PLAY_ONCE finishes
             *  Delay stopping by one frame so the final instruction keyframe runs and the next Bedrock controller transition blends properly,
             *  so this check must come after the block above
             */
            if (this.state == AnimationState.RUNNING && currentLoopType == LoopType.PLAY_ONCE
                && animTicks >= currentAnim.animationLength) {
                resetEventKeyframes(evaluation, allowEmitting);
                setupEndingTransition(renderTicks, Event.COMPLETE, "play-once");
                animTicks = getAnimTicks(renderTicks);
            }

            if (this.state == AnimationState.IDLE) {
                // When no animation is playing, try switching to the next animation
                if (!loadNextAnim(evaluation)) {
                    return;
                }

                this.animTickOffset = renderTicks;
                animTicks = 0;

                if (this.beginningTransition.length() > 0) {
                    this.state = AnimationState.BEGINNING_TRANSITION;
                } else {
                    // If transition length is 0, start playing immediately
                    this.state = AnimationState.RUNNING;
                }
                tracePlayback(Event.PLAY, currentAnim.name, state.name());
            }

            resetBoneAnimationQueues();

            if (this.state == AnimationState.BEGINNING_TRANSITION) {
                if (animTicks < this.beginningTransition.length()) {
                    // Update beginning transition animation
                    animationContext.setAnimTime(0);
                    runBeginningTransition(evaluation, animTicks);
                    return;
                } else {
                    // Once elapsed time exceeds transition length, start playing
                    animTicks = animTicks - this.beginningTransition.length();
                    this.animTickOffset = renderTicks - animTicks;
                    this.state = AnimationState.RUNNING;
                }
            }

            // Playing
            if (this.state == AnimationState.RUNNING) {
                if (animTicks > this.currentAnim.animationLength) {
                    this.currentAnimFinished = true;

                    if (currentLoopType == LoopType.LOOP) {
                        // For looping animations, reset tick offset after each cycle to start the next loop
                        if (currentAnim.animationLength > 0) {
                            animTicks = animTicks % currentAnim.animationLength;
                        } else {
                            animTicks = 0;
                        }
                        resetEventKeyframes(evaluation, allowEmitting);
                        animTickOffset = renderTicks - animTicks;
                    } else if (currentLoopType == LoopType.HOLD_ON_LAST_FRAME) {
                        // For hold-on-last-frame animations, lock anim ticks at the final frame after completion
                        animTicks = currentAnim.animationLength;
                    } else {
                        // PLAY_ONCE was already handled above
                    }
                }

                animationContext.setAnimTime(animTicks / 20f);
                // Update event keyframes (instructions, sounds, particles, etc.)
                executeEventKeyframes(evaluation, animTicks, allowEmitting);
                // Update animation
                runAnimation(evaluation, animTicks);
                return;
            }

            if (this.state == AnimationState.ENDING_TRANSITION) {
                if (animTicks > endingTransitionLength) {
                    animTicks = endingTransitionLength;
                }

                animationContext.setAnimTime(endingTransitionSrcTick / 20f);
                // Update end transition animation
                runEndingTransition(evaluation, animTicks);
            }
        } finally {
            evaluation.endAnimationContext();
        }
    }

    public AnimationExecutionState getAnimationContext() {
        return this.animationContext;
    }

    private void resetEventKeyframes(EntityExpressionRuntime.Evaluation evaluation, boolean allowEmitting) {
        animationContext.setAnimTime(currentAnim.animationLength / 20f);
        if (this.instructionKeyFrameExecutor != null) {
            this.instructionKeyFrameExecutor.executeRemaining(evaluation, allowEmitting);
            this.instructionKeyFrameExecutor.reset();
        }
        if (this.soundKeyFrameExecutor != null) {
            this.soundKeyFrameExecutor.reset();
        }
    }

    private void executeEventKeyframes(EntityExpressionRuntime.Evaluation evaluation, float animTicks,
        boolean allowEmitting) {
        if (soundKeyFrameExecutor != null) {
            soundKeyFrameExecutor.executeTo(animatableEntity, animTicks, allowEmitting);
        }
        if (instructionKeyFrameExecutor != null) {
            instructionKeyFrameExecutor.executeTo(evaluation, animTicks, allowEmitting);
        }
    }

    /**
     * Save current pose as start point before beginning end transition; must be called before resetBoneAnimationQueues
     */
    private void setupEndingTransition(float renderTicks, Event outcome, String reason) {
        if (state == AnimationState.RUNNING || state == AnimationState.BEGINNING_TRANSITION) {
            var animTick = getAnimTicks(renderTicks);
            for (var queue : activeBoneAnimQueues) {
                if (queue.rotation != null && queue.rotation.lastLerpResult != null) {
                    queue.rotationOffset = new Vector3f(queue.rotation.lastLerpResult);
                }

                if (queue.position != null && queue.position.lastLerpResult != null) {
                    queue.positionOffset = new Vector3f(queue.position.lastLerpResult);
                }

                if (queue.scale != null && queue.scale.lastLerpResult != null) {
                    queue.scaleOffset = new Vector3f(queue.scale.lastLerpResult);
                }
            }

            this.animTickOffset = renderTicks;
            if (state == AnimationState.RUNNING) {
                if (animTick > currentAnim.animationLength) {
                    animTick = currentAnim.animationLength;
                }
                this.endingTransitionSrcTick = animTick;
            } else {
                this.endingTransitionSrcTick = 0;
            }
            this.currentAnimFinished = true;
            this.state = AnimationState.ENDING_TRANSITION;
            tracePlayback(outcome, currentAnim.name, reason);
        }
    }

    private void tracePlayback(Event event, String name, String detail) {
        if (ClientTrace.mayTraceAnimation(animatableEntity.traceSubject()))
            event.record(animatableEntity.animationTraceContext(), name, detail);
    }

    private void runBeginningTransition(EntityExpressionRuntime.Evaluation evaluation, float transitionTicks) {
        var blendWeight = currentAnim.blendWeight != null ? evaluation.evaluate(currentAnim.blendWeight) : 1;
        var percentProgress = this.beginningTransition.get(transitionTicks);

        for (BoneAnimationQueue boneAnimationQueue : activeBoneAnimQueues) {
            boneAnimationQueue.setBlendWeight(blendWeight);
            BoneSnapshot transitionOffset = boneAnimationQueue.transitionOffset();

            // Add initial pose of upcoming animation so the model transitions into it
            if (boneAnimationQueue.rotationKeyFrames != null) {
                boneAnimationQueue.rotation = getBeginningTransitionPointAtTick(boneAnimationQueue.rotationKeyFrames,
                    transitionTicks, percentProgress, transitionOffset.rotation);
            }

            if (boneAnimationQueue.positionKeyFrames != null) {
                boneAnimationQueue.position = getBeginningTransitionPointAtTick(boneAnimationQueue.positionKeyFrames,
                    transitionTicks, percentProgress, transitionOffset.position);
            }

            if (boneAnimationQueue.scaleKeyFrames != null) {
                boneAnimationQueue.scale = disableBeginningTransitionScale
                    ? getBeginningTransitionPointAtTick(boneAnimationQueue.scaleKeyFrames,
                        this.beginningTransition.length(), 1.0f, transitionOffset.scale)
                    : getBeginningTransitionPointAtTick(boneAnimationQueue.scaleKeyFrames, transitionTicks,
                        percentProgress, transitionOffset.scale);
            }
        }
    }

    private void runAnimation(EntityExpressionRuntime.Evaluation evaluation, float animTicks) {
        // Iterate each bone animation in the current animation and process values
        var blendWeight = currentAnim.blendWeight != null ? evaluation.evaluate(currentAnim.blendWeight) : 1;
        for (BoneAnimationQueue boneAnimationQueue : activeBoneAnimQueues) {
            boneAnimationQueue.setBlendWeight(blendWeight);

            if (boneAnimationQueue.rotationKeyFrames != null) {
                boneAnimationQueue.rotation = getKeyFramePointAtTick(boneAnimationQueue.rotationKeyFrames, animTicks);
            }

            if (boneAnimationQueue.positionKeyFrames != null) {
                boneAnimationQueue.position = getKeyFramePointAtTick(boneAnimationQueue.positionKeyFrames, animTicks);
            }

            if (boneAnimationQueue.scaleKeyFrames != null) {
                boneAnimationQueue.scale = getKeyFramePointAtTick(boneAnimationQueue.scaleKeyFrames, animTicks);
            }
        }
    }

    private void runEndingTransition(EntityExpressionRuntime.Evaluation evaluation, float transitionTicks) {
        var blendWeight = currentAnim.blendWeight != null ? evaluation.evaluate(currentAnim.blendWeight) : 1;

        for (BoneAnimationQueue boneAnimationQueue : activeBoneAnimQueues) {
            boneAnimationQueue.setBlendWeight(blendWeight);

            if (boneAnimationQueue.rotationOffset != null) {
                boneAnimationQueue.rotation = getEndingTransitionPointAtTick(transitionTicks,
                    boneAnimationQueue.rotationOffset, boneAnimationQueue.disableEndingTransition);
            }

            if (boneAnimationQueue.positionOffset != null) {
                boneAnimationQueue.position = getEndingTransitionPointAtTick(transitionTicks,
                    boneAnimationQueue.positionOffset, boneAnimationQueue.disableEndingTransition);
            }

            if (boneAnimationQueue.scaleOffset != null) {
                boneAnimationQueue.scale = getEndingTransitionPointAtTick(transitionTicks,
                    boneAnimationQueue.scaleOffset, boneAnimationQueue.disableEndingTransition);
            }
        }
    }

    public void resetBoneAnimationQueues() {
        if (this.state != AnimationState.IDLE) {
            for (BoneAnimationQueue queue : activeBoneAnimQueues) {
                queue.resetQueues();
            }
        }
    }

    /**
     * Return current keyframe progress point
     */
    private KeyFramePoint getKeyFramePointAtTick(SegmentCursor<BoneKeyFrame> frames, float tick) {
        var frame = frames.search(tick);
        return new KeyFramePoint(tick - frame.getStartTick(), frame);
    }

    /**
     * Return beginning transition point; progress must be passed separately due to custom transition curves rather than tick / length
     */
    private BeginningTransitionPoint getBeginningTransitionPointAtTick(SegmentCursor<BoneKeyFrame> frames, float tick,
        float transitionPercentProgress, Vector3f offsetPoint) {
        var dstFrame = frames.search(0);
        return new BeginningTransitionPoint(tick, transitionPercentProgress, this.beginningTransition.length(),
            offsetPoint, (TransitionKeyFrame)dstFrame);
    }

    /**
     * Return end transition point
     */
    private EndingTransitionPoint getEndingTransitionPointAtTick(float tick, Vector3f offsetPoint,
        boolean disableEndingTransition) {
        return new EndingTransitionPoint(tick, disableEndingTransition ? 0f : endingTransitionLength, offsetPoint);
    }

    /**
     * Try loading the next animation
     */
    private boolean loadNextAnim(EntityExpressionRuntime.Evaluation evaluation) {
        var next = this.nextAnim;
        if (next == null) {
            return false;
        }
        this.nextAnim = null;

        this.currentAnim = next.getSecond();
        this.currentLoopType = next.getFirst();
        this.currentAnimFinished = false;

        for (BoneAnimation animation : currentAnim.boneAnimations) {
            BoneAnimationQueue queue = boneAnimQueues.get(animation.bonePooledName);
            if (queue == null) {
                continue;
            }
            queue.setActive(animation, evaluation);
            activeBoneAnimQueues.add(queue);
        }
        instructionKeyFrameExecutor = new InstructionKeyFrameExecutor(currentAnim.customInstructionKeyframes);
        soundKeyFrameExecutor = new SoundKeyframeExecutor(currentAnim.soundKeyFrames, animationContext.soundManager());

        return true;
    }

    /**
     * Stop animation and enter IDLE state; note the next setAnimation cannot play the same animation.
     */
    private void resetToIdle(String reason) {
        if (this.state != AnimationState.IDLE) {
            var previousState = this.state;
            var previousAnimation = this.currentAnim;
            this.state = AnimationState.IDLE;
            if (soundKeyFrameExecutor != null) {
                soundKeyFrameExecutor.reset();
            }
            soundKeyFrameExecutor = null;
            instructionKeyFrameExecutor = null;

            for (var queue : this.activeBoneAnimQueues) {
                queue.setInactive();
            }
            this.activeBoneAnimQueues.clear();

            this.currentAnim = null;
            this.currentAnimFinished = true;
            if (previousState != AnimationState.ENDING_TRANSITION && previousAnimation != null)
                tracePlayback(Event.STOP, previousAnimation.name, reason);
        }
    }

    /**
     * Current animation; null only in IDLE state
     */
    @Nullable
    public Animation getCurrentAnim() {
        return this.currentAnim;
    }

    /**
     * Current animation player state
     */
    public AnimationState getState() {
        return this.state;
    }

    /**
     * Bone animation queues for all bones in the current model
     */
    public Int2ReferenceOpenHashMap<BoneAnimationQueue> getAllBoneAnimQueues() {
        return this.boneAnimQueues;
    }

    /**
     * Bone animation queues for animated bones in the current model
     */
    public ReferenceArrayList<BoneAnimationQueue> getActiveBoneAnimQueues() {
        return this.activeBoneAnimQueues;
    }

    /**
     * Check whether animation playback has completed at the current time.
     * <p>
     * True after a looping animation finishes its first cycle or a hold-on-last-frame animation stops.
     * <p>
     * Always false in Transition state, always true in Idle state.
     */
    public boolean currentAnimFinished() {
        return currentAnimFinished;
    }

    public void setBeginningTransition(IBlendTransition beginningTransition) {
        this.beginningTransition = beginningTransition;
    }

    public void setDisableBeginningTransitionScale(boolean value) {
        this.disableBeginningTransitionScale = value;
    }

    public float getBeginningTransitionLength() {
        return this.beginningTransition.length() * 20f;
    }

    public float getAnimTicks(float renderTicks) {
        return Math.max(renderTicks - this.animTickOffset, 0.0f);
    }

    /**
     * Stop all currently playing audio.
     */
    public void stopPlayingSounds() {
        if (this.soundKeyFrameExecutor != null) {
            this.soundKeyFrameExecutor.stopAll();
        }
    }

    /**
     * Reset to initial state
     */
    public void reset() {
        this.lastSetAnim = null;
        this.stableRequest = false;
        this.lastResolvedAnimation = null;
        this.nextAnim = null;
        resetToIdle("reset");
    }

    /**
     * Clear all state
     */
    public void clear() {
        // Committed playback belongs to its sound owner after this controller ends.
        soundKeyFrameExecutor = null;
        reset();
        this.currentAnim = null;
        this.instructionKeyFrameExecutor = null;
        this.activeBoneAnimQueues.clear();
        this.boneAnimQueues.clear();
    }

    /**
     * Allow the next setAnimation to pass the same animation to reload it
     */
    public void indicateReload() {
        this.lastSetAnim = null;
    }

    void invalidateAnimationSource() {
        // Verified playback survives resource rebinding; a previous absence does not.
        if (lastResolvedAnimation == null)
            stableRequest = false;
    }

    void retryAnimation() {
        if (lastSetAnim != null && !stableRequest)
            setAnimation(lastSetAnim.getSecond(), lastSetAnim.getFirst());
    }

    /**
     * Enter end transition from the current point, then stop playback
     */
    public void stop(float renderTicks) {
        setupEndingTransition(renderTicks, Event.STOP, "explicit");
    }
}
