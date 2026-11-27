package com.miniclip.challenge.common.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class CleanEventContractTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static List<String> check(String json) throws Exception {
    JsonNode event = MAPPER.readTree(json);
    return CleanEventContract.violations(event);
  }

  @Test
  void aCleanEventOfEachTypeSatisfiesTheContract() throws Exception {
    assertEquals(
        List.of(),
        check(
            "{\"event-type\":\"init\",\"time\":1,\"user-id\":\"42\",\"country_name\":\"BRAZIL\",\"platform\":\"IOS\"}"));
    assertEquals(
        List.of(),
        check("{\"event-type\":\"match\",\"time\":1,\"user-a\":\"a\",\"user-b\":\"b\"}"));
    assertEquals(
        List.of(),
        check(
            "{\"event-type\":\"in-app-purchase\",\"time\":1,\"user-id\":\"u\",\"purchase_value\":0.99}"));
  }

  @Test
  void aMissingOrNullFieldIsReported() throws Exception {
    assertEquals(
        List.of("init: missing country_name", "init: missing platform"),
        check(
            "{\"event-type\":\"init\",\"time\":1,\"user-id\":\"42\",\"country\":\"BR\",\"platform\":null}"));
  }

  @Test
  void aFieldOfTheWrongTypeIsReported() throws Exception {
    assertEquals(
        List.of("init: user-id must be text", "init: time must be number"),
        List.of(
                check(
                    "{\"event-type\":\"init\",\"time\":1,\"user-id\":42,\"country_name\":\"B\",\"platform\":\"P\"}"),
                check(
                    "{\"event-type\":\"init\",\"time\":\"1\",\"user-id\":\"42\",\"country_name\":\"B\",\"platform\":\"P\"}"))
            .stream()
            .flatMap(List::stream)
            .toList());
  }

  @Test
  void anUnknownEventTypeIsReported() throws Exception {
    assertEquals(List.of("unknown event-type 'login'"), check("{\"event-type\":\"login\"}"));
    assertEquals(List.of("unknown event-type ''"), check("{}"));
  }

  @Test
  void everyTypeStartsWithEventTypeAndTime() {
    for (EventType type : EventType.values()) {
      List<CleanEventContract.Field> fields = CleanEventContract.requiredFields(type);
      assertEquals(
          new CleanEventContract.Field("event-type", CleanEventContract.Kind.TEXT), fields.get(0));
      assertEquals(
          new CleanEventContract.Field("time", CleanEventContract.Kind.NUMBER), fields.get(1));
    }
  }
}
