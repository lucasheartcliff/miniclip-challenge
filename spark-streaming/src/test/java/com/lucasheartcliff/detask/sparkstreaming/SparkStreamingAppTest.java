package com.lucasheartcliff.detask.sparkstreaming;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SparkStreamingAppTest {

    @Test
    void descriptionNamesTheComponent() {
        assertTrue(SparkStreamingApp.description().startsWith("spark-streaming"));
    }
}
