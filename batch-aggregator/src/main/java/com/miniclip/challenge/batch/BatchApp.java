package com.miniclip.challenge.batch;

import com.miniclip.challenge.common.log.JsonLog;
import java.time.Clock;
import java.util.Map;
import org.apache.spark.sql.SparkSession;

/** Entry point of the batch job: computes one UTC day and exits. */
public final class BatchApp {

  private BatchApp() {}

  /**
   * Runs the job.
   *
   * @param args ignored; settings come from environment variables
   */
  public static void main(String[] args) {
    Clock clock = Clock.systemUTC();
    JsonLog log = new JsonLog(System.out, clock, "batch-aggregator");
    BatchConfig config = BatchConfig.fromEnv(System.getenv(), clock);
    log.info("starting", Map.of("day", config.day().toString(), "topic", config.topic()));
    SparkSession spark = BatchJob.session(System.getenv().getOrDefault("SPARK_MASTER", "local[*]"));
    try {
      long rows = BatchJob.run(spark, config).count();
      log.info(
          "done",
          Map.of("day", config.day().toString(), "rows", rows, "output", config.outputPath()));
    } finally {
      spark.stop();
    }
  }
}
