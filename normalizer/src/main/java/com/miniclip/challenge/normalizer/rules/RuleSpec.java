package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * One rule as written in the rules file.
 *
 * @param field path of the field, with dots for nested fields (for example {@code
 *     user-a-postmatch-info.platform})
 * @param transformation name of a registered transformation
 * @param newField true to write the result to {@code target} and keep {@code field}; false to
 *     overwrite {@code field}. Required.
 * @param target path of the new field; required when {@code newField} is true, forbidden otherwise
 * @param mapping name of the mapping a {@code map-id} rule uses
 * @param events {@code event-type} values the rule applies to; every event type when absent
 * @param input {@code field} (the default) to transform the value of {@code field}, or {@code
 *     event} to compute a new field from the whole event with an {@link EventTransformation}
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record RuleSpec(
    @JsonProperty("field") String field,
    @JsonProperty("transformation") String transformation,
    @JsonProperty("new-field") Boolean newField,
    @JsonProperty("target") String target,
    @JsonProperty("mapping") String mapping,
    @JsonProperty("events") List<String> events,
    @JsonProperty("input") String input) {

  /** Input of a rule that transforms the value of one field. */
  public static final String FIELD_INPUT = "field";

  /** Input of a rule that computes a new field from the whole event. */
  public static final String EVENT_INPUT = "event";

  /** Whether the rule computes a new field from the whole event. */
  public boolean readsWholeEvent() {
    return EVENT_INPUT.equals(input);
  }

  /** How error messages name the rule: its field, or its target for a rule on the whole event. */
  String label() {
    return field != null ? field : "event -> " + target;
  }
}
