package com.miniclip.challenge.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.miniclip.challenge.common.testing.KafkaTestEnv;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The batch job against a real Kafka (IT-B-1 to IT-B-3, CT-4). */
class BatchJobIT {

  private static final LocalDate DAY1 = LocalDate.parse("2026-11-24");
  private static final LocalDate DAY2 = LocalDate.parse("2026-11-25");
  private static final long D1 = Instant.parse("2026-11-24T10:00:00Z").toEpochMilli();
  private static final long D2 = Instant.parse("2026-11-25T10:00:00Z").toEpochMilli();

  @TempDir Path output;

  private static String init(long time, String user, String country, String platform) {
    return "{\"event-type\":\"init\",\"time\":"
        + time
        + ",\"user-id\":\""
        + user
        + "\",\"country\":\"XX\",\"country_name\":\""
        + country
        + "\",\"platform\":\""
        + platform
        + "\"}";
  }

  /** Publishes a fixed set of clean events over two days and returns the topic. */
  private static String publish() {
    String topic = KafkaTestEnv.uniqueTopic("clean-it");
    List<String> events =
        List.of(
            init(D1, "u1", "BRAZIL", "ANDROID"),
            init(D1 + 1, "u1", "BRAZIL", "ANDROID"),
            init(D1 + 2, "u2", "BRAZIL", "ANDROID"),
            init(D1 + 3, "u3", "BRAZIL", "IOS"),
            init(D1 + 4, "u4", "JAPAN", "IOS"),
            init(D2, "u1", "BRAZIL", "ANDROID"),
            init(D2 + 1, "u9", "JAPAN", "ANDROID"),
            "{\"event-type\":\"in-app-purchase\",\"time\":" + D1 + ",\"user-id\":\"u7\"}");
    List<Map.Entry<byte[], byte[]>> records = new ArrayList<>();
    for (String event : events) {
      records.add(
          Map.entry("k".getBytes(StandardCharsets.UTF_8), event.getBytes(StandardCharsets.UTF_8)));
    }
    KafkaTestEnv.send(topic, records);
    return topic;
  }

  private BatchConfig config(String topic, LocalDate day) {
    return new BatchConfig(
        KafkaTestEnv.bootstrapServers(), topic, day, output.resolve("daily").toString());
  }

  private static Set<String> rows(Dataset<Row> result) {
    return result.collectAsList().stream()
        .map(
            r ->
                r.getAs("country_name")
                    + "/"
                    + r.getAs("platform")
                    + "="
                    + r.getAs("distinct_users"))
        .collect(Collectors.toSet());
  }

  // IT-B-1
  @Test
  void readsTheTopicAndWritesTheExpectedRows() {
    String topic = publish();

    Dataset<Row> result = BatchJob.run(SparkTestSession.get(), config(topic, DAY1));

    assertEquals(Set.of("BRAZIL/ANDROID=2", "BRAZIL/IOS=1", "JAPAN/IOS=1"), rows(result));
  }

  // IT-B-2
  @Test
  void runningTheSameDayTwiceLeavesTheSameRows() {
    String topic = publish();
    // Idempotence is what is tested here; the day will be a past day, for which the guard against
    // partial overwrites would otherwise apply (it has its own tests below).
    BatchConfig config = withPartialOverwriteAllowed(config(topic, DAY1));

    BatchJob.run(SparkTestSession.get(), config);
    Dataset<Row> second = BatchJob.run(SparkTestSession.get(), config);

    assertEquals(Set.of("BRAZIL/ANDROID=2", "BRAZIL/IOS=1", "JAPAN/IOS=1"), rows(second));
    assertEquals(
        3,
        SparkTestSession.get().read().parquet(config.outputPath()).count(),
        "a rerun must not duplicate rows");
  }

  // IT-B-3
  @Test
  void runningAnotherDayDoesNotTouchThePartitionOfTheFirst() {
    String topic = publish();
    BatchJob.run(SparkTestSession.get(), config(topic, DAY1));
    File day1Dir = output.resolve("daily").resolve("day=2026-11-24").toFile();
    long before = newestModification(day1Dir);

    BatchJob.run(SparkTestSession.get(), config(topic, DAY2));

    assertEquals(before, newestModification(day1Dir), "the first day's files were rewritten");
    Dataset<Row> all = SparkTestSession.get().read().parquet(config(topic, DAY1).outputPath());
    assertEquals(5, all.count());
    assertEquals(
        Set.of("BRAZIL/ANDROID=1", "JAPAN/ANDROID=1"), rows(all.filter("day = '2026-11-25'")));
  }

  // CT-4
  @Test
  void theParquetSchemaIsTheDocumentedOne() {
    String topic = publish();
    BatchJob.run(SparkTestSession.get(), config(topic, DAY1));

    StructType schema =
        SparkTestSession.get().read().parquet(config(topic, DAY1).outputPath()).schema();

    assertEquals(
        List.of("country_name", "platform", "distinct_users", "day"), List.of(schema.fieldNames()));
    assertEquals(DataTypes.StringType, schema.apply("country_name").dataType());
    assertEquals(DataTypes.StringType, schema.apply("platform").dataType());
    assertEquals(DataTypes.LongType, schema.apply("distinct_users").dataType());
    assertEquals(DataTypes.DateType, schema.apply("day").dataType());
  }

  private static long newestModification(File dir) {
    File[] files = dir.listFiles();
    assertTrue(files != null && files.length > 0, "no files in " + dir);
    long newest = 0;
    for (File file : files) {
      newest = Math.max(newest, file.lastModified());
    }
    return newest;
  }

  private static BatchConfig withPartialOverwriteAllowed(BatchConfig c) {
    return new BatchConfig(c.bootstrapServers(), c.topic(), c.day(), c.outputPath(), true);
  }

  /** The events are on 2020-01-01 but Kafka stamps them with the publishing time (later). */
  private static final LocalDate PAST_DAY = LocalDate.parse("2020-01-01");

  private String publishOnThePastDay() {
    String topic = KafkaTestEnv.uniqueTopic("clean-it");
    long time = Instant.parse("2020-01-01T10:00:00Z").toEpochMilli();
    KafkaTestEnv.send(
        topic,
        List.of(
            Map.entry(
                "k".getBytes(StandardCharsets.UTF_8),
                init(time, "u1", "BRAZIL", "ANDROID").getBytes(StandardCharsets.UTF_8))));
    return topic;
  }

  @Test
  void refusesToOverwriteAPastDayWhenKafkaNoLongerHoldsItsStart() {
    String topic = publishOnThePastDay();
    BatchConfig config = config(topic, PAST_DAY);
    BatchJob.run(SparkTestSession.get(), config); // first computation: nothing to overwrite

    IllegalStateException error =
        org.junit.jupiter.api.Assertions.assertThrows(
            IllegalStateException.class, () -> BatchJob.run(SparkTestSession.get(), config));

    assertTrue(error.getMessage().contains("Refusing to overwrite"), error.getMessage());
    assertEquals(1, SparkTestSession.get().read().parquet(config.outputPath()).count());
  }

  @Test
  void theOverrideLetsARerunReplaceThePastDay() {
    String topic = publishOnThePastDay();
    BatchConfig config = config(topic, PAST_DAY);
    BatchJob.run(SparkTestSession.get(), config);

    Dataset<Row> again = BatchJob.run(SparkTestSession.get(), withPartialOverwriteAllowed(config));

    assertEquals(Set.of("BRAZIL/ANDROID=1"), rows(again));
  }
}
