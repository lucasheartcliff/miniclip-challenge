package com.miniclip.challenge.normalizer;

import com.miniclip.challenge.common.Topics;
import java.util.Map;

/**
 * Settings of the service, from environment variables.
 *
 * @param bootstrapServers {@code KAFKA_BOOTSTRAP_SERVERS}, default {@code localhost:29092}
 * @param rawTopic {@code NORMALIZER_RAW_TOPIC}, default {@code game-events}
 * @param cleanTopic {@code NORMALIZER_CLEAN_TOPIC}, default {@code game-events-clean}
 * @param unknownTopic {@code NORMALIZER_UNKNOWN_TOPIC}, default {@code game-events-unknown}
 * @param streamThreads {@code NORMALIZER_STREAM_THREADS}, default 6, one per partition
 */
public record AppConfig(
    String bootstrapServers,
    String rawTopic,
    String cleanTopic,
    String unknownTopic,
    int streamThreads) {

  /**
   * Reads the settings.
   *
   * @param env environment variables
   * @return the settings
   * @throws IllegalArgumentException when the thread count is not a positive integer
   */
  public static AppConfig fromEnv(Map<String, String> env) {
    return new AppConfig(
        env.getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "localhost:29092"),
        env.getOrDefault("NORMALIZER_RAW_TOPIC", Topics.RAW),
        env.getOrDefault("NORMALIZER_CLEAN_TOPIC", Topics.CLEAN),
        env.getOrDefault("NORMALIZER_UNKNOWN_TOPIC", Topics.UNKNOWN),
        threads(env.get("NORMALIZER_STREAM_THREADS")));
  }

  private static int threads(String value) {
    if (value == null || value.isBlank()) {
      return 6;
    }
    try {
      int threads = Integer.parseInt(value.trim());
      if (threads < 1) {
        throw new NumberFormatException();
      }
      return threads;
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(
          "NORMALIZER_STREAM_THREADS must be a positive integer, was '" + value + "'");
    }
  }
}
