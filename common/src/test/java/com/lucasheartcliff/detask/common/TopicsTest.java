package com.lucasheartcliff.detask.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class TopicsTest {

    @Test
    void rawAndCleanTopicsAreDistinct() {
        assertEquals("events.raw", Topics.RAW_EVENTS);
        assertEquals("events.clean", Topics.CLEAN_EVENTS);
        assertNotEquals(Topics.RAW_EVENTS, Topics.CLEAN_EVENTS);
    }
}
