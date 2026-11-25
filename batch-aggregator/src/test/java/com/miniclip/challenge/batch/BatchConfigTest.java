package com.miniclip.challenge.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BatchConfigTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-11-24T23:30:00Z"), ZoneOffset.ofHours(-3));

  @Test
  void defaultsToTheCurrentUtcDay() {
    BatchConfig config = BatchConfig.fromEnv(Map.of(), CLOCK);

    assertEquals(LocalDate.parse("2026-11-24"), config.day());
    assertEquals("game-events-clean", config.topic());
    assertEquals("localhost:29092", config.bootstrapServers());
    assertEquals("/data/output/daily", config.outputPath());
  }

  @Test
  void readsEveryVariable() {
    BatchConfig config =
        BatchConfig.fromEnv(
            Map.of(
                "KAFKA_BOOTSTRAP_SERVERS", "kafka:9092",
                "BATCH_TOPIC", "t",
                "BATCH_DAY", "2026-01-02",
                "BATCH_OUTPUT", "/tmp/out"),
            CLOCK);

    assertEquals(
        new BatchConfig("kafka:9092", "t", LocalDate.parse("2026-01-02"), "/tmp/out", false),
        config);
  }

  @Test
  void aBlankDayFallsBackToToday() {
    assertEquals(
        LocalDate.parse("2026-11-24"), BatchConfig.fromEnv(Map.of("BATCH_DAY", " "), CLOCK).day());
  }

  @Test
  void rejectsAnInvalidDay() {
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> BatchConfig.fromEnv(Map.of("BATCH_DAY", "24/11/2026"), CLOCK));

    assertEquals("BATCH_DAY must be yyyy-MM-dd, was '24/11/2026'", error.getMessage());
  }

  @Test
  void theOverrideForPartialOverwritesIsOffByDefaultAndReadFromTheEnvironment() {
    assertEquals(false, BatchConfig.fromEnv(Map.of(), CLOCK).allowPartialOverwrite());
    assertEquals(
        true,
        BatchConfig.fromEnv(Map.of("BATCH_ALLOW_PARTIAL_OVERWRITE", "TRUE"), CLOCK)
            .allowPartialOverwrite());
  }
}
