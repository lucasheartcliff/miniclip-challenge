package com.miniclip.challenge.common.schema;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;

/**
 * Parses a JSON schema, tolerating the one defect present in the challenge schemas: {@code
 * match.json} declares {@code minimum} twice on {@code game-tier}. A normal JSON parser would keep
 * the last value (5) and reject tiers 1 to 4, so the second, larger value is read as {@code
 * maximum}. Any other duplicated key is an error.
 */
final class SchemaParser {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private SchemaParser() {}

  /**
   * Parses a schema.
   *
   * @param in the schema JSON
   * @return the schema tree
   * @throws IOException when the JSON is malformed
   * @throws IllegalArgumentException when a key other than {@code minimum} is duplicated
   */
  static JsonNode parse(InputStream in) throws IOException {
    try (JsonParser parser = MAPPER.getFactory().createParser(in)) {
      parser.nextToken();
      return readValue(parser);
    }
  }

  private static JsonNode readValue(JsonParser parser) throws IOException {
    JsonToken token = parser.currentToken();
    if (token == JsonToken.START_OBJECT) {
      return readObject(parser);
    }
    if (token == JsonToken.START_ARRAY) {
      return readArray(parser);
    }
    return MAPPER.readTree(parser);
  }

  private static ArrayNode readArray(JsonParser parser) throws IOException {
    ArrayNode array = JsonNodeFactory.instance.arrayNode();
    while (parser.nextToken() != JsonToken.END_ARRAY) {
      array.add(readValue(parser));
    }
    return array;
  }

  private static ObjectNode readObject(JsonParser parser) throws IOException {
    ObjectNode object = JsonNodeFactory.instance.objectNode();
    while (parser.nextToken() == JsonToken.FIELD_NAME) {
      String name = parser.currentName();
      parser.nextToken();
      JsonNode value = readValue(parser);
      if (!object.has(name)) {
        object.set(name, value);
      } else if (isSecondMinimumReadAsMaximum(object, name, value)) {
        object.set("maximum", value);
      } else {
        throw new IllegalArgumentException("Duplicate key in schema: " + name);
      }
    }
    return object;
  }

  private static boolean isSecondMinimumReadAsMaximum(
      ObjectNode object, String name, JsonNode value) {
    return name.equals("minimum")
        && !object.has("maximum")
        && value.isNumber()
        && value.decimalValue().compareTo(object.get("minimum").decimalValue()) > 0;
  }
}
