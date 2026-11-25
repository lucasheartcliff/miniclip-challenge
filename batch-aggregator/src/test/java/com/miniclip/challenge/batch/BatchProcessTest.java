package com.miniclip.challenge.batch;

import static org.apache.spark.sql.functions.lit;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Encoders;
import org.apache.spark.sql.Row;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The batch write logic without Kafka: edge cases of an empty day found by the QA review. */
class BatchProcessTest {

  private static final LocalDate DAY = LocalDate.parse("2026-11-24");
  private static final long NOON = Instant.parse("2026-11-24T12:00:00Z").toEpochMilli();

  @TempDir Path output;

  private static String init(String user, String country) {
    return "{\"event-type\":\"init\",\"time\":"
        + NOON
        + ",\"user-id\":\""
        + user
        + "\",\"country\":\"XX\",\"country_name\":\""
        + country
        + "\",\"platform\":\"ANDROID\"}";
  }

  /** Records as Kafka would deliver them: a value and the time Kafka got them. */
  private static Dataset<Row> records(String... json) {
    return SparkTestSession.get()
        .createDataset(Arrays.asList(json), Encoders.STRING())
        .toDF("value")
        .withColumn("timestamp", lit(Timestamp.from(Instant.parse("2026-11-24T13:00:00Z"))));
  }

  private BatchConfig config() {
    return new BatchConfig("unused", "unused", DAY, output.resolve("daily").toString(), true);
  }

  private long rowsOnDisk() {
    try {
      return SparkTestSession.get().read().parquet(config().outputPath()).count();
    } catch (Exception e) {
      return 0; // no Parquet file at all
    }
  }

  @Test
  void aFirstRunForADayWithNoEventsDoesNotFail() {
    Dataset<Row> result = BatchJob.process(records(), config());

    assertEquals(0, result.count());
  }

  @Test
  void rerunningADayThatNowHasNoEventsReplacesItsOldResultWithNothing() {
    BatchJob.process(records(init("u1", "BRAZIL"), init("u2", "BRAZIL")), config());
    assertEquals(1, rowsOnDisk());

    // The day is recomputed and its events are gone: the stored result must not stay as it was.
    BatchJob.process(records(), config());

    assertEquals(0, rowsOnDisk(), "the old result of the day was left in place");
  }

  @Test
  void anEmptyRerunDoesNotTouchTheOtherDays() {
    BatchConfig other =
        new BatchConfig("unused", "unused", DAY.plusDays(1), config().outputPath(), true);
    BatchJob.process(
        records(
            init("u1", "BRAZIL").replace(String.valueOf(NOON), String.valueOf(NOON + 86_400_000L))),
        other);
    BatchJob.process(records(init("u2", "JAPAN")), config());

    BatchJob.process(records(), config()); // day 1 becomes empty

    List<Row> left = SparkTestSession.get().read().parquet(config().outputPath()).collectAsList();
    assertEquals(1, left.size());
    assertEquals("BRAZIL", left.get(0).getAs("country_name"));
  }
}
