package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.JsonNode;

/** Outcome of one transformation: a new value, or the reason it could not be applied. */
public sealed interface TransformationResult {

  /**
   * The transformation worked.
   *
   * @param value the new value
   */
  record Success(JsonNode value) implements TransformationResult {}

  /**
   * The transformation could not be applied.
   *
   * @param reason a short code, for example {@code unmapped-id} or {@code invalid-value}
   */
  record Failure(String reason) implements TransformationResult {}
}
