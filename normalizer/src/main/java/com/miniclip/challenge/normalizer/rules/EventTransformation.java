package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Computes the value of a new field from the whole event, for example from several of its fields.
 * Rules that use one have {@code "input": "event"} and must write a new field (ADR 0027).
 * Implementations must be stateless.
 */
@FunctionalInterface
public interface EventTransformation {

  /**
   * Computes the new value.
   *
   * @param event a copy of the event as the earlier rules left it; changing it has no effect
   * @return the value of the new field, or a failure that sends the whole event to the unknown
   *     topic
   */
  TransformationResult apply(JsonNode event);
}
