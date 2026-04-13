package org.sc.shipmentservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.sc.common.error.AuthContextProblems;
import org.sc.shipmentservice.error.ShipmentProblems;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class SecurityContextHelper {

    private static final String ADMIN = "ADMIN";
    private static final String COURIER = "COURIER";

    private final DSLContext dsl;

    public UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            log.warn("currentUserId called with missing or unauthenticated security context");
            throw AuthContextProblems.notAuthenticated();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof String s) {
            try {
                return UUID.fromString(s);
            } catch (IllegalArgumentException ex) {
                log.warn("JWT subject is not a UUID string: {}", s);
                throw AuthContextProblems.unexpectedPrincipal("principalValue=" + s);
            }
        }
        log.error(
                "Security principal is not a string (expected JWT sub as UUID); type={}",
                principal == null ? "null" : principal.getClass().getName());
        throw AuthContextProblems.unexpectedPrincipal(
                "principalType=" + (principal == null ? "null" : principal.getClass().getName()));
    }

    public boolean isAdmin() {
        return hasAuthority(ADMIN) || hasAuthority("ROLE_" + ADMIN);
    }

    public boolean hasCourierRole() {
        return hasAuthority(COURIER) || hasAuthority("ROLE_" + COURIER);
    }

    private boolean hasAuthority(String name) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(name::equals);
    }

    /**
     * Courier row id for the logged-in user, if they are registered as a courier.
     */
    public Optional<UUID> tryCourierEntityId() {
        UUID userId = currentUserId();
        Record courier = dsl.fetchOne("select id from courier where user_id = ?", userId);
        return courier == null ? Optional.empty() : Optional.of(courier.get("id", UUID.class));
    }

    public UUID requireCourierEntityId() {
        UUID userId = currentUserId();
        Record courier = dsl.fetchOne("select id from courier where user_id = ?", userId);
        if (courier == null) {
            log.warn("requireCourierEntityId: no courier row for userId={}", userId);
            throw ShipmentProblems.notRegisteredCourier(userId);
        }
        return courier.get("id", UUID.class);
    }
}
