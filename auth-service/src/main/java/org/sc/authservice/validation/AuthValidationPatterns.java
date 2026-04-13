package org.sc.authservice.validation;

/**
 * Shared Bean Validation regexes and messages for auth payloads.
 */
public final class AuthValidationPatterns {

    private AuthValidationPatterns() {}

    /**
     * At least one lowercase, one uppercase, one digit, and one non-alphanumeric; length 8–128.
     */
    public static final String PASSWORD =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,128}$";

    public static final String PASSWORD_MESSAGE =
            "Password must be 8–128 characters and include at least one uppercase letter, "
                    + "one lowercase letter, one digit, and one special character (not a letter or digit).";

    /**
     * Single email address: local part + @ + domain labels + TLD (no leading/trailing space — trim in service).
     */
    public static final String EMAIL =
            "^(?=.{1,254}$)[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@"
                    + "[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?"
                    + "(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+$";

    public static final String EMAIL_MESSAGE =
            "Enter a valid email address (e.g. name@example.com).";

    /** For optional email fields: null skips validation; empty string allowed. */
    public static final String EMAIL_OPTIONAL = "^$|" + EMAIL;

    /**
     * E.164-style: {@code +}, exactly 2-digit country calling code, then exactly 10-digit national number (no spaces).
     */
    public static final String PHONE_INTERNATIONAL = "^\\+[0-9]{2}[0-9]{10}$";

    public static final String PHONE_INTERNATIONAL_MESSAGE =
            "Phone must start with +, then a 2-digit country code, then exactly 10 digits (e.g. +919876543210).";

    /** For optional phone: null skips validation; empty string allowed (e.g. clear profile phone). */
    public static final String PHONE_OPTIONAL = "^$|" + PHONE_INTERNATIONAL;
}
