package com.elfmcys.ysm.api.internal.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.CLASS;

/**
 * Indicates that this method may be called in parallel on a background thread; the value is the parallelism granularity
 */
@Documented
@Retention(value = CLASS)
@Target(value = {METHOD})
public @interface ParallelInvoke {
    String value();
}
