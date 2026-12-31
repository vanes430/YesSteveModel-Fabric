/*
 * Copyright (c) 2020. Author: Bernie G. (Gecko)
 */

package com.elfmcys.ysm.geckolib3.core;

public enum AnimationState {
    /**
     * Idle
     */
    IDLE,
    /**
     * Transition before start
     */
    BEGINNING_TRANSITION,
    /**
     * Playing
     */
    RUNNING,
    /**
     * Transition after PLAY_ONCE animation ends
     */
    ENDING_TRANSITION
}
