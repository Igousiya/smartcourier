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

    public enum DistanceMode {
        HAVERSINE,
        MOCK
    }
}
