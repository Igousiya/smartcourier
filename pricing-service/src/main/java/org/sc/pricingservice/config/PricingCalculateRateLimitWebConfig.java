package org.sc.pricingservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.tracing.Tracer;
import org.sc.pricingservice.filter.PricingCalculateRateLimitFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Rate limiting only for the public quote endpoint. Registered as a servlet filter (not in the Spring Security
 * chain) so {@code GET /api/v1/pricing/calculate} never runs the JWT filter; all other API paths use JWT only.
 */
@Configuration
public class PricingCalculateRateLimitWebConfig {

    @Bean
    public PricingCalculateRateLimitFilter pricingCalculateRateLimitFilter(
            PricingRateLimitProperties props,
            ObjectMapper objectMapper,
            ObjectProvider<Tracer> tracerProvider) {
        return new PricingCalculateRateLimitFilter(props, objectMapper, tracerProvider);
    }

    @Bean
    public FilterRegistrationBean<PricingCalculateRateLimitFilter> pricingCalculateRateLimitFilterRegistration(
            PricingCalculateRateLimitFilter filter) {
        FilterRegistrationBean<PricingCalculateRateLimitFilter> reg = new FilterRegistrationBean<>();
        reg.setFilter(filter);
        reg.addUrlPatterns("/api/v1/pricing/calculate");
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
        reg.setName("pricingCalculateRateLimitFilter");
        return reg;
    }
}
