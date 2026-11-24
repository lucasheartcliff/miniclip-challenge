package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AppConfigTest {

  @Test
  void usesDefaultsWhenNothingIsSet() {
    AppConfig config = AppConfig.fromEnv(Map.of());

    assertEquals("localhost:29092", config.bootstrapServers());
    assertEquals("game-events", config.topic());
    assertEquals(5000, config.eventsPerSecond());
    assertEquals(GeneratorConfig.defaults(), config.simulation());
  }

  @Test
  void readsEveryVariable() {
    AppConfig config =
        AppConfig.fromEnv(
            Map.of(
                "KAFKA_BOOTSTRAP_SERVERS", "kafka:9092",
                "GENERATOR_TOPIC", "raw",
                "GENERATOR_EVENTS_PER_SECOND", "250.5",
                "GENERATOR_SEED", "7",
                "GENERATOR_MAX_USERS", "10",
                "GENERATOR_LATE_SHARE", "0.2",
                "GENERATOR_VERY_LATE_SHARE", "0.1"));

    assertEquals("kafka:9092", config.bootstrapServers());
    assertEquals("raw", config.topic());
    assertEquals(250.5, config.eventsPerSecond());
    assertEquals(7, config.simulation().seed());
    assertEquals(10, config.simulation().maxUsers());
    assertEquals(0.2, config.simulation().late().lateShare());
    assertEquals(0.1, config.simulation().late().veryLateShare());
  }

  @Test
  void blankValueFallsBackToTheDefault() {
    assertEquals(
        5000, AppConfig.fromEnv(Map.of("GENERATOR_EVENTS_PER_SECOND", " ")).eventsPerSecond());
  }

  @Test
  void rejectsANonNumericValueNamingTheVariable() {
    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> AppConfig.fromEnv(Map.of("GENERATOR_SEED", "abc")));

    assertEquals("GENERATOR_SEED must be a number, was 'abc'", error.getMessage());
  }

  @Test
  void rejectsAnInvalidShare() {
    assertThrows(
        IllegalArgumentException.class,
        () -> AppConfig.fromEnv(Map.of("GENERATOR_LATE_SHARE", "2")));
  }
}
