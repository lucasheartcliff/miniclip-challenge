package com.miniclip.challenge.common.kafka;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** IT-G-4 (logic): the generator waits for Kafka with exponential backoff and recovers. */
class KafkaWaitTest {

  @Test
  void returnsAtOnceWhenKafkaIsUp() {
    List<Duration> sleeps = new ArrayList<>();

    KafkaWait.await(
        () -> true, Duration.ofMillis(100), Duration.ofSeconds(1), 5, sleeps::add, a -> {});

    assertEquals(List.of(), sleeps);
  }

  @Test
  void retriesWithDoublingBackoffCappedAtTheMaximumThenRecovers() {
    AtomicInteger probes = new AtomicInteger();
    List<Duration> sleeps = new ArrayList<>();
    List<Integer> retries = new ArrayList<>();

    KafkaWait.await(
        () -> probes.incrementAndGet() > 5,
        Duration.ofMillis(100),
        Duration.ofMillis(500),
        10,
        sleeps::add,
        retries::add);

    assertEquals(
        List.of(
            Duration.ofMillis(100),
            Duration.ofMillis(200),
            Duration.ofMillis(400),
            Duration.ofMillis(500),
            Duration.ofMillis(500)),
        sleeps);
    assertEquals(List.of(1, 2, 3, 4, 5), retries);
  }

  @Test
  void givesUpAfterTheLastAttempt() {
    AtomicInteger probes = new AtomicInteger();

    IllegalStateException error =
        assertThrows(
            IllegalStateException.class,
            () ->
                KafkaWait.await(
                    () -> {
                      probes.incrementAndGet();
                      return false;
                    },
                    Duration.ofMillis(1),
                    Duration.ofMillis(2),
                    3,
                    d -> {},
                    a -> {}));

    assertEquals(3, probes.get());
    assertEquals("Kafka not reachable after 3 attempts", error.getMessage());
  }

  @Test
  void brokerProbeIsFalseWhenNothingListens() {
    assertFalse(KafkaWait.brokerProbe("localhost:1").getAsBoolean());
  }

  @Test
  void topicProbeIsFalseWhenNothingListens() {
    assertFalse(KafkaWait.topicProbe("localhost:1", "any").getAsBoolean());
  }

  @Test
  void waitingForATopicThatNeverAppearsGivesUp() {
    IllegalStateException error =
        assertThrows(
            IllegalStateException.class,
            () ->
                KafkaWait.await(
                    KafkaWait.topicProbe("localhost:1", "any"),
                    Duration.ofMillis(1),
                    Duration.ofMillis(2),
                    2,
                    d -> {},
                    a -> {}));

    assertEquals("Kafka not reachable after 2 attempts", error.getMessage());
  }
}
