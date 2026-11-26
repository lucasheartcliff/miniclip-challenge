package com.miniclip.challenge.batch;

import static org.apache.spark.sql.functions.col;
import static org.apache.spark.sql.functions.from_json;

import com.miniclip.challenge.common.event.CleanEventContract;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;

/** Reads the clean events (topic {@code game-events-clean}) into columns the jobs can use. */
public final class CleanEvents {

  /** The fields of a clean event the batch job needs. Other fields are ignored. */
  static final StructType SCHEMA =
      new StructType()
          .add(CleanEventContract.EVENT_TYPE, DataTypes.StringType)
          .add(CleanEventContract.TIME, DataTypes.LongType)
          .add(CleanEventContract.USER_ID, DataTypes.StringType)
          .add(CleanEventContract.COUNTRY_NAME, DataTypes.StringType)
          .add(CleanEventContract.PLATFORM, DataTypes.StringType);

  private CleanEvents() {}

  /** A field of the parsed event, quoted because clean field names contain dashes. */
  private static Column field(String name) {
    return col("e.`" + name + "`");
  }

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
            field(CleanEventContract.EVENT_TYPE).as("event_type"),
            field(CleanEventContract.TIME).as("time"),
            field(CleanEventContract.USER_ID).as("user_id"),
            field(CleanEventContract.COUNTRY_NAME).as("country_name"),
            field(CleanEventContract.PLATFORM).as("platform"));
  }
}
