package com.miniclip.challenge.generator;

import java.time.Duration;
import java.util.random.RandomGenerator;

/** Decides how long an event is delayed, following a {@link LateEventConfig}. */
final class LatePolicy {

  private final LateEventConfig config;
  private final RandomGenerator random;

  LatePolicy(LateEventConfig config, RandomGenerator random) {
    this.config = config;
    this.random = random;
  }

  /**
   * Draws the delay of one event.
   *
   * @return {@link Duration#ZERO} for an on-time event, otherwise a late or very late delay
   */
  Duration nextDelay() {
    double roll = random.nextDouble();
    if (roll < config.veryLateShare()) {
      return between(config.veryLateMin(), config.veryLateMax());
    }
    if (roll < config.veryLateShare() + config.lateShare()) {
      return between(config.lateMin(), config.lateMax());
    }
    return Duration.ZERO;
  }

  private Duration between(Duration min, Duration max) {
    long span = max.toMillis() - min.toMillis();
    return min.plusMillis(random.nextLong(span + 1));
  }
}
