package org.sc.orderservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.sc.orderservice.dto.Events;
import org.sc.orderservice.dto.OrderRequest;
import org.sc.orderservice.jooq.tables.records.OrdersRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.sc.orderservice.jooq.Tables.ORDERS;

/**
 * Holds the transactional DB write for order creation as a separate Spring bean.
 * This ensures the order row and its outbox event are committed to the database
 * before OrderService starts waiting for the pricing.calculated Kafka response.
 * (A self-call within the same bean would not trigger a new proxy transaction.)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderTransactionalHelper {

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    @Transactional
    public UUID saveOrderAndOutbox(UUID customerId, OrderRequest request) {
        UUID orderId = UUID.randomUUID();

        OrdersRecord order = dsl.newRecord(ORDERS);
        order.setId(orderId)
                .setCustomerId(customerId)
                .setSenderName(request.getSenderName())
                .setSenderPhone(request.getSenderPhone())
                .setPickupAddress(request.getPickupAddress())
                .setPickupPincode(request.getPickupPincode())
                .setReceiverName(request.getReceiverName())
                .setReceiverPhone(request.getReceiverPhone())
                .setDropoffAddress(request.getDropoffAddress())
                .setDropoffPincode(request.getDropoffPincode())
                .setWeightKg(request.getWeightKg())
                .setStatus("NEW")
                .setCreatedAt(OffsetDateTime.now());
        order.store();

        Events.OrderCreated event = Events.OrderCreated.builder()
                .version("v1")
                .eventId(UUID.randomUUID())
                .eventType("order.created")
                .occurredAt(OffsetDateTime.now())
                .orderId(orderId)
                .customerId(customerId)
                .senderName(request.getSenderName())
                .senderPhone(request.getSenderPhone())
                .pickupAddress(request.getPickupAddress())
                .pickupPincode(request.getPickupPincode())
                .receiverName(request.getReceiverName())
                .receiverPhone(request.getReceiverPhone())
                .dropoffAddress(request.getDropoffAddress())
                .dropoffPincode(request.getDropoffPincode())
                .weightKg(request.getWeightKg())
                .build();

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize order.created outbox payload", e);
        }
        OrdersOutboxInsert.insert(
                dsl,
                event.getEventId(),
                orderId,
                event.getEventType(),
                payloadJson,
                OffsetDateTime.now());

        log.info("Persisted order {} and outbox event for customer {}", orderId, customerId);
        return orderId;
    }
}
