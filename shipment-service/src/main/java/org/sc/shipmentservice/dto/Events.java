package org.sc.shipmentservice.dto;

import lombok.Builder;
import lombok.Data;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class Events {

    @Data
    @Builder
    public static class OrderConfirmed {
        private String version;
        private UUID eventId;
        private String eventType;
        private OffsetDateTime occurredAt;
        private UUID orderId;
        private UUID customerId;
    }

    @Data
    @Builder
    public static class CourierCreated {
        private UUID eventId;
        private UUID userId;
        private String name;
        private String phone;
    }

    @Data
    @Builder
    public static class ShipmentUpdated {
        private UUID eventId;
        private UUID shipmentId;
        private UUID orderId;
        /** Order owner (from order.confirmed); used for customer-visible shipment notifications. */
        private UUID customerId;
        private UUID courierId;
        /** Courier's auth user id (for notifications); null if unassigned. */
        private UUID courierUserId;
        private String status;
        private OffsetDateTime occurredAt;
    }
}
