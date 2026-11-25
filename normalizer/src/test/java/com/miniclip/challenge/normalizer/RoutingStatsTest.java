package com.miniclip.challenge.normalizer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RoutingStatsTest {

  @Test
  void countsCleanAndEachReasonSeparately() {
    RoutingStats stats = new RoutingStats();

    stats.clean();
    stats.clean();
    stats.unknown("malformed");
    stats.unknown("unmapped-id");
    stats.unknown("malformed");

    assertEquals(
        Map.of("clean", 2L, "unknown.malformed", 2L, "unknown.unmapped-id", 1L), stats.snapshot());
  }

  @Test
  void startsEmpty() {
    assertEquals(Map.of(), new RoutingStats().snapshot());
  }
}
