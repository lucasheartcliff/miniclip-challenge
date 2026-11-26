package com.miniclip.challenge.common.event;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The fields of a clean event that the Spark jobs read, by event type. The normalizer checks its
 * rules against this contract at startup, and the Spark jobs take their field names from it, so a
 * rule that renames or drops one of these fields stops the normalizer instead of giving nulls
 * downstream.
 */
public final class CleanEventContract {

  public static final String EVENT_TYPE = "event-type";
  public static final String TIME = "time";
  public static final String USER_ID = "user-id";
  public static final String USER_A = "user-a";
  public static final String USER_B = "user-b";
  public static final String COUNTRY_NAME = "country_name";
  public static final String PLATFORM = "platform";
  public static final String PURCHASE_VALUE = "purchase_value";

  /** The JSON type a contract field must have. */
  public enum Kind {
    TEXT,
    NUMBER
  }

  /**
   * One field of the contract.
   *
   * @param name the top-level field name
   * @param kind the JSON type it must have
   */
  public record Field(String name, Kind kind) {}

  private CleanEventContract() {}

  /**
   * The fields a clean event of a type must have.
   *
   * @param type the event type
   * @return the fields, {@code event-type} and {@code time} first
   */
  public static List<Field> requiredFields(EventType type) {
    List<Field> fields = new ArrayList<>(List.of(text(EVENT_TYPE), number(TIME)));
    switch (type) {
      case INIT -> fields.addAll(List.of(text(USER_ID), text(COUNTRY_NAME), text(PLATFORM)));
      case MATCH -> fields.addAll(List.of(text(USER_A), text(USER_B)));
      case IN_APP_PURCHASE -> fields.addAll(List.of(text(USER_ID), number(PURCHASE_VALUE)));
    }
    return List.copyOf(fields);
  }

  /**
   * Checks a clean event against the contract.
   *
   * @param cleanEvent the event after the normalizer's rules
   * @return what is wrong, empty when the event satisfies the contract
   */
  public static List<String> violations(JsonNode cleanEvent) {
    String typeName = cleanEvent.path(EVENT_TYPE).asText();
    Optional<EventType> type = EventType.fromWireName(typeName);
    if (type.isEmpty()) {
      return List.of("unknown event-type '" + typeName + "'");
    }
    List<String> violations = new ArrayList<>();
    for (Field field : requiredFields(type.get())) {
      JsonNode value = cleanEvent.get(field.name());
      if (value == null || value.isNull()) {
        violations.add(typeName + ": missing " + field.name());
      } else if (!hasKind(value, field.kind())) {
        violations.add(
            typeName + ": " + field.name() + " must be " + field.kind().name().toLowerCase());
      }
    }
    return List.copyOf(violations);
  }

  private static boolean hasKind(JsonNode value, Kind kind) {
    return kind == Kind.TEXT ? value.isTextual() : value.isNumber();
  }

  private static Field text(String name) {
    return new Field(name, Kind.TEXT);
  }

  private static Field number(String name) {
    return new Field(name, Kind.NUMBER);
  }
}
