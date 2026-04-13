package org.sc.pricingservice.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.sc.common.error.ApiErrors;
import org.sc.pricingservice.config.PricingRateLimitProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Token-bucket rate limit for {@code GET /api/v1/pricing/calculate} keyed by client IP (X-Forwarded-For aware).
 * Registered only for that URL via {@link org.sc.pricingservice.config.PricingCalculateRateLimitWebConfig} (not
 * part of the Spring Security filter chain).
 */
public class PricingCalculateRateLimitFilter extends OncePerRequestFilter {

    private final PricingRateLimitProperties props;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<Tracer> tracerProvider;
    private final com.github.benmanes.caffeine.cache.Cache<String, Bucket> bucketCache;

    public PricingCalculateRateLimitFilter(
            PricingRateLimitProperties props,
            ObjectMapper objectMapper,
            ObjectProvider<Tracer> tracerProvider) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.tracerProvider = tracerProvider;
        long max = Math.max(1_000L, props.getBucketCacheMaxEntries());
        int idle = Math.max(5, props.getBucketIdleTtlMinutes());
        this.bucketCache =
                Caffeine.newBuilder().maximumSize(max).expireAfterAccess(Duration.ofMinutes(idle)).build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!props.isEnabled()) {
            return true;
        }
        return !"GET".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String clientKey = clientIp(request);
        Bucket bucket = bucketCache.get(clientKey, this::newBucket);
        if (bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(429);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8");
        objectMapper.writeValue(response.getOutputStream(), ApiErrors.rateLimitExceeded(tracerProvider.getIfAvailable()));
    }

    private Bucket newBucket(String ignored) {
        int cap = Math.max(1, props.getCapacity());
        int minutes = Math.max(1, props.getRefillMinutes());
        Bandwidth limit = Bandwidth.classic(cap, Refill.intervally(cap, Duration.ofMinutes(minutes)));
        return Bucket.builder().addLimit(limit).build();
    }

    private static String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
