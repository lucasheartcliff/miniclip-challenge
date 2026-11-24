package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.json.EventJson;
import com.miniclip.challenge.common.schema.EventSchemaValidator;
import com.miniclip.challenge.common.testing.KafkaTestEnv;
import java.time.Clock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

/** The generator against a real Kafka broker (IT-G-1 to IT-G-3, CT-1, NF-5 in small). */
class GeneratorServiceIT {

  private static final double RATE = 5000;
  private static final long RUN_NANOS = 4_000_000_000L;

  /** Runs the generator for a few seconds against the shared broker. */
  private static String runGenerator(String topic) throws Exception {
    try (KafkaEventSink sink =
        new KafkaEventSink(KafkaEventSink.newProducer(KafkaTestEnv.bootstrapServers()), topic)) {
      // The deadline starts here: creating the sink may have started the broker container.
      long deadline = System.nanoTime() + RUN_NANOS;
      long emitted =
          new EventLoop(
                  new GameSimulator(GeneratorConfig.defaults(), Clock.systemUTC()),
                  sink,
                  RATE,
                  System::nanoTime,
                  LockSupport::parkNanos)
              .run(() -> System.nanoTime() < deadline);
      sink.close();
      return "emitted=" + emitted + " " + sink.counters() + " lastError=" + sink.lastError();
    }
  }

  private static List<ConsumerRecord<byte[], byte[]>> generateAndRead(String topic)
      throws Exception {
    String outcome = runGenerator(topic);
    List<ConsumerRecord<byte[], byte[]>> records = KafkaTestEnv.readAll(topic);
    assertFalse(records.isEmpty(), "nothing reached " + topic + ": " + outcome);
    return records;
  }

  @Test
  void eventsReachTheTopicSchemaValidAndKeyedByUserAtTheTargetRate() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("gen-it1");
    EventSchemaValidator validator = EventSchemaValidator.fromClasspath();

    List<ConsumerRecord<byte[], byte[]>> records = generateAndRead(topic);

    double expected = RATE * RUN_NANOS / 1e9;
    assertTrue(
        records.size() >= expected * 0.8, "got " + records.size() + ", expected ~" + expected);
    for (ConsumerRecord<byte[], byte[]> record : records) {
      JsonNode tree = EventJson.readTree(record.value());
      assertTrue(validator.validate(tree).isValid(), tree.toString());
      String user =
          tree.has("user-id") ? tree.get("user-id").asText() : tree.get("user-a").asText();
      assertEquals(user, new String(record.key()));
    }
  }

  @Test
  void theFirstRecordOfEveryUserInItsPartitionIsAnInit() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("gen-it2");

    List<ConsumerRecord<byte[], byte[]>> records = generateAndRead(topic);

    Map<String, Boolean> sawInit = new HashMap<>();
    Set<Integer> partitions = new HashSet<>();
    for (ConsumerRecord<byte[], byte[]> record : records) {
      partitions.add(record.partition());
      String user = new String(record.key());
      boolean isInit = EventJson.readTree(record.value()).get("event-type").asText().equals("init");
      if (!sawInit.containsKey(user)) {
        assertTrue(isInit, "first record of " + user + " was not an init");
        sawInit.put(user, true);
      }
    }
    assertTrue(
        partitions.size() > 1,
        "records must spread over several partitions, used "
            + partitions
            + " of "
            + KafkaTestEnv.partitionCount(topic)
            + " ("
            + records.size()
            + " records)");
    assertFalse(sawInit.isEmpty());
  }

  @Test
  void theTopicIsCreatedAutomatically() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("gen-it3");
    assertFalse(KafkaTestEnv.topicExists(topic));

    runGenerator(topic);

    assertTrue(KafkaTestEnv.topicExists(topic));
    assertEquals(6, KafkaTestEnv.partitionCount(topic));
  }
}
