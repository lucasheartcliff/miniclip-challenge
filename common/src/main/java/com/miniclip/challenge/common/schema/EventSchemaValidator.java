package com.miniclip.challenge.common.schema;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.event.EventType;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Validates event payloads against the challenge JSON schemas (draft-03).
 *
 * <p>It implements only the keywords the schemas use: {@code type}, {@code enum}, {@code required},
 * {@code minimum}, {@code maximum}, {@code minLength}, {@code maxLength}, {@code properties} and
 * {@code additionalProperties}. A general-purpose validator is not used because current libraries
 * do not support draft-03.
 */
public final class EventSchemaValidator {

  private final Map<EventType, JsonNode> schemas;

  private EventSchemaValidator(Map<EventType, JsonNode> schemas) {
    this.schemas = schemas;
  }

  /**
   * Loads the schemas packaged in the classpath under {@code schemas/}.
   *
   * @return a validator for every event type
   * @throws UncheckedIOException when a schema cannot be read
   */
  public static EventSchemaValidator fromClasspath() {
    Map<EventType, JsonNode> loaded = new EnumMap<>(EventType.class);
    for (EventType type : EventType.values()) {
      loaded.put(type, load(type.schemaResource()));
    }
    return new EventSchemaValidator(loaded);
  }

  private static JsonNode load(String resource) {
    try (InputStream in =
        EventSchemaValidator.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("Schema not found on the classpath: " + resource);
      }
      return SchemaParser.parse(in);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read schema " + resource, e);
    }
  }

  /**
   * Validates one event payload.
   *
   * @param event the parsed JSON of one event
   * @return the violations found; valid when none
   */
  public ValidationResult validate(JsonNode event) {
    List<String> violations = new ArrayList<>();
    if (!event.isObject()) {
      violations.add("$: must be a JSON object");
      return new ValidationResult(violations);
    }
    Optional<EventType> type = eventTypeOf(event);
    if (type.isEmpty()) {
      violations.add("$.event-type: missing or unknown");
    } else {
      validateNode(schemas.get(type.get()), event, "$", violations);
    }
    return new ValidationResult(violations);
  }

  private static Optional<EventType> eventTypeOf(JsonNode event) {
    JsonNode name = event.get("event-type");
    return name != null && name.isTextual()
        ? EventType.fromWireName(name.asText())
        : Optional.empty();
  }

  /** Validates a value against an arbitrary schema; package-private so keywords can be tested. */
  static List<String> validateAgainst(JsonNode schema, JsonNode value) {
    List<String> violations = new ArrayList<>();
    validateNode(schema, value, "$", violations);
    return violations;
  }

  private static void validateNode(
      JsonNode schema, JsonNode value, String path, List<String> violations) {
    if (!matchesType(schema.get("type"), value)) {
      violations.add(path + ": wrong type, expected " + schema.get("type"));
      return;
    }
    checkEnum(schema.get("enum"), value, path, violations);
    checkRange(schema, value, path, violations);
    checkLength(schema, value, path, violations);
    if (value.isObject() && schema.has("properties")) {
      checkObject(schema, value, path, violations);
    }
  }

  private static boolean matchesType(JsonNode declared, JsonNode value) {
    if (declared == null) {
      return true;
    }
    if (declared.isArray()) {
      for (JsonNode option : declared) {
        if (matchesType(option, value)) {
          return true;
        }
      }
      return false;
    }
    return switch (declared.asText()) {
      case "string" -> value.isTextual();
      case "integer" -> value.isIntegralNumber();
      case "number" -> value.isNumber();
      case "object" -> value.isObject();
      case "array" -> value.isArray();
      case "boolean" -> value.isBoolean();
      case "null" -> value.isNull();
      default -> true;
    };
  }

  private static void checkEnum(
      JsonNode allowed, JsonNode value, String path, List<String> violations) {
    if (allowed == null) {
      return;
    }
    for (JsonNode option : allowed) {
      if (option.equals(value)) {
        return;
      }
    }
    violations.add(path + ": must be one of " + allowed);
  }

  private static void checkRange(
      JsonNode schema, JsonNode value, String path, List<String> violations) {
    if (!value.isNumber()) {
      return;
    }
    // A literal such as 1e999 is read as a double Infinity and has no decimal value.
    if (value.isFloatingPointNumber() && !Double.isFinite(value.doubleValue())) {
      violations.add(path + ": must be a finite number");
      return;
    }
    BigDecimal number = value.decimalValue();
    if (schema.has("minimum") && number.compareTo(schema.get("minimum").decimalValue()) < 0) {
      violations.add(path + ": must be >= " + schema.get("minimum"));
    }
    if (schema.has("maximum") && number.compareTo(schema.get("maximum").decimalValue()) > 0) {
      violations.add(path + ": must be <= " + schema.get("maximum"));
    }
  }

  private static void checkLength(
      JsonNode schema, JsonNode value, String path, List<String> violations) {
    if (!value.isTextual()) {
      return;
    }
    int length = value.asText().codePointCount(0, value.asText().length());
    if (schema.has("minLength") && length < schema.get("minLength").asInt()) {
      violations.add(path + ": length must be >= " + schema.get("minLength"));
    }
    if (schema.has("maxLength") && length > schema.get("maxLength").asInt()) {
      violations.add(path + ": length must be <= " + schema.get("maxLength"));
    }
  }

  private static void checkObject(
      JsonNode schema, JsonNode object, String path, List<String> violations) {
    JsonNode properties = schema.get("properties");
    Iterator<Map.Entry<String, JsonNode>> declared = properties.fields();
    while (declared.hasNext()) {
      Map.Entry<String, JsonNode> property = declared.next();
      JsonNode child = object.get(property.getKey());
      String childPath = path + "." + property.getKey();
      if (child == null) {
        if (property.getValue().path("required").asBoolean(false)) {
          violations.add(childPath + ": missing required property");
        }
      } else {
        validateNode(property.getValue(), child, childPath, violations);
      }
    }
    if (schema.path("additionalProperties").isBoolean()
        && !schema.get("additionalProperties").asBoolean()) {
      object
          .fieldNames()
          .forEachRemaining(
              name -> {
                if (!properties.has(name)) {
                  violations.add(path + "." + name + ": property not allowed");
                }
              });
    }
  }
}
