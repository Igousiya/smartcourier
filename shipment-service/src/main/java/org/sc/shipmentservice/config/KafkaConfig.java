package org.sc.shipmentservice.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Configures Kafka listener containers with:
 *  - AckMode.RECORD  : offset committed only after the listener method returns
 *                       without throwing, so DB failures prevent offset commit.
 *  - DefaultErrorHandler: retries transient failures (3 attempts, 1 s apart)
 *                          then logs and skips permanently bad messages.
 */
@Configuration
@Slf4j
public class KafkaConfig {

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory) {

        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);

        // Commit offset per-record only after successful processing
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);

        // Retry up to 3 times with a 1-second pause, then log and skip
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                (record, exception) -> log.error(
                        "Permanent failure processing message from topic={} partition={} offset={}: {}",
                        record.topic(), record.partition(), record.offset(), exception.getMessage()),
                new FixedBackOff(1000L, 3L)
        );

        factory.setCommonErrorHandler(errorHandler);
        return factory;
    }
}
