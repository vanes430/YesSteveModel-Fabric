package com.elfmcys.ysm.api.internal.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.*;
import static java.lang.annotation.RetentionPolicy.CLASS;

/**
 * Indicates that this method is called on the MC render thread
 */
@Retention(value = CLASS)
@Target(value = {METHOD, TYPE})
public @interface RenderThreadInvoke {}
