package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Reads and writes fields by dotted path, for example {@code user-a-postmatch-info.platform}. */
final class JsonPaths {

  private JsonPaths() {}

  /** The value at a path, or null when any step is missing or not an object. */
  static JsonNode get(JsonNode root, String path) {
    JsonNode current = root;
    for (String step : path.split("\\.")) {
      if (current == null || !current.isObject()) {
        return null;
      }
      current = current.get(step);
    }
    return current;
  }

  /** Writes a value at a path, creating the objects on the way. The parents must be objects. */
  static void set(ObjectNode root, String path, JsonNode value) {
    String[] steps = path.split("\\.");
    ObjectNode current = root;
    for (int i = 0; i < steps.length - 1; i++) {
      JsonNode next = current.get(steps[i]);
      current = next instanceof ObjectNode object ? object : current.putObject(steps[i]);
    }
    current.set(steps[steps.length - 1], value);
  }
}
