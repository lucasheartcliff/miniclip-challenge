package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.miniclip.challenge.common.event.InitEvent;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ScheduledEventTest {

  private static final InitEvent EVENT = new InitEvent(1, "u", "BR", "ios");

  @Test
  void zeroDelayIsOnTime() {
    assertFalse(new ScheduledEvent(EVENT, Duration.ZERO).isLate());
  }

  @Test
  void positiveDelayIsLate() {
    assertTrue(new ScheduledEvent(EVENT, Duration.ofSeconds(5)).isLate());
  }
}
