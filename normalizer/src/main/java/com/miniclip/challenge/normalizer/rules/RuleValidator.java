package com.miniclip.challenge.normalizer.rules;

import com.miniclip.challenge.common.event.EventType;
import java.util.List;
import java.util.Set;

/**
 * Checks a rule from the rules file and turns it into a {@link Rule}. Every mistake is found when
 * the rules are loaded, so a bad rules file stops the normalizer at startup instead of producing
 * wrong events.
 */
final class RuleValidator {

  private RuleValidator() {}

  /**
   * Validates a rule and builds it.
   *
   * @param spec the rule as written
   * @param registry the available transformations
   * @return the rule
   * @throws IllegalArgumentException when {@code new-field}, {@code target} or {@code events} are
   *     inconsistent, or the transformation or mapping is unknown
   */
  static Rule toRule(RuleSpec spec, TransformationRegistry registry) {
    String target = targetOf(spec);
    Set<String> events = eventsOf(spec);
    return new Rule(spec.field(), target, spec.newField(), events, registry.create(spec));
  }

  private static String targetOf(RuleSpec spec) {
    if (spec.newField() == null) {
      throw invalid(spec, "must declare new-field (true or false)");
    }
    if (!spec.newField()) {
      if (spec.target() != null) {
        throw invalid(
            spec, "has new-field false, so it overwrites the field and cannot name a target");
      }
      return spec.field();
    }
    if (spec.target() == null || spec.target().isBlank()) {
      throw invalid(spec, "has new-field true and must name the target field");
    }
    if (spec.target().equals(spec.field())) {
      throw invalid(spec, "has new-field true, so its target must differ from the field");
    }
    return spec.target();
  }

  private static Set<String> eventsOf(RuleSpec spec) {
    List<String> events = spec.events();
    if (events == null) {
      return Set.of();
    }
    if (events.isEmpty()) {
      throw invalid(spec, "has an empty events list, so it would never run");
    }
    for (String event : events) {
      if (EventType.fromWireName(event).isEmpty()) {
        throw invalid(spec, "names an unknown event type: " + event);
      }
    }
    return Set.copyOf(events);
  }

  private static IllegalArgumentException invalid(RuleSpec spec, String problem) {
    return new IllegalArgumentException("Rule for '" + spec.field() + "' " + problem);
  }
}
