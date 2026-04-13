package org.sc.notificationservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationConsumer {

    private final EventDrivenNotificationService eventNotifications;

    @KafkaListener(topics = "shipment.updated", groupId = "notification-service-group")
    public void handleShipmentUpdated(String message) {
        log.debug("Kafka shipment.updated received (length={})", message != null ? message.length() : 0);
        eventNotifications.onShipmentUpdated(message);
    }

    @KafkaListener(topics = "pricing.calculated", groupId = "notification-service-group")
    public void handlePricingCalculated(String message) {
        log.debug("Kafka pricing.calculated received (length={})", message != null ? message.length() : 0);
        eventNotifications.onPricingCalculated(message);
    }

    @KafkaListener(topics = "order.confirmed", groupId = "notification-service-group")
    public void handleOrderConfirmed(String message) {
        log.debug("Kafka order.confirmed received (length={})", message != null ? message.length() : 0);
        eventNotifications.onOrderConfirmed(message);
    }
}
