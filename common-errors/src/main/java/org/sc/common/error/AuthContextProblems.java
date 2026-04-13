package org.sc.common.error;

import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Failures when resolving the caller from Spring Security (JWT subject as UUID).
 * Shared across services that use the same auth model.
 */
public final class AuthContextProblems {

    private AuthContextProblems() {
    }

    public static ServiceException notAuthenticated() {
        return new ServiceException(
                "Authentication is required but no valid security context was found.",
                HttpStatus.UNAUTHORIZED,
                "UNAUTHENTICATED",
                List.of("hint=Send a valid Bearer JWT"));
    }

    public static ServiceException unexpectedPrincipal(String description) {
        return new ServiceException(
                "The security principal could not be interpreted as a user id (expected UUID string from JWT subject).",
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INVALID_SECURITY_CONTEXT",
                List.of(description));
    }
}
