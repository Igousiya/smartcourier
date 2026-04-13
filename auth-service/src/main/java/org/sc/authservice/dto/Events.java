package org.sc.authservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public class Events {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserCreatedEvent {
        private String version;
        private UUID eventId;
        private String eventType;
        private Instant occurredAt;
        private UUID userId;
        private String email;
        private String fullName;
        private String phone;
        private Set<String> roles;
    }
}
