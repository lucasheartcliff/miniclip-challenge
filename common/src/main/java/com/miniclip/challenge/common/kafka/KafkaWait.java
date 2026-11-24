package com.miniclip.challenge.common.kafka;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.apache.kafka.clients.admin.AdminClient;

/**
 * Waits for Kafka, or for a topic, retrying with exponential backoff. Services start in any order
 * in Docker Compose, so a service that needs the broker or a topic must wait for it instead of
 * failing: a Kafka Streams application started before its source topic exists goes to ERROR and
 * stays dead, and a Spark job that subscribes to a missing topic crashes.
 */
public final class KafkaWait {

  private KafkaWait() {}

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

  /**
   * A probe that is true when the topic exists on the broker.
   *
   * @param bootstrapServers Kafka bootstrap servers
   * @param topic the topic to look for
   * @return the probe; false while the broker is unreachable or the topic is missing
   */
  public static BooleanSupplier topicProbe(String bootstrapServers, String topic) {
    return () -> {
      try (AdminClient admin =
          AdminClient.create(
              Map.of(
                  "bootstrap.servers", bootstrapServers,
                  "request.timeout.ms", "3000",
                  "default.api.timeout.ms", "3000"))) {
        return admin.listTopics().names().get(3, TimeUnit.SECONDS).contains(topic);
      } catch (Exception e) {
        return false;
      }
    };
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
