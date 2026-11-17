package com.lucasheartcliff.detask.sparkbatch;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SparkBatchAppTest {

    @Test
    void descriptionNamesTheComponent() {
        assertTrue(SparkBatchApp.description().startsWith("spark-batch"));
    }
}
