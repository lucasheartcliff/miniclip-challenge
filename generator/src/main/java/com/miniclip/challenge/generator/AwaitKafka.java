package com.miniclip.challenge.generator;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.apache.kafka.clients.admin.AdminClient;

/**
 * Waits for Kafka to accept connections, retrying with exponential backoff. Lets the generator
 * start before the broker and recover when it comes up.
 */
public final class AwaitKafka {

  private AwaitKafka() {}

  /**
   * Retries a probe until it succeeds or the deadline passes.
   *
   * @param probe returns true when Kafka is reachable; must not throw
   * @param initialBackoff first wait between attempts, doubled after each failure
   * @param maxBackoff cap of the wait
   * @param attempts maximum number of probes
   * @param sleeper sleeps for a duration ({@code Thread::sleep} in production)
   * @param onRetry called before each wait with the attempt number, for logging
   * @throws IllegalStateException when every attempt fails
   */
  public static void await(
      BooleanSupplier probe,
      Duration initialBackoff,
      Duration maxBackoff,
      int attempts,
      Consumer<Duration> sleeper,
      Consumer<Integer> onRetry) {
    Duration backoff = initialBackoff;
    for (int attempt = 1; attempt <= attempts; attempt++) {
      if (probe.getAsBoolean()) {
        return;
      }
      if (attempt == attempts) {
        break;
      }
      onRetry.accept(attempt);
      sleeper.accept(backoff);
      backoff =
          backoff.multipliedBy(2).compareTo(maxBackoff) > 0 ? maxBackoff : backoff.multipliedBy(2);
    }
    throw new IllegalStateException("Kafka not reachable after " + attempts + " attempts");
  }

  /** A probe that asks the broker for cluster metadata. */
  public static BooleanSupplier brokerProbe(String bootstrapServers) {
    return () -> {
      try (AdminClient admin =
          AdminClient.create(
              Map.of(
                  "bootstrap.servers", bootstrapServers,
                  "request.timeout.ms", "3000",
                  "default.api.timeout.ms", "3000"))) {
        admin.describeCluster().nodes().get(3, TimeUnit.SECONDS);
        return true;
      } catch (Exception e) {
        return false;
      }
    };
  }
}
