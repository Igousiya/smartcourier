package org.sc.orderservice.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Validates phone numbers for {@link ValidPhone}.
 *
 * <p>Rules:
 * <ul>
 *   <li>Null / blank → valid (defer to {@code @NotBlank}).</li>
 *   <li>Total length: 7–32 characters.</li>
 *   <li>Allowed characters: {@code +}, digits (0–9), spaces, hyphens ({@code -}),
 *       and parentheses ({@code (}, {@code )}).</li>
 *   <li>{@code +} may only appear as the very first character.</li>
 *   <li>Must start and end with a digit (ignoring a leading {@code +}).</li>
 *   <li>Digit count (after stripping all non-digit characters): exactly 12.</li>
 * </ul>
 */
public class PhoneValidator implements ConstraintValidator<ValidPhone, String> {

    private static final int REQUIRED_DIGITS = 12;
    private static final int MAX_LENGTH = 32;

    /** Allows only +, digits, spaces, hyphens, parentheses. */
    private static final java.util.regex.Pattern ALLOWED_CHARS =
            java.util.regex.Pattern.compile("^\\+?[0-9][0-9 \\-()]*[0-9]$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }

        String trimmed = value.trim();

        if (trimmed.length() > MAX_LENGTH) {
            return false;
        }

        if (!ALLOWED_CHARS.matcher(trimmed).matches()) {
            return false;
        }

        long digitCount = trimmed.chars().filter(Character::isDigit).count();
        return digitCount == REQUIRED_DIGITS;
    }
}
