package com.miniclip.challenge.common.event;

import java.util.Arrays;
import java.util.Optional;

/** The three event types sent by the game server, with their wire name and schema resource. */
public enum EventType {
  INIT("init"),
  MATCH("match"),
  IN_APP_PURCHASE("in-app-purchase");

  private final String wireName;

  EventType(String wireName) {
    this.wireName = wireName;
  }

  /** Value of the {@code event-type} field in the JSON payload. */
  public String wireName() {
    return wireName;
  }

  /** Classpath location of the JSON schema that describes this event type. */
  public String schemaResource() {
    return "schemas/" + wireName + ".json";
  }

  /**
   * Finds an event type by its wire name.
   *
   * @param wireName value of the {@code event-type} field
   * @return the matching type, or empty when the name is unknown
   */
  public static Optional<EventType> fromWireName(String wireName) {
    return Arrays.stream(values()).filter(type -> type.wireName.equals(wireName)).findFirst();
  }
}
