package com.lucasheartcliff.detask.common;

import java.util.Arrays;

/** Event types emitted by the 8ballpool game server, identified by their {@code event-type} wire value. */
public enum EventType {
    INIT("init"),
    MATCH("match"),
    IN_APP_PURCHASE("in-app-purchase");

    private final String wireName;

    EventType(String wireName) {
        this.wireName = wireName;
    }

    /** Returns the value of the {@code event-type} field as defined in the JSON schemas. */
    public String wireName() {
        return wireName;
    }

    /**
     * Resolves an event type from its wire value.
     *
     * @param wireName the {@code event-type} field value
     * @return the matching event type
     * @throws IllegalArgumentException if the value is not a known event type
     */
    public static EventType fromWireName(String wireName) {
        return Arrays.stream(values())
                .filter(type -> type.wireName.equals(wireName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown event type: " + wireName));
    }
}
