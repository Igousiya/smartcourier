package org.sc.pricingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.sc.pricingservice.config.PricingRouteProperties;
import org.sc.pricingservice.jooq.tables.pojos.Tariffs;
import org.sc.pricingservice.jooq.tables.records.PriceHistoryRecord;
import org.sc.pricingservice.jooq.tables.records.PricingOutboxRecord;
import org.sc.pricingservice.util.IndiaPincodeGeoModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.sc.pricingservice.jooq.Tables.PRICE_HISTORY;
import static org.sc.pricingservice.jooq.Tables.PRICING_OUTBOX;

@Service
@RequiredArgsConstructor
@Slf4j
public class PricingService {

    private final DSLContext dsl;
    private final TariffService tariffService;
    private final ObjectMapper objectMapper;
    private final IndiaPincodeGeoModel geoModel;
    private final PricingRouteProperties routeProps;

    @Transactional
    public void calculateAndPublishPrice(
            UUID orderId, UUID customerId, BigDecimal weightKg,
            String pickupPincode, String dropoffPincode) {
        Tariffs tariff = tariffService.getLatestTariff();
        if (tariff == null) {
            log.error("No active tariff found for order {}", orderId);
            return;
        }

        BigDecimal distanceKm;
        if (pickupPincode != null && !pickupPincode.isBlank()
                && dropoffPincode != null && !dropoffPincode.isBlank()) {
            double km = geoModel.distanceKm(pickupPincode.trim(), dropoffPincode.trim()).kilometers();
            distanceKm = BigDecimal.valueOf(km);
            log.info("Distance {} → {} = {} km", pickupPincode, dropoffPincode, km);
        } else {
            distanceKm = BigDecimal.valueOf(routeProps.getFallbackDistanceKm());
            log.warn("No pincodes for order {}; using fallback distance {} km", orderId, distanceKm);
        }

        long priceMinor = calculatePrice(tariff, weightKg, distanceKm);

        // Save to history
        PriceHistoryRecord history = dsl.newRecord(PRICE_HISTORY);
        history.setOrderId(orderId)
                .setCustomerId(customerId)
                .setPriceMinor(priceMinor)
                .setCurrency(tariff.getCurrency())
                .setCalculatedAt(OffsetDateTime.now());
        history.store();

        // Create Outbox entry (customerId lets downstream services notify the buyer)
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("version", "v1");
        event.put("eventId", UUID.randomUUID().toString());
        event.put("eventType", "pricing.calculated");
        event.put("occurredAt", OffsetDateTime.now().toString());
        event.put("orderId", orderId.toString());
        event.put("price", BigDecimal.valueOf(priceMinor).divide(BigDecimal.valueOf(100)));
        if (customerId != null) {
            event.put("customerId", customerId.toString());
        }

        PricingOutboxRecord outbox = dsl.newRecord(PRICING_OUTBOX);
        outbox.setId(UUID.randomUUID())
                .setAggregateId(orderId)
                .setEventType("pricing.calculated")
                .setPayload(JSON.valueOf(serialize(event)))
                .setPublished(false)
                .setCreatedAt(OffsetDateTime.now());
        outbox.store();

        log.info("Calculated price for order {}: {} {}", orderId, priceMinor, tariff.getCurrency());
    }

    private long calculatePrice(Tariffs tariff, BigDecimal weightKg, BigDecimal distanceKm) {
        long base = tariff.getBaseFeeMinor();
        long weightFee = weightKg.multiply(BigDecimal.valueOf(tariff.getPerKgFeeMinor())).longValue();
        long distanceFee = distanceKm.multiply(BigDecimal.valueOf(tariff.getPerKmFeeMinor())).longValue();

        return base + weightFee + distanceFee;
    }

    private String serialize(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize event", e);
        }
    }
}
