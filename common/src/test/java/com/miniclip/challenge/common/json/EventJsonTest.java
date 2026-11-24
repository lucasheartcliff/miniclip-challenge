package com.miniclip.challenge.common.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.Samples;
import com.miniclip.challenge.common.event.EventType;
import com.miniclip.challenge.common.event.GameEvent;
import com.miniclip.challenge.common.event.InAppPurchaseEvent;
import com.miniclip.challenge.common.event.InitEvent;
import com.miniclip.challenge.common.event.MatchEvent;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** UT-C-4: every event type survives a serialization round trip. */
class EventJsonTest {

  @ParameterizedTest
  @ValueSource(strings = {Samples.INIT, Samples.PURCHASE, Samples.MATCH})
  void roundTripKeepsEveryField(String json) {
    GameEvent event = EventJson.fromJson(json);

    assertEquals(Samples.tree(json), Samples.tree(EventJson.toJson(event)));
    assertEquals(event, EventJson.fromJson(EventJson.toJson(event)));
  }

  @Test
  void deserializesEachSampleIntoItsType() {
    assertInstanceOf(InitEvent.class, EventJson.fromJson(Samples.INIT));
    assertInstanceOf(InAppPurchaseEvent.class, EventJson.fromJson(Samples.PURCHASE));
    assertInstanceOf(MatchEvent.class, EventJson.fromJson(Samples.MATCH));
  }

  @Test
  void typeMatchesTheEventType() {
    assertEquals(EventType.INIT, EventJson.fromJson(Samples.INIT).type());
    assertEquals(EventType.MATCH, EventJson.fromJson(Samples.MATCH).type());
    assertEquals(EventType.IN_APP_PURCHASE, EventJson.fromJson(Samples.PURCHASE).type());
  }

  @Test
  void integerUserIdIsReadAsString() {
    InitEvent event = (InitEvent) EventJson.fromJson(Samples.INIT.replace("\"u1\"", "42"));

    assertEquals("42", event.userId());
  }

  @Test
  void purchaseValueKeepsItsDecimalPlaces() {
    InAppPurchaseEvent event = (InAppPurchaseEvent) EventJson.fromJson(Samples.PURCHASE);

    assertEquals(new BigDecimal("9.99"), event.purchaseValue());
    assertEquals(
        new BigDecimal("0.10"),
        ((InAppPurchaseEvent) EventJson.fromJson(Samples.PURCHASE.replace("9.99", "0.10")))
            .purchaseValue());
  }

  @Test
  void absentSecondPlayerInfoIsKeptAbsent() {
    String json = Samples.MATCH.replaceAll(",\"user-b-postmatch-info\":\\{[^}]*\\}", "");
    MatchEvent event = (MatchEvent) EventJson.fromJson(json);

    assertNull(event.userBPostMatchInfo());
    assertFalse(EventJson.toJson(event).contains("user-b-postmatch-info"));
  }

  @Test
  void bytesAreUtf8Json() {
    GameEvent event = EventJson.fromJson(Samples.INIT);

    assertEquals(
        EventJson.toJson(event), new String(EventJson.toBytes(event), StandardCharsets.UTF_8));
  }

  @Test
  void readTreeParsesJson() {
    JsonNode tree = EventJson.readTree("{\"a\":1}".getBytes(StandardCharsets.UTF_8));

    assertEquals(1, tree.get("a").asInt());
  }

  @Test
  void aTreeSerializesToTheSameJson() {
    JsonNode tree = Samples.tree(Samples.INIT);

    assertEquals(tree, EventJson.readTree(EventJson.toBytes(tree)));
  }

  @Test
  void malformedJsonIsRejected() {
    assertThrows(UncheckedIOException.class, () -> EventJson.fromJson("not json"));
    assertThrows(
        UncheckedIOException.class,
        () -> EventJson.readTree("{oops".getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void unknownEventTypeIsRejected() {
    assertThrows(
        UncheckedIOException.class,
        () -> EventJson.fromJson("{\"event-type\":\"login\",\"time\":1}"));
  }

  @Test
  void aTreeKeepsEveryDigitOfADecimalValue() {
    String json = Samples.PURCHASE.replace("9.99", "12345678901234567.89");

    String written = new String(EventJson.toBytes(Samples.tree(json)), StandardCharsets.UTF_8);

    assertEquals(true, written.contains("\"purchase_value\":12345678901234567.89"), written);
  }
}
