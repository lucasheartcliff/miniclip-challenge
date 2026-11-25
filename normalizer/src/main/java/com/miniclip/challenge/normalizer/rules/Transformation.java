package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.JsonNode;

/** A change applied to the value of one field. Implementations must be stateless. */
@FunctionalInterface
public interface Transformation {

  /**
   * Transforms a value.
   *
   * @param value the current value of the field, never null
   * @return the new value, or a failure that sends the whole event to the unknown topic
   */
  TransformationResult apply(JsonNode value);
}
