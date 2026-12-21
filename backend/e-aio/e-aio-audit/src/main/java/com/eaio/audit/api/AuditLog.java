package com.eaio.audit.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {
    String module();
    AuditAction action();
    String objectType() default "";
    String objectId() default "";
    boolean captureBefore() default false;
    boolean captureAfter() default false;
    AuditMode mode() default AuditMode.ASYNC;
    String summary() default "";
}
