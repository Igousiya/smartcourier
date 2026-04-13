package org.sc.common.error;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Per-service error codes for validation-style failures (configure via {@code sc.errors.*}).
 */
@ConfigurationProperties(prefix = "sc.errors")
public class ErrorHandlingProperties {

    /**
     * Code for {@code @Valid} request body failures ({@link org.springframework.web.bind.MethodArgumentNotValidException}).
     */
    private String validationErrorCode = "REQUEST_VALIDATION";

    /**
     * Code for parameter / constraint violations ({@link jakarta.validation.ConstraintViolationException}).
     */
    private String constraintViolationErrorCode = "CONSTRAINT_VIOLATION";

    public String getValidationErrorCode() {
        return validationErrorCode;
    }

    public void setValidationErrorCode(String validationErrorCode) {
        this.validationErrorCode = validationErrorCode;
    }

    public String getConstraintViolationErrorCode() {
        return constraintViolationErrorCode;
    }

    public void setConstraintViolationErrorCode(String constraintViolationErrorCode) {
        this.constraintViolationErrorCode = constraintViolationErrorCode;
    }
}
