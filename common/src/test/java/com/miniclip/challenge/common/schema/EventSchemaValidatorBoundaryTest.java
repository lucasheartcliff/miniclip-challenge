package com.miniclip.challenge.common.schema;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.miniclip.challenge.common.Samples;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Boundary and hostile data found by the QA review: every length limit of the challenge schemas,
 * text that is longer in UTF-16 than in code points, numbers beyond the usual ranges, and payloads
 * that the schema allows but that look odd. Where the schema accepts something surprising the test
 * says so: it documents a decision, it does not endorse the value.
 */
class EventSchemaValidatorBoundaryTest {

  private static final EventSchemaValidator VALIDATOR = EventSchemaValidator.fromClasspath();

  private static boolean valid(String json) {
    return VALIDATOR.validate(Samples.tree(json)).isValid();
  }

  /** A text field of an event, with the JSON of its current value and the limit of the schema. */
  private record Field(String name, String event, String current, int max) {

    String with(String text) {
      return event.replace(current, text);
    }
  }

  private static final List<Field> TEXT_FIELDS =
      List.of(
          new Field("init user-id", Samples.INIT, "\"user-id\":\"u1\"", 50),
          new Field("init country", Samples.INIT, "\"country\":\"BR\"", 100),
          new Field("init platform", Samples.INIT, "\"platform\":\"android\"", 100),
          new Field("purchase user-id", Samples.PURCHASE, "\"user-id\":\"u1\"", 50),
          new Field("purchase product-id", Samples.PURCHASE, "\"product-id\":\"coins-100\"", 100),
          new Field("match user-a", Samples.MATCH, "\"user-a\":\"u1\"", 50),
          new Field("match user-b", Samples.MATCH, "\"user-b\":\"u2\"", 50),
          new Field("match winner", Samples.MATCH, "\"winner\":\"u1\"", 50),
          new Field("match device", Samples.MATCH, "\"device\":\"pixel\"", 200),
          new Field("match post-match platform", Samples.MATCH, "\"platform\":\"android\"", 10));

  private static String jsonKeyOf(Field f) {
    return f.current().substring(0, f.current().indexOf(':') + 1);
  }

  @Test
  void everyTextFieldAcceptsItsMaximumLengthAndRejectsOneMore() {
    for (Field f : TEXT_FIELDS) {
      String atLimit = jsonKeyOf(f) + "\"" + "x".repeat(f.max()) + "\"";
      String overLimit = jsonKeyOf(f) + "\"" + "x".repeat(f.max() + 1) + "\"";

      assertTrue(valid(f.with(atLimit)), f.name() + " at " + f.max());
      assertFalse(valid(f.with(overLimit)), f.name() + " at " + (f.max() + 1));
    }
  }

  @Test
  void everyTextFieldRejectsAnEmptyString() {
    for (Field f : TEXT_FIELDS) {
      assertFalse(valid(f.with(jsonKeyOf(f) + "\"\"")), f.name() + " empty");
    }
  }

  @Test
  void lengthCountsCodePointsNotUtf16Units() {
    String emoji = "🎱"; // the 8-ball, two UTF-16 units and one code point
    Field userId = TEXT_FIELDS.get(0);

    assertTrue(valid(userId.with("\"user-id\":\"" + emoji.repeat(50) + "\"")), "50 code points");
    assertFalse(valid(userId.with("\"user-id\":\"" + emoji.repeat(51) + "\"")), "51 code points");
  }

  @Test
  void aStringOfOnlySpacesIsValidBecauseTheSchemaHasNoPattern() {
    // Documents a decision: nothing in the schema rejects blank text, so such a user-id is
    // accepted.
    assertTrue(valid(TEXT_FIELDS.get(0).with("\"user-id\":\"   \"")));
  }

  @Test
  void aMegabyteStringIsRejectedQuicklyWithoutBlowingUp() {
    String megabyte = "\"user-id\":\"" + "x".repeat(1_000_000) + "\"";
    long start = System.nanoTime();

    boolean ok = valid(TEXT_FIELDS.get(0).with(megabyte));

    assertFalse(ok);
    assertTrue((System.nanoTime() - start) / 1_000_000 < 2_000, "took too long");
  }

  @Test
  void anIntegerUserIdBeyondTheRangeOfALongIsValid() {
    assertTrue(valid(Samples.INIT.replace("\"u1\"", "123456789012345678901234567890")));
  }

  @Test
  void aTimeBeyondTheRangeOfALongIsValidBySchemaSoDownstreamJobsMustGuardIt() {
    // The schema only says time >= 0. The streaming job ignores times after year 9999; this test
    // pins that the schema itself lets them through.
    assertTrue(valid(Samples.INIT.replace("1700000000000", "9223372036854775807")));
    assertTrue(valid(Samples.INIT.replace("1700000000000", "1000000000000000000000000000000")));
  }

  @Test
  void aTimeWrittenAsAFloatOrInExponentFormIsNotAnInteger() {
    assertFalse(valid(Samples.INIT.replace("1700000000000", "5.0")));
    assertFalse(valid(Samples.INIT.replace("1700000000000", "1e3")));
    assertFalse(valid(Samples.INIT.replace("1700000000000", "\"1700000000000\"")));
  }

  @Test
  void purchaseValueAcceptsZeroExponentsAndVeryLargeFiniteNumbers() {
    assertTrue(valid(Samples.PURCHASE.replace("9.99", "0")));
    assertTrue(valid(Samples.PURCHASE.replace("9.99", "0.0")));
    assertTrue(valid(Samples.PURCHASE.replace("9.99", "1E2")));
    assertTrue(valid(Samples.PURCHASE.replace("9.99", "1e300")));
    assertFalse(valid(Samples.PURCHASE.replace("9.99", "-0.01")));
  }

  @Test
  void duplicateKeysInAPayloadAreReadAsTheLastValue() {
    // Jackson keeps the last of two equal keys. The validator and the normalizer see the same tree,
    // so what is validated is what is processed; the raw bytes still reach the unknown topic as
    // sent.
    assertTrue(
        valid(
            "{\"event-type\":\"init\",\"time\":-1,\"time\":5,\"user-id\":\"u\",\"country\":\"BR\",\"platform\":\"a\"}"));
    assertFalse(
        valid(
            "{\"event-type\":\"init\",\"time\":5,\"time\":-1,\"user-id\":\"u\",\"country\":\"BR\",\"platform\":\"a\"}"));
  }

  @Test
  void aMatchAgainstOneselfAndAWinnerWhoDidNotPlayAreValidBySchema() {
    // The schema has no cross-field rules. The generator never produces these; other producers
    // might.
    assertTrue(valid(Samples.MATCH.replace("\"user-b\":\"u2\"", "\"user-b\":\"u1\"")));
    assertTrue(valid(Samples.MATCH.replace("\"winner\":\"u1\"", "\"winner\":\"stranger\"")));
  }

  @Test
  void nullInPlaceOfARequiredValueIsRejectedForEveryType() {
    assertFalse(valid(Samples.INIT.replace("\"BR\"", "null")));
    assertFalse(valid(Samples.PURCHASE.replace("9.99", "null")));
    assertFalse(valid(Samples.MATCH.replace("\"winner\":\"u1\"", "\"winner\":null")));
    assertFalse(valid(Samples.INIT.replace("1700000000000", "null")));
  }
}
