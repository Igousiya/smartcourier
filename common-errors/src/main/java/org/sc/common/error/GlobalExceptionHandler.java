package org.sc.common.error;

import io.micrometer.tracing.Tracer;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.InsufficientAuthenticationException;

import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    private final ObjectProvider<Tracer> tracerProvider;
    private final ErrorHandlingProperties errorCodes;

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<ApiErrorResponse> handleServiceException(ServiceException ex) {
        logAtAppropriateLevel(ex.getStatus(), ex);
        return ResponseEntity.status(ex.getStatus())
                .body(build(ex.getStatus().value(), ex.getCode(), ex.getMessage(), ex.getDetails()));
    }

    /**
     * Unique / FK violations from JDBC (e.g. PostgreSQL 23505) become a clear 409 instead of 500.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        Throwable root = ex.getMostSpecificCause();
        String rootMsg = root != null ? root.getMessage() : ex.getMessage();
        log.warn("Data integrity violation: {}", rootMsg);

        String code = "DUPLICATE_KEY";
        String message = "This operation conflicts with existing data (duplicate or invalid reference).";
        List<String> details = new ArrayList<>();

        if (root instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
            details.add("sqlState=23505");
            String lower = rootMsg != null ? rootMsg.toLowerCase(Locale.ROOT) : "";
            boolean phone = lower.contains("phone");
            boolean email = lower.contains("email");
            if (phone && email) {
                code = "EMAIL_AND_PHONE_EXIST";
                message = "This email and phone combination conflicts with existing unique constraints.";
            } else if (phone) {
                code = "PHONE_EXISTS";
                message = "This phone number is already registered.";
            } else if (email) {
                code = "USER_EXISTS";
                message = "This email is already registered.";
            }
        }

        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(build(HttpStatus.CONFLICT.value(), code, message, details));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleResponseStatusException(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String message = ex.getReason() != null ? ex.getReason() : status.getReasonPhrase();
        logAtAppropriateLevel(status, ex);
        return ResponseEntity.status(ex.getStatusCode())
                .body(build(status.value(), defaultCodeForHttpStatus(status.value()), message, List.of()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        List<String> details = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.toList());
        log.warn("Validation failed: {}", details);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(build(HttpStatus.BAD_REQUEST.value(), errorCodes.getValidationErrorCode(),
                        "Request validation failed", details));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        List<String> details = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.toList());
        log.warn("Constraint violation: {}", details);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(build(HttpStatus.BAD_REQUEST.value(), errorCodes.getConstraintViolationErrorCode(),
                        "Request parameter validation failed", details));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleNotReadable(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(build(HttpStatus.BAD_REQUEST.value(), "MALFORMED_JSON",
                        "Request body is missing or not valid JSON", List.of()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(MissingServletRequestParameterException ex) {
        String detail = "Required parameter '" + ex.getParameterName() + "' is missing";
        log.warn(detail);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(build(HttpStatus.BAD_REQUEST.value(), "MISSING_PARAMETER", detail, List.of(detail)));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String detail = "Parameter '" + ex.getName() + "' has an invalid value";
        if (ex.getValue() != null) {
            detail += ": " + ex.getValue();
        }
        log.warn(detail);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(build(HttpStatus.BAD_REQUEST.value(), "TYPE_MISMATCH", detail, List.of(detail)));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        log.warn("Method not allowed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(build(HttpStatus.METHOD_NOT_ALLOWED.value(), "METHOD_NOT_ALLOWED",
                        ex.getMessage(), List.of()));
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoHandler(NoHandlerFoundException ex) {
        log.warn("No handler: {}", ex.getRequestURL());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(build(HttpStatus.NOT_FOUND.value(), "NOT_FOUND",
                        "No handler for " + ex.getHttpMethod() + " " + ex.getRequestURL(), List.of()));
    }

    /**
     * Browsers request {@code /favicon.ico} on every origin; API apps usually have no static resource there.
     * Without this handler, Spring MVC 6 throws here and the generic {@link Exception} handler logs a false "INTERNAL_SERVER_ERROR".
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<?> handleNoResourceFound(NoResourceFoundException ex) {
        String path = ex.getResourcePath();
        if (path != null && path.endsWith("favicon.ico")) {
            return ResponseEntity.noContent().build();
        }
        log.debug("No static resource: {}", path);
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(build(HttpStatus.NOT_FOUND.value(), "NOT_FOUND",
                        "No static resource for " + path, List.of()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(build(HttpStatus.BAD_REQUEST.value(), "BAD_REQUEST",
                        ex.getMessage() != null ? ex.getMessage() : "Invalid argument", List.of()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        log.warn("Access denied: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(build(HttpStatus.FORBIDDEN.value(), "ACCESS_DENIED",
                        "You do not have permission to perform this action", List.of()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication(AuthenticationException ex) {
        log.warn("Authentication failed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(build(HttpStatus.UNAUTHORIZED.value(), "UNAUTHORIZED",
                        "Authentication required or credentials invalid", List.of()));
    }

    @ExceptionHandler(InsufficientAuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleInsufficientAuthentication(InsufficientAuthenticationException ex) {
        log.warn("Insufficient authentication: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiErrors.missingAuthentication(tracerProvider.getIfAvailable()));
    }

    @ExceptionHandler(AuthenticationCredentialsNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleCredentialsNotFound(AuthenticationCredentialsNotFoundException ex) {
        log.warn("Credentials not found: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiErrors.missingAuthentication(tracerProvider.getIfAvailable()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnhandled(Exception ex) {
        log.error("Unhandled error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(build(HttpStatus.INTERNAL_SERVER_ERROR.value(), "INTERNAL_SERVER_ERROR",
                        "An unexpected error occurred. Please try again later.", List.of()));
    }

    private ApiErrorResponse build(int status, String code, String message, List<String> details) {
        List<String> safeDetails = details == null ? List.of() : new ArrayList<>(details);
        return ApiErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(status)
                .code(code)
                .message(message)
                .traceId(traceId())
                .details(safeDetails)
                .build();
    }

    private String traceId() {
        Tracer tracer = tracerProvider.getIfAvailable();
        if (tracer != null && tracer.currentSpan() != null && tracer.currentSpan().context() != null) {
            return tracer.currentSpan().context().traceId();
        }
        return "N/A";
    }

    private static String defaultCodeForHttpStatus(int status) {
        HttpStatus resolved = HttpStatus.resolve(status);
        return resolved != null ? resolved.name() : "HTTP_" + status;
    }

    private static void logAtAppropriateLevel(HttpStatus status, Throwable ex) {
        if (status.is4xxClientError()) {
            log.warn("{}: {}", ex.getClass().getSimpleName(), ex.getMessage());
        } else {
            log.error("{}: {}", ex.getClass().getSimpleName(), ex.getMessage());
        }
    }
}
