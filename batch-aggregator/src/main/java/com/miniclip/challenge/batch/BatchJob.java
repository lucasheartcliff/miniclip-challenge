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
    return process(raw, config);
  }

  /**
   * Computes the day from already-loaded Kafka records and writes it. Separate from {@link #run} so
   * it can be tested without a broker.
   *
   * @param raw records with a {@code value} (the JSON) and a {@code timestamp} (when Kafka got it)
   * @param config job settings
   * @return the rows of the day
   */
  static Dataset<Row> process(Dataset<Row> raw, BatchConfig config) {
    SparkSession spark = raw.sparkSession();
    refuseToOverwriteWithIncompleteInput(raw, config);
    // The result is small (at most countries x platforms rows). It is cached and counted once, so
    // the
    // topic is read a single time and the same rows are written and returned.
    Dataset<Row> result = DailyDistinctUsers.compute(CleanEvents.parse(raw), config.day()).cache();
    if (result.count() == 0) {
      // A day with no events writes no partition at all: an old result of that day would stay in
      // place, and reading back a folder that was never written fails. Recomputing the day means
      // its
      // result is now empty, so the old partition is removed.
      removePartitionOfTheDay(spark, config);
    } else {
      result.write().mode(SaveMode.Overwrite).partitionBy("day").parquet(config.outputPath());
    }
    return result;
  }

  /**
   * Deletes {@code day=YYYY-MM-DD} under the output path, if it exists. Other days are not touched.
   */
  private static void removePartitionOfTheDay(SparkSession spark, BatchConfig config) {
    org.apache.hadoop.fs.Path partition =
        new org.apache.hadoop.fs.Path(config.outputPath(), "day=" + config.day());
    try {
      org.apache.hadoop.fs.FileSystem fs =
          partition.getFileSystem(spark.sparkContext().hadoopConfiguration());
      fs.delete(partition, true);
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException("Cannot remove the old result " + partition, e);
    }
  }
}
