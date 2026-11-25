package com.miniclip.challenge.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.miniclip.challenge.common.testing.KafkaTestEnv;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.streaming.StreamingQuery;
import org.apache.spark.sql.streaming.Trigger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The country state against a real Kafka (IT-S-6, state kept across restarts). */
class CountryStateIT {

  @TempDir Path dir;

  private static String init(long time, String user, String country) {
    return "{\"event-type\":\"init\",\"time\":"
        + time
        + ",\"user-id\":\""
        + user
        + "\",\"country\":\"XX\",\"country_name\":\""
        + country
        + "\",\"platform\":\"ANDROID\"}";
  }

  private static String purchase(long time, String user, String value) {
    return "{\"event-type\":\"in-app-purchase\",\"time\":"
        + time
        + ",\"user-id\":\""
        + user
        + "\",\"purchase_value\":"
        + value
        + ",\"product-id\":\"p\"}";
  }

  private static String match(long time, String a, String b) {
    return "{\"event-type\":\"match\",\"time\":"
        + time
        + ",\"user-a\":\""
        + a
        + "\",\"user-b\":\""
        + b
        + "\",\"winner\":\""
        + a
        + "\"}";
  }

  private static void publish(String topic, String... events) {
    List<Map.Entry<byte[], byte[]>> records = new ArrayList<>();
    for (String event : events) {
      records.add(
          Map.entry("k".getBytes(StandardCharsets.UTF_8), event.getBytes(StandardCharsets.UTF_8)));
    }
    KafkaTestEnv.send(topic, records);
  }

  /**
   * Runs the enrichment until {@code expected} rows are in the output, then a little longer to
   * catch duplicates, then stops. A periodic trigger is used on purpose: with processing-time state
   * timeouts Spark always schedules one more batch, so {@code Trigger.AvailableNow} never finishes.
   */
  private void runUntil(String topic, long expected) throws Exception {
    Dataset<Row> raw =
        SparkTestSession.get()
            .readStream()
            .format("kafka")
            .option("kafka.bootstrap.servers", KafkaTestEnv.bootstrapServers())
            .option("subscribe", topic)
            .option("startingOffsets", "earliest")
            .load();
    StreamingQuery query =
        CountryEnricher.enrich(StreamEvents.parse(raw), Duration.ofHours(24))
            .toDF()
            .writeStream()
            .format("parquet")
            .option("path", dir.resolve("out").toString())
            .option("checkpointLocation", dir.resolve("checkpoint").toString())
            .outputMode("append")
            .trigger(Trigger.ProcessingTime(500))
            .start();
    try {
      long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
      while (outputCountOrZero() < expected) {
        if (query.exception().isDefined()) {
          throw new IllegalStateException(query.exception().get());
        }
        if (System.nanoTime() > deadline) {
          throw new IllegalStateException(
              "expected " + expected + " rows, found " + outputCountOrZero());
        }
        Thread.sleep(500);
      }
      Thread.sleep(3_000);
    } finally {
      query.stop();
    }
  }

  private long outputCountOrZero() {
    try {
      return outputCount();
    } catch (Exception e) {
      // Spark's AnalysisException ("unable to infer schema") means no file was written yet.
      return 0;
    }
  }

  /** Rows as "kind/user-country". */
  private Set<String> output() {
    return SparkTestSession.get()
        .read()
        .parquet(dir.resolve("out").toString())
        .collectAsList()
        .stream()
        .map(r -> r.getAs("kind") + "/" + r.getAs("countryName") + "/" + r.getAs("amount"))
        .collect(Collectors.toSet());
  }

  private long outputCount() {
    return SparkTestSession.get().read().parquet(dir.resolve("out").toString()).count();
  }

  // IT-S-6: on the first start the state is rebuilt from the init events kept in Kafka
  @Test
  void theFirstStartRebuildsTheStateFromTheInitEventsInKafka() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("state-it");
    publish(
        topic,
        init(1_000, "u1", "BRAZIL"),
        purchase(2_000, "u1", "5.00"),
        purchase(3_000, "ghost", "1.00"),
        match(4_000, "u1", "u2"));

    runUntil(topic, 4);

    assertEquals(4, outputCount());
    Set<String> rows = output();
    assertEquals(
        true, rows.stream().anyMatch(r -> r.startsWith("purchase/BRAZIL/5.0")), rows.toString());
    assertEquals(
        true, rows.stream().anyMatch(r -> r.startsWith("purchase/null/1.0")), rows.toString());
    assertEquals(
        true, rows.stream().anyMatch(r -> r.startsWith("match/BRAZIL/null")), rows.toString());
    assertEquals(
        true, rows.stream().anyMatch(r -> r.startsWith("match/null/null")), rows.toString());
  }

  @Test
  void theMostRecentInitWinsInTheStream() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("state-it");
    publish(
        topic,
        init(1_000, "u1", "BRAZIL"),
        init(2_000, "u1", "JAPAN"),
        purchase(3_000, "u1", "2.00"));

    runUntil(topic, 1);

    assertEquals(1, outputCount());
    assertEquals(true, output().iterator().next().startsWith("purchase/JAPAN/"));
  }

  @Test
  void theStateSurvivesARestartFromTheCheckpoint() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("state-it");
    publish(topic, init(1_000, "u1", "BRAZIL"), purchase(2_000, "u1", "5.00"));
    runUntil(topic, 1);
    assertEquals(1, outputCount());

    // No init this time: the country can only come from the checkpointed state.
    publish(topic, purchase(3_000, "u1", "7.00"));
    runUntil(topic, 2);

    assertEquals(2, outputCount(), "the old events must not be processed twice");
    assertEquals(
        2L,
        SparkTestSession.get()
            .read()
            .parquet(dir.resolve("out").toString())
            .filter("countryName = 'BRAZIL'")
            .count());
  }
}
