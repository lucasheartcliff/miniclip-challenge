package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class EventLoopTest {

  /** A fake clock that only moves when the loop sleeps, so rate tests are deterministic. */
  private static long runFor(double rate, long nanos, List<ScheduledEvent> received) {
    AtomicLong now = new AtomicLong();
    GameSimulator simulator =
        new GameSimulator(GeneratorConfig.defaults(), new TestClock(1_700_000_000_000L));
    EventLoop loop = new EventLoop(simulator, received::add, rate, now::get, now::addAndGet);
    return loop.run(() -> now.get() < nanos);
  }

  @Test
  void sendsTheConfiguredRatePerSecond() {
    List<ScheduledEvent> received = new ArrayList<>();

    long sent = runFor(5000, 1_000_000_000L, received);

    assertEquals(received.size(), sent);
    assertTrue(Math.abs(sent - 5000) <= 55, "sent " + sent);
  }

  @Test
  void lowRatesSendFractionsAcrossTicks() {
    List<ScheduledEvent> received = new ArrayList<>();

    long sent = runFor(10, 2_000_000_000L, received);

    assertTrue(Math.abs(sent - 20) <= 1, "sent " + sent);
  }

  @Test
  void catchesUpWhenTheSenderIsSlow() {
    AtomicLong now = new AtomicLong();
    GameSimulator simulator =
        new GameSimulator(GeneratorConfig.defaults(), new TestClock(1_700_000_000_000L));
    List<ScheduledEvent> received = new ArrayList<>();
    // Each event costs 1 ms of "time" in the sink, more than the 0.2 ms the rate allows.
    EventLoop loop =
        new EventLoop(
            simulator,
            e -> {
              received.add(e);
              now.addAndGet(1_000_000L);
            },
            5000,
            now::get,
            now::addAndGet);

    loop.run(() -> now.get() < 100_000_000L);

    assertTrue(received.size() >= 100, "it never skips events, it just runs late");
  }

  @Test
  void stopsImmediatelyWhenNotRunning() {
    List<ScheduledEvent> received = new ArrayList<>();
    AtomicLong now = new AtomicLong();
    EventLoop loop =
        new EventLoop(
            new GameSimulator(GeneratorConfig.defaults(), new TestClock(0)),
            received::add,
            100,
            now::get,
            now::addAndGet);

    assertEquals(0, loop.run(() -> false));
    assertTrue(received.isEmpty());
  }

  @Test
  void rateMustBePositive() {
    GameSimulator simulator = new GameSimulator(GeneratorConfig.defaults(), new TestClock(0));

    assertThrows(
        IllegalArgumentException.class,
        () -> new EventLoop(simulator, e -> {}, 0, () -> 0, n -> {}));
    assertThrows(
        IllegalArgumentException.class,
        () -> new EventLoop(simulator, e -> {}, -5, () -> 0, n -> {}));
  }

  @Test
  void rejectsNaNAndInfinityBecauseTheyWouldSendNothingOrNeverStop() {
    GameSimulator simulator = new GameSimulator(GeneratorConfig.defaults(), new TestClock(0));

    for (double bad :
        new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
      assertThrows(
          IllegalArgumentException.class,
          () -> new EventLoop(simulator, e -> {}, bad, () -> 0, n -> {}),
          "rate " + bad);
    }
  }
}
