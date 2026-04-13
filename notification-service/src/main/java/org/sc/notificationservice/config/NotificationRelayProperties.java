package org.sc.notificationservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Outbound Kafka relay: notification-service consumes {@code shipment.updated} then forwards to order-service
 * via {@link org.springframework.kafka.core.KafkaTemplate} so orders stay in sync with shipment status.
 */
@ConfigurationProperties(prefix = "notification.relay")
public class NotificationRelayProperties {

    /**
     * Topic carrying the same JSON payload as {@code shipment.updated}; {@link org.sc.orderservice.service.OrderEventConsumer} listens here.
     */
    private String orderShipmentTopic = "order.sync.from-shipment";

    public String getOrderShipmentTopic() {
        return orderShipmentTopic;
    }

    public void setOrderShipmentTopic(String orderShipmentTopic) {
        this.orderShipmentTopic = orderShipmentTopic;
    }
}
