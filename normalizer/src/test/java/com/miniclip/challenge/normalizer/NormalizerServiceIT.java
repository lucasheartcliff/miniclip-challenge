package com.miniclip.challenge.normalizer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.miniclip.challenge.common.json.EventJson;
import com.miniclip.challenge.common.schema.EventSchemaValidator;
import com.miniclip.challenge.common.testing.KafkaTestEnv;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.streams.KafkaStreams;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The normalizer against a real Kafka broker (IT-N-1 to IT-N-6, CT-2). */
class NormalizerServiceIT {

  private final List<KafkaStreams> running = new ArrayList<>();

  /** Topic names of one test, so tests do not see each other's records. */
  private record Topics(String raw, String clean, String unknown, String appId) {
    static Topics unique() throws Exception {
      String id = Long.toString(System.nanoTime());
      Topics topics = new Topics("raw-" + id, "clean-" + id, "unknown-" + id, "norm-" + id);
      KafkaTestEnv.createTopic(topics.raw(), 6);
      KafkaTestEnv.createTopic(topics.clean(), 6);
      KafkaTestEnv.createTopic(topics.unknown(), 6);
      return topics;
    }
  }

  @AfterEach
  void stopApps() {
    running.forEach(s -> s.close(Duration.ofSeconds(10)));
  }

  private KafkaStreams start(Topics topics) throws Exception {
    return start(topics, null, null);
  }

  private KafkaStreams start(Topics topics, Path rulesFile, Path mappingsDir) throws Exception {
    AppConfig config =
        new AppConfig(
            KafkaTestEnv.bootstrapServers(),
            topics.raw(),
            topics.clean(),
            topics.unknown(),
            3,
            rulesFile,
            mappingsDir);
    KafkaStreams streams = StreamsRunner.create(config, topics.appId(), new RoutingStats());
    running.add(streams);
    streams.start();
    long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
    while (streams.state() != KafkaStreams.State.RUNNING) {
      if (System.nanoTime() > deadline) {
        throw new IllegalStateException("normalizer did not reach RUNNING: " + streams.state());
      }
      Thread.sleep(200);
    }
    return streams;
  }

  private static void send(Topics topics, String key, String value) {
    KafkaTestEnv.send(
        topics.raw(),
        List.of(
            Map.entry(
                key.getBytes(StandardCharsets.UTF_8), value.getBytes(StandardCharsets.UTF_8))));
  }

  /** Reads a topic until it holds at least {@code count} records. */
  private static List<ConsumerRecord<byte[], byte[]>> awaitRecords(String topic, int count)
      throws Exception {
    long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
    List<ConsumerRecord<byte[], byte[]>> records = KafkaTestEnv.readAll(topic);
    while (records.size() < count) {
      if (System.nanoTime() > deadline) {
        throw new IllegalStateException(
            "expected " + count + " records in " + topic + ", found " + records.size());
      }
      Thread.sleep(500);
      records = KafkaTestEnv.readAll(topic);
    }
    return records;
  }

  private static String reason(ConsumerRecord<byte[], byte[]> record) {
    return new String(record.headers().lastHeader("reason").value(), StandardCharsets.UTF_8);
  }

  private static String init(int id, String country, String platform) {
    return "{\"event-type\":\"init\",\"time\":"
        + id
        + ",\"user-id\":\"u"
        + id
        + "\",\"country\":\""
        + country
        + "\",\"platform\":\""
        + platform
        + "\"}";
  }

  // IT-N-1
  @Test
  void aRawEventArrivesCleanedOnTheCleanTopic() throws Exception {
    Topics topics = Topics.unique();
    start(topics);

    send(topics, "u1", init(1, "BR", "android"));

    ConsumerRecord<byte[], byte[]> out = awaitRecords(topics.clean(), 1).get(0);
    JsonNode event = EventJson.readTree(out.value());
    assertEquals("ANDROID", event.get("platform").asText());
    assertEquals("BR", event.get("country").asText());
    assertEquals("BRAZIL", event.get("country_name").asText());
    assertEquals("u1", new String(out.key(), StandardCharsets.UTF_8));
    assertTrue(KafkaTestEnv.readAll(topics.unknown()).isEmpty());
  }

  // IT-N-7
  @Test
  void rulesAndMappingsMountedAtDeployTimeAreUsed(@TempDir Path dir) throws Exception {
    Path mappings = Files.createDirectories(dir.resolve("mappings"));
    Files.writeString(mappings.resolve("countries.csv"), "code,name\nBR,BRASIL\n");
    Files.writeString(mappings.resolve("products.csv"), "code,name\ncue-1,GOLD CUE\n");
    try (InputStream shipped =
        getClass().getClassLoader().getResourceAsStream("quality-rules.json")) {
      ObjectNode rules = (ObjectNode) EventJson.readTree(shipped.readAllBytes());
      ((ArrayNode) rules.get("rules"))
          .add(
              EventJson.readTree(
                  ("{\"field\":\"product-id\",\"events\":[\"in-app-purchase\"],"
                          + "\"transformation\":\"map-id\",\"mapping\":\"products\","
                          + "\"new-field\":true,\"target\":\"product_name\"}")
                      .getBytes(StandardCharsets.UTF_8)));
      Files.writeString(dir.resolve("rules.json"), rules.toString());
    }
    Topics topics = Topics.unique();
    start(topics, dir.resolve("rules.json"), mappings);

    send(topics, "u1", init(1, "BR", "android"));
    send(
        topics,
        "u2",
        "{\"event-type\":\"in-app-purchase\",\"time\":2,\"purchase_value\":1.5,"
            + "\"user-id\":\"u2\",\"product-id\":\"cue-1\"}");

    List<JsonNode> clean =
        awaitRecords(topics.clean(), 2).stream()
            .map(record -> EventJson.readTree(record.value()))
            .toList();
    assertTrue(
        clean.stream().anyMatch(e -> "BRASIL".equals(e.path("country_name").asText())),
        clean.toString());
    assertTrue(
        clean.stream().anyMatch(e -> "GOLD CUE".equals(e.path("product_name").asText())),
        clean.toString());
  }

  // IT-N-2
  @Test
  void anUnmappedIdArrivesUnchangedOnUnknownWithTheReason() throws Exception {
    Topics topics = Topics.unique();
    start(topics);
    String payload = init(1, "ZZ", "android");

    send(topics, "u1", payload);

    ConsumerRecord<byte[], byte[]> out = awaitRecords(topics.unknown(), 1).get(0);
    assertArrayEquals(payload.getBytes(StandardCharsets.UTF_8), out.value());
    assertEquals("unmapped-id", reason(out));
    assertTrue(KafkaTestEnv.readAll(topics.clean()).isEmpty());
  }

  // IT-N-3
  @Test
  void aSchemaInvalidEventGoesToUnknown() throws Exception {
    Topics topics = Topics.unique();
    start(topics);

    send(topics, "u1", "{\"event-type\":\"init\",\"time\":1,\"user-id\":\"u1\"}");

    assertEquals("schema-invalid", reason(awaitRecords(topics.unknown(), 1).get(0)));
    assertTrue(KafkaTestEnv.readAll(topics.clean()).isEmpty());
  }

  // IT-N-4
  @Test
  void bytesThatAreNotJsonDoNotStopTheApplication() throws Exception {
    Topics topics = Topics.unique();
    KafkaStreams streams = start(topics);

    send(topics, "k", "this is {not json");
    send(topics, "u2", init(2, "US", "ios"));

    assertEquals("malformed", reason(awaitRecords(topics.unknown(), 1).get(0)));
    assertEquals(1, awaitRecords(topics.clean(), 1).size());
    assertEquals(KafkaStreams.State.RUNNING, streams.state());
  }

  /** The 300-event mix: which ones are valid, unmappable, schema-invalid or garbage. */
  private static String mixed(int i) {
    if (i % 11 == 0) {
      return "garbage-" + i;
    }
    if (i % 7 == 0) {
      return "{\"event-type\":\"init\",\"time\":" + i + "}";
    }
    if (i % 5 == 0) {
      return init(i, "QQ", "android");
    }
    return init(i, i % 2 == 0 ? "BR" : "US", i % 3 == 0 ? "ios" : "android");
  }

  private static int timeOf(byte[] value) {
    JsonNode node = EventJson.readTree(value);
    return node.get("time").asInt();
  }

  // IT-N-5 and CT-2
  @Test
  void everyEventGoesToExactlyOneTopicAndCleanEventsMatchTheCleanContract() throws Exception {
    Topics topics = Topics.unique();
    List<Map.Entry<byte[], byte[]>> batch = new ArrayList<>();
    Set<Integer> expectedUnknown = new HashSet<>();
    Set<Integer> expectedClean = new HashSet<>();
    for (int i = 1; i <= 300; i++) {
      String payload = mixed(i);
      batch.add(
          Map.entry(
              ("u" + i).getBytes(StandardCharsets.UTF_8),
              payload.getBytes(StandardCharsets.UTF_8)));
      (i % 11 == 0 || i % 7 == 0 || i % 5 == 0 ? expectedUnknown : expectedClean).add(i);
    }
    KafkaTestEnv.send(topics.raw(), batch);
    start(topics);

    List<ConsumerRecord<byte[], byte[]>> clean = awaitRecords(topics.clean(), expectedClean.size());
    List<ConsumerRecord<byte[], byte[]>> unknown =
        awaitRecords(topics.unknown(), expectedUnknown.size());

    assertEquals(expectedClean.size(), clean.size());
    assertEquals(expectedUnknown.size(), unknown.size());
    Set<Integer> cleanIds = new HashSet<>();
    EventSchemaValidator validator = EventSchemaValidator.fromClasspath();
    for (ConsumerRecord<byte[], byte[]> record : clean) {
      assertTrue(cleanIds.add(timeOf(record.value())), "duplicate in clean");
      ObjectNode event = (ObjectNode) EventJson.readTree(record.value());
      // CT-2: platform upper-case, user-id a string, country_name present, and apart from
      // country_name the event is still a valid raw event.
      assertEquals(event.get("platform").asText().toUpperCase(), event.get("platform").asText());
      assertTrue(event.get("user-id").isTextual());
      assertTrue(event.has("country_name"));
      event.remove("country_name");
      assertTrue(validator.validate(event).isValid(), event.toString());
    }
    assertEquals(expectedClean, cleanIds);
    Set<Integer> unknownIds = new HashSet<>();
    for (ConsumerRecord<byte[], byte[]> record : unknown) {
      String text = new String(record.value(), StandardCharsets.UTF_8);
      int id =
          Integer.parseInt(
              text.startsWith("garbage-") ? text.substring(8) : timeOf(record.value()) + "");
      assertTrue(unknownIds.add(id), "duplicate in unknown");
    }
    assertEquals(expectedUnknown, unknownIds);
    cleanIds.retainAll(unknownIds);
    assertTrue(cleanIds.isEmpty(), "events on both topics: " + cleanIds);
  }

  // IT-N-6
  @Test
  void restartingTheApplicationMidBatchProducesNoDuplicates() throws Exception {
    Topics topics = Topics.unique();
    int total = 3000;
    List<Map.Entry<byte[], byte[]>> batch = new ArrayList<>();
    for (int i = 1; i <= total; i++) {
      batch.add(
          Map.entry(
              ("u" + i).getBytes(StandardCharsets.UTF_8),
              init(i, "BR", "android").getBytes(StandardCharsets.UTF_8)));
    }
    KafkaTestEnv.send(topics.raw(), batch);

    KafkaStreams first = start(topics);
    awaitRecords(topics.clean(), 50);
    first.close(Duration.ofSeconds(20));
    running.remove(first);

    start(topics);
    List<ConsumerRecord<byte[], byte[]>> clean = awaitRecords(topics.clean(), total);

    Set<Integer> ids = new HashSet<>();
    for (ConsumerRecord<byte[], byte[]> record : clean) {
      assertTrue(ids.add(timeOf(record.value())), "duplicate event " + timeOf(record.value()));
    }
    assertEquals(total, ids.size());
    assertEquals(total, clean.size());
  }
}
