package org.sc.common.error;

import io.micrometer.tracing.Tracer;

import java.time.Instant;
import java.util.List;

/**
 * Factory for standard {@link ApiErrorResponse} instances (e.g. JWT / security 401s)
 * where a {@link org.springframework.web.bind.annotation.RestControllerAdvice} is not used.
 */
public final class ApiErrors {

    private ApiErrors() {
    }

    public static ApiErrorResponse invalidAccessToken(Tracer tracer) {
        return of(401, "INVALID_ACCESS_TOKEN", "Invalid or expired JWT token", List.of(), tracer);
    }

    public static ApiErrorResponse expiredAccessToken(Tracer tracer) {
        return of(401, "EXPIRED_ACCESS_TOKEN", "JWT access token has expired; call POST /api/v1/auth/refresh or login again",
                List.of(), tracer);
    }

    public static ApiErrorResponse missingAuthentication(Tracer tracer) {
        return of(401, "MISSING_AUTHENTICATION",
                "Protected route: send JWT via Authorization: Bearer <token> (or raw JWT), optional "
                        + "X-Access-Token / ?access_token= / access_token cookie; obtain token from POST /api/v1/auth/login.",
                List.of(), tracer);
    }

    /**
     * Unauthenticated access to a protected resource (Spring Security entry point).
     */
    public static ApiErrorResponse authenticationRequired(Tracer tracer) {
        return of(401, "UNAUTHORIZED", "Authentication required or credentials invalid", List.of(), tracer);
    }

    /**
     * Authenticated but not allowed (e.g. missing role) — used by Spring Security access-denied handling.
     */
    public static ApiErrorResponse accessDenied(Tracer tracer) {
        return of(403, "ACCESS_DENIED", "You do not have permission to perform this action", List.of(), tracer);
    }

    /**
     * HTTP 429 — used by servlet filters (e.g. per-IP rate limiting) where {@code @ControllerAdvice} does not run.
     */
    public static ApiErrorResponse rateLimitExceeded(Tracer tracer) {
        return of(429, "RATE_LIMIT_EXCEEDED",
                "Too many requests from this client. Please retry after one minute.", List.of(), tracer);
    }

    public static ApiErrorResponse of(int status, String code, String message, List<String> details, Tracer tracer) {
        List<String> d = details == null ? List.of() : List.copyOf(details);
        return ApiErrorResponse.builder()
                .timestamp(Instant.now().toString())
                .status(status)
                .code(code)
                .message(message)
                .traceId(traceId(tracer))
                .details(d)
                .build();
    }

    private static String traceId(Tracer tracer) {
        if (tracer != null && tracer.currentSpan() != null && tracer.currentSpan().context() != null) {
            return tracer.currentSpan().context().traceId();
        }
        return "N/A";
    }
}
