package org.sc.shipmentservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.jooq.impl.SQLDataType;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShipmentEventConsumer {

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;
    private final ShipmentService shipmentService;

    @KafkaListener(topics = "order.confirmed", groupId = "shipment-service-group")
    @Transactional
    public void handleOrderConfirmed(String message) throws Exception {
        JsonNode payload = parsePayload(message);
        UUID eventId = UUID.fromString(payload.get("eventId").asText());

        if (isEventProcessed(eventId)) {
            log.info("Skipping already-processed order.confirmed event: {}", eventId);
            return;
        }

        UUID orderId = UUID.fromString(payload.get("orderId").asText());
        UUID customerId =
                payload.has("customerId") && !payload.get("customerId").isNull()
                        ? UUID.fromString(payload.get("customerId").asText())
                        : null;
        shipmentService.createShipment(orderId, customerId);
        markEventAsProcessed(eventId);
        log.info("Processed order.confirmed event: {} for order: {}", eventId, orderId);
    }

    @KafkaListener(topics = "user.created", groupId = "shipment-service-group")
    @Transactional
    public void handleUserCreated(String message) throws Exception {
        JsonNode payload = parsePayload(message);
        UUID eventId = UUID.fromString(payload.get("eventId").asText());

        if (isEventProcessed(eventId)) {
            log.info("Skipping already-processed user.created event: {}", eventId);
            return;
        }

        JsonNode rolesNode = payload.get("roles");
        boolean isCourier = false;
        if (rolesNode != null && rolesNode.isArray()) {
            for (JsonNode role : rolesNode) {
                if ("COURIER".equals(role.asText())) {
                    isCourier = true;
                    break;
                }
            }
        }

        if (!isCourier) {
            markEventAsProcessed(eventId);
            return;
        }

        UUID userId = UUID.fromString(payload.get("userId").asText());
        String name = payload.has("fullName") && !payload.get("fullName").isNull()
                ? payload.get("fullName").asText() : "Unknown";
        String phone = payload.has("phone") && !payload.get("phone").isNull()
                ? payload.get("phone").asText() : null;

        dsl.execute(
                "insert into courier (id, user_id, name, phone, created_at) " +
                "values (?, ?, ?, ?, now()) " +
                "on conflict (user_id) do update set name = excluded.name, phone = excluded.phone",
                UUID.randomUUID(), userId, name, phone
        );

        markEventAsProcessed(eventId);
        log.info("Processed user.created (COURIER) event: {} userId: {}", eventId, userId);
    }

    @lombok.SneakyThrows
    private JsonNode parsePayload(String message) {
        JsonNode payload = objectMapper.readTree(message);
        if (payload.isTextual()) {
            payload = objectMapper.readTree(payload.asText());
        }
        return payload;
    }

    private boolean isEventProcessed(UUID eventId) {
        return dsl.fetchExists(
                DSL.selectOne()
                        .from(DSL.table(DSL.name("processed_event")))
                        .where(DSL.field(DSL.name("event_id"), SQLDataType.UUID).eq(eventId))
        );
    }

    private void markEventAsProcessed(UUID eventId) {
        dsl.execute(
                "insert into processed_event (event_id) values (?) on conflict (event_id) do nothing",
                eventId
        );
    }
}
