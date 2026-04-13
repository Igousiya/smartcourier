package org.sc.pricingservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Public route quote: distance, weight-based charges, and total in minor currency units.")
public record RoutePricingResponse(
        @Schema(description = "Origin PIN", example = "560001")
        String sourcePincode,
        @Schema(description = "Destination PIN", example = "110009")
        String destinationPincode,
        @Schema(description = "Shipment weight used for the quote (kg)", example = "12.50")
        BigDecimal weightKg,
        @Schema(description = "Estimated route distance in kilometres")
        double distanceKm,
        @Schema(description = "HAVERSINE (synthetic geocode) or MOCK", example = "HAVERSINE")
        String distanceMode,
        @Schema(description = "Base fare plus per-km component in minor units (before surge)", example = "2105000")
        long distanceChargeMinor,
        @Schema(description = "Per-kg component in minor units (before surge)", example = "10000")
        long weightChargeMinor,
        @Schema(description = "Total price in minor units after optional surge (e.g. paise)", example = "2115000")
        long totalMinor,
        @Schema(example = "INR")
        String currency,
        @Schema(description = "Whether surge multiplier was applied to the combined distance + weight subtotal")
        boolean surgeApplied,
        @Schema(description = "Effective surge multiplier when advanced pricing is on")
        BigDecimal surgeMultiplierEffective,
        @Schema(description = "True when value was served from Redis cache")
        boolean servedFromCache,
        @Schema(description = "True when configured fallback distance was used after calculation failure")
        boolean distanceFallbackUsed
) {
    public RoutePricingResponse withServedFromCache(boolean cached) {
        if (this.servedFromCache == cached) {
            return this;
        }
        return new RoutePricingResponse(
                sourcePincode,
                destinationPincode,
                weightKg,
                distanceKm,
                distanceMode,
                distanceChargeMinor,
                weightChargeMinor,
                totalMinor,
                currency,
                surgeApplied,
                surgeMultiplierEffective,
                cached,
                distanceFallbackUsed);
    }
}
