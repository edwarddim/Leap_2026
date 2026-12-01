package com.example.kafkademo.controller;

import com.example.kafkademo.producer.EventProducer;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Simple HTTP endpoints so you can trigger the producer from curl/Postman
 * and watch the consumer pick the events up in the application logs.
 */
@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventProducer producer;

    public EventController(EventProducer producer) {
        this.producer = producer;
    }

    /** Send one event. Example: POST /api/events?key=order-1  body: "Order created" */
    @PostMapping
    public ResponseEntity<Map<String, Object>> sendOne(@RequestParam(defaultValue = "demo-key") String key,
                                                       @RequestBody String message) {
        var result = producer.send(key, message).join();   // wait for the broker's ack so we can return it
        var meta = result.getRecordMetadata();
        return ResponseEntity.ok(Map.of(
                "topic", meta.topic(),
                "partition", meta.partition(),
                "offset", meta.offset(),
                "key", key,
                "value", message));
    }

    /**
     * Send a numbered batch to show ordering on a single partition.
     * Example: POST /api/events/batch?count=5
     * The consumer logs will show Message 1..N with consecutive offsets, in order.
     */
    @PostMapping("/batch")
    public ResponseEntity<Map<String, Object>> sendBatch(@RequestParam(defaultValue = "5") int count) {
        for (int i = 1; i <= count; i++) {
            producer.send("order-" + i, "Message " + i + " of " + count);
        }
        return ResponseEntity.accepted().body(Map.of(
                "sent", count,
                "note", "Check the application logs to see the producer and consumer output"));
    }
}
