package org.sc.pricingservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.sc.pricingservice.jooq.tables.records.PricingOutboxRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.sc.pricingservice.jooq.Tables.PRICING_OUTBOX;

@Service
@RequiredArgsConstructor
@Slf4j
public class PricingOutboxPublisher {

    private final DSLContext dsl;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void publishEvents() {
        List<PricingOutboxRecord> unpublishedEvents = dsl.selectFrom(PRICING_OUTBOX)
                .where(PRICING_OUTBOX.PUBLISHED.eq(false))
                .limit(10)
                .fetch();

        for (PricingOutboxRecord record : unpublishedEvents) {
            String topic = getTopicForEvent(record.getEventType());
            String key = record.getAggregateId().toString();

            // Parse the stored JSONB payload into a JsonNode so that KafkaTemplate
            // serializes it as a JSON object — not as a double-encoded JSON string.
            JsonNode payloadNode;
            try {
                payloadNode = objectMapper.readTree(record.getPayload().data());
            } catch (Exception parseEx) {
                log.error("Failed to parse outbox payload for event {}", record.getId(), parseEx);
                continue;
            }

            kafkaTemplate.send(topic, key, payloadNode.toString()).whenComplete((result, ex) -> {
                if (ex == null) {
                    dsl.update(PRICING_OUTBOX)
                            .set(PRICING_OUTBOX.PUBLISHED, true)
                            .where(PRICING_OUTBOX.ID.eq(record.getId()))
                            .execute();
                    log.info("Published event {} to topic {}", record.getId(), topic);
                } else {
                    log.error("Failed to publish event {}", record.getId(), ex);
                }
            });
        }
    }

    private String getTopicForEvent(String eventType) {
        if ("pricing.calculated".equals(eventType)) {
            return "pricing.calculated";
        }
        return "default-topic";
    }
}
