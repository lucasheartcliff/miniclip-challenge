package com.miniclip.challenge.batch;

import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.from_json;

import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/** Reads the clean events (topic {@code game-events-clean}) into columns the jobs can use. */
public final class CleanEvents {

  /** The fields of a clean event the batch job needs. Other fields are ignored. */
  static final StructType SCHEMA =
      new StructType()
          .add("event-type", DataTypes.StringType)
          .add("time", DataTypes.LongType)
          .add("user-id", DataTypes.StringType)
          .add("country_name", DataTypes.StringType)
          .add("platform", DataTypes.StringType);

  private CleanEvents() {}

  /**
   * Parses the JSON in the {@code value} column.
   *
   * @param raw a dataset with a {@code value} column, binary (from Kafka) or string
   * @return columns {@code event_type}, {@code time} (epoch ms), {@code user_id}, {@code
   *     country_name} and {@code platform}; a row whose value is not valid JSON has nulls
   */
  public static Dataset<Row> parse(Dataset<Row> raw) {
    return raw.select(from_json(col("value").cast("string"), SCHEMA).as("e"))
        .select(
            col("e.`event-type`").as("event_type"),
            col("e.time").as("time"),
            col("e.`user-id`").as("user_id"),
            col("e.country_name").as("country_name"),
            col("e.platform").as("platform"));
  }
}
