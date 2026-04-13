package org.sc.notificationservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sc.notificationservice.config.NotificationRelayProperties;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventDrivenNotificationService {

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final NotificationRelayProperties relayProperties;

    @Transactional
    public void onOrderConfirmed(String rawMessage) {
        try {
            JsonNode n = parse(rawMessage);
            UUID customerId = uuid(n, "customerId");
            UUID orderId = uuid(n, "orderId");
            if (customerId == null || orderId == null) {
                log.warn("order.confirmed missing customerId or orderId payload={}", n);
                return;
            }
            Map<String, String> vars = Map.of("orderId", orderId.toString());
            notificationService.createFromKafkaTemplate(customerId, "ORDER_CONFIRMED", vars, "order.confirmed", orderId);
        } catch (Exception e) {
            log.error("Failed to process order.confirmed for notification", e);
        }
    }

    @Transactional
    public void onPricingCalculated(String rawMessage) {
        try {
            JsonNode n = parse(rawMessage);
            UUID customerId = uuid(n, "customerId");
            UUID orderId = uuid(n, "orderId");
            if (orderId == null) {
                log.warn("pricing.calculated missing orderId");
                return;
            }
            if (customerId == null) {
                log.debug("pricing.calculated has no customerId; skip user notification for order {}", orderId);
                return;
            }
            BigDecimal price = n.has("price") && !n.get("price").isNull()
                    ? new BigDecimal(n.get("price").asText())
                    : BigDecimal.ZERO;
            notificationService.createFromKafkaTemplate(
                    customerId,
                    "PRICING_CALCULATED",
                    NotificationService.pricingVars(orderId, price),
                    "pricing.calculated",
                    orderId);
        } catch (Exception e) {
            log.error("Failed to process pricing.calculated for notification", e);
        }
    }

    @Transactional
    public void onShipmentUpdated(String rawMessage) {
        try {
            JsonNode n = parse(rawMessage);
            relayShipmentToOrderService(rawMessage, n);
            UUID shipmentId = uuid(n, "shipmentId");
            UUID orderId = uuid(n, "orderId");
            String status = text(n, "status");
            if (orderId == null) {
                log.warn("shipment.updated missing orderId; skip notifications");
                return;
            }
            var vars = NotificationService.shipmentVars(shipmentId, orderId, status);
            UUID customerId = uuid(n, "customerId");
            if (customerId != null) {
                notificationService.createFromKafkaTemplate(
                        customerId, "SHIPMENT_UPDATED", vars, "shipment.updated", orderId);
            }
            UUID courierUserId = uuid(n, "courierUserId");
            if (courierUserId != null && !courierUserId.equals(customerId)) {
                notificationService.createFromKafkaTemplate(
                        courierUserId, "SHIPMENT_UPDATED", vars, "shipment.updated", orderId);
            }
            if (customerId == null && courierUserId == null) {
                log.debug(
                        "shipment.updated has no customerId or courierUserId; no in-app notification shipmentId={} orderId={}",
                        shipmentId,
                        orderId);
            }
        } catch (Exception e) {
            log.error("Failed to process shipment.updated for notification", e);
        }
    }

    /**
     * Order-service listens on {@link NotificationRelayProperties#getOrderShipmentTopic()} with the same payload
     * shape as {@code shipment.updated} (eventId, orderId, status, …).
     */
    private void relayShipmentToOrderService(String rawMessage, JsonNode n) {
        if (n == null || !n.has("orderId") || n.get("orderId").isNull() || !n.has("eventId") || n.get("eventId").isNull()) {
            return;
        }
        String orderId = n.get("orderId").asText();
        try {
            kafkaTemplate.send(relayProperties.getOrderShipmentTopic(), orderId, rawMessage);
            log.debug("Relayed shipment payload to topic {} orderId={}", relayProperties.getOrderShipmentTopic(), orderId);
        } catch (Exception e) {
            log.error("Failed to relay shipment update to order topic {}", relayProperties.getOrderShipmentTopic(), e);
        }
    }

    private JsonNode parse(String raw) throws com.fasterxml.jackson.core.JsonProcessingException {
        JsonNode n = objectMapper.readTree(raw);
        if (n.isTextual()) {
            n = objectMapper.readTree(n.asText());
        }
        return n;
    }

    private static UUID uuid(JsonNode n, String field) {
        if (n == null || !n.has(field) || n.get(field).isNull()) {
            return null;
        }
        try {
            return UUID.fromString(n.get(field).asText());
        } catch (Exception e) {
            return null;
        }
    }

    private static String text(JsonNode n, String field) {
        if (n == null || !n.has(field) || n.get(field).isNull()) {
            return "";
        }
        return n.get(field).asText();
    }
}
