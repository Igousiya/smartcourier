package org.sc.pricingservice.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class OrderPricingResponse {

    private final UUID orderId;
    private final UUID customerId;
    private final BigDecimal price;
    private final String currency;
    private final OffsetDateTime calculatedAt;

    public OrderPricingResponse(
            UUID orderId,
            UUID customerId,
            BigDecimal price,
            String currency,
            OffsetDateTime calculatedAt) {
        this.orderId = orderId;
        this.customerId = customerId;
        this.price = price;
        this.currency = currency;
        this.calculatedAt = calculatedAt;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    public OffsetDateTime getCalculatedAt() {
        return calculatedAt;
    }
}
