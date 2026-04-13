package org.sc.pricingservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({PricingRouteProperties.class, PricingRateLimitProperties.class})
public class PricingConfiguration {
}
