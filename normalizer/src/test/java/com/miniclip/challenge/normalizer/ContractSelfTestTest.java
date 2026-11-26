package com.miniclip.challenge.normalizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.event.EventType;
import com.miniclip.challenge.common.schema.EventSchemaValidator;
import com.miniclip.challenge.normalizer.rules.Mapping;
import com.miniclip.challenge.normalizer.rules.Normalizer;
import com.miniclip.challenge.normalizer.rules.TransformationRegistry;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ContractSelfTestTest {

  private static final String UPPER_PLATFORMS =
      "{\"field\":\"platform\",\"transformation\":\"uppercase\",\"new-field\":false},";
  private static final String USER_ID_TEXT =
      "{\"field\":\"user-id\",\"transformation\":\"to-text\",\"new-field\":false}";

  private static Normalizer rules(String countryRule, String mappingCsv, String userIdRule) {
    Mapping countries =
        Mapping.fromCsv(new ByteArrayInputStream(mappingCsv.getBytes(StandardCharsets.UTF_8)));
    String json = "{\"rules\":[" + UPPER_PLATFORMS + countryRule + "," + userIdRule + "]}";
    return Normalizer.fromJson(
        new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)),
        TransformationRegistry.standard(Map.of("countries", countries)));
  }

  private static String countryRule(String target) {
    return "{\"field\":\"country\",\"transformation\":\"map-id\",\"mapping\":\"countries\","
        + "\"new-field\":true,\"target\":\""
        + target
        + "\"}";
  }

  private static String failure(Normalizer normalizer) {
    return assertThrows(IllegalStateException.class, () -> ContractSelfTest.verified(normalizer))
        .getMessage();
  }

  @Test
  void theShippedRulesSatisfyTheContract() {
    Normalizer standard = Normalizer.standard();

    assertSame(standard, ContractSelfTest.verified(standard));
  }

  @Test
  void renamingAFieldTheJobsReadStopsTheService() {
    String message =
        failure(rules(countryRule("country_label"), "code,name\nBR,BRAZIL\n", USER_ID_TEXT));

    assertTrue(message.contains("init: missing country_name"), message);
  }

  @Test
  void aFieldLeftWithTheWrongTypeStopsTheService() {
    String keepIntegerIds =
        "{\"field\":\"winner\",\"transformation\":\"uppercase\",\"new-field\":false}";

    String message =
        failure(rules(countryRule("country_name"), "code,name\nBR,BRAZIL\n", keepIntegerIds));

    assertTrue(message.contains("init: user-id must be text"), message);
    assertTrue(message.contains("in-app-purchase: user-id must be text"), message);
  }

  @Test
  void rulesThatRejectAValidSampleStopTheService() {
    String message =
        failure(rules(countryRule("country_name"), "code,name\nUS,UNITED STATES\n", USER_ID_TEXT));

    assertTrue(message.contains("init: the rules reject the sample event (unmapped-id)"), message);
  }

  @Test
  void theSamplesAreValidRawEventsOneForEachType() {
    EventSchemaValidator validator = EventSchemaValidator.fromClasspath();

    for (JsonNode sample : ContractSelfTest.samples()) {
      assertTrue(validator.validate(sample).isValid(), sample + " " + validator.validate(sample));
    }
    assertEquals(
        Arrays.stream(EventType.values()).map(EventType::wireName).sorted().toList(),
        ContractSelfTest.samples().stream()
            .map(sample -> sample.path("event-type").asText())
            .sorted()
            .toList());
  }
}
