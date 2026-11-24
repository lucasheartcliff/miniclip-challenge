package com.miniclip.challenge.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * NF-5: the generator at the target rate of 5000 events/s for {@code e2e.load.seconds} (60 by
 * default; 600 by hand before the final tag). The normalizer must route every input event.
 *
 * <p>The streaming job's lag is not checked here: Spark does not commit offsets to a consumer
 * group, so there is no lag to read from Kafka (see the module README).
 */
class LoadE2E {

  @Test
  void nf5_theNormalizerRoutesEveryEventOfTheLoad() {
    long seconds = Long.getLong("e2e.load.seconds", 60);
    Map<String, String> env =
        Map.of("GENERATOR_EVENTS_PER_SECOND", "5000", "KAFKA_PARTITIONS", "6");
    try (Stack stack =
        new Stack("load", env, "kafka", "generator", "normalizer", "streaming-aggregator")) {
      stack.start();
      Kafka kafka = new Kafka(stack.bootstrapServers());

      Wait.pause(Duration.ofSeconds(seconds)); // the load itself is wall-clock by nature
      stack.stop("generator"); // on shutdown it sends the events it still held back

      int raw =
          Wait.until(
              "the number of events on game-events to stop growing",
              Duration.ofMinutes(2),
              () -> {
                int first = kafka.count("game-events");
                Wait.pause(Duration.ofSeconds(5));
                return kafka.count("game-events") == first ? Optional.of(first) : Optional.empty();
              });
      assertTrue(raw > 0, "the generator produced events");

      Wait.until(
          "every raw event on clean or unknown",
          Duration.ofMinutes(5),
          () ->
              kafka.count("game-events-clean") + kafka.count("game-events-unknown") == raw
                  ? Optional.of(true)
                  : Optional.empty());
      assertEquals(0, kafka.count("game-events-unknown"), "generated events are all valid");
    }
  }
}
