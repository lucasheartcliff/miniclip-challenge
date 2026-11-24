package com.miniclip.challenge.batch;

import static org.apache.spark.sql.functions.min;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SaveMode;
import org.apache.spark.sql.SparkSession;

/** Reads the clean topic, computes one day and writes it as Parquet (ADR 0012, 0013). */
public final class BatchJob {

  private BatchJob() {}

  /**
   * Creates a local Spark session set up for the job.
   *
   * @param master Spark master, for example {@code local[*]}
   * @return the session
   */
  public static SparkSession session(String master) {
    return SparkSession.builder()
        .appName("batch-aggregator")
        .master(master)
        .config("spark.sql.session.timeZone", "UTC")
        // Only the partitions of the computed day are replaced (a rerun never duplicates rows).
        .config("spark.sql.sources.partitionOverwriteMode", "dynamic")
        .config("spark.ui.enabled", "false")
        .getOrCreate();
  }

  /**
   * Stops a rerun from replacing a complete result with a partial one. The job reads whatever the
   * topic still holds, and Kafka deletes old records (24 hours in the Compose broker), so
   * recomputing a past day later can see only the end of it. If the day is in the past, its
   * partition already exists and the oldest record of the topic is newer than the start of the day,
   * the job refuses to overwrite it; {@code BATCH_ALLOW_PARTIAL_OVERWRITE=true} overrides that. The
   * check looks at the output folder through the local file system, so it does not apply to a
   * remote output path. The current day is never refused: its data starts when the stack does.
   */
  static void refuseToOverwriteWithIncompleteInput(Dataset<Row> raw, BatchConfig config) {
    Path partition = Path.of(config.outputPath(), "day=" + config.day());
    boolean pastDay = config.day().isBefore(LocalDate.now(ZoneOffset.UTC));
    if (config.allowPartialOverwrite() || !pastDay || !Files.isDirectory(partition)) {
      return;
    }
    Row oldest = raw.agg(min("timestamp")).first();
    long dayStart = config.day().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    if (oldest.isNullAt(0) || oldest.getTimestamp(0).getTime() > dayStart) {
      throw new IllegalStateException(
          "Refusing to overwrite "
              + partition
              + ": Kafka no longer holds the start of "
              + config.day()
              + " (oldest record: "
              + (oldest.isNullAt(0) ? "none" : oldest.getTimestamp(0).toInstant())
              + "), so the new result would be incomplete. Set BATCH_ALLOW_PARTIAL_OVERWRITE=true"
              + " to replace it anyway.");
    }
  }

  /**
   * Runs the job for the day in the configuration.
   *
   * @param spark the session
   * @param config job settings
   * @return the rows written
   */
  public static Dataset<Row> run(SparkSession spark, BatchConfig config) {
    Dataset<Row> raw =
        spark
            .read()
            .format("kafka")
            .option("kafka.bootstrap.servers", config.bootstrapServers())
            .option("subscribe", config.topic())
            .option("startingOffsets", "earliest")
            .option("endingOffsets", "latest")
            .load();
    refuseToOverwriteWithIncompleteInput(raw, config);
    Dataset<Row> result = DailyDistinctUsers.compute(CleanEvents.parse(raw), config.day());
    result.write().mode(SaveMode.Overwrite).partitionBy("day").parquet(config.outputPath());
    return spark.read().parquet(config.outputPath()).filter("day = '" + config.day() + "'");
  }
}
