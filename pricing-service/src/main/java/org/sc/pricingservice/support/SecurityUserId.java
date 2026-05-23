package org.sc.pricingservice.support;

import lombok.extern.slf4j.Slf4j;
import org.sc.common.error.AuthContextProblems;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/**
 * Resolves the authenticated user's id from the JWT {@code sub} claim (UUID string), as used by pricing RBAC.
 */
@Slf4j
public final class SecurityUserId {

    private SecurityUserId() {
    }

    public static UUID requireCurrentUserUuid() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            log.warn("requireCurrentUserUuid: missing or unauthenticated context");
            throw AuthContextProblems.notAuthenticated();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof String s) {
            return parseSubjectUuid(s);
        }
        if (principal instanceof Jwt jwt) {
            return parseSubjectUuid(jwt.getSubject());
        }
        log.error(
                "Security principal is neither String nor Jwt (expected JWT sub as UUID); type={}",
                principal == null ? "null" : principal.getClass().getName());
        throw AuthContextProblems.unexpectedPrincipal(
                "principalType=" + (principal == null ? "null" : principal.getClass().getName()));
    }

    private static UUID parseSubjectUuid(String subject) {
        if (subject == null || subject.isBlank()) {
            log.warn("JWT subject is missing/blank");
            throw AuthContextProblems.unexpectedPrincipal("principalValue=<blank>");
        }
        try {
            return UUID.fromString(subject.trim());
        } catch (IllegalArgumentException ex) {
            log.warn("JWT subject is not a valid UUID string");
            throw AuthContextProblems.unexpectedPrincipal("principalValue=" + subject);
        }
    }
}
