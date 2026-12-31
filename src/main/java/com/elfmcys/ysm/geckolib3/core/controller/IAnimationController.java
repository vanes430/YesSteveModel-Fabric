package com.elfmcys.ysm.geckolib3.core.controller;

import com.elfmcys.ysm.geckolib3.core.event.predicate.AnimationEvent;
import com.elfmcys.ysm.expression.aot.EntityExpressionRuntime;
import com.elfmcys.ysm.expression.aot.EventProgram;
import com.elfmcys.ysm.geckolib3.core.snapshot.BoneTopLevelSnapshot;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import it.unimi.dsi.fastutil.objects.Object2ReferenceMap;

import java.util.List;
import java.util.function.Consumer;

/**
 * Advances one owner's controller state and exposes its current pose queues.
 *
 * <p>
 * Execution: all calls use the owning entity's exclusive execution or installation window. Controller evaluation is
 * synchronous and must not reenter the owner's public lifecycle.
 *
 * <p>
 * Ownership: events, evaluation contexts, resource definitions, and queues are borrowed. A controller must not share
 * mutable playback state with another owner.
 *
 * <p>
 * Seam: refines [playback state](docs/architecture/animation/controllers-and-playback.md#playback-state) and [resolution and
 * playback lifetimes](docs/architecture/animation/controllers-and-playback.md#resolution-cache-and-playback-lifetime).
 */
public interface IAnimationController<T extends AnimatableEntity<?>> {
    /**
     * Get animation controller name
     */
    String getName();

    /**
     * Get current controller state
     */
    String getStateName();

    /**
     * Update model
     */
    void updateModel(List<BoneTopLevelSnapshot> modelRendererList,
        Object2ReferenceMap<String, List<EventProgram>> eventHandlers, java.util.function.Function<String,
            com.elfmcys.ysm.geckolib3.core.builder.controller.AnimationControllerData> definitions);

    /**
     * Prepares resource references for a later activation callback in the owner's installation window.
     *
     * <p>
     * Ownership: the callback retains borrowed program and definition references from the candidate resource. The
     * caller must keep that resource alive through callback use.
     *
     * @return the synchronous binding callback; the default implementation changes no controller state
     */
    default Runnable prepareResourceBinding(Object2ReferenceMap<String, List<EventProgram>> eventHandlers,
        java.util.function.Function<String,
            com.elfmcys.ysm.geckolib3.core.builder.controller.AnimationControllerData> definitions) {
        return () -> {
        };
    }

    default void invalidateAnimationSource() {}

    /**
     * Advances this controller inside the caller's open animation evaluation.
     *
     * <p>
     * Requires: the event and evaluation describe this controller's exact owner and installation.
     *
     * <p>
     * Execution: allowEmitting gates sound keyframes and can only narrow ACTION permission for instruction frames.
     *
     * <p>
     * Failure: typed fallback can continue evaluation; earlier domain actions remain effective.
     */
    void process(AnimationEvent<T> event, EntityExpressionRuntime.Evaluation evaluation, boolean allowEmitting);

    /**
     * Visits the current mutable pose queues synchronously in the owner's execution window.
     *
     * <p>
     * Ownership: the visitor must not retain queues beyond the current pose consumption or mutate the controller during
     * traversal. Empty traversal means that this controller contributes no current queues.
     */
    void visitBoneAnimationQueues(Consumer<IBoneAnimationQueue> visitor);

    /**
     * This parameter exists to handle a legacy YSM issue
     * <p>
     * A past YSM version added parallel animation blending, but only blended rotation values
     *
     * @return true only for parallel animations if CodedAnimationController
     *         <p>
     *         always false if using a Bedrock animation controller
     */
    @Deprecated
    default boolean blendRotation() {
        return false;
    }

    void clear();
}
