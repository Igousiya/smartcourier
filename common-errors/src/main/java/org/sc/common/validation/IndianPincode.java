package org.sc.common.validation;

/**
 * Shared validation constants for Indian postal index numbers (PIN): six digits, first digit 1–9.
 */
public final class IndianPincode {

    public static final String REGEX = "^[1-9][0-9]{5}$";

    public static final String MESSAGE =
            "Must be a valid 6-digit Indian PIN code (first digit 1–9, no leading zero)";

    private IndianPincode() {
    }
}
