package com.example.kafkademo.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * CONSUMER: reads events from a Kafka topic.
 *
 * @KafkaListener makes Spring start a background thread that continuously "polls"
 * the broker for new records on the topic and calls this method for each one.
 *
 * CONSUMER GROUP: consumers that share a group-id split a topic's partitions between
 * them. Because our topic has ONE partition, only one consumer in the group can be
 * active at a time, and it receives every message in order.
 *
 * OFFSET COMMIT: after processing, the consumer records ("commits") the offset it
 * reached. If the app restarts, it resumes from the last committed offset instead of
 * re-reading everything. Spring commits automatically once this method returns.
 */
@Component
public class EventConsumer {

    private static final Logger log = LoggerFactory.getLogger(EventConsumer.class);

    @KafkaListener(topics = "${app.topic.name}", groupId = "${spring.kafka.consumer.group-id}")
    public void consume(ConsumerRecord<String, String> record) {
        log.info("CONSUMER <= received  key='{}' value='{}' partition={} offset={}",
                record.key(), record.value(), record.partition(), record.offset());

        // Real business logic would go here (save to DB, call a service, etc.).
    }
}
