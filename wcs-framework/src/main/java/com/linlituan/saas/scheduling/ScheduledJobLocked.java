package com.linlituan.saas.scheduling;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Prevents the same scheduled batch from running concurrently across application instances. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ScheduledJobLocked {
    String key();
    long leaseSeconds() default 300;
}
