package com.miniclip.challenge.streaming;

import org.apache.spark.sql.SparkSession;

/** One small local Spark session shared by the tests of the JVM. */
final class SparkTestSession {

  private static SparkSession session;

  private SparkTestSession() {}

  static synchronized SparkSession get() {
    if (session == null) {
      session =
          SparkSession.builder()
              .appName("streaming-aggregator-test")
              .master("local[2]")
              .config("spark.sql.session.timeZone", "UTC")
              .config("spark.sql.shuffle.partitions", "2")
              .config("spark.ui.enabled", "false")
              .getOrCreate();
    }
    return session;
  }
}
