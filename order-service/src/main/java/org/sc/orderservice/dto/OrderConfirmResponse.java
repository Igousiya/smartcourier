package org.sc.orderservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/**
 * Body for {@code PATCH /api/v1/orders/{id}/confirm}: order id plus async notification summary (delivery is Kafka-driven).
 */
@Schema(description = "Confirmed order id and notification pipeline acknowledgement.")
public record OrderConfirmResponse(
        @Schema(description = "Confirmed order id") UUID orderId,
        @Schema(description = "Email notification pipeline status for this confirmation (id set when persisted async)")
                NotificationAck notification) {

    @Schema(description = "Notification hand-off for the confirm flow")
    public record NotificationAck(
            @Schema(description = "Notification row id when available") UUID id,
            @Schema(description = "Primary channel", example = "EMAIL") String channel,
            @Schema(
                            description =
                                    "QUEUED: confirmation accepted; row created asynchronously via order.confirmed → notification-service")
                    String status) {}
}
