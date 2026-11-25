package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** UT-G-9: invalid configuration fails with a clear message. */
class GeneratorConfigTest {

  private static GeneratorConfig with(
      double init, double purchase, int maxUsers, List<String> countries, List<String> platforms) {
    return new GeneratorConfig(
        1, init, purchase, 0.2, 0.1, maxUsers, countries, platforms, LateEventConfig.none());
  }

  private static final List<String> OK = List.of("BR");

  @Test
  void defaultsAreValid() {
    GeneratorConfig config = GeneratorConfig.defaults();

    assertEquals(20, config.countries().size());
  }

  @Test
  void sharesMustBeBetweenZeroAndOne() {
    assertThrows(IllegalArgumentException.class, () -> with(-0.1, 0.1, 10, OK, OK));
    assertThrows(IllegalArgumentException.class, () -> with(0.1, 1.1, 10, OK, OK));
    assertThrows(IllegalArgumentException.class, () -> with(Double.NaN, 0.1, 10, OK, OK));
  }

  @Test
  void initAndPurchaseSharesMustNotExceedOne() {
    IllegalArgumentException error =
        assertThrows(IllegalArgumentException.class, () -> with(0.6, 0.6, 10, OK, OK));

    assertEquals("initShare + purchaseShare must not exceed 1", error.getMessage());
  }

  @Test
  void poolNeedsAtLeastTwoUsers() {
    assertThrows(IllegalArgumentException.class, () -> with(0.1, 0.1, 1, OK, OK));
  }

  @Test
  void countriesAndPlatformsMustNotBeEmpty() {
    assertThrows(IllegalArgumentException.class, () -> with(0.1, 0.1, 10, List.of(), OK));
    assertThrows(IllegalArgumentException.class, () -> with(0.1, 0.1, 10, OK, List.of()));
  }

  @Test
  void countriesMustBeIsoAlpha2Codes() {
    IllegalArgumentException error =
        assertThrows(IllegalArgumentException.class, () -> with(0.1, 0.1, 10, List.of("BRA"), OK));

    assertEquals("Not an ISO 3166-1 alpha-2 country code: BRA", error.getMessage());
    assertThrows(IllegalArgumentException.class, () -> with(0.1, 0.1, 10, List.of("br"), OK));
  }

  @Test
  void listsAreCopiedSoLaterChangesDoNotLeakIn() {
    List<String> countries = new ArrayList<>(List.of("BR"));
    GeneratorConfig config = with(0.1, 0.1, 10, countries, OK);
    countries.add("US");

    assertEquals(List.of("BR"), config.countries());
  }

  @Test
  void withersChangeOnlyTheirField() {
    GeneratorConfig base = GeneratorConfig.defaults();

    assertEquals(9, base.withSeed(9).seed());
    assertEquals(5, base.withMaxUsers(5).maxUsers());
    assertEquals(LateEventConfig.none(), base.withLate(LateEventConfig.none()).late());
    assertEquals(base.countries(), base.withSeed(9).countries());
  }

  @Test
  void lateConfigRejectsBadSharesAndRanges() {
    Duration a = Duration.ofSeconds(1);
    Duration b = Duration.ofSeconds(2);

    assertThrows(IllegalArgumentException.class, () -> new LateEventConfig(-1, a, b, 0, a, b));
    assertThrows(IllegalArgumentException.class, () -> new LateEventConfig(0, a, b, 2, a, b));
    assertThrows(IllegalArgumentException.class, () -> new LateEventConfig(0.6, a, b, 0.6, a, b));
    assertThrows(IllegalArgumentException.class, () -> new LateEventConfig(0.1, b, a, 0, a, b));
    assertThrows(
        IllegalArgumentException.class, () -> new LateEventConfig(0.1, a.negated(), b, 0, a, b));
  }
}
