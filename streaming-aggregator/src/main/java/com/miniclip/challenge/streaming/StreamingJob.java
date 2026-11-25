package com.miniclip.challenge.streaming;

import java.util.List;
import java.util.concurrent.TimeoutException;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.streaming.StreamingQuery;
import org.apache.spark.sql.streaming.Trigger;

/**
 * Starts the two per-minute queries on {@code game-events-clean}: the global one and the one by
 * country. Each writes append-only Parquet with its own checkpoint, so a restart resumes where it
 * stopped and never writes a minute twice (ADR 0006, 0012).
 */
public final class StreamingJob {

  /** Folder of the global dataset under the output path. */
  public static final String GLOBAL_DATASET = "minute_global";

  /** Folder of the by-country dataset under the output path. */
  public static final String COUNTRY_DATASET = "minute_by_country";

  private StreamingJob() {}

  /**
   * Creates a local Spark session set up for the job.
   *
   * @param master Spark master, for example {@code local[*]}
   * @param shufflePartitions partitions of every shuffle and state store (fixed by the checkpoint)
   * @return the session
   */
  public static SparkSession session(String master, int shufflePartitions) {
    return SparkSession.builder()
        .appName("streaming-aggregator")
        .master(master)
        .config("spark.sql.session.timeZone", "UTC")
        .config("spark.ui.enabled", "false")
        .config("spark.sql.shuffle.partitions", shufflePartitions)
        .getOrCreate();
  }

  /**
   * Starts both queries.
   *
   * @param spark the session
   * @param config job settings
   * @return the running queries
   * @throws TimeoutException when a query cannot start
   */
  public static List<StreamingQuery> start(SparkSession spark, StreamingConfig config)
      throws TimeoutException {
    Dataset<Row> global = MinuteAggregations.global(parsed(spark, config), config.watermark());
    Dataset<Row> byCountry =
        MinuteAggregations.byCountry(
            CountryEnricher.enrich(parsed(spark, config), config.stateTtl()), config.watermark());
    return List.of(sink(global, config, GLOBAL_DATASET), sink(byCountry, config, COUNTRY_DATASET));
  }

  /** Reads the topic from the earliest offset; after the first start the checkpoint decides. */
  private static Dataset<Row> parsed(SparkSession spark, StreamingConfig config) {
    return StreamEvents.parse(
        spark
            .readStream()
            .format("kafka")
            .option("kafka.bootstrap.servers", config.bootstrapServers())
            .option("subscribe", config.topic())
            .option("startingOffsets", "earliest")
            .option("failOnDataLoss", "false")
            .load());
  }

  private static StreamingQuery sink(Dataset<Row> result, StreamingConfig config, String name)
      throws TimeoutException {
    return result
        .writeStream()
        .queryName(name)
        .format("parquet")
        .outputMode("append")
        .option("path", config.outputPath() + "/" + name)
        .option("checkpointLocation", config.checkpointPath() + "/" + name)
        .trigger(Trigger.ProcessingTime(config.triggerInterval().toMillis()))
        .start();
  }
}
