package com.miniclip.challenge.generator;

import java.time.Duration;

/**
 * How often and by how much events are delivered later than their event time.
 *
 * <p>"Late" events arrive inside the streaming watermark (default 2 minutes) and are corrected;
 * "very late" events arrive beyond it and are dropped by the aggregation, so both behaviors are
 * visible in the reports.
 *
 * @param lateShare share of events that are late, from 0 to 1
 * @param lateMin shortest delay of a late event
 * @param lateMax longest delay of a late event
 * @param veryLateShare share of events that are very late, from 0 to 1
 * @param veryLateMin shortest delay of a very late event
 * @param veryLateMax longest delay of a very late event
 */
public record LateEventConfig(
    double lateShare,
    Duration lateMin,
    Duration lateMax,
    double veryLateShare,
    Duration veryLateMin,
    Duration veryLateMax) {

  /** Validates the shares and the delay ranges. */
  public LateEventConfig {
    requireShare(lateShare, "lateShare");
    requireShare(veryLateShare, "veryLateShare");
    if (lateShare + veryLateShare > 1) {
      throw new IllegalArgumentException("lateShare + veryLateShare must not exceed 1");
    }
    requireRange(lateMin, lateMax, "late");
    requireRange(veryLateMin, veryLateMax, "veryLate");
  }

  /** About 3 % late (5 to 90 s) and 0.5 % very late (121 to 300 s). */
  public static LateEventConfig defaults() {
    return new LateEventConfig(
        0.03,
        Duration.ofSeconds(5),
        Duration.ofSeconds(90),
        0.005,
        Duration.ofSeconds(121),
        Duration.ofSeconds(300));
  }

  /** No event is delayed. */
  public static LateEventConfig none() {
    return new LateEventConfig(0, Duration.ZERO, Duration.ZERO, 0, Duration.ZERO, Duration.ZERO);
  }

  private static void requireShare(double share, String name) {
    if (Double.isNaN(share) || share < 0 || share > 1) {
      throw new IllegalArgumentException(name + " must be between 0 and 1, was " + share);
    }
  }

  private static void requireRange(Duration min, Duration max, String name) {
    if (min.isNegative() || max.compareTo(min) < 0) {
      throw new IllegalArgumentException(name + " delay range is invalid: " + min + " to " + max);
    }
  }
}
