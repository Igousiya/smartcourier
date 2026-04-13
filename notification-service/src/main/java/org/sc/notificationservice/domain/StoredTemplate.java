package org.sc.notificationservice.domain;

import java.time.OffsetDateTime;

public record StoredTemplate(
        int id,
        String code,
        String name,
        String channel,
        String subjectTemplate,
        String bodyTemplate,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
