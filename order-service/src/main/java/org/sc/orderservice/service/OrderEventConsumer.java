package org.sc.orderservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.sc.orderservice.jooq.tables.records.OrdersRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.sc.orderservice.jooq.Tables.ORDERS;
import static org.sc.orderservice.jooq.Tables.PROCESSED_EVENTS;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderEventConsumer {

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;
    private final CustomerService customerService;
    private final CustomerSyncCoordinator customerSyncCoordinator;
    private final PricingSyncCoordinator pricingSyncCoordinator;

    @KafkaListener(topics = "user.created", groupId = "order-service-group")
    @Transactional
    public void handleUserCreated(String message) {
        try {
            JsonNode payload = parsePayload(message);

            UUID eventId = UUID.fromString(payload.get("eventId").asText());

            UUID userId = UUID.fromString(payload.get("userId").asText());
            String email = payload.has("email") && !payload.get("email").isNull()
                    ? payload.get("email").asText()
                    : null;

            // auth-service publishes `fullName` (not `name`)
            JsonNode nameNode = payload.get("name");
            if (nameNode == null || nameNode.isNull()) {
                nameNode = payload.get("fullName");
            }
            String name = (nameNode != null && !nameNode.isNull()) ? nameNode.asText() : null;

            // Store event in inbox (idempotent via eventId PK)
            dsl.insertInto(org.sc.orderservice.jooq.Tables.USER_CREATED_INBOX)
                    .set(org.sc.orderservice.jooq.Tables.USER_CREATED_INBOX.EVENT_ID, eventId)
                    .set(org.sc.orderservice.jooq.Tables.USER_CREATED_INBOX.USER_ID, userId)
                    .set(org.sc.orderservice.jooq.Tables.USER_CREATED_INBOX.EMAIL, email)
                    .set(org.sc.orderservice.jooq.Tables.USER_CREATED_INBOX.FULL_NAME, name)
                    .set(org.sc.orderservice.jooq.Tables.USER_CREATED_INBOX.RECEIVED_AT, OffsetDateTime.now())
                    .onDuplicateKeyIgnore()
                    .execute();

            // Upsert customer into local cache
            customerService.upsertCustomer(userId, email, name);

            // Signal any waiting OrderService threads
            customerSyncCoordinator.customerUpserted(userId);

            log.info("Processed user.created event: eventId={} userId={}", eventId, userId);
        } catch (Exception e) {
            log.error("Error processing user.created event", e);
        }
    }

    @KafkaListener(topics = "pricing.calculated", groupId = "order-service-group")
    @Transactional
    public void handlePricingCalculated(String message) {
        try {
            JsonNode payload = parsePayload(message);

            if (!payload.has("eventId") || !payload.has("orderId")) {
                log.error("Missing required fields in pricing.calculated payload: {}", message);
                return;
            }

            UUID eventId = UUID.fromString(payload.get("eventId").asText());

            if (isEventProcessed(eventId))
                return;

            UUID orderId = UUID.fromString(payload.get("orderId").asText());

            // Extract price — pricing-service sends price as a decimal (e.g. 150.00 = 15000
            // minor)
            Long priceMinor = null;
            String currency = "INR";
            if (payload.has("price") && !payload.get("price").isNull()) {
                BigDecimal price = new BigDecimal(payload.get("price").asText());
                priceMinor = price.multiply(BigDecimal.valueOf(100)).longValue();
            }

            dsl.update(ORDERS)
                    .set(ORDERS.STATUS, "PRICED")
                    .set(ORDERS.PRICE_MINOR, priceMinor)
                    .set(ORDERS.CURRENCY, currency)
                    .where(ORDERS.ID.eq(orderId))
                    .execute();

            markEventAsProcessed(eventId);

            // Signal any waiting createOrder request
            pricingSyncCoordinator.pricingReceived(orderId);

            log.info("Processed pricing.calculated event: {} for order: {} price: {}", eventId, orderId, priceMinor);
        } catch (Exception e) {
            log.error("Error processing pricing.calculated event", e);
        }
    }

    /**
     * Consumes relayed shipment updates from {@code notification-service} (same payload as original {@code shipment.updated}).
     */
    @KafkaListener(topics = "${orders.shipment-sync-topic:order.sync.from-shipment}", groupId = "order-service-group")
    @Transactional
    public void handleShipmentUpdated(String message) {
        try {
            JsonNode payload = parsePayload(message);
            UUID eventId = UUID.fromString(payload.get("eventId").asText());

            if (isEventProcessed(eventId))
                return;

            UUID orderId = UUID.fromString(payload.get("orderId").asText());
            String shipmentStatus = payload.get("status").asText();

            String orderStatus = mapShipmentStatusToOrderStatus(shipmentStatus);
            if (orderStatus == null) {
                log.info("Ignoring shipment status update: {}", shipmentStatus);
                markEventAsProcessed(eventId);
                return;
            }

            OrdersRecord order = dsl.selectFrom(ORDERS).where(ORDERS.ID.eq(orderId)).fetchOne();
            if (order == null) {
                log.error("Order not found for shipment update: {}", orderId);
                markEventAsProcessed(eventId);
                return;
            }

            int updated = dsl.update(ORDERS)
                    .set(ORDERS.STATUS, orderStatus)
                    .set(ORDERS.VERSION, order.getVersion() + 1)
                    .where(ORDERS.ID.eq(orderId))
                    .and(ORDERS.VERSION.eq(order.getVersion()))
                    .execute();

            if (updated == 0) {
                log.warn("Optimistic lock failure for order {} on shipment update", orderId);
                // In a real system, we might retry or throw an exception to trigger Kafka retry
                return;
            }

            markEventAsProcessed(eventId);
            log.info("Processed shipment.updated event: {} for order: {} with status: {}", eventId, orderId,
                    orderStatus);
        } catch (Exception e) {
            log.error("Error processing shipment.updated event", e);
        }
    }

    private String mapShipmentStatusToOrderStatus(String shipmentStatus) {
        return switch (shipmentStatus) {
            case "ASSIGNED" -> "SHIPPED";
            case "DELIVERED" -> "DELIVERED";
            case "FAILED", "CANCELLED" -> "CANCELLED";
            default -> null;
        };
    }

    /**
     * Parses a Kafka message, handling double-encoding from JsonSerializer.
     */
    private JsonNode parsePayload(String message) throws Exception {
        JsonNode payload = objectMapper.readTree(message);
        if (payload.isTextual()) {
            payload = objectMapper.readTree(payload.asText());
        }
        return payload;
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
