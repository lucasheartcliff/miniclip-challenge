package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.node.TextNode;
import java.util.Locale;

/** The transformations the challenge requires, and the one that makes user ids uniform. */
public final class Transformations {

  private static final String INVALID_VALUE = "invalid-value";
  private static final String UNMAPPED_ID = "unmapped-id";

  private Transformations() {}

  /** Upper-cases a text value. A value that is not text is a failure. */
  public static Transformation uppercase() {
    return value ->
        value.isTextual()
            ? new TransformationResult.Success(
                TextNode.valueOf(value.asText().toUpperCase(Locale.ROOT)))
            : new TransformationResult.Failure(INVALID_VALUE);
  }

  /**
   * Replaces an id with its name. An id that is not in the mapping is a failure.
   *
   * @param mapping the id-to-name table
   */
  public static Transformation mapId(Mapping mapping) {
    return value ->
        value.isTextual()
            ? mapping
                .lookup(value.asText())
                .<TransformationResult>map(
                    name -> new TransformationResult.Success(TextNode.valueOf(name)))
                .orElseGet(() -> new TransformationResult.Failure(UNMAPPED_ID))
            : new TransformationResult.Failure(INVALID_VALUE);
  }

  /**
   * Turns a string or an integer into a string, so {@code 42} and {@code "42"} are the same user.
   * Any other type is a failure.
   */
  public static Transformation toText() {
    return value ->
        value.isTextual() || value.isIntegralNumber()
            ? new TransformationResult.Success(TextNode.valueOf(value.asText()))
            : new TransformationResult.Failure(INVALID_VALUE);
  }
}
