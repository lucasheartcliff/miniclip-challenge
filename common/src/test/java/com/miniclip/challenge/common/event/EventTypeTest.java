package com.miniclip.challenge.common.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class EventTypeTest {

  @Test
  void findsEveryTypeByWireName() {
    for (EventType type : EventType.values()) {
      assertEquals(Optional.of(type), EventType.fromWireName(type.wireName()));
    }
  }

  @Test
  void unknownWireNameIsEmpty() {
    assertTrue(EventType.fromWireName("login").isEmpty());
    assertTrue(EventType.fromWireName(null).isEmpty());
  }

  @Test
  void schemaResourceFollowsWireName() {
    assertEquals("schemas/in-app-purchase.json", EventType.IN_APP_PURCHASE.schemaResource());
  }
}
