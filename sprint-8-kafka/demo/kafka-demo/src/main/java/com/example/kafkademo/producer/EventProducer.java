package com.example.kafkademo.producer;

import org.apache.kafka.clients.producer.RecordMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * PRODUCER: writes events to a Kafka topic.
 *
 * KafkaTemplate is Spring's wrapper around the Kafka producer client. Each call to
 * send(topic, key, value) creates a "record" (an event) and appends it to the topic.
 *
 * The broker then tells us WHERE the record was stored:
 *   - partition: which log inside the topic (always 0 here, since there's only one)
 *   - offset:    the record's position in that log (0, 1, 2, ... increasing forever)
 */
@Service
public class EventProducer {

    private static final Logger log = LoggerFactory.getLogger(EventProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;

    public EventProducer(KafkaTemplate<String, String> kafkaTemplate,
                         @Value("${app.topic.name}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public CompletableFuture<SendResult<String, String>> send(String key, String message) {
        log.info("PRODUCER -> sending   key='{}' value='{}' to topic '{}'", key, message, topic);

        // send() is asynchronous: it returns immediately and completes when the broker acknowledges.
        CompletableFuture<SendResult<String, String>> future = kafkaTemplate.send(topic, key, message);

        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("PRODUCER x  failed    key='{}': {}", key, ex.getMessage());
            } else {
                RecordMetadata meta = result.getRecordMetadata();
                log.info("PRODUCER <- stored    key='{}' topic='{}' partition={} offset={}",
                        key, meta.topic(), meta.partition(), meta.offset());
            }
        });

        return future;
    }
}
