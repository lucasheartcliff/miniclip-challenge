package com.lucasheartcliff.detask.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class EventTypeTest {

    @Test
    void wireNamesMatchTheSchemaEnums() {
        assertEquals("init", EventType.INIT.wireName());
        assertEquals("match", EventType.MATCH.wireName());
        assertEquals("in-app-purchase", EventType.IN_APP_PURCHASE.wireName());
    }

    @Test
    void resolvesEveryTypeFromItsWireName() {
        for (EventType type : EventType.values()) {
            assertEquals(type, EventType.fromWireName(type.wireName()));
        }
    }

    @Test
    void rejectsUnknownWireName() {
        assertThrows(IllegalArgumentException.class, () -> EventType.fromWireName("login"));
    }
}
