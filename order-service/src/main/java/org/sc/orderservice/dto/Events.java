package org.sc.orderservice.dto;

import lombok.Builder;
import lombok.Data;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class Events {

    @Data
    @Builder
    public static class OrderCreated {
        private String version;
        private UUID eventId;
        private String eventType;
        private OffsetDateTime occurredAt;
        private UUID orderId;
        private UUID customerId;
        private String senderName;
        private String senderPhone;
        private String pickupAddress;
        private String pickupPincode;
        private String receiverName;
        private String receiverPhone;
        private String dropoffAddress;
        private String dropoffPincode;
        private BigDecimal weightKg;
    }

    @Data
    @Builder
    public static class PricingCalculated {
        private UUID orderId;
        private BigDecimal price;
    }

    @Data
    @Builder
    public static class ShipmentUpdated {
        private UUID orderId;
        private String status;
    }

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
}
