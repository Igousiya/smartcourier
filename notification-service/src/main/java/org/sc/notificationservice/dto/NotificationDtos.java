package org.sc.notificationservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    @Data
    @Schema(description = "Send EMAIL or SMS to a user. Optional templateId for rendering.")
    public static class SendNotificationRequest {
        @NotNull
        @Schema(description = "Recipient user id")
        private UUID userId;
        @NotBlank
        @Pattern(regexp = "EMAIL|SMS", flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "channel must be EMAIL or SMS")
        @Schema(description = "EMAIL or SMS", example = "EMAIL")
        private String channel;
        @Size(max = 512)
        @Schema(maxLength = 512)
        private String subject;
        @NotBlank
        @Size(max = 8000)
        @Schema(maxLength = 8000, description = "Plain body or rendered content")
        private String body;
        @Schema(description = "Optional template id for server-side rendering")
        private Integer templateId;
        @Schema(description = "Optional order id this notification relates to (stored for lookups)")
        private UUID orderId;
    }

    @Data
    @Schema(description = "New notification template")
    public static class CreateTemplateRequest {
        @NotBlank
        @Size(max = 64)
        @Schema(maxLength = 64, example = "ORDER_CONFIRMED")
        private String code;
        @NotBlank
        @Size(max = 255)
        @Schema(maxLength = 255)
        private String name;
        @NotBlank
        @Pattern(regexp = "EMAIL|SMS", flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "channel must be EMAIL or SMS")
        @Schema(example = "EMAIL")
        private String channel;
        @Size(max = 512)
        @Schema(maxLength = 512)
        private String subjectTemplate;
        @NotBlank
        @Size(max = 8000)
        @Schema(maxLength = 8000)
        private String bodyTemplate;
    }

    @Data
    @Schema(description = "Partial update; all fields optional — only provided fields are applied.")
    public static class UpdateTemplateRequest {
        @Size(max = 255)
        @Schema(maxLength = 255)
        private String name;
        @Pattern(regexp = "EMAIL|SMS", flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "channel must be EMAIL or SMS")
        @Schema(example = "SMS")
        private String channel;
        @Size(max = 512)
        @Schema(maxLength = 512)
        private String subjectTemplate;
        @Size(max = 8000)
        @Schema(maxLength = 8000)
        private String bodyTemplate;
    }

    @Data
    @Builder
    public static class NotificationResponse {
        private UUID id;
        private UUID userId;
        private UUID orderId;
        private String channel;
        private String subject;
        private String body;
        private String status;
        private Integer templateId;
        private String errorMessage;
        private int retryCount;
        private OffsetDateTime readAt;
        private String sourceEvent;
        private OffsetDateTime createdAt;
        private OffsetDateTime updatedAt;
    }

    @Data
    @Builder
    @Schema(description = "Latest notification for an order for the current user, or a fallback message.")
    public static class OrderNotificationResponse {
        private UUID orderId;
        private NotificationResponse notification;
        @Schema(description = "Set when no stored notification is linked to this order for your account.")
        private String message;
    }

    @Data
    @Builder
    public static class TemplateResponse {
        private int id;
        private String code;
        private String name;
        private String channel;
        private String subjectTemplate;
        private String bodyTemplate;
        private OffsetDateTime createdAt;
        private OffsetDateTime updatedAt;
    }

    @Data
    @Builder
    public static class PageResponse<T> {
        private List<T> content;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }
}
