package com.miniclip.challenge.streaming;

import static org.apache.spark.sql.functions.array;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.concat_ws;
import static org.apache.spark.sql.functions.explode;
import static org.apache.spark.sql.functions.from_json;
import static org.apache.spark.sql.functions.lit;

import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/** Reads the clean events (topic {@code game-events-clean}) into columns the job can use. */
public final class StreamEvents {

  /** Revenue is a decimal with two places, never a floating-point number (ADR 0012). */
  static final org.apache.spark.sql.types.DecimalType MONEY = DataTypes.createDecimalType(18, 2);

  /** The fields of a clean event the job needs. */
  static final StructType SCHEMA =
      new StructType()
          .add("event-type", DataTypes.StringType)
          .add("time", DataTypes.LongType)
          .add("user-id", DataTypes.StringType)
          .add("user-a", DataTypes.StringType)
          .add("user-b", DataTypes.StringType)
          .add("country_name", DataTypes.StringType)
          .add("purchase_value", MONEY);

  private StreamEvents() {}

  /**
   * Parses the JSON in the {@code value} column.
   *
   * @param raw a dataset with a {@code value} column, binary (from Kafka) or string
   * @return columns {@code event_type}, {@code time} (epoch ms), {@code user_id}, {@code user_a},
   *     {@code user_b}, {@code country_name} and {@code amount}; unreadable rows have nulls
   */
  public static Dataset<Row> parse(Dataset<Row> raw) {
    return raw.select(from_json(col("value").cast("string"), SCHEMA).as("e"))
        .select(
            col("e.`event-type`").as("event_type"),
            col("e.time").as("time"),
            col("e.`user-id`").as("user_id"),
            col("e.`user-a`").as("user_a"),
            col("e.`user-b`").as("user_b"),
            col("e.country_name").as("country_name"),
            col("e.purchase_value").as("amount"));
  }

  /**
   * Turns parsed events into events seen from one user: an {@code init} and a purchase are one row,
   * a match is one row for each player (both share a match key).
   *
   * @param parsed output of {@link #parse}
   * @return columns named like {@link UserEvent}
   */
  static Dataset<Row> perUser(Dataset<Row> parsed) {
    org.apache.spark.sql.Column none = lit(null).cast("string");
    org.apache.spark.sql.Column noAmount = lit(null).cast(DataTypes.createDecimalType(38, 18));
    Dataset<Row> inits =
        parsed
            .filter(col("event_type").equalTo("init").and(col("user_id").isNotNull()))
            .select(
                col("user_id").as("userId"),
                lit("init").as("eventType"),
                col("time"),
                col("country_name").as("countryName"),
                noAmount.as("amount"),
                none.as("matchKey"));
    Dataset<Row> purchases =
        parsed
            .filter(col("event_type").equalTo("in-app-purchase").and(col("user_id").isNotNull()))
            .select(
                col("user_id").as("userId"),
                lit("purchase").as("eventType"),
                col("time"),
                none.as("countryName"),
                col("amount").cast(DataTypes.createDecimalType(38, 18)).as("amount"),
                none.as("matchKey"));
    Dataset<Row> players =
        parsed
            .filter(
                col("event_type")
                    .equalTo("match")
                    .and(col("user_a").isNotNull())
                    .and(col("user_b").isNotNull()))
            .select(
                explode(array(col("user_a"), col("user_b"))).as("userId"),
                lit("match").as("eventType"),
                col("time"),
                none.as("countryName"),
                noAmount.as("amount"),
                concat_ws("|", col("time"), col("user_a"), col("user_b")).as("matchKey"));
    return inits.unionByName(purchases).unionByName(players);
  }
}
