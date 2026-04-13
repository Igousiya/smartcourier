package org.sc.notificationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sc.notificationservice.config.NotificationRelayProperties;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class EventDrivenNotificationServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private NotificationService notificationService;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private EventDrivenNotificationService eventDriven;

    private NotificationRelayProperties relayProperties;

    @BeforeEach
    void setUp() {
        relayProperties = new NotificationRelayProperties();
        eventDriven = new EventDrivenNotificationService(
                notificationService, objectMapper, kafkaTemplate, relayProperties);
    }

    @Test
    @SuppressWarnings("unchecked")
    void onOrderConfirmed_parsesAndNotifiesCustomer() throws Exception {
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String json = objectMapper.writeValueAsString(
                Map.of(
                        "orderId", orderId.toString(),
                        "customerId", customerId.toString(),
                        "eventType", "order.confirmed"));

        eventDriven.onOrderConfirmed(json);

        ArgumentCaptor<Map<String, String>> vars = ArgumentCaptor.forClass(Map.class);
        verify(notificationService)
                .createFromKafkaTemplate(
                        eq(customerId), eq("ORDER_CONFIRMED"), vars.capture(), eq("order.confirmed"), eq(orderId));
        assertThat(vars.getValue()).containsEntry("orderId", orderId.toString());
    }

    @Test
    void onPricingCalculated_skipsWithoutCustomerId() {
        String json = "{\"orderId\":\"" + UUID.randomUUID() + "\",\"price\":\"10.50\"}";
        eventDriven.onPricingCalculated(json);
        verifyNoInteractions(notificationService);
    }

    @Test
    void onShipmentUpdated_relaysToOrderTopic_evenWhenCourierMissing() {
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        String json =
                """
                        {"eventId":"%s","orderId":"%s","shipmentId":"%s","status":"ASSIGNED"}
                        """
                        .formatted(eventId, orderId, UUID.randomUUID());

        eventDriven.onShipmentUpdated(json);

        verify(kafkaTemplate).send(eq(relayProperties.getOrderShipmentTopic()), eq(orderId.toString()), eq(json));
        verifyNoInteractions(notificationService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void onShipmentUpdated_notifiesCustomer_whenCustomerIdPresent() throws Exception {
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID shipmentId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        String json =
                objectMapper.writeValueAsString(
                        Map.of(
                                "eventId", eventId.toString(),
                                "orderId", orderId.toString(),
                                "shipmentId", shipmentId.toString(),
                                "customerId", customerId.toString(),
                                "status", "DELIVERED"));

        eventDriven.onShipmentUpdated(json);

        verify(kafkaTemplate).send(eq(relayProperties.getOrderShipmentTopic()), eq(orderId.toString()), eq(json));
        ArgumentCaptor<Map<String, String>> vars = ArgumentCaptor.forClass(Map.class);
        verify(notificationService)
                .createFromKafkaTemplate(
                        eq(customerId),
                        eq("SHIPMENT_UPDATED"),
                        vars.capture(),
                        eq("shipment.updated"),
                        eq(orderId));
        assertThat(vars.getValue())
                .containsEntry("orderId", orderId.toString())
                .containsEntry("shipmentId", shipmentId.toString())
                .containsEntry("status", "DELIVERED");
    }
}
