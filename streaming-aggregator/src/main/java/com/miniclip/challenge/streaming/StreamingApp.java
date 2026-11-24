package com.miniclip.challenge.streaming;

import com.miniclip.challenge.common.log.JsonLog;
import java.time.Clock;
import java.util.Map;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.streaming.StreamingQueryException;

/** Entry point of the streaming job: runs until stopped. */
public final class StreamingApp {

  private StreamingApp() {}

  /**
   * Runs the job.
   *
   * @param args ignored; settings come from environment variables
   * @throws Exception when a query fails
   */
  public static void main(String[] args) throws Exception {
    JsonLog log = new JsonLog(System.out, Clock.systemUTC(), "streaming-aggregator");
    StreamingConfig config = StreamingConfig.fromEnv(System.getenv());
    log.info(
        "starting",
        Map.of(
            "topic", config.topic(),
            "watermarkSeconds", config.watermark().toSeconds(),
            "stateTtlHours", config.stateTtl().toHours()));
    SparkSession spark =
        StreamingJob.session(
            System.getenv().getOrDefault("SPARK_MASTER", "local[*]"), config.shufflePartitions());
    spark.streams().addListener(new ProgressLogger(log));
    StreamingJob.start(spark, config);
    try {
      spark.streams().awaitAnyTermination();
    } catch (StreamingQueryException e) {
      log.warn("query failed", Map.of("error", String.valueOf(e.getMessage())));
      throw e;
    } finally {
      spark.stop();
    }
  }
}
