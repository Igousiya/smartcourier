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

            // Customer: passive status update ("your parcel is …")
            UUID customerId = uuid(n, "customerId");
            if (customerId != null) {
                String customerTemplate = resolveCustomerShipmentTemplate(status);
                notificationService.createFromKafkaTemplate(
                        customerId, customerTemplate, vars, "shipment.updated", orderId);
                log.debug("Queued customer shipment notification userId={} template={} status={}",
                        customerId, customerTemplate, status);
            }

            // Courier: action-oriented update ("you need to …" / "well done")
            // Couriers are NOT notified about order confirmation or pricing —
            // those events are irrelevant to their job.
            UUID courierUserId = uuid(n, "courierUserId");
            if (courierUserId != null && !courierUserId.equals(customerId)) {
                String courierTemplate = resolveCourierShipmentTemplate(status);
                notificationService.createFromKafkaTemplate(
                        courierUserId, courierTemplate, vars, "shipment.updated.courier", orderId);
                log.debug("Queued courier shipment notification userId={} template={} status={}",
                        courierUserId, courierTemplate, status);
            }

            if (customerId == null && courierUserId == null) {
                log.debug("shipment.updated has no recipients; no notification shipmentId={} orderId={}",
                        shipmentId, orderId);
            }
        } catch (Exception e) {
            log.error("Failed to process shipment.updated for notification", e);
        }
    }

    /**
     * Customer-facing template: passive language ("your parcel has been…").
     * Falls back to the generic {@code SHIPMENT_UPDATED} for unknown statuses.
     */
    private static String resolveCustomerShipmentTemplate(String status) {
        return switch ((status != null ? status.trim().toUpperCase() : "")) {
            case "ASSIGNED"   -> "SHIPMENT_ASSIGNED";
            case "PICKED_UP"  -> "SHIPMENT_PICKED_UP";
            case "IN_TRANSIT" -> "SHIPMENT_IN_TRANSIT";
            case "DELIVERED"  -> "SHIPMENT_DELIVERED";
            default           -> "SHIPMENT_UPDATED";
        };
    }

    /**
     * Courier-facing template: action-oriented language ("you have a new job", "pickup confirmed…").
     * Falls back to the generic {@code SHIPMENT_UPDATED} for unknown statuses so the courier
     * still gets a notification even if the status is unexpected.
     */
    private static String resolveCourierShipmentTemplate(String status) {
        return switch ((status != null ? status.trim().toUpperCase() : "")) {
            case "ASSIGNED"   -> "COURIER_JOB_ASSIGNED";
            case "PICKED_UP"  -> "COURIER_PICKUP_CONFIRMED";
            case "IN_TRANSIT" -> "COURIER_IN_TRANSIT";
            case "DELIVERED"  -> "COURIER_DELIVERY_COMPLETED";
            default           -> "SHIPMENT_UPDATED";
        };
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
