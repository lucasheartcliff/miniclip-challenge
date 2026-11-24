package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One rule as written in the rules file.
 *
 * @param field path of the field, with dots for nested fields (for example {@code
 *     user-a-postmatch-info.platform})
 * @param transformation name of a registered transformation
 * @param target path where the result is written; the source field when absent
 * @param mapping name of the mapping a {@code map-id} rule uses
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record RuleSpec(
    @JsonProperty("field") String field,
    @JsonProperty("transformation") String transformation,
    @JsonProperty("target") String target,
    @JsonProperty("mapping") String mapping) {}
