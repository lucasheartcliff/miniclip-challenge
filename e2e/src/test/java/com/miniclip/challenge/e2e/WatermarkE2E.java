package com.miniclip.challenge.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * E2E-8: the watermark is configuration; a larger one counts a late event that a small one drops.
 */
class WatermarkE2E {

  private static final Duration TIMEOUT = Duration.ofMinutes(3);
  private static final Instant M0 = Instant.parse("2026-02-01T09:00:00Z");
  private static final Instant M3 = Instant.parse("2026-02-01T09:03:00Z");

  /**
   * The same input is sent to two stacks, one with a 10 second watermark and one with 300 seconds.
   * A purchase of minute 09:00 arrives after an event of 09:03: it is three minutes late.
   */
  @Test
  void e2e8_aLargerWatermarkCountsTheLateEvent() {
    List<Output.Global> small = run(10);
    List<Output.Global> large = run(300);

    assertEquals(new Output.Global(M0, 1, new BigDecimal("1.00"), 1), small.get(0));
    assertEquals(new Output.Global(M0, 2, new BigDecimal("5.00"), 1), large.get(0));
    // The minute of the advancing event is the same in both.
    assertEquals(new Output.Global(M3, 1, new BigDecimal("2.00"), 1), small.get(1));
    assertEquals(small.get(1), large.get(1));
  }

  private static List<Output.Global> run(int watermarkSeconds) {
    Map<String, String> env =
        Map.of("STREAMING_WATERMARK_SECONDS", String.valueOf(watermarkSeconds));
    try (Stack stack =
        new Stack(
            "watermark-" + watermarkSeconds, env, "kafka", "normalizer", "streaming-aggregator")) {
      stack.start();
      Kafka kafka = new Kafka(stack.bootstrapServers());

      kafka.publish(
          "game-events",
          List.of(
              Events.init(Instant.parse("2026-02-01T09:00:05Z"), "late-user", "BR", "android")));
      kafka.awaitCount("game-events-clean", 1, TIMEOUT);
      kafka.publish(
          "game-events",
          List.of(
              Events.purchase(Instant.parse("2026-02-01T09:00:10Z"), "late-user", "1.00"),
              Events.purchase(M3, "late-user", "2.00")));
      kafka.awaitCount("game-events-clean", 3, TIMEOUT);

      // The watermark only moves at the end of a micro-batch, and the late event below must be read
      // by a LATER batch than the one that moved it. A fixed pause guessed that and failed on a
      // slow
      // machine (the job was still starting, so one batch read everything). The job logs a progress
      // line when a batch ends, so wait until it has read the three events published so far.
      Wait.until(
          "the streaming job to read the first events",
          TIMEOUT,
          () -> {
            long rows = stack.streamingInputRows("minute_global");
            return rows >= 3 ? Optional.of(rows) : Optional.empty();
          });

      kafka.publish(
          "game-events",
          List.of(Events.purchase(Instant.parse("2026-02-01T09:00:20Z"), "late-user", "4.00")));
      kafka.publish(
          "game-events",
          List.of(Events.purchase(Instant.parse("2026-02-01T09:30:00Z"), "late-user", "0.50")));
      kafka.awaitCount("game-events-clean", 5, TIMEOUT);

      return Wait.until(
          "the minutes 09:00 and 09:03 to be written",
          Duration.ofMinutes(4),
          () -> {
            List<Output.Global> rows = Output.read(stack.copyOutput()).global();
            return rows.size() == 2 ? Optional.of(rows) : Optional.empty();
          });
    }
  }
}
