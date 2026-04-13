package org.sc.pricingservice.service;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Tracer;
import org.sc.pricingservice.config.PricingRouteProperties;
import org.sc.pricingservice.config.RedisPricingCacheConfig;
import org.sc.pricingservice.dto.RoutePricingResponse;
import org.sc.pricingservice.util.IndiaPincodeGeoModel;
import org.sc.pricingservice.util.RouteDistanceResult;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class RoutePricingCalculationService {

    private static final org.slf4j.Logger ROUTE_LOG = org.slf4j.LoggerFactory.getLogger("org.sc.pricingservice.route");

    /**
     * Set to {@code true} only when the {@link Cacheable} method body runs (cache miss).
     */
    private static final ThreadLocal<Boolean> CACHE_MISS = new ThreadLocal<>();

    private final PricingRouteProperties props;
    private final IndiaPincodeGeoModel geoModel;
    private final MeterRegistry registry;
    private final ObjectProvider<Tracer> tracerProvider;
    private final RoutePricingCalculationService self;

    public RoutePricingCalculationService(
            PricingRouteProperties props,
            IndiaPincodeGeoModel geoModel,
            MeterRegistry registry,
            ObjectProvider<Tracer> tracerProvider,
            @Lazy RoutePricingCalculationService self) {
        this.props = props;
        this.geoModel = geoModel;
        this.registry = registry;
        this.tracerProvider = tracerProvider;
        this.self = self;
    }

    /**
     * Idempotent GET semantics: same PIN pair and weight returns the same quote until cache expiry.
     */
    public RoutePricingResponse calculate(String sourcePincode, String destinationPincode, BigDecimal weightKg) {
        String src = sourcePincode.trim();
        String dst = destinationPincode.trim();
        BigDecimal weight = weightKg.setScale(2, RoundingMode.HALF_UP);
        String weightKey = weight.stripTrailingZeros().toPlainString();
        Timer.Sample sample = Timer.start(registry);
        long startNanos = System.nanoTime();
        try {
            CACHE_MISS.set(false);
            RoutePricingResponse body = self.cachedQuote(src, dst, weightKey, weight);
            boolean servedFromCache = !Boolean.TRUE.equals(CACHE_MISS.get());
            body = body.withServedFromCache(servedFromCache);

            sample.stop(registry.timer("pricing.route.calculate.latency", "outcome", "success"));
            registry.counter("pricing.route.requests", "outcome", "success").increment();
            logSuccess(src, dst, weight, body, startNanos, servedFromCache);
            return body;
        } catch (RuntimeException e) {
            sample.stop(registry.timer("pricing.route.calculate.latency", "outcome", "error"));
            registry.counter("pricing.route.requests", "outcome", "error").increment();
            ROUTE_LOG.warn(
                    "pricing.calculate.failed outcome=error sourcePincode={} destinationPincode={} weightKg={} message={}",
                    src,
                    dst,
                    weight,
                    e.getMessage());
            throw e;
        } finally {
            CACHE_MISS.remove();
        }
    }

    /**
     * Redis-backed cache; {@code sync=true} reduces thundering herd on hot keys. Key includes normalized weight.
     */
    @Cacheable(cacheNames = RedisPricingCacheConfig.PRICING_ROUTES, key = "#src + '|' + #dst + '|' + #weightKey", sync = true)
    public RoutePricingResponse cachedQuote(String src, String dst, String weightKey, BigDecimal weightKg) {
        CACHE_MISS.set(true);
        return buildUncached(src, dst, weightKg);
    }

    private RoutePricingResponse buildUncached(String src, String dst, BigDecimal weightKg) {
        RouteDistanceResult dist = geoModel.distanceKm(src, dst);
        double km = dist.kilometers();
        String mode = props.getDistanceMode().name();

        BigDecimal surge = props.getSurgeMultiplier() != null ? props.getSurgeMultiplier() : BigDecimal.ONE;
        boolean surgeApplied = props.isAdvancedPricingEnabled() && surge.compareTo(BigDecimal.ONE) > 0;

        BigDecimal distanceCharge = BigDecimal.valueOf(props.getBaseFareMinor())
                .add(BigDecimal.valueOf(km).multiply(BigDecimal.valueOf(props.getPerKmMinor())));
        BigDecimal weightCharge = weightKg.multiply(BigDecimal.valueOf(props.getPerKgMinor()));
        BigDecimal distanceRounded = distanceCharge.setScale(0, RoundingMode.HALF_UP);
        BigDecimal weightRounded = weightCharge.setScale(0, RoundingMode.HALF_UP);
        BigDecimal subtotal = distanceRounded.add(weightRounded);
        if (surgeApplied) {
            subtotal = subtotal.multiply(surge);
        }
        long totalMinor = subtotal.setScale(0, RoundingMode.HALF_UP).longValue();
        long distanceChargeMinor = distanceRounded.longValue();
        long weightChargeMinor = weightRounded.longValue();

        return new RoutePricingResponse(
                src,
                dst,
                weightKg,
                km,
                mode,
                distanceChargeMinor,
                weightChargeMinor,
                totalMinor,
                props.getCurrency(),
                surgeApplied,
                surge,
                false,
                dist.fallbackUsed());
    }

    private void logSuccess(
            String src, String dst, BigDecimal weightKg, RoutePricingResponse body, long startNanos, boolean servedFromCache) {
        Tracer t = tracerProvider.getIfAvailable();
        String traceId = "";
        String spanId = "";
        if (t != null && t.currentSpan() != null && t.currentSpan().context() != null) {
            traceId = t.currentSpan().context().traceId();
            spanId = t.currentSpan().context().spanId();
        }
        long latencyMs = (System.nanoTime() - startNanos) / 1_000_000L;
        ROUTE_LOG.info(
                "pricing.calculate.complete outcome=success sourcePincode={} destinationPincode={} weightKg={} latencyMs={} traceId={} spanId={} servedFromCache={} distanceKm={} distanceChargeMinor={} weightChargeMinor={} totalMinor={} distanceFallbackUsed={}",
                src,
                dst,
                weightKg,
                latencyMs,
                traceId,
                spanId,
                servedFromCache,
                body.distanceKm(),
                body.distanceChargeMinor(),
                body.weightChargeMinor(),
                body.totalMinor(),
                body.distanceFallbackUsed());
    }
}
