package com.miniclip.challenge.streaming;

import static org.apache.spark.sql.functions.coalesce;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.collect_set;
import static org.apache.spark.sql.functions.expr;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.size;
import static org.apache.spark.sql.functions.sum;
import static org.apache.spark.sql.functions.timestamp_millis;
import static org.apache.spark.sql.functions.when;
import static org.apache.spark.sql.functions.window;

import java.time.Duration;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;

/**
 * The per-minute aggregations of the Pro level. A minute is a UTC minute of the event time, never
 * of the processing clock (ADR 0010). The watermark makes a row final once it is written: a window
 * is emitted only when the watermark has passed its end, and events later than that are dropped.
 *
 * <p>Exact distinct users cannot be computed with {@code count(distinct)} on a stream, so each
 * minute keeps the set of users seen ({@code collect_set}); its size is the count. A minute at 5000
 * events/s holds at most the user pool in that set, which fits in memory.
 */
public final class MinuteAggregations {

  private static final String ONE_MINUTE = "1 minute";

  private MinuteAggregations() {}

  /**
   * Purchases, revenue and distinct users per minute, for all countries.
   *
   * <p>Distinct users are every user in an {@code init} or a purchase, and both players of every
   * match, so {@code user-b} counts even when its post-match info is absent (ADR 0011).
   *
   * @param parsed output of {@link StreamEvents#parse}
   * @param watermark how late an event may be and still be counted
   * @return columns {@code minute} (timestamp), {@code purchases} (long), {@code revenue} (decimal
   *     38,18, exact and never rounded) and {@code distinct_users} (long)
   */
  public static Dataset<Row> global(Dataset<Row> parsed, Duration watermark) {
    Column users =
        when(col("event_type").equalTo("match"), expr("array(user_a, user_b)"))
            .otherwise(expr("array(user_id)"));
    Dataset<Row> perUser =
        parsed
            .filter(
                col("time")
                    .isNotNull()
                    .and(col("event_type").isin("init", "in-app-purchase", "match")))
            .select(
                timestamp_millis(col("time")).as("event_time"),
                col("event_type"),
                col("amount"),
                org.apache.spark.sql.functions.explode(users).as("user"))
            .filter(col("user").isNotNull());
    return perUser
        .withWatermark("event_time", seconds(watermark))
        .groupBy(window(col("event_time"), ONE_MINUTE))
        .agg(
            sum(when(col("event_type").equalTo("in-app-purchase"), lit(1L)).otherwise(lit(0L)))
                .as("purchases"),
            coalesce(sum(col("amount")), lit(0)).cast(StreamEvents.MONEY).as("revenue"),
            size(collect_set(col("user"))).cast("long").as("distinct_users"))
        .select(
            col("window.start").as("minute"),
            col("purchases"),
            col("revenue"),
            col("distinct_users"));
  }

  /**
   * Revenue and matches per minute and country, using the country of each user.
   *
   * <p>A match counts once for the country of each of its players, and once when both are from the
   * same country. Purchases and matches of users with no known country are left out, and no
   * placeholder country is invented (ADR 0008).
   *
   * @param enriched output of {@link CountryEnricher#enrich}
   * @param watermark how late an event may be and still be counted
   * @return columns {@code minute} (timestamp), {@code country_name}, {@code revenue} (decimal
   *     38,18, exact and never rounded) and {@code matches} (long)
   */
  public static Dataset<Row> byCountry(Dataset<EnrichedEvent> enriched, Duration watermark) {
    return enriched
        .toDF()
        .filter(col("countryName").isNotNull())
        .withWatermark("eventTime", seconds(watermark))
        .groupBy(window(col("eventTime"), ONE_MINUTE), col("countryName"))
        .agg(
            coalesce(sum(col("amount")), lit(0)).cast(StreamEvents.MONEY).as("revenue"),
            size(collect_set(when(col("kind").equalTo("match"), col("matchKey"))))
                .cast("long")
                .as("matches"))
        .select(
            col("window.start").as("minute"),
            col("countryName").as("country_name"),
            col("revenue"),
            col("matches"));
  }

  private static String seconds(Duration duration) {
    return duration.toSeconds() + " seconds";
  }
}
