package com.example.kafkademo.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the topic used by the demo.
 *
 * Spring Boot auto-configures a KafkaAdmin bean. On startup, KafkaAdmin finds every
 * NewTopic bean and creates the topic on the broker if it doesn't already exist.
 *
 * TOPIC     = a named stream of events (like a table name or a folder).
 * PARTITION = an ordered, append-only log inside a topic. With ONE partition,
 *             every message lands in the same log, so consumers see them in
 *             exactly the order they were produced.
 * REPLICAS  = copies of each partition on different brokers. We only run one
 *             broker locally, so replication factor must be 1.
 */
@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic demoTopic(@Value("${app.topic.name}") String topicName,
                              @Value("${app.topic.partitions}") int partitions) {
        return TopicBuilder.name(topicName)
                .partitions(partitions)   // 1 partition
                .replicas(1)              // 1 copy (single local broker)
                .build();
    }
}
