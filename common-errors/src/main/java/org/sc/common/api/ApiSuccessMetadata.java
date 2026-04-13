package org.sc.common.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Optional metadata for {@link SuccessEnvelopeResponseBodyAdvice}: stable {@code code} and human
 * {@code message} describing the action (outer envelope). Omit on controller methods to fall back to HTTP status.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ApiSuccessMetadata {

    /**
     * Machine-readable code (e.g. {@code AUTH_LOGIN_SUCCESS}).
     */
    String code();

    /**
     * Human-readable description of the action (outer envelope {@code message}).
     */
    String message() default "";
}
