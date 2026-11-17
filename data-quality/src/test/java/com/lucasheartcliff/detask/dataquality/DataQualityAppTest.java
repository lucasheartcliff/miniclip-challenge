package com.lucasheartcliff.detask.dataquality;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DataQualityAppTest {

    @Test
    void descriptionNamesTheComponent() {
        assertTrue(DataQualityApp.description().startsWith("data-quality"));
    }
}
