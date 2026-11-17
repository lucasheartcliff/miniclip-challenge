package com.lucasheartcliff.detask.common;

/** Kafka topic names shared by all pipeline components. */
public final class Topics {

    /** Events as sent by the game server, before data quality rules are applied. */
    public static final String RAW_EVENTS = "events.raw";

    /** Events after the data quality transformations. */
    public static final String CLEAN_EVENTS = "events.clean";

    private Topics() {
    }
}
