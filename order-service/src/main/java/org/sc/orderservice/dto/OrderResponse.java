package org.sc.orderservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderResponse {
    private UUID id;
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
    private String status;
    private BigDecimal price;
    private String currency;
    private OffsetDateTime createdAt;
}
