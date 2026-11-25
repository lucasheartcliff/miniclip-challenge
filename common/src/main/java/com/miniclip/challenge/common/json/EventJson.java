package com.miniclip.challenge.common.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.miniclip.challenge.common.event.GameEvent;
import java.io.IOException;
import java.io.UncheckedIOException;

/** JSON (de)serialization of game events. Stateless and thread-safe. */
public final class EventJson {

  private static final ObjectMapper MAPPER =
      JsonMapper.builder()
          .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
          // Without this a JSON number with a fraction becomes a binary double in a tree, so a
          // purchase_value with more than about 15 significant digits changed on its way through
          // the normalizer, against ADR 0012 (revenue never goes through floating point).
          .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
          .build();

  private EventJson() {}

  /**
   * Serializes an event to JSON bytes.
   *
   * @param event the event to serialize
   * @return UTF-8 JSON
   */
  public static byte[] toBytes(GameEvent event) {
    try {
      return MAPPER.writeValueAsBytes(event);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException("Cannot serialize " + event.type(), e);
    }
  }

  /**
   * Serializes a JSON tree, for payloads handled as trees (for example cleaned events).
   *
   * @param tree the tree to serialize
   * @return UTF-8 JSON
   */
  public static byte[] toBytes(JsonNode tree) {
    try {
      return MAPPER.writeValueAsBytes(tree);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException("Cannot serialize JSON tree", e);
    }
  }

  /**
   * Serializes an event to a JSON string.
   *
   * @param event the event to serialize
   * @return JSON text
   */
  public static String toJson(GameEvent event) {
    return new String(toBytes(event), java.nio.charset.StandardCharsets.UTF_8);
  }

  /**
   * Deserializes an event.
   *
   * @param json JSON text of one event
   * @return the typed event
   * @throws UncheckedIOException when the JSON is malformed or does not fit any event type
   */
  public static GameEvent fromJson(String json) {
    try {
      return MAPPER.readValue(json, GameEvent.class);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException("Cannot deserialize event", e);
    }
  }

  /**
   * Parses JSON bytes into a tree without interpreting them as an event. Used to validate payloads
   * that may not be valid events.
   *
   * @param bytes JSON bytes
   * @return the parsed tree
   * @throws UncheckedIOException when the bytes are not valid JSON
   */
  public static JsonNode readTree(byte[] bytes) {
    try {
      return MAPPER.readTree(bytes);
    } catch (IOException e) {
      throw new UncheckedIOException("Not valid JSON", e);
    }
  }
}
