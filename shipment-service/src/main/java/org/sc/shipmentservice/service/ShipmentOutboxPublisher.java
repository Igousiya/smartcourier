package org.sc.shipmentservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.jooq.impl.SQLDataType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShipmentOutboxPublisher {

    private final DSLContext dsl;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    private static final org.jooq.Table<Record> OUTBOX = DSL.table(DSL.name("shipment_outbox"));
    private static final org.jooq.Field<UUID> EVENT_ID = DSL.field(DSL.name("event_id"), SQLDataType.UUID);
    private static final org.jooq.Field<UUID> AGGREGATE_ID = DSL.field(DSL.name("aggregate_id"), SQLDataType.UUID);
    private static final org.jooq.Field<String> EVENT_TYPE = DSL.field(DSL.name("event_type"), SQLDataType.VARCHAR);
    private static final org.jooq.Field<String> PAYLOAD = DSL.field(DSL.name("payload"), SQLDataType.VARCHAR);
    private static final org.jooq.Field<Boolean> PUBLISHED = DSL.field(DSL.name("published"), SQLDataType.BOOLEAN);

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishEvents() {
        var rows = dsl.select(EVENT_ID, AGGREGATE_ID, EVENT_TYPE, PAYLOAD)
                .from(OUTBOX)
                .where(PUBLISHED.eq(false))
                .limit(10)
                .fetch();

        for (var row : rows) {
            try {
                UUID eventId = row.get(EVENT_ID);
                String aggregateId = row.get(AGGREGATE_ID).toString();
                String eventType = row.get(EVENT_TYPE);
                String payloadStr = row.get(PAYLOAD);

                JsonNode payloadNode = objectMapper.readTree(payloadStr);

                kafkaTemplate.send(eventType, aggregateId, payloadNode.toString())
                        .whenComplete((result, ex) -> {
                            if (ex == null) {
                                dsl.update(OUTBOX)
                                        .set(PUBLISHED, true)
                                        .where(EVENT_ID.eq(eventId))
                                        .execute();
                                log.info("Published event {} to topic {}", eventId, eventType);
                            } else {
                                log.error("Failed to publish event {}", eventId, ex);
                            }
                        });
            } catch (Exception e) {
                log.error("Error sending event to Kafka", e);
            }
        }
    }
}
