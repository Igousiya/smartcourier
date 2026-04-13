package org.sc.notificationservice.support;

import lombok.extern.slf4j.Slf4j;
import org.sc.common.error.AuthContextProblems;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Slf4j
public class SecurityContextHelper {

    private static final String ADMIN = "ADMIN";
    private static final String SYSTEM = "SYSTEM";

    public UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            log.warn("currentUserId: unauthenticated");
            throw AuthContextProblems.notAuthenticated();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof String s) {
            try {
                return UUID.fromString(s);
            } catch (IllegalArgumentException ex) {
                log.warn("JWT subject is not a UUID");
                throw AuthContextProblems.unexpectedPrincipal("principalValue=" + s);
            }
        }
        log.error("Unexpected principal type {}", principal == null ? "null" : principal.getClass().getName());
        throw AuthContextProblems.unexpectedPrincipal(
                "principalType=" + (principal == null ? "null" : principal.getClass().getName()));
    }

    public boolean isAdmin() {
        return hasAuthority(ADMIN) || hasAuthority("ROLE_" + ADMIN);
    }

    public boolean isSystem() {
        return hasAuthority(SYSTEM) || hasAuthority("ROLE_" + SYSTEM);
    }

    private boolean hasAuthority(String name) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(name::equals);
    }
}
