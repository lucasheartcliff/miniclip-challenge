package com.miniclip.challenge.generator;

/** Where generated events go. */
public interface EventSink {

  /**
   * Sends an event, after its delay.
   *
   * @param scheduled the event and its delivery delay
   */
  void send(ScheduledEvent scheduled);
}
