package com.miniclip.challenge.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StreamingConfigTest {

  @Test
  void usesTheDocumentedDefaults() {
    StreamingConfig config = StreamingConfig.fromEnv(Map.of());

    assertEquals("localhost:29092", config.bootstrapServers());
    assertEquals("game-events-clean", config.topic());
    assertEquals(Duration.ofMinutes(2), config.watermark());
    assertEquals(Duration.ofHours(24), config.stateTtl());
    assertEquals("/data/output", config.outputPath());
    assertEquals("/data/checkpoints", config.checkpointPath());
    assertEquals(Duration.ofSeconds(10), config.triggerInterval());
    assertEquals(8, config.shufflePartitions());
  }

  @Test
  void theWatermarkIsConfigurable() {
    StreamingConfig config = StreamingConfig.fromEnv(Map.of("STREAMING_WATERMARK_SECONDS", "600"));

    assertEquals(Duration.ofMinutes(10), config.watermark());
  }

  @Test
  void readsEveryVariable() {
    StreamingConfig config =
        StreamingConfig.fromEnv(
            Map.of(
                "KAFKA_BOOTSTRAP_SERVERS", "kafka:9092",
                "STREAMING_TOPIC", "t",
                "STREAMING_STATE_TTL_HOURS", "1",
                "STREAMING_OUTPUT", "/o",
                "STREAMING_CHECKPOINTS", "/c",
                "STREAMING_TRIGGER_SECONDS", "3",
                "STREAMING_SHUFFLE_PARTITIONS", "4"));

    assertEquals(
        new StreamingConfig(
            "kafka:9092",
            "t",
            Duration.ofSeconds(120),
            Duration.ofHours(1),
            "/o",
            "/c",
            Duration.ofSeconds(3),
            4),
        config);
  }

  @Test
  void rejectsNumbersThatAreNotPositiveIntegers() {
    for (String bad : new String[] {"0", "-5", "abc", "1.5"}) {
      IllegalArgumentException error =
          assertThrows(
              IllegalArgumentException.class,
              () -> StreamingConfig.fromEnv(Map.of("STREAMING_WATERMARK_SECONDS", bad)));
      assertEquals(
          "STREAMING_WATERMARK_SECONDS must be a positive integer, was '" + bad + "'",
          error.getMessage());
    }
    assertEquals(
        Duration.ofMinutes(2),
        StreamingConfig.fromEnv(Map.of("STREAMING_WATERMARK_SECONDS", " ")).watermark());
  }
}
