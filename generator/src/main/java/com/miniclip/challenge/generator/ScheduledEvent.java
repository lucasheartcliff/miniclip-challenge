package com.miniclip.challenge.generator;

import com.miniclip.challenge.common.event.GameEvent;
import java.time.Duration;

/**
 * An event and how long after its event time it must be sent.
 *
 * @param event the event; its {@code time} is when it happened, not when it is sent
 * @param delay how long to wait before sending; zero for an event sent on time
 */
public record ScheduledEvent(GameEvent event, Duration delay) {

  /** True when the event is sent later than it happened. */
  public boolean isLate() {
    return !delay.isZero();
  }
}
