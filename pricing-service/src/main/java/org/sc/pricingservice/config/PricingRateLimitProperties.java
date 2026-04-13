package org.sc.pricingservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@ConfigurationProperties(prefix = "sc.pricing.rate-limit")
public class PricingRateLimitProperties {

    private boolean enabled = true;

    private int capacity = 10;

    private int refillMinutes = 1;

    private long bucketCacheMaxEntries = 50_000L;

    private int bucketIdleTtlMinutes = 30;
}
