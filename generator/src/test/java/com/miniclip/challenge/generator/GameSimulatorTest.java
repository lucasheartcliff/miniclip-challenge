package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.miniclip.challenge.common.event.GameEvent;
import com.miniclip.challenge.common.event.InAppPurchaseEvent;
import com.miniclip.challenge.common.event.InitEvent;
import com.miniclip.challenge.common.event.MatchEvent;
import com.miniclip.challenge.common.json.EventJson;
import com.miniclip.challenge.common.schema.EventSchemaValidator;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GameSimulatorTest {

  private static final long START = 1_700_000_000_000L;
  private static final int SAMPLE = 20_000;

  private static List<ScheduledEvent> generate(GeneratorConfig config, int count) {
    GameSimulator simulator = new GameSimulator(config, new TestClock(START));
    List<ScheduledEvent> events = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      events.add(simulator.next());
    }
    return events;
  }

  // UT-G-1
  @Test
  void firstEventOfEveryUserIsAnInit() {
    Set<String> seen = new HashSet<>();
    for (ScheduledEvent scheduled : generate(GeneratorConfig.defaults(), SAMPLE)) {
      switch (scheduled.event()) {
        case InitEvent init -> seen.add(init.userId());
        case InAppPurchaseEvent purchase -> assertTrue(seen.contains(purchase.userId()));
        case MatchEvent match -> {
          assertTrue(seen.contains(match.userA()));
          assertTrue(seen.contains(match.userB()));
        }
      }
    }
  }

  @Test
  void initIsNeverDelayedSoItIsAlwaysSentBeforeOtherEventsOfTheUser() {
    GeneratorConfig allLate =
        GeneratorConfig.defaults()
            .withLate(
                new LateEventConfig(
                    1,
                    Duration.ofSeconds(5),
                    Duration.ofSeconds(90),
                    0,
                    Duration.ZERO,
                    Duration.ZERO));

    for (ScheduledEvent scheduled : generate(allLate, SAMPLE)) {
      if (scheduled.event() instanceof InitEvent) {
        assertFalse(scheduled.isLate());
      } else {
        assertTrue(scheduled.isLate());
      }
    }
  }

  // UT-G-2
  @Test
  void matchIsBetweenTwoDifferentUsersAndTheWinnerIsOneOfThem() {
    long matches = 0;
    for (ScheduledEvent scheduled : generate(GeneratorConfig.defaults(), SAMPLE)) {
      if (scheduled.event() instanceof MatchEvent match) {
        matches++;
        assertNotEquals(match.userA(), match.userB());
        assertTrue(match.winner().equals(match.userA()) || match.winner().equals(match.userB()));
        assertTrue(match.gameTier() >= 1 && match.gameTier() <= 5);
        assertTrue(match.duration() >= 30);
      }
    }
    assertTrue(matches > 0, "the sample must contain matches");
  }

  @Test
  void secondPlayerInfoIsSometimesMissing() {
    List<MatchEvent> matches =
        generate(GeneratorConfig.defaults(), SAMPLE).stream()
            .map(ScheduledEvent::event)
            .filter(MatchEvent.class::isInstance)
            .map(MatchEvent.class::cast)
            .toList();

    assertTrue(matches.stream().anyMatch(m -> m.userBPostMatchInfo() == null));
    assertTrue(matches.stream().anyMatch(m -> m.userBPostMatchInfo() != null));
    assertTrue(matches.stream().allMatch(m -> m.userAPostMatchInfo() != null));
  }

  // UT-G-3 is covered by firstEventOfEveryUserIsAnInit (purchases only for users with init)

  @Test
  void purchaseValueMatchesTheProductPriceWithTwoDecimals() {
    for (ScheduledEvent scheduled : generate(GeneratorConfig.defaults(), 2_000)) {
      if (scheduled.event() instanceof InAppPurchaseEvent purchase) {
        assertEquals(2, purchase.purchaseValue().scale());
        assertTrue(
            Catalog.PRODUCTS.stream()
                .anyMatch(
                    p ->
                        p.id().equals(purchase.productId())
                            && p.price().equals(purchase.purchaseValue())));
      }
    }
  }

  // UT-G-4
  @Test
  void everyGeneratedEventValidatesAgainstTheChallengeSchemas() {
    EventSchemaValidator validator = EventSchemaValidator.fromClasspath();
    for (ScheduledEvent scheduled : generate(GeneratorConfig.defaults(), SAMPLE)) {
      var result = validator.validate(EventJson.readTree(EventJson.toBytes(scheduled.event())));
      assertTrue(result.isValid(), result.violations() + " in " + scheduled.event());
    }
  }

  // UT-G-5
  @Test
  void eventTimeComesFromTheInjectedClock() {
    TestClock clock = new TestClock(START);
    GameSimulator simulator = new GameSimulator(GeneratorConfig.defaults(), clock);

    assertEquals(START, simulator.next().event().time());
    clock.advance(1_500);
    assertEquals(START + 1_500, simulator.next().event().time());
  }

  // UT-G-6
  @Test
  void countriesAreIsoAlpha2CodesFromTheConfiguration() {
    Set<String> iso = Set.of(Locale.getISOCountries());
    GeneratorConfig config = GeneratorConfig.defaults();
    Set<String> used = new HashSet<>();
    for (ScheduledEvent scheduled : generate(config, SAMPLE)) {
      if (scheduled.event() instanceof InitEvent init) {
        used.add(init.country());
        assertTrue(iso.contains(init.country()));
        assertTrue(config.countries().contains(init.country()));
        assertTrue(config.platforms().contains(init.platform()));
      }
    }
    assertTrue(used.size() > 1, "several countries must be used");
  }

  // UT-G-7
  @Test
  void lateAndVeryLateSharesAndRangesFollowTheConfiguration() {
    LateEventConfig late = LateEventConfig.defaults();
    int late1 = 0;
    int veryLate = 0;
    int delayable = 0;
    for (ScheduledEvent scheduled : generate(GeneratorConfig.defaults(), 200_000)) {
      if (scheduled.event() instanceof InitEvent) {
        continue;
      }
      delayable++;
      Duration delay = scheduled.delay();
      if (delay.compareTo(late.veryLateMin()) >= 0) {
        veryLate++;
        assertTrue(delay.compareTo(late.veryLateMax()) <= 0);
      } else if (scheduled.isLate()) {
        late1++;
        assertTrue(delay.compareTo(late.lateMin()) >= 0 && delay.compareTo(late.lateMax()) <= 0);
      }
    }
    assertEquals(late.lateShare(), (double) late1 / delayable, 0.005);
    assertEquals(late.veryLateShare(), (double) veryLate / delayable, 0.002);
  }

  @Test
  void noEventIsDelayedWhenLateSimulationIsOff() {
    GeneratorConfig config = GeneratorConfig.defaults().withLate(LateEventConfig.none());

    assertTrue(generate(config, SAMPLE).stream().noneMatch(ScheduledEvent::isLate));
  }

  @Test
  void veryLateDelaysExceedTheDefaultWatermarkAndLateOnesStayInside() {
    LateEventConfig late = LateEventConfig.defaults();

    assertTrue(late.lateMax().compareTo(Duration.ofMinutes(2)) < 0);
    assertTrue(late.veryLateMin().compareTo(Duration.ofMinutes(2)) > 0);
  }

  // UT-G-8
  @Test
  void sameSeedGivesTheSameSequenceAndAnotherSeedDoesNot() {
    GeneratorConfig config = GeneratorConfig.defaults();

    assertEquals(generate(config, 5_000), generate(config, 5_000));
    assertNotEquals(generate(config, 5_000), generate(config.withSeed(7), 5_000));
  }

  @Test
  void userPoolStopsGrowingAtMaxUsersAndInitsBecomeRepeats() {
    GeneratorConfig config = GeneratorConfig.defaults().withMaxUsers(50);
    Set<String> users = new HashSet<>();
    long inits = 0;
    for (ScheduledEvent scheduled : generate(config, SAMPLE)) {
      if (scheduled.event() instanceof InitEvent init) {
        users.add(init.userId());
        inits++;
      }
    }
    assertEquals(50, users.size());
    assertTrue(inits > users.size(), "users open the app more than once");
  }

  @Test
  void startsWithInitBecauseNobodyExistsYet() {
    GameSimulator simulator = new GameSimulator(GeneratorConfig.defaults(), new TestClock(START));

    GameEvent first = simulator.next().event();

    assertTrue(first instanceof InitEvent);
  }
}
