package org.sc.notificationservice.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record StoredNotification(
        UUID id,
        UUID userId,
        UUID orderId,
        String channel,
        String subject,
        String body,
        String status,
        Integer templateId,
        String errorMessage,
        int retryCount,
        OffsetDateTime readAt,
        String sourceEvent,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
