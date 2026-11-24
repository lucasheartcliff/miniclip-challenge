package com.miniclip.challenge.common.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.Samples;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class EventSchemaValidatorTest {

  private static final EventSchemaValidator VALIDATOR = EventSchemaValidator.fromClasspath();

  private static ValidationResult validate(String json) {
    return VALIDATOR.validate(Samples.tree(json));
  }

  private static void assertViolation(String json, String expectedPart) {
    ValidationResult result = validate(json);
    assertFalse(result.isValid(), "expected a violation for " + json);
    assertTrue(
        result.violations().stream().anyMatch(v -> v.contains(expectedPart)),
        result.violations().toString());
  }

  // UT-C-1: valid events pass, invalid ones return violations

  @ParameterizedTest
  @ValueSource(strings = {Samples.INIT, Samples.PURCHASE, Samples.MATCH})
  void acceptsValidEvents(String json) {
    assertTrue(validate(json).isValid(), validate(json).violations().toString());
  }

  @Test
  void rejectsMissingRequiredField() {
    assertViolation(Samples.INIT.replace(",\"country\":\"BR\"", ""), "$.country: missing required");
    assertViolation(Samples.PURCHASE.replace(",\"product-id\":\"coins-100\"", ""), "$.product-id");
    assertViolation(Samples.MATCH.replace(",\"winner\":\"u1\"", ""), "$.winner");
  }

  @Test
  void rejectsWrongType() {
    assertViolation(Samples.INIT.replace("1700000000000", "\"now\""), "$.time: wrong type");
    assertViolation(Samples.INIT.replace("1700000000000", "1.5"), "$.time: wrong type");
    assertViolation(Samples.PURCHASE.replace("9.99", "\"9.99\""), "$.purchase_value: wrong type");
  }

  @Test
  void rejectsExtraProperty() {
    assertViolation(Samples.INIT.replace("}", ",\"extra\":1}"), "$.extra: property not allowed");
    assertViolation(
        Samples.MATCH.replace("\"device\":\"pixel\"", "\"device\":\"pixel\",\"x\":1"),
        "$.user-a-postmatch-info.x: property not allowed");
  }

  @Test
  void rejectsNegativeNumbers() {
    assertViolation(Samples.INIT.replace("1700000000000", "-1"), "$.time: must be >= 0");
    assertViolation(Samples.PURCHASE.replace("9.99", "-0.01"), "$.purchase_value: must be >= 0");
  }

  @Test
  void rejectsWrongEventTypeValue() {
    assertViolation(Samples.INIT.replace("\"init\"", "\"login\""), "$.event-type");
    assertViolation(Samples.INIT.replace("\"event-type\"", "\"kind\""), "$.event-type");
    assertViolation("{\"event-type\":5}", "$.event-type");
  }

  @Test
  void rejectsNonObjectRoot() {
    assertEquals(List.of("$: must be a JSON object"), validate("[1]").violations());
  }

  @Test
  void rejectsNumbersThatAreNotFinite() {
    // Jackson reads 1e999 as a double Infinity; asking for its decimal value would throw.
    assertViolation(
        Samples.PURCHASE.replace("9.99", "1e999"), "$.purchase_value: must be a finite number");
    assertViolation(
        Samples.PURCHASE.replace("9.99", "-1e999"), "$.purchase_value: must be a finite number");
  }

  @Test
  void validatesNestedPostMatchInfo() {
    assertViolation(
        Samples.MATCH.replace("\"level-after-match\":2", "\"level-after-match\":-2"),
        "$.user-a-postmatch-info.level-after-match: must be >= 0");
  }

  @Test
  void secondPlayerInfoIsOptional() {
    String withoutB = Samples.MATCH.replaceAll(",\"user-b-postmatch-info\":\\{[^}]*\\}", "");

    assertTrue(validate(withoutB).isValid());
  }

  @Test
  void firstPlayerInfoIsRequired() {
    String withoutA = Samples.MATCH.replaceAll("\"user-a-postmatch-info\":\\{[^}]*\\},", "");

    assertViolation(withoutA, "$.user-a-postmatch-info: missing required");
  }

  // UT-C-2: user-id is a string or an integer, 1 to 50 characters

  @ParameterizedTest
  @ValueSource(strings = {"\"u1\"", "42", "0"})
  void acceptsStringAndIntegerUserId(String userId) {
    assertTrue(validate(Samples.INIT.replace("\"u1\"", userId)).isValid());
    assertTrue(validate(Samples.PURCHASE.replace("\"u1\"", userId)).isValid());
  }

  @Test
  void rejectsInvalidUserId() {
    assertViolation(Samples.INIT.replace("\"u1\"", "\"\""), "$.user-id: length must be >= 1");
    assertViolation(
        Samples.INIT.replace("\"u1\"", "\"" + "x".repeat(51) + "\""),
        "$.user-id: length must be <= 50");
    assertViolation(Samples.INIT.replace("\"u1\"", "-3"), "$.user-id: must be >= 0");
    assertViolation(Samples.INIT.replace("\"u1\"", "true"), "$.user-id: wrong type");
    assertTrue(validate(Samples.INIT.replace("\"u1\"", "\"" + "x".repeat(50) + "\"")).isValid());
  }

  @Test
  void matchUsersMustBeStrings() {
    assertViolation(
        Samples.MATCH.replace("\"user-a\":\"u1\"", "\"user-a\":1"), "$.user-a: wrong type");
  }

  // UT-C-3: game-tier is 1..5 although the schema declares minimum twice

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4, 5})
  void acceptsTiersOneToFive(int tier) {
    assertTrue(
        validate(Samples.MATCH.replace("\"game-tier\":3", "\"game-tier\":" + tier)).isValid());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 6, -1})
  void rejectsTiersOutsideOneToFive(int tier) {
    assertViolation(
        Samples.MATCH.replace("\"game-tier\":3", "\"game-tier\":" + tier), "$.game-tier");
  }

  @Test
  void validationResultIsImmutable() {
    List<String> source = new java.util.ArrayList<>(List.of("a"));
    ValidationResult result = new ValidationResult(source);
    source.add("b");

    assertEquals(List.of("a"), result.violations());
  }

  // Keywords the challenge schemas do not use today, exercised with inline schemas.

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "array|[1]|{}",
        "boolean|true|1",
        "null|null|1",
        "object|{}|1",
        "number|1.5|\"x\"",
        "string|\"x\"|1"
      })
  void typeKeywordAcceptsMatchingAndRejectsOtherValues(String type, String good, String bad) {
    JsonNode schema = Samples.tree("{\"type\":\"" + type + "\"}");

    assertTrue(EventSchemaValidator.validateAgainst(schema, Samples.tree(good)).isEmpty());
    assertFalse(EventSchemaValidator.validateAgainst(schema, Samples.tree(bad)).isEmpty());
  }

  @Test
  void unknownTypeKeywordAcceptsAnything() {
    JsonNode schema = Samples.tree("{\"type\":\"any\"}");

    assertTrue(EventSchemaValidator.validateAgainst(schema, Samples.tree("1")).isEmpty());
  }

  @Test
  void additionalPropertiesTrueAllowsExtraFields() {
    JsonNode schema =
        Samples.tree("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":true}");

    assertTrue(EventSchemaValidator.validateAgainst(schema, Samples.tree("{\"x\":1}")).isEmpty());
  }

  @Test
  void enumRejectsValuesOutsideTheList() {
    JsonNode schema = Samples.tree("{\"enum\":[\"a\",\"b\"]}");

    assertTrue(EventSchemaValidator.validateAgainst(schema, Samples.tree("\"a\"")).isEmpty());
    assertFalse(EventSchemaValidator.validateAgainst(schema, Samples.tree("\"c\"")).isEmpty());
  }
}
