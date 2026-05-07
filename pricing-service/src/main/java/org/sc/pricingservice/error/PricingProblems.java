package org.sc.pricingservice.error;

import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Canonical {@link ServiceException} builders for pricing / tariffs.
 */
public final class PricingProblems {

    private PricingProblems() {
    }

    public static ServiceException pricingNotFound(UUID orderId) {
        return new ServiceException(
                "No calculated price exists for this order yet. The order may still be new or pricing may not have run.",
                HttpStatus.NOT_FOUND,
                "PRICING_NOT_FOUND",
                List.of("orderId=" + orderId));
    }

    public static ServiceException pricingNotVisibleToCustomer(UUID orderId) {
        return new ServiceException(
                "Pricing was not found for this order, or it does not belong to your account.",
                HttpStatus.NOT_FOUND,
                "PRICING_NOT_FOUND",
                List.of("orderId=" + orderId, "reason=NOT_OWNER_OR_MISSING_CUSTOMER_ID"));
    }

    public static ServiceException tariffNotFound(int tariffId) {
        return new ServiceException(
                "No tariff exists with the given id.",
                HttpStatus.NOT_FOUND,
                "TARIFF_NOT_FOUND",
                List.of("tariffId=" + tariffId));
    }

    public static ServiceException earningsNotFound(UUID shipmentId) {
        return new ServiceException(
                "No earnings record exists for this shipment yet. Earnings are calculated when a courier is assigned.",
                HttpStatus.NOT_FOUND,
                "EARNINGS_NOT_FOUND",
                List.of("shipmentId=" + shipmentId));
    }

    public static ServiceException earningsNotVisible(UUID shipmentId) {
        return new ServiceException(
                "Earnings for this shipment do not belong to your account.",
                HttpStatus.FORBIDDEN,
                "EARNINGS_FORBIDDEN",
                List.of("shipmentId=" + shipmentId));
    }
}
