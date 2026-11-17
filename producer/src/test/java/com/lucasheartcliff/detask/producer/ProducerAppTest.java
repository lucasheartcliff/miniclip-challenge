package com.lucasheartcliff.detask.producer;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProducerAppTest {

    @Test
    void descriptionNamesTheComponent() {
        assertTrue(ProducerApp.description().startsWith("producer"));
    }
}
