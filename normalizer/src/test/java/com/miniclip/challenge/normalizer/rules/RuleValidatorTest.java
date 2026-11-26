package com.miniclip.challenge.normalizer.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RuleValidatorTest {

  private static final TransformationRegistry REGISTRY = TransformationRegistry.standard(Map.of());

  private static RuleSpec spec(Boolean newField, String target, List<String> events) {
    return new RuleSpec("platform", "uppercase", newField, target, null, events, null);
  }

  private static String rejection(RuleSpec spec) {
    return assertThrows(IllegalArgumentException.class, () -> RuleValidator.toRule(spec, REGISTRY))
        .getMessage();
  }

  @Test
  void anOverwritingRuleWritesBackToItsField() {
    Rule rule = RuleValidator.toRule(spec(false, null, null), REGISTRY);

    assertEquals("platform", rule.sourcePath());
    assertEquals("platform", rule.targetPath());
    assertEquals(false, rule.newField());
    assertEquals(Set.of(), rule.events());
  }

  @Test
  void aNewFieldRuleWritesToItsTarget() {
    Rule rule = RuleValidator.toRule(spec(true, "platform_upper", List.of("init")), REGISTRY);

    assertEquals("platform_upper", rule.targetPath());
    assertEquals(true, rule.newField());
    assertEquals(Set.of("init"), rule.events());
  }

  @Test
  void aRuleMustDeclareNewField() {
    assertEquals(
        "Rule for 'platform' must declare new-field (true or false)",
        rejection(spec(null, null, null)));
  }

  @Test
  void anOverwritingRuleCannotNameATarget() {
    assertEquals(
        "Rule for 'platform' has new-field false, so it overwrites the field and cannot name a target",
        rejection(spec(false, "other", null)));
  }

  @Test
  void aNewFieldRuleMustNameItsTarget() {
    String expected = "Rule for 'platform' has new-field true and must name the target field";

    assertEquals(expected, rejection(spec(true, null, null)));
    assertEquals(expected, rejection(spec(true, " ", null)));
  }

  @Test
  void aNewFieldRuleCannotTargetItsOwnField() {
    assertEquals(
        "Rule for 'platform' has new-field true, so its target must differ from the field",
        rejection(spec(true, "platform", null)));
  }

  @Test
  void anUnknownEventTypeIsRejected() {
    assertEquals(
        "Rule for 'platform' names an unknown event type: inti",
        rejection(spec(false, null, List.of("init", "inti"))));
  }

  @Test
  void anEmptyEventsListIsRejected() {
    assertEquals(
        "Rule for 'platform' has an empty events list, so it would never run",
        rejection(spec(false, null, List.of())));
  }

  @Test
  void theRuleFileIsCheckedWhenLoaded() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            Normalizer.fromJson(
                new java.io.ByteArrayInputStream(
                    "{\"rules\":[{\"field\":\"a\",\"transformation\":\"uppercase\"}]}".getBytes()),
                REGISTRY));
  }
}
