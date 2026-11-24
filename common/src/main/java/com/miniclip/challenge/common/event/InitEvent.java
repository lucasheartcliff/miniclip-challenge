package com.miniclip.challenge.common.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Sent when a player opens the app. It is the first event of every user.
 *
 * @param time event time in epoch milliseconds
 * @param userId the user, as a string (the schema also accepts an integer)
 * @param country ISO 3166-1 alpha-2 country code, for example {@code BR}
 * @param platform the platform, for example {@code android}
 */
public record InitEvent(
    @JsonProperty("time") long time,
    @JsonProperty("user-id") String userId,
    @JsonProperty("country") String country,
    @JsonProperty("platform") String platform)
    implements GameEvent {

  @Override
  @JsonIgnore
  public EventType type() {
    return EventType.INIT;
  }
}
