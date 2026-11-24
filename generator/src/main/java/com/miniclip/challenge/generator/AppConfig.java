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
            .withSeed((long) number(env, "GENERATOR_SEED", defaults.seed()))
            .withMaxUsers((int) number(env, "GENERATOR_MAX_USERS", defaults.maxUsers()))
            .withLate(newLate);
    return new AppConfig(
        env.getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "localhost:29092"),
        env.getOrDefault("GENERATOR_TOPIC", "game-events"),
        number(env, "GENERATOR_EVENTS_PER_SECOND", 5000),
        simulation);
  }

  private static double number(Map<String, String> env, String name, double fallback) {
    String value = env.get(name);
    if (value == null || value.isBlank()) {
      return fallback;
    }
    try {
      return Double.parseDouble(value.trim());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(name + " must be a number, was '" + value + "'");
    }
  }
}
