package com.miniclip.challenge.streaming;

import java.time.Duration;
import java.util.Map;

/**
 * Settings of the streaming job, from environment variables.
 *
 * @param bootstrapServers {@code KAFKA_BOOTSTRAP_SERVERS}, default {@code localhost:29092}
 * @param topic {@code STREAMING_TOPIC}, default {@code game-events-clean}
 * @param watermark {@code STREAMING_WATERMARK_SECONDS}, default 120 (ADR 0010)
 * @param stateTtl {@code STREAMING_STATE_TTL_HOURS}, default 24 (ADR 0008)
 * @param outputPath {@code STREAMING_OUTPUT}, default {@code /data/output}
 * @param checkpointPath {@code STREAMING_CHECKPOINTS}, default {@code /data/checkpoints}
 * @param triggerInterval {@code STREAMING_TRIGGER_SECONDS}, default 10
 */
public record StreamingConfig(
    String bootstrapServers,
    String topic,
    Duration watermark,
    Duration stateTtl,
    String outputPath,
    String checkpointPath,
    Duration triggerInterval) {

  /**
   * Reads the settings.
   *
   * @param env environment variables
   * @return the settings
   * @throws IllegalArgumentException when a number is not a positive integer
   */
  public static StreamingConfig fromEnv(Map<String, String> env) {
    return new StreamingConfig(
        env.getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "localhost:29092"),
        env.getOrDefault("STREAMING_TOPIC", "game-events-clean"),
        Duration.ofSeconds(positive(env, "STREAMING_WATERMARK_SECONDS", 120)),
        Duration.ofHours(positive(env, "STREAMING_STATE_TTL_HOURS", 24)),
        env.getOrDefault("STREAMING_OUTPUT", "/data/output"),
        env.getOrDefault("STREAMING_CHECKPOINTS", "/data/checkpoints"),
        Duration.ofSeconds(positive(env, "STREAMING_TRIGGER_SECONDS", 10)));
  }

  private static long positive(Map<String, String> env, String name, long fallback) {
    String value = env.get(name);
    if (value == null || value.isBlank()) {
      return fallback;
    }
    try {
      long number = Long.parseLong(value.trim());
      if (number < 1) {
        throw new NumberFormatException();
      }
      return number;
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(name + " must be a positive integer, was '" + value + "'");
    }
  }
}
