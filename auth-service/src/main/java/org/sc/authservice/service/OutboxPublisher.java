package org.sc.authservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.sc.authservice.jooq.tables.Outbox.OUTBOX;

@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxPublisher {

    private final DSLContext dsl;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishEvents() {
        List<org.sc.authservice.jooq.tables.records.OutboxRecord> unpublishedEvents = dsl.selectFrom(OUTBOX)
                .where(OUTBOX.PUBLISHED.eq(false))
                .limit(10)
                .fetch();

        for (org.sc.authservice.jooq.tables.records.OutboxRecord record : unpublishedEvents) {
            String eventType = record.getEventType();
            String payloadStr = record.getPayload().data();
            String topic = getTopicForEvent(eventType);

            try {
                JsonNode payload = objectMapper.readTree(payloadStr);
                String key = payload.has("userId") ? payload.get("userId").asText() : record.getId().toString();

                kafkaTemplate.send(topic, key, payload.toString()).whenComplete((result, ex) -> {
                    if (ex == null) {
                        dsl.update(OUTBOX)
                                .set(OUTBOX.PUBLISHED, true)
                                .where(OUTBOX.ID.eq(record.getId()))
                                .execute();
                        log.info("Published event {} ({}) to topic {}", record.getId(), eventType, topic);
                    } else {
                        log.error("Failed to publish event {}", record.getId(), ex);
                    }
                });
            } catch (Exception e) {
                log.error("Error processing outbox record {}", record.getId(), e);
            }
        }
    }

    private String getTopicForEvent(String eventType) {
        return switch (eventType) {
            case "user.created" -> "user.created";
            default -> "default-topic";
        };
    }
}
