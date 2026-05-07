package org.sc.pricingservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;

@Data
@Validated
@ConfigurationProperties(prefix = "sc.pricing.route")
public class PricingRouteProperties {

    /**
     * HAVERSINE: synthetic coordinates from PIN + great-circle distance. MOCK: |src−dst|/divisor km.
     */
    private DistanceMode distanceMode = DistanceMode.HAVERSINE;

    private int mockDistanceDivisor = 800;

    private long baseFareMinor = 5_000L;

    private long perKmMinor = 1_200L;

    /** Weight surcharge in minor units per kilogram (e.g. paise per kg). */
    private long perKgMinor = 800L;

    private BigDecimal surgeMultiplier = BigDecimal.ONE;

    private boolean advancedPricingEnabled = true;

    private double fallbackDistanceKm = 25.0;

    private Duration cacheTtl = Duration.ofMinutes(10);

    private String currency = "INR";

    /**
     * Tax rate applied to the shipment subtotal (after surge), e.g. 18.0 for 18% GST.
     * Set to 0 to disable tax.
     */
    private BigDecimal taxRatePercent = new BigDecimal("18.0");

    /**
     * Fraction of the order subtotal (before tax) that is paid to the courier as gross earnings.
     * E.g. 65.0 means the courier earns 65 % and the platform keeps 35 %.
     */
    private BigDecimal courierSharePercent = new BigDecimal("65.0");

    public enum DistanceMode {
        HAVERSINE,
        MOCK
    }
}
