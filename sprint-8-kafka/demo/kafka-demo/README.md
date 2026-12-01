# Spring Boot Kafka Demo (Single Partition)

A minimal demo of how **producers** write events to a **topic** and how **consumers** read them.
The topic has exactly **one partition**, so every event is stored and consumed in strict order.

## The concepts

```
                 ┌──────────────── Topic: demo-orders ────────────────┐
  Producer  ───► │  Partition 0:  [0] [1] [2] [3] [4] [5] ...  ──►    │ ───►  Consumer
 (KafkaTemplate) │                 offsets, append-only log            │      (@KafkaListener,
                 └─────────────────────────────────────────────────────┘       group: demo-consumer-group)
```

| Term | Meaning | Where in the code |
|---|---|---|
| **Broker** | The Kafka server that stores events | `docker-compose.yml` |
| **Topic** | A named stream of events | `KafkaTopicConfig` (`demo-orders`) |
| **Partition** | An ordered, append-only log inside a topic. One partition = total ordering | `KafkaTopicConfig` (`partitions(1)`) |
| **Record / Event** | A key + value pair written to the topic | `EventProducer.send(key, value)` |
| **Offset** | The record's position in the partition (0, 1, 2…) | logged by the producer and the consumer |
| **Producer** | Writes records to a topic | `EventProducer` (uses `KafkaTemplate`) |
| **Consumer** | Polls the topic and processes records | `EventConsumer` (`@KafkaListener`) |
| **Consumer group** | Consumers sharing a `group-id` split the partitions between them and share committed offsets | `application.yml` (`demo-consumer-group`) |

**Why one partition matters:** Kafka only guarantees order *within* a partition. With one partition,
the consumer sees every message in exactly the order it was produced. The trade-off is that only one
consumer in a group can read at a time, so there is no parallelism.

## Project layout

```
kafka-demo/
├── docker-compose.yml                      # local Kafka broker (KRaft mode, no ZooKeeper)
├── pom.xml
└── src/main/
    ├── java/com/example/kafkademo/
    │   ├── KafkaDemoApplication.java
    │   ├── config/KafkaTopicConfig.java    # creates topic "demo-orders" with 1 partition
    │   ├── producer/EventProducer.java     # KafkaTemplate -> topic, logs partition/offset
    │   ├── consumer/EventConsumer.java     # @KafkaListener, logs partition/offset
    │   └── controller/EventController.java # REST endpoints that trigger the producer
    └── resources/application.yml           # broker address, serializers, group id
```

## Running it

**Prerequisites:** Java 17+, Maven, Docker.

1. Start Kafka:
   ```bash
   docker compose up -d
   ```
2. Start the app:
   ```bash
   mvn spring-boot:run
   ```
   On startup, `KafkaAdmin` creates the `demo-orders` topic with one partition.

3. Produce a single event:
   ```bash
   curl -X POST "http://localhost:8080/api/events?key=order-42" -H "Content-Type: text/plain" -d "Order 42 created"
   ```
   Response:
   ```json
   {"topic":"demo-orders","partition":0,"offset":0,"key":"order-42","value":"Order 42 created"}
   ```

4. Produce a batch to see the ordering:
   ```bash
   curl -X POST "http://localhost:8080/api/events/batch?count=5"
   ```

## What you'll see in the logs

```
PRODUCER -> sending   key='order-1' value='Message 1 of 5' to topic 'demo-orders'
...
PRODUCER <- stored    key='order-1' topic='demo-orders' partition=0 offset=1
PRODUCER <- stored    key='order-2' topic='demo-orders' partition=0 offset=2
...
CONSUMER <= received  key='order-1' value='Message 1 of 5' partition=0 offset=1
CONSUMER <= received  key='order-2' value='Message 2 of 5' partition=0 offset=2
CONSUMER <= received  key='order-3' value='Message 3 of 5' partition=0 offset=3
...
```

Points to make during the demo:
- Every record goes to **partition 0**. Even with different keys, there's nowhere else to go.
- Offsets **increase by one** for each record, and the consumer receives them **in the same order**.
- The producer and consumer are **decoupled**: the producer doesn't know who reads the data, and the
  consumer doesn't know who wrote it. They only share the topic name.

## Experiments to try

**1. Offsets survive a restart.** Stop the app, produce nothing, and start it again. The consumer does
*not* re-read old messages, because its group committed its offset. Produce new events, and the offsets
continue from where they left off.

**2. Replay from the beginning with a new group.** Change `spring.kafka.consumer.group-id` to
`demo-consumer-group-2` and restart. Because `auto-offset-reset: earliest` applies to a group with no
committed offset, the new group reads **every** message from offset 0. Kafka keeps the events after
they're consumed. Consuming doesn't delete them.

**3. Two app instances, one partition.** Run a second copy on another port:
```bash
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081
```
Both instances are in the same group, but there's only one partition, so only **one** instance receives
messages. The other sits idle as a standby and takes over if the first stops (watch for a rebalance).

**4. Inspect the topic with Kafka's CLI tools:**
```bash
# Topic details: shows PartitionCount: 1
docker exec -it kafka /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server localhost:9092 --describe --topic demo-orders

# Read everything in the topic from the start, with keys
docker exec -it kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic demo-orders --from-beginning \
  --property print.key=true --property print.offset=true

# The consumer group's committed offset and lag
docker exec -it kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --describe --group demo-consumer-group
```

## Cleanup

```bash
docker compose down
```
