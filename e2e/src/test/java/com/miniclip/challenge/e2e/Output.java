package com.miniclip.challenge.e2e;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;

/** The Parquet datasets of a snapshot copied out of the Docker volume. */
record Output(List<Global> global, List<Country> byCountry, List<Daily> daily) {

  /** A row of {@code minute_global}. */
  record Global(Instant minute, long purchases, BigDecimal revenue, long distinctUsers) {}

  /** A row of {@code minute_by_country}. */
  record Country(Instant minute, String countryName, BigDecimal revenue, long matches) {}

  /** A row of the daily batch dataset. */
  record Daily(LocalDate day, String countryName, String platform, long distinctUsers) {}

  private static SparkSession spark;

  /**
   * Reads the three datasets under {@code folder}; a dataset that does not exist yet is empty. A
   * copy taken while the streaming job writes can be inconsistent (metadata ahead of a file); the
   * caller retries.
   */
  static Output read(Path folder) {
    return new Output(
        rows(folder.resolve("minute_global"), Output::global),
        rows(folder.resolve("minute_by_country"), Output::country),
        rows(folder.resolve("daily"), Output::daily));
  }

  /**
   * Revenue is stored with 18 decimals (ADR 0024). The scenarios of these tests use at most two, so
   * the scale can be reduced to 2 without rounding; {@code setScale} throws if a value had more.
   */
  private static BigDecimal money(BigDecimal value) {
    return value.setScale(2);
  }

  private static Global global(Row r) {
    return new Global(
        r.getTimestamp(r.fieldIndex("minute")).toInstant(),
        r.getLong(r.fieldIndex("purchases")),
        money(r.getDecimal(r.fieldIndex("revenue"))),
        r.getLong(r.fieldIndex("distinct_users")));
  }

  private static Country country(Row r) {
    return new Country(
        r.getTimestamp(r.fieldIndex("minute")).toInstant(),
        r.getString(r.fieldIndex("country_name")),
        money(r.getDecimal(r.fieldIndex("revenue"))),
        r.getLong(r.fieldIndex("matches")));
  }

  private static Daily daily(Row r) {
    return new Daily(
        r.getDate(r.fieldIndex("day")).toLocalDate(),
        r.getString(r.fieldIndex("country_name")),
        r.getString(r.fieldIndex("platform")),
        r.getLong(r.fieldIndex("distinct_users")));
  }

  private static <T> List<T> rows(Path dataset, java.util.function.Function<Row, T> mapper) {
    if (!Files.isDirectory(dataset)) {
      return List.of();
    }
    try {
      ignoreStreamingLog(dataset);
      return session().read().parquet(dataset.toString()).collectAsList().stream()
          .map(mapper)
          .sorted(Comparator.comparing(Object::toString))
          .toList();
    } catch (Exception e) {
      // The dataset folder exists but holds no Parquet file yet (an empty file sink). Spark's
      // AnalysisException is not a RuntimeException, so it has to be caught as an Exception.
      String message = String.valueOf(e.getMessage());
      if (message.contains("UNABLE_TO_INFER_SCHEMA")
          || message.contains("Unable to infer schema")) {
        return List.of();
      }
      throw new IllegalStateException("Cannot read the Parquet dataset " + dataset, e);
    }
  }

  /**
   * Deletes the {@code _spark_metadata} folder of a copied streaming dataset. The file sink writes
   * the absolute paths of the container ({@code /data/output/...}) in it, and Spark reads only the
   * files that log lists, so on the host it finds none of them and returns no rows. Without the log
   * Spark reads the Parquet files that are there. The folder is a throwaway copy, so deleting is
   * safe; a file that is still being written fails to read and the caller retries.
   */
  private static void ignoreStreamingLog(Path dataset) {
    Path log = dataset.resolve("_spark_metadata");
    if (!Files.isDirectory(log)) {
      return;
    }
    try (java.util.stream.Stream<Path> files = Files.walk(log)) {
      files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  private static synchronized SparkSession session() {
    if (spark == null) {
      spark =
          SparkSession.builder()
              .appName("e2e-parquet-reader")
              .master("local[1]")
              .config("spark.sql.session.timeZone", "UTC")
              .config("spark.ui.enabled", "false")
              .getOrCreate();
    }
    return spark;
  }
}
