package com.miniclip.challenge.normalizer.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NormalizerTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final Normalizer STANDARD = Normalizer.standard();

  private static JsonNode json(String text) throws Exception {
    return MAPPER.readTree(text);
  }

  private static JsonNode clean(Normalizer normalizer, String event) throws Exception {
    return assertInstanceOf(NormalizationResult.Clean.class, normalizer.normalize(json(event)))
        .event();
  }

  private static Normalizer custom(String rulesJson, TransformationRegistry registry) {
    return Normalizer.fromJson(
        new ByteArrayInputStream(rulesJson.getBytes(StandardCharsets.UTF_8)), registry);
  }

  private static final String INIT =
      "{\"event-type\":\"init\",\"time\":1,\"user-id\":\"u1\",\"country\":\"BR\",\"platform\":\"android\"}";

  // UT-N-1
  @Test
  void uppercasesAFieldAndLeavesTheOthersUntouched() throws Exception {
    JsonNode result = clean(STANDARD, INIT);

    assertEquals("ANDROID", result.get("platform").asText());
    assertEquals("init", result.get("event-type").asText());
    assertEquals(1, result.get("time").asInt());
    assertEquals("u1", result.get("user-id").asText());
  }

  // UT-N-2
  @Test
  void mapsTheCountryCodeToANameKeepingTheCode() throws Exception {
    JsonNode result = clean(STANDARD, INIT);

    assertEquals("BR", result.get("country").asText());
    assertEquals("BRAZIL", result.get("country_name").asText());
  }

  // UT-N-3
  @Test
  void anUnmappedIdIsReportedNotThrown() throws Exception {
    NormalizationResult result = STANDARD.normalize(json(INIT.replace("\"BR\"", "\"ZZ\"")));

    assertEquals(new NormalizationResult.Unknown("unmapped-id"), result);
  }

  // UT-N-4
  @Test
  void anIntegerUserIdBecomesAString() throws Exception {
    JsonNode init = clean(STANDARD, INIT.replace("\"u1\"", "42"));
    JsonNode purchase =
        clean(
            STANDARD,
            "{\"event-type\":\"in-app-purchase\",\"time\":1,\"purchase_value\":1.5,\"user-id\":42,\"product-id\":\"p\"}");

    assertEquals(TextNode.valueOf("42"), init.get("user-id"));
    assertEquals(TextNode.valueOf("42"), purchase.get("user-id"));
    assertEquals(
        TextNode.valueOf("42"), clean(STANDARD, INIT.replace("\"u1\"", "\"42\"")).get("user-id"));
  }

  @Test
  void upperCasesThePlatformInsideThePostMatchInfoAndSkipsAnAbsentSecondPlayer() throws Exception {
    String match =
        "{\"event-type\":\"match\",\"time\":1,\"user-a\":\"a\",\"user-b\":\"b\","
            + "\"user-a-postmatch-info\":{\"coin-balance-after-match\":1,\"level-after-match\":1,\"device\":\"d\",\"platform\":\"ios\"},"
            + "\"winner\":\"a\",\"game-tier\":1,\"duration\":60}";

    JsonNode result = clean(STANDARD, match);

    assertEquals("IOS", result.at("/user-a-postmatch-info/platform").asText());
    assertEquals("d", result.at("/user-a-postmatch-info/device").asText());
    assertEquals(true, result.path("user-b-postmatch-info").isMissingNode());
  }

  @Test
  void aValueOfTheWrongTypeIsAFailureNotAnException() throws Exception {
    assertEquals(
        new NormalizationResult.Unknown("invalid-value"),
        STANDARD.normalize(json(INIT.replace("\"android\"", "5"))));
    assertEquals(
        new NormalizationResult.Unknown("invalid-value"),
        STANDARD.normalize(json(INIT.replace("\"BR\"", "7"))));
    assertEquals(
        new NormalizationResult.Unknown("invalid-value"),
        STANDARD.normalize(json(INIT.replace("\"u1\"", "true"))));
    assertEquals(
        new NormalizationResult.Unknown("invalid-value"),
        STANDARD.normalize(json(INIT.replace("\"u1\"", "1.5"))));
  }

  @Test
  void neverChangesItsInput() throws Exception {
    JsonNode original = json(INIT);
    JsonNode snapshot = original.deepCopy();

    STANDARD.normalize(original);

    assertEquals(snapshot, original);
  }

  // UT-N-5: a rule for a new field is configuration only
  @Test
  void aRuleForANewFieldNeedsNoCode() throws Exception {
    Normalizer normalizer =
        custom(
            "{\"rules\":[{\"field\":\"winner\",\"transformation\":\"uppercase\",\"new-field\":false}]}",
            TransformationRegistry.standard(Map.of()));

    JsonNode result = clean(normalizer, "{\"winner\":\"bob\",\"x\":1}");

    assertEquals("BOB", result.get("winner").asText());
  }

  // UT-N-6: a new transformation is one class plus one registry entry
  @Test
  void aNewTransformationIsOneRegistryEntry() throws Exception {
    TransformationRegistry registry =
        TransformationRegistry.standard(Map.of())
            .register(
                "reverse",
                spec ->
                    value ->
                        new TransformationResult.Success(
                            TextNode.valueOf(
                                new StringBuilder(value.asText()).reverse().toString())));
    Normalizer normalizer =
        custom(
            "{\"rules\":[{\"field\":\"a\",\"transformation\":\"reverse\",\"new-field\":true,\"target\":\"b\"}]}",
            registry);

    JsonNode result = clean(normalizer, "{\"a\":\"abc\"}");

    assertEquals("cba", result.get("b").asText());
    assertEquals("abc", result.get("a").asText());
  }

  @Test
  void anUnknownTransformationFailsWhenTheRulesAreLoaded() {
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                custom(
                    "{\"rules\":[{\"field\":\"a\",\"transformation\":\"nope\",\"new-field\":false}]}",
                    TransformationRegistry.standard(Map.of())));

    assertEquals("Rule for 'a' uses an unknown transformation: nope", error.getMessage());
  }

  @Test
  void anUnknownMappingFailsWhenTheRulesAreLoaded() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            custom(
                "{\"rules\":[{\"field\":\"a\",\"transformation\":\"map-id\",\"mapping\":\"zzz\",\"new-field\":false}]}",
                TransformationRegistry.standard(Map.of())));
  }

  @Test
  void aTransformationNameCannotBeRegisteredTwice() {
    TransformationRegistry registry = TransformationRegistry.standard(Map.of());

    assertThrows(
        IllegalArgumentException.class,
        () -> registry.register("uppercase", spec -> Transformations.uppercase()));
  }

  @Test
  void aRuleWithAnUnknownPropertyIsRejected() {
    assertThrows(
        Exception.class,
        () ->
            custom(
                "{\"rules\":[{\"field\":\"a\",\"transformation\":\"uppercase\",\"typo\":1}]}",
                TransformationRegistry.standard(Map.of())));
  }

  // UT-N-7
  @Test
  void rulesRunInTheOrderOfTheFile() throws Exception {
    String rules =
        "{\"rules\":["
            + "{\"field\":\"p\",\"transformation\":\"uppercase\",\"new-field\":false},"
            + "{\"field\":\"p\",\"transformation\":\"to-text\",\"new-field\":true,\"target\":\"copy\"}]}";
    Normalizer normalizer = custom(rules, TransformationRegistry.standard(Map.of()));

    JsonNode result = clean(normalizer, "{\"p\":\"abc\"}");

    assertEquals("ABC", result.get("copy").asText());
  }

  @Test
  void aCleanEventIsNotCleanedAgainBecauseItsNewFieldsExist() throws Exception {
    JsonNode once = clean(STANDARD, INIT.replace("\"u1\"", "42"));

    assertEquals(
        new NormalizationResult.Unknown(Normalizer.TARGET_EXISTS), STANDARD.normalize(once));
  }

  @Test
  void anOverwritingRuleGivesTheSameValueWhenAppliedTwice() throws Exception {
    Normalizer overwriteOnly =
        custom(
            "{\"rules\":[{\"field\":\"platform\",\"transformation\":\"uppercase\",\"new-field\":false}]}",
            TransformationRegistry.standard(Map.of()));
    JsonNode once = clean(overwriteOnly, INIT);

    assertEquals(once, clean(overwriteOnly, once.toString()));
  }

  @Test
  void aNewFieldRuleNeverOverwritesAFieldTheEventAlreadyHas() throws Exception {
    JsonNode input = json(INIT.replace("\"platform\"", "\"country_name\":\"MARS\",\"platform\""));
    JsonNode snapshot = input.deepCopy();

    assertEquals(
        new NormalizationResult.Unknown(Normalizer.TARGET_EXISTS), STANDARD.normalize(input));
    assertEquals(snapshot, input);
  }

  @Test
  void aNewFieldThatIsExplicitlyNullStillCountsAsExisting() throws Exception {
    assertEquals(
        new NormalizationResult.Unknown(Normalizer.TARGET_EXISTS),
        STANDARD.normalize(
            json(INIT.replace("\"platform\"", "\"country_name\":null,\"platform\""))));
  }

  @Test
  void twoNewFieldRulesWritingTheSameTargetConflict() throws Exception {
    Normalizer normalizer =
        custom(
            "{\"rules\":["
                + "{\"field\":\"a\",\"transformation\":\"uppercase\",\"new-field\":true,\"target\":\"t\"},"
                + "{\"field\":\"b\",\"transformation\":\"uppercase\",\"new-field\":true,\"target\":\"t\"}]}",
            TransformationRegistry.standard(Map.of()));

    assertEquals(
        new NormalizationResult.Unknown(Normalizer.TARGET_EXISTS),
        normalizer.normalize(json("{\"a\":\"x\",\"b\":\"y\"}")));
  }

  @Test
  void aNewFieldRuleKeepsTheOriginalFieldAndCanWriteANestedTarget() throws Exception {
    Normalizer normalizer =
        custom(
            "{\"rules\":[{\"field\":\"platform\",\"transformation\":\"uppercase\","
                + "\"new-field\":true,\"target\":\"derived.platform_upper\"}]}",
            TransformationRegistry.standard(Map.of()));

    JsonNode result = clean(normalizer, INIT);

    assertEquals("android", result.get("platform").asText());
    assertEquals("ANDROID", result.at("/derived/platform_upper").asText());
  }

  @Test
  void aRuleLimitedToAnEventTypeSkipsTheOthers() throws Exception {
    Normalizer normalizer =
        custom(
            "{\"rules\":[{\"field\":\"user-id\",\"events\":[\"in-app-purchase\"],"
                + "\"transformation\":\"uppercase\",\"new-field\":true,\"target\":\"buyer\"}]}",
            TransformationRegistry.standard(Map.of()));

    JsonNode purchase =
        clean(normalizer, "{\"event-type\":\"in-app-purchase\",\"user-id\":\"u1\"}");
    JsonNode init = clean(normalizer, INIT);

    assertEquals("U1", purchase.get("buyer").asText());
    assertEquals(true, init.path("buyer").isMissingNode());
  }

  @Test
  void aSkippedEventTypeIsNotCheckedForAnExistingTarget() throws Exception {
    // country_name on a purchase is not touched by the init-only country rule
    JsonNode purchase =
        clean(
            STANDARD,
            "{\"event-type\":\"in-app-purchase\",\"time\":1,\"purchase_value\":1,\"user-id\":\"u\",\"product-id\":\"p\",\"country\":\"BR\",\"country_name\":\"x\"}");

    assertEquals("x", purchase.get("country_name").asText());
  }

  @Test
  void theShippedRulesStillGiveTheSameCleanInit() throws Exception {
    assertEquals(
        json(
            "{\"event-type\":\"init\",\"time\":1,\"user-id\":\"42\",\"country\":\"BR\","
                + "\"platform\":\"ANDROID\",\"country_name\":\"BRAZIL\"}"),
        clean(STANDARD, INIT.replace("\"u1\"", "42")));
  }

  @Test
  void theFirstFailingRuleStopsTheEvent() throws Exception {
    // platform is fine, the country is not: the whole event is unknown
    assertEquals(
        new NormalizationResult.Unknown("unmapped-id"),
        STANDARD.normalize(json(INIT.replace("\"BR\"", "\"XX\"").replace("android", "ios"))));
  }

  @Test
  void missingResourcesAreReported() {
    assertThrows(IllegalStateException.class, () -> Mapping.fromClasspath("mappings/none.csv"));
  }
}
