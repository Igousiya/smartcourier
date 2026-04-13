package org.sc.pricingservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.sc.pricingservice.dto.RoutePricingResponse;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.Set;

/**
 * Hooks into Spring Boot's {@link org.springframework.data.redis.cache.RedisCacheManager} builder so cache values
 * use JSON (Jackson) instead of the default JDK serialization (which fails for {@link RoutePricingResponse} records).
 */
@Configuration
public class RedisPricingCacheConfig {

    public static final String PRICING_ROUTES = "pricingRoutes";

    @Bean
    public RedisCacheManagerBuilderCustomizer routePricingRedisCacheCustomizer(
            ObjectMapper objectMapper, PricingRouteProperties routeProperties) {
        RedisSerializer<RoutePricingResponse> valueSerializer =
                new Jackson2JsonRedisSerializer<>(objectMapper, RoutePricingResponse.class);

        Duration ttl =
                routeProperties.getCacheTtl() != null ? routeProperties.getCacheTtl() : Duration.ofMinutes(10);

        RedisCacheConfiguration cacheConfiguration = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(valueSerializer));

        return builder -> builder.cacheDefaults(cacheConfiguration).initialCacheNames(Set.of(PRICING_ROUTES));
    }
}
