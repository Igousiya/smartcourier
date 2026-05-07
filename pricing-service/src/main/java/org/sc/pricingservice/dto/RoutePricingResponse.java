package org.sc.pricingservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Full route quote with itemised price breakdown: distance, weight, surge, tax, and grand total — all amounts in minor currency units (e.g. paise for INR).")
public record RoutePricingResponse(

        // ── Route inputs ─────────────────────────────────────────────────────
        @Schema(description = "Origin PIN", example = "560001")
        String sourcePincode,

        @Schema(description = "Destination PIN", example = "110009")
        String destinationPincode,

        @Schema(description = "Shipment weight used for the quote (kg)", example = "2.50")
        BigDecimal weightKg,

        // ── Distance ─────────────────────────────────────────────────────────
        @Schema(description = "Estimated route distance in kilometres", example = "1742.5")
        double distanceKm,

        @Schema(description = "Algorithm used to compute distance: HAVERSINE (synthetic geocode) or MOCK", example = "HAVERSINE")
        String distanceMode,

        // ── Rate cards used (for display) ─────────────────────────────────────
        @Schema(description = "Fixed base fee in minor units (e.g. paise) applied regardless of distance", example = "5000")
        long baseFeeMinor,

        @Schema(description = "Per-kilometre rate in minor units used for this quote", example = "1200")
        long perKmMinor,

        @Schema(description = "Per-kilogram rate in minor units used for this quote", example = "800")
        long perKgMinor,

        // ── Charge components (pre-surge) ─────────────────────────────────────
        @Schema(description = "Distance component in minor units: baseFee + (distanceKm × perKmMinor), rounded half-up", example = "2091400")
        long distanceChargeMinor,

        @Schema(description = "Weight component in minor units: weightKg × perKgMinor, rounded half-up", example = "2000")
        long weightChargeMinor,

        // ── Surge ────────────────────────────────────────────────────────────
        @Schema(description = "Whether a surge multiplier > 1 was applied to the distance + weight subtotal")
        boolean surgeApplied,

        @Schema(description = "Effective surge multiplier (1.0 when surge not applied)", example = "1.0")
        BigDecimal surgeMultiplierEffective,

        @Schema(description = "Additional charge due to surge in minor units (0 when surge not applied)", example = "0")
        long surgeChargeMinor,

        // ── Pre-tax subtotal ──────────────────────────────────────────────────
        @Schema(description = "Subtotal in minor units after surge, before tax: distanceCharge + weightCharge + surgeCharge", example = "2093400")
        long subtotalBeforeTaxMinor,

        // ── Tax ──────────────────────────────────────────────────────────────
        @Schema(description = "Tax rate applied as a percentage (e.g. 18.0 for 18 % GST)", example = "18.0")
        BigDecimal taxRatePercent,

        @Schema(description = "Tax amount in minor units (subtotalBeforeTax × taxRate / 100), rounded half-up", example = "376812")
        long taxMinor,

        // ── Grand total ───────────────────────────────────────────────────────
        @Schema(description = "Grand total in minor units: subtotalBeforeTax + tax", example = "2470212")
        long totalMinor,

        @Schema(example = "INR")
        String currency,

        // ── Meta ─────────────────────────────────────────────────────────────
        @Schema(description = "True when the response was served from Redis cache")
        boolean servedFromCache,

        @Schema(description = "True when the configured fallback distance was used after a geocoding failure")
        boolean distanceFallbackUsed

) {
    /** Return a copy with the {@code servedFromCache} flag toggled; other fields unchanged. */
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
                baseFeeMinor,
                perKmMinor,
                perKgMinor,
                distanceChargeMinor,
                weightChargeMinor,
                surgeApplied,
                surgeMultiplierEffective,
                surgeChargeMinor,
                subtotalBeforeTaxMinor,
                taxRatePercent,
                taxMinor,
                totalMinor,
                currency,
                cached,
                distanceFallbackUsed);
    }
}
