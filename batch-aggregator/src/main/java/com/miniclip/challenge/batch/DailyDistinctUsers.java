package com.miniclip.challenge.batch;

import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.countDistinct;
import static org.apache.spark.sql.functions.lit;

import java.time.LocalDate;
import java.time.ZoneOffset;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/**
 * Number of distinct users per day, country and platform (ADR 0011).
 *
 * <p>Only {@code init} events count, because only they carry the country and the platform. A user
 * with several {@code init} in the day counts once per {@code (country_name, platform)} pair, so
 * the rows can overlap. A day is a UTC day.
 */
public final class DailyDistinctUsers {

  private DailyDistinctUsers() {}

  /**
   * Computes the result of one day.
   *
   * @param events parsed clean events, see {@link CleanEvents#parse}
   * @param day the UTC day to compute
   * @return columns {@code day} (date), {@code country_name}, {@code platform}, {@code
   *     distinct_users} (long); empty when the day has no {@code init}
   */
  public static Dataset<Row> compute(Dataset<Row> events, LocalDate day) {
    long start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    long end = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    return events
        .filter(
            col("event_type")
                .equalTo("init")
                .and(col("time").geq(start))
                .and(col("time").lt(end))
                .and(col("user_id").isNotNull())
                .and(col("country_name").isNotNull())
                .and(col("platform").isNotNull()))
        .groupBy("country_name", "platform")
        .agg(countDistinct("user_id").as("distinct_users"))
        .withColumn("day", lit(java.sql.Date.valueOf(day)))
        .select("day", "country_name", "platform", "distinct_users");
  }
}
