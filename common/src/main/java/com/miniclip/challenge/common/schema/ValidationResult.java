package com.miniclip.challenge.common.schema;

import java.util.List;

/**
 * Outcome of validating one event.
 *
 * @param violations human-readable violations, each prefixed with the JSON path; empty when valid
 */
public record ValidationResult(List<String> violations) {

  /** Keeps the list immutable. */
  public ValidationResult {
    violations = List.copyOf(violations);
  }

  /** True when the event has no violation. */
  public boolean isValid() {
    return violations.isEmpty();
  }
}
