package com.miniclip.challenge.common.event;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * An event sent by the game server. The JSON discriminator is the {@code event-type} field, so
 * (de)serialization picks the right record without extra code.
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.PROPERTY,
    property = "event-type")
@JsonSubTypes({
  @JsonSubTypes.Type(value = InitEvent.class, name = "init"),
  @JsonSubTypes.Type(value = MatchEvent.class, name = "match"),
  @JsonSubTypes.Type(value = InAppPurchaseEvent.class, name = "in-app-purchase")
})
public sealed interface GameEvent permits InitEvent, MatchEvent, InAppPurchaseEvent {

  /** Event time in epoch milliseconds. */
  long time();

  /** The type of this event. */
  EventType type();
}
