package com.miniclip.challenge.batch;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;

/**
 * Settings of the batch job, from environment variables.
 *
 * @param bootstrapServers {@code KAFKA_BOOTSTRAP_SERVERS}, default {@code localhost:29092}
 * @param topic {@code BATCH_TOPIC}, default {@code game-events-clean}
 * @param day {@code BATCH_DAY} as {@code yyyy-MM-dd}; the current UTC day when absent
 * @param outputPath {@code BATCH_OUTPUT}, default {@code /data/output/daily}
 */
public record BatchConfig(String bootstrapServers, String topic, LocalDate day, String outputPath) {

  /**
   * Reads the settings.
   *
   * @param env environment variables
   * @param clock decides "today" when {@code BATCH_DAY} is absent
   * @return the settings
   * @throws IllegalArgumentException when {@code BATCH_DAY} is not a valid date
   */
  public static BatchConfig fromEnv(Map<String, String> env, Clock clock) {
    return new BatchConfig(
        env.getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "localhost:29092"),
        env.getOrDefault("BATCH_TOPIC", "game-events-clean"),
        day(env.get("BATCH_DAY"), clock),
        env.getOrDefault("BATCH_OUTPUT", "/data/output/daily"));
  }

  private static LocalDate day(String value, Clock clock) {
    if (value == null || value.isBlank()) {
      return LocalDate.now(clock.withZone(java.time.ZoneOffset.UTC));
    }
    try {
      return LocalDate.parse(value.trim());
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("BATCH_DAY must be yyyy-MM-dd, was '" + value + "'");
    }
  }
}
