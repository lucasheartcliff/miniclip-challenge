package com.miniclip.challenge.generator;

import java.util.Map;

/**
 * Settings of the service, read from environment variables.
 *
 * @param bootstrapServers {@code KAFKA_BOOTSTRAP_SERVERS}, default {@code localhost:29092}
 * @param topic {@code GENERATOR_TOPIC}, default {@code game-events}
 * @param eventsPerSecond {@code GENERATOR_EVENTS_PER_SECOND}, default 5000
 * @param simulation the simulation settings built from {@code GENERATOR_SEED}, {@code
 *     GENERATOR_MAX_USERS}, {@code GENERATOR_LATE_SHARE} and {@code GENERATOR_VERY_LATE_SHARE}
 */
public record AppConfig(
    String bootstrapServers, String topic, double eventsPerSecond, GeneratorConfig simulation) {

  /**
   * Reads the settings.
   *
   * @param env environment variables
   * @return the settings
   * @throws IllegalArgumentException when a value is not valid
   */
  public static AppConfig fromEnv(Map<String, String> env) {
    GeneratorConfig defaults = GeneratorConfig.defaults();
    LateEventConfig late = LateEventConfig.defaults();
    LateEventConfig newLate =
        new LateEventConfig(
            number(env, "GENERATOR_LATE_SHARE", late.lateShare()),
            late.lateMin(),
            late.lateMax(),
            number(env, "GENERATOR_VERY_LATE_SHARE", late.veryLateShare()),
            late.veryLateMin(),
            late.veryLateMax());
    GeneratorConfig simulation =
        defaults
            .withSeed(integer(env, "GENERATOR_SEED", defaults.seed()))
            .withMaxUsers(wholeInt(env, "GENERATOR_MAX_USERS", defaults.maxUsers()))
            .withLate(newLate);
    return new AppConfig(
        env.getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "localhost:29092"),
        env.getOrDefault("GENERATOR_TOPIC", "game-events"),
        number(env, "GENERATOR_EVENTS_PER_SECOND", 5000),
        simulation);
  }

  /**
   * A finite decimal number; {@code NaN} and {@code Infinity} parse as doubles but are not valid.
   */
  private static double number(Map<String, String> env, String name, double fallback) {
    String value = env.get(name);
    if (value == null || value.isBlank()) {
      return fallback;
    }
    try {
      double number = Double.parseDouble(value.trim());
      if (!Double.isFinite(number)) {
        throw new NumberFormatException();
      }
      return number;
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(name + " must be a number, was '" + value + "'");
    }
  }

  /**
   * A whole number. It is parsed as a {@code long}, not as a double that is then cast, because a
   * cast truncates {@code 2.5} to {@code 2} and saturates {@code 1e30} without any error.
   */
  private static long integer(Map<String, String> env, String name, long fallback) {
    String value = env.get(name);
    if (value == null || value.isBlank()) {
      return fallback;
    }
    try {
      return Long.parseLong(value.trim());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(name + " must be a whole number, was '" + value + "'");
    }
  }

  /** A whole number that fits in an {@code int}; one that does not is rejected, not wrapped. */
  private static int wholeInt(Map<String, String> env, String name, int fallback) {
    long value = integer(env, name, fallback);
    if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
      throw new IllegalArgumentException(
          name + " must be a whole number that fits in 32 bits, was '" + env.get(name) + "'");
    }
    return (int) value;
  }
}
