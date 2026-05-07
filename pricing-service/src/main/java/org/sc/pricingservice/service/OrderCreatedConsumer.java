package org.sc.pricingservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.sc.pricingservice.jooq.Tables.PROCESSED_EVENTS;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderCreatedConsumer {

    private final PricingService pricingService;
    private final ObjectMapper objectMapper;
    private final DSLContext dsl;

    @KafkaListener(topics = "order.created", groupId = "pricing-service-group")
    @Transactional
    public void handleOrderCreated(String message) {
        try {
            log.info("Received order.created event: {}", message);
            JsonNode payload = objectMapper.readTree(message);

            // Handle double-encoding: if JsonSerializer wrapped an already-serialized
            // JSON string, the root node will be a TextNode instead of ObjectNode.
            if (payload.isTextual()) {
                payload = objectMapper.readTree(payload.asText());
            }

            if (!payload.has("eventId") || !payload.has("orderId") || !payload.has("weightKg")) {
                log.error("Missing required fields in order.created payload. Keys present: {}", payload.fieldNames());
                return;
            }

            UUID eventId = UUID.fromString(payload.get("eventId").asText());

            if (isEventProcessed(eventId)) {
                log.info("Event {} already processed, skipping", eventId);
                return;
            }

            UUID orderId = UUID.fromString(payload.get("orderId").asText());
            BigDecimal weightKg = new BigDecimal(payload.get("weightKg").asText());
            UUID customerId = null;
            if (payload.has("customerId") && !payload.get("customerId").isNull()) {
                customerId = UUID.fromString(payload.get("customerId").asText());
            } else {
                log.warn("order.created missing customerId for order {} — pricing row will not be owner-scoped", orderId);
            }

            String pickupPincode  = payload.has("pickupPincode")  && !payload.get("pickupPincode").isNull()
                    ? payload.get("pickupPincode").asText()  : null;
            String dropoffPincode = payload.has("dropoffPincode") && !payload.get("dropoffPincode").isNull()
                    ? payload.get("dropoffPincode").asText() : null;

            pricingService.calculateAndPublishPrice(orderId, customerId, weightKg, pickupPincode, dropoffPincode);

            markEventAsProcessed(eventId);
            log.info("Processed order.created event: {} for order: {}", eventId, orderId);
        } catch (Exception e) {
            log.error("Error processing order.created event", e);
        }
    }

    private boolean isEventProcessed(UUID eventId) {
        return dsl.fetchExists(dsl.selectFrom(PROCESSED_EVENTS).where(PROCESSED_EVENTS.EVENT_ID.eq(eventId)));
    }

    private void markEventAsProcessed(UUID eventId) {
        dsl.insertInto(PROCESSED_EVENTS)
                .set(PROCESSED_EVENTS.EVENT_ID, eventId)
                .execute();
    }
}
