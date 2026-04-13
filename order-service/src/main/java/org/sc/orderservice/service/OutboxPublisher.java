package org.sc.orderservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.sc.orderservice.jooq.tables.records.OrdersOutboxRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.sc.orderservice.jooq.Tables.ORDERS_OUTBOX;

@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxPublisher {

    private final DSLContext dsl;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishEvents() {
        List<OrdersOutboxRecord> unpublishedEvents = dsl.selectFrom(ORDERS_OUTBOX)
                .where(ORDERS_OUTBOX.PUBLISHED.eq(false))
                .limit(10)
                .fetch();

        for (OrdersOutboxRecord event : unpublishedEvents) {
            try {
                String topic = event.getEventType();
                kafkaTemplate.send(topic, event.getAggregateId().toString(), event.getPayload().toString())
                        .whenComplete((result, ex) -> {
                            if (ex == null) {
                                dsl.update(ORDERS_OUTBOX)
                                        .set(ORDERS_OUTBOX.PUBLISHED, true)
                                        .where(ORDERS_OUTBOX.EVENT_ID.eq(event.getEventId()))
                                        .execute();
                                log.info("Published event: {} to topic: {}", event.getEventId(), topic);
                            } else {
                                log.error("Failed to publish event: {}", event.getEventId(), ex);
                            }
                        });
            } catch (Exception e) {
                log.error("Error sending event to Kafka: {}", event.getEventId(), e);
            }
        }
    }
}
