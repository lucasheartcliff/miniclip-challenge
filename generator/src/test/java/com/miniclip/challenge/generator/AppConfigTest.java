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

    assertEquals("GENERATOR_SEED must be a whole number, was 'abc'", error.getMessage());
  }

  @Test
  void rejectsAnInvalidShare() {
    assertThrows(
        IllegalArgumentException.class,
        () -> AppConfig.fromEnv(Map.of("GENERATOR_LATE_SHARE", "2")));
  }

  /** Found by the QA review: NaN and Infinity parse as doubles and used to pass. */
  @Test
  void rejectsNaNAndInfinityEverywhereANumberIsRead() {
    for (String name :
        new String[] {
          "GENERATOR_EVENTS_PER_SECOND", "GENERATOR_LATE_SHARE", "GENERATOR_VERY_LATE_SHARE"
        }) {
      for (String bad : new String[] {"NaN", "Infinity", "-Infinity"}) {
        assertThrows(
            IllegalArgumentException.class,
            () -> AppConfig.fromEnv(Map.of(name, bad)),
            name + "=" + bad);
      }
    }
  }

  @Test
  void aSeedAndAUserPoolSizeMustBeWholeNumbers() {
    // A cast from double used to turn 2.5 into 2 and 1e30 into Long.MAX_VALUE without an error.
    for (String bad : new String[] {"2.5", "1e3", "NaN", "abc", "9223372036854775808"}) {
      assertThrows(
          IllegalArgumentException.class,
          () -> AppConfig.fromEnv(Map.of("GENERATOR_SEED", bad)),
          "seed " + bad);
    }
    for (String bad : new String[] {"2.5", "1e10", "NaN", "2147483648"}) {
      assertThrows(
          IllegalArgumentException.class,
          () -> AppConfig.fromEnv(Map.of("GENERATOR_MAX_USERS", bad)),
          "max users " + bad);
    }
  }

  @Test
  void aNegativeAndAVeryLargeSeedAreValidWholeNumbers() {
    assertEquals(-7L, AppConfig.fromEnv(Map.of("GENERATOR_SEED", "-7")).simulation().seed());
    assertEquals(
        Long.MAX_VALUE,
        AppConfig.fromEnv(Map.of("GENERATOR_SEED", "9223372036854775807")).simulation().seed());
  }

  @Test
  void aRateOfZeroOrBelowIsRejectedByTheLoop() {
    // The config reads the number; the loop owns the rule that it must be positive.
    assertEquals(
        0.0, AppConfig.fromEnv(Map.of("GENERATOR_EVENTS_PER_SECOND", "0")).eventsPerSecond());
  }
}
