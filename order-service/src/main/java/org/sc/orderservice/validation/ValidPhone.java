package org.sc.orderservice.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * Validates that a phone number field contains 10–15 digits (after stripping
 * formatting characters) and uses only allowed symbols: {@code +}, digits,
 * spaces, hyphens, and parentheses.
 *
 * <p>Null and blank values are considered valid — combine with {@code @NotBlank}
 * to enforce presence.
 */
@Documented
@Constraint(validatedBy = PhoneValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPhone {

    String message() default "Must be a valid phone number: exactly 12 digits, optionally formatted with +, spaces, hyphens, or parentheses (e.g. +91 98765 43210)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
