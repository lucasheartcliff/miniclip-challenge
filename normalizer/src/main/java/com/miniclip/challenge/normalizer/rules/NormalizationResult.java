package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.JsonNode;

/** What happened to an event: it is clean, or it cannot be cleaned and why. */
public sealed interface NormalizationResult {

  /**
   * Every rule was applied.
   *
   * @param event the cleaned event, a new object
   */
  record Clean(JsonNode event) implements NormalizationResult {}

  /**
   * A rule could not be applied; the original event must be kept unchanged.
   *
   * @param reason the failure code of the rule, for example {@code unmapped-id}
   */
  record Unknown(String reason) implements NormalizationResult {}
}
