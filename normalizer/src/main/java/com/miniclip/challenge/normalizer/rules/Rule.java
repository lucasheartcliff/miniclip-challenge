package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;

/**
 * A ready-to-run rule.
 *
 * @param sourcePath path of the field to read
 * @param targetPath path of the field to write; equal to {@code sourcePath} when the rule
 *     overwrites
 * @param newField true when the rule writes a new field and must never overwrite one
 * @param events {@code event-type} values the rule applies to; empty for every event type
 * @param transformation what to do with the value
 */
record Rule(
    String sourcePath,
    String targetPath,
    boolean newField,
    Set<String> events,
    Transformation transformation) {

  /** Whether the rule applies to an event, judged by its {@code event-type}. */
  boolean appliesTo(JsonNode event) {
    return events.isEmpty() || events.contains(event.path("event-type").asText());
  }
}
