package com.miniclip.challenge.streaming;

import static org.apache.spark.sql.functions.array;
import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.concat_ws;
import static org.apache.spark.sql.functions.explode;
import static org.apache.spark.sql.functions.from_json;
import static org.apache.spark.sql.functions.lit;
import static org.apache.spark.sql.functions.when;

import com.miniclip.challenge.common.event.CleanEventContract;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/** Reads the clean events (topic {@code game-events-clean}) into columns the job can use. */
public final class StreamEvents {

  /**
   * Money is kept exactly as sent and never rounded (ADR 0024). Rounding and formatting belong to
   * the presentation layer, outside this system. Sums and revenue columns use 20 integer digits and
   * 18 decimals.
   */
  static final org.apache.spark.sql.types.DecimalType MONEY = DataTypes.createDecimalType(38, 18);

  /**
   * What a single {@code purchase_value} is read as: 10 integer digits and 18 decimals. It is
   * narrower than {@link #MONEY} on purpose, so the sum of a minute has 10 digits of headroom. With
   * 20 integer digits on input, two large values would overflow the sum, which fails under Spark's
   * ANSI mode and would make the job fail again on the same offset after every restart. A value
   * with more than 10 integer digits (ten billion) is read as missing.
   */
  static final org.apache.spark.sql.types.DecimalType PURCHASE_VALUE =
      DataTypes.createDecimalType(28, 18);

  /** The fields of a clean event the job needs. */
  static final StructType SCHEMA =
      new StructType()
          .add(CleanEventContract.EVENT_TYPE, DataTypes.StringType)
          .add(CleanEventContract.TIME, DataTypes.LongType)
          .add(CleanEventContract.USER_ID, DataTypes.StringType)
          .add(CleanEventContract.USER_A, DataTypes.StringType)
          .add(CleanEventContract.USER_B, DataTypes.StringType)
          .add(CleanEventContract.COUNTRY_NAME, DataTypes.StringType)
          .add(CleanEventContract.PURCHASE_VALUE, PURCHASE_VALUE);

  /**
   * Latest event time the job accepts, 9999-12-31T23:59:59.999Z in epoch milliseconds. The schema
   * only requires {@code time >= 0}, so {@code 9223372036854775807} is a valid event; turning it
   * into a timestamp overflows ({@code ArithmeticException}) and would make the job fail again on
   * the same offset after every restart. An event outside the range is ignored.
   */
  static final long MAX_EVENT_TIME_MS = 253_402_300_799_999L;

  private StreamEvents() {}

  /** A field of the parsed event, quoted because clean field names contain dashes. */
  private static Column field(String name) {
    return col("e.`" + name + "`");
  }

  /**
   * Parses the JSON in the {@code value} column.
   *
   * @param raw a dataset with a {@code value} column, binary (from Kafka) or string
   * @return columns {@code event_type}, {@code time} (epoch ms), {@code user_id}, {@code user_a},
   *     {@code user_b}, {@code country_name} and {@code amount}; unreadable rows have nulls, and so
   *     does {@code time} when it is outside 0 to {@link #MAX_EVENT_TIME_MS}
   */
  public static Dataset<Row> parse(Dataset<Row> raw) {
    return raw.select(from_json(col("value").cast("string"), SCHEMA).as("e"))
        .select(
            field(CleanEventContract.EVENT_TYPE).as("event_type"),
            when(
                    field(CleanEventContract.TIME).between(0L, MAX_EVENT_TIME_MS),
                    field(CleanEventContract.TIME))
                .as("time"),
            field(CleanEventContract.USER_ID).as("user_id"),
            field(CleanEventContract.USER_A).as("user_a"),
            field(CleanEventContract.USER_B).as("user_b"),
            field(CleanEventContract.COUNTRY_NAME).as("country_name"),
            field(CleanEventContract.PURCHASE_VALUE).as("amount"));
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
    org.apache.spark.sql.Column noAmount = lit(null).cast(MONEY);
    Dataset<Row> inits =
        parsed
            .filter(
                col("event_type")
                    .equalTo("init")
                    .and(col("user_id").isNotNull())
                    .and(col("time").isNotNull()))
            .select(
                col("user_id").as("userId"),
                lit("init").as("eventType"),
                col("time"),
                col("country_name").as("countryName"),
                noAmount.as("amount"),
                none.as("matchKey"));
    Dataset<Row> purchases =
        parsed
            .filter(
                col("event_type")
                    .equalTo("in-app-purchase")
                    .and(col("user_id").isNotNull())
                    .and(col("time").isNotNull()))
            .select(
                col("user_id").as("userId"),
                lit("purchase").as("eventType"),
                col("time"),
                none.as("countryName"),
                col("amount").cast(MONEY).as("amount"),
                none.as("matchKey"));
    Dataset<Row> players =
        parsed
            .filter(
                col("event_type")
                    .equalTo("match")
                    .and(col("user_a").isNotNull())
                    .and(col("user_b").isNotNull())
                    .and(col("time").isNotNull()))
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
