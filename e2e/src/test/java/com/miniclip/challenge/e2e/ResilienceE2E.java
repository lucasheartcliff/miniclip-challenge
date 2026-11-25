package com.miniclip.challenge.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** E2E-7: the normalizer and the streaming job are killed in the middle of the run. */
class ResilienceE2E {

  private static final Duration TIMEOUT = Duration.ofMinutes(3);

  /**
   * Same input as {@link KnownInputE2E}. Both services are killed (SIGKILL) after the first half of
   * the activity and started again; the second half is published while they are down. The final
   * output must equal the hand-computed one of a run without restarts, and the clean topic must
   * hold no duplicate.
   */
  @Test
  void e2e7_killingTheNormalizerAndTheStreamingJobDoesNotChangeTheOutput() {
    try (Stack stack =
        new Stack("resilience", Map.of(), "kafka", "normalizer", "streaming-aggregator")) {
      stack.start();
      Kafka kafka = new Kafka(stack.bootstrapServers());

      kafka.publish("game-events", KnownScenario.inits());
      kafka.awaitCount("game-events-clean", KnownScenario.INITS_CLEAN, TIMEOUT);
      kafka.publish("game-events", KnownScenario.activityFirstHalf());
      kafka.awaitCount("game-events-clean", KnownScenario.INITS_CLEAN + 4, TIMEOUT);

      stack.kill("normalizer", "streaming-aggregator");
      kafka.publish("game-events", KnownScenario.activitySecondHalf());
      stack.startAgain("normalizer", "streaming-aggregator");

      kafka.awaitCount("game-events-clean", KnownScenario.INITS_CLEAN + 8, TIMEOUT);
      kafka.publish("game-events", KnownScenario.closer());
      kafka.awaitCount("game-events-clean", KnownScenario.CLEAN_TOTAL, TIMEOUT);

      stack.runBatch(KnownScenario.DAY.toString());
      Output output = KnownScenario.awaitOutput(stack, 2, 3, 3);

      KnownScenario.assertExpected(output);
      // Exactly-once: after the restart nothing was written twice.
      assertEquals(KnownScenario.CLEAN_TOTAL, kafka.count("game-events-clean"));
      assertEquals(KnownScenario.DIRTY, kafka.count("game-events-unknown"));
    }
  }
}
