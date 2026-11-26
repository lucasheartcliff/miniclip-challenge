package com.miniclip.challenge.normalizer.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventLevelRulesTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String PURCHASE =
      "{\"event-type\":\"in-app-purchase\",\"time\":1,\"purchase_value\":25,\"user-id\":\"u\",\"product-id\":\"cue-gold\"}";
  private static final String INIT =
      "{\"event-type\":\"init\",\"time\":1,\"user-id\":\"u\",\"country\":\"BR\",\"platform\":\"android\"}";

  /** A new field computed from two fields: a purchase of 20 or more of a gold product. */
  private static final EventTransformation BIG_GOLD_PURCHASE =
      event ->
          new TransformationResult.Success(
              BooleanNode.valueOf(
                  event.path("purchase_value").asDouble() >= 20
                      && event.path("product-id").asText().endsWith("-gold")));

  private static TransformationRegistry registry() {
    return TransformationRegistry.standard(
            Map.of("countries", Mapping.fromClasspath("mappings/countries.csv")))
        .registerEventLevel("big-gold-purchase", spec -> BIG_GOLD_PURCHASE);
  }

  private static RuleSpec eventRule(
      String transformation, Boolean newField, String target, List<String> events) {
    return new RuleSpec(null, transformation, newField, target, null, events, "event");
  }

  private static JsonNode clean(Normalizer normalizer, String event) throws Exception {
    return assertInstanceOf(
            NormalizationResult.Clean.class, normalizer.normalize(MAPPER.readTree(event)))
        .event();
  }

  private static String rejection(RuleSpec spec, TransformationRegistry registry) {
    return assertThrows(
            IllegalArgumentException.class, () -> Normalizer.of(List.of(spec), registry))
        .getMessage();
  }

  @Test
  void aNewFieldIsComputedFromTwoFieldsOfOneEventType() throws Exception {
    Normalizer normalizer =
        Normalizer.of(
            List.of(
                eventRule(
                    "big-gold-purchase", true, "big_gold_purchase", List.of("in-app-purchase"))),
            registry());

    JsonNode purchase = clean(normalizer, PURCHASE);
    JsonNode cheap = clean(normalizer, PURCHASE.replace("25", "5"));
    JsonNode init = clean(normalizer, INIT);

    assertEquals(true, purchase.get("big_gold_purchase").asBoolean());
    assertEquals(25, purchase.get("purchase_value").asInt());
    assertEquals(false, cheap.get("big_gold_purchase").asBoolean());
    assertEquals(true, init.path("big_gold_purchase").isMissingNode());
  }

  @Test
  void theSameRulesCanBeWrittenInJson() throws Exception {
    String json =
        "{\"rules\":[{\"input\":\"event\",\"events\":[\"in-app-purchase\"],"
            + "\"transformation\":\"big-gold-purchase\",\"new-field\":true,\"target\":\"big_gold_purchase\"}]}";
    Normalizer normalizer =
        Normalizer.fromJson(new java.io.ByteArrayInputStream(json.getBytes()), registry());

    assertEquals(true, clean(normalizer, PURCHASE).get("big_gold_purchase").asBoolean());
  }

  @Test
  void anEventRuleSeesTheFieldsWrittenByEarlierRules() throws Exception {
    TransformationRegistry registry =
        registry()
            .registerEventLevel(
                "label",
                spec ->
                    event ->
                        new TransformationResult.Success(
                            TextNode.valueOf(
                                event.path("platform").asText()
                                    + "@"
                                    + event.path("country_name").asText())));
    Normalizer normalizer =
        Normalizer.of(
            List.of(
                new RuleSpec("platform", "uppercase", false, null, null, null, null),
                new RuleSpec("country", "map-id", true, "country_name", "countries", null, "field"),
                eventRule("label", true, "label", List.of("init"))),
            registry);

    assertEquals("ANDROID@BRAZIL", clean(normalizer, INIT).get("label").asText());
  }

  @Test
  void anEventRuleCannotChangeTheEvent() throws Exception {
    TransformationRegistry registry =
        registry()
            .registerEventLevel(
                "vandal",
                spec ->
                    event -> {
                      ((ObjectNode) event).put("user-id", "hacked");
                      return new TransformationResult.Success(TextNode.valueOf("x"));
                    });
    Normalizer normalizer = Normalizer.of(List.of(eventRule("vandal", true, "v", null)), registry);

    JsonNode result = clean(normalizer, PURCHASE);

    assertEquals("u", result.get("user-id").asText());
    assertEquals("x", result.get("v").asText());
  }

  @Test
  void aFailureSendsTheEventToUnknown() throws Exception {
    TransformationRegistry registry =
        registry()
            .registerEventLevel(
                "picky", spec -> event -> new TransformationResult.Failure("invalid-value"));
    Normalizer normalizer = Normalizer.of(List.of(eventRule("picky", true, "p", null)), registry);

    assertEquals(
        new NormalizationResult.Unknown("invalid-value"),
        normalizer.normalize(MAPPER.readTree(PURCHASE)));
  }

  @Test
  void anEventRuleNeverOverwritesAnExistingField() throws Exception {
    Normalizer normalizer =
        Normalizer.of(
            List.of(eventRule("big-gold-purchase", true, "product-id", null)), registry());

    assertEquals(
        new NormalizationResult.Unknown(Normalizer.TARGET_EXISTS),
        normalizer.normalize(MAPPER.readTree(PURCHASE)));
  }

  @Test
  void anEventRuleMustWriteANewField() {
    assertEquals(
        "Rule for 'event -> b' reads the whole event, so it must write a new field (new-field true)",
        rejection(eventRule("big-gold-purchase", false, "b", null), registry()));
    assertEquals(
        "Rule for 'event -> null' reads the whole event, so it must write a new field (new-field true)",
        rejection(eventRule("big-gold-purchase", null, null, null), registry()));
    assertEquals(
        "Rule for 'event -> null' has new-field true and must name the target field",
        rejection(eventRule("big-gold-purchase", true, null, null), registry()));
  }

  @Test
  void anEventRuleCannotNameAField() {
    assertEquals(
        "Rule for 'platform' reads the whole event, so it cannot name a field",
        rejection(
            new RuleSpec("platform", "big-gold-purchase", true, "b", null, null, "event"),
            registry()));
  }

  @Test
  void theInputMustMatchTheTransformation() {
    assertEquals(
        "Rule for 'platform' uses big-gold-purchase, which reads the whole event, so the rule needs \"input\": \"event\"",
        rejection(
            new RuleSpec("platform", "big-gold-purchase", true, "b", null, null, null),
            registry()));
    assertEquals(
        "Rule for 'event -> b' uses uppercase, which reads one field, so the rule cannot have \"input\": \"event\"",
        rejection(eventRule("uppercase", true, "b", null), registry()));
  }

  @Test
  void anUnknownInputIsRejected() {
    assertEquals(
        "Rule for 'platform' has an unknown input: payload (use field or event)",
        rejection(
            new RuleSpec("platform", "uppercase", false, null, null, null, "payload"), registry()));
  }

  @Test
  void aFieldRuleMustNameItsField() {
    assertEquals(
        "Rule for 'event -> b' must name the field it transforms",
        rejection(new RuleSpec(null, "uppercase", true, "b", null, null, "field"), registry()));
  }

  @Test
  void eventLevelAndFieldNamesShareOneNamespace() {
    assertThrows(
        IllegalArgumentException.class,
        () -> registry().registerEventLevel("uppercase", spec -> BIG_GOLD_PURCHASE));
  }

  @Test
  void rulesWrittenInCodePassTheSameChecksAsRulesFromAFile() {
    assertEquals(
        "Rule for 'platform' must declare new-field (true or false)",
        rejection(new RuleSpec("platform", "uppercase", null, null, null, null, null), registry()));
  }
}
