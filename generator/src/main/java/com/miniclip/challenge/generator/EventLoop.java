package com.miniclip.challenge.generator;

import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * Sends events at a steady rate. Time is split in ticks of 10 ms and each tick sends its share of
 * events, so high rates (5000 per second means 50 per tick) do not need a sleep per event. If the
 * loop falls behind, it catches up on the next ticks.
 */
public final class EventLoop {

  /** Length of one tick. */
  static final long TICK_NANOS = 10_000_000L;

  private final GameSimulator simulator;
  private final EventSink sink;
  private final double eventsPerSecond;
  private final LongSupplier nanoClock;
  private final LongConsumer sleeper;

  /**
   * Creates a loop.
   *
   * @param simulator source of events
   * @param sink destination of events
   * @param eventsPerSecond target rate; must be positive
   * @param nanoClock monotonic time in nanoseconds ({@code System::nanoTime} in production)
   * @param sleeper sleeps for the given nanoseconds ({@code LockSupport::parkNanos} in production)
   */
  public EventLoop(
      GameSimulator simulator,
      EventSink sink,
      double eventsPerSecond,
      LongSupplier nanoClock,
      LongConsumer sleeper) {
    // NaN fails "> 0" and Infinity would be an endless burst, so both are rejected here too.
    if (!(eventsPerSecond > 0) || Double.isInfinite(eventsPerSecond)) {
      throw new IllegalArgumentException(
          "eventsPerSecond must be positive and finite, was " + eventsPerSecond);
    }
    this.simulator = simulator;
    this.sink = sink;
    this.eventsPerSecond = eventsPerSecond;
    this.nanoClock = nanoClock;
    this.sleeper = sleeper;
  }

  /**
   * Runs until {@code running} turns false.
   *
   * @param running checked once per tick
   * @return how many events were sent
   */
  public long run(BooleanSupplier running) {
    long start = nanoClock.getAsLong();
    long sent = 0;
    while (running.getAsBoolean()) {
      long elapsed = nanoClock.getAsLong() - start;
      long due = (long) (elapsed / 1e9 * eventsPerSecond) - sent;
      for (long i = 0; i < due; i++) {
        sink.send(simulator.next());
      }
      sent += Math.max(due, 0);
      sleeper.accept(TICK_NANOS);
    }
    return sent;
  }
}
