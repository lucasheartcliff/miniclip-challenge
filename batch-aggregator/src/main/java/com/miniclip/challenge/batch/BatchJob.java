package com.miniclip.challenge.batch;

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
    Dataset<Row> result = DailyDistinctUsers.compute(CleanEvents.parse(raw), config.day());
    result.write().mode(SaveMode.Overwrite).partitionBy("day").parquet(config.outputPath());
    return spark.read().parquet(config.outputPath()).filter("day = '" + config.day() + "'");
  }
}
