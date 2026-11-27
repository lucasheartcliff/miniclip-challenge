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
   * @throws IllegalArgumentException when {@code input}, {@code field}, {@code new-field}, {@code
   *     target} or {@code events} are inconsistent, or the transformation or mapping is unknown
   */
  static Rule toRule(RuleSpec spec, TransformationRegistry registry) {
    checkInput(spec);
    String target = targetOf(spec);
    Set<String> events = eventsOf(spec);
    String source = spec.readsWholeEvent() ? null : spec.field();
    return new Rule(source, target, spec.newField(), events, registry.create(spec));
  }

  private static void checkInput(RuleSpec spec) {
    String input = spec.input();
    if (input != null
        && !input.equals(RuleSpec.FIELD_INPUT)
        && !input.equals(RuleSpec.EVENT_INPUT)) {
      throw invalid(spec, "has an unknown input: " + input + " (use field or event)");
    }
    if (!spec.readsWholeEvent()) {
      if (spec.field() == null || spec.field().isBlank()) {
        throw invalid(spec, "must name the field it transforms");
      }
      return;
    }
    if (spec.field() != null) {
      throw invalid(spec, "reads the whole event, so it cannot name a field");
    }
    if (!Boolean.TRUE.equals(spec.newField())) {
      throw invalid(spec, "reads the whole event, so it must write a new field (new-field true)");
    }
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
    return new IllegalArgumentException("Rule for '" + spec.label() + "' " + problem);
  }
}
