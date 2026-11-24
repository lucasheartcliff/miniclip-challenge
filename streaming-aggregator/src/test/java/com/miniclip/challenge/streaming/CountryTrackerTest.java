package com.miniclip.challenge.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CountryTrackerTest {

  private static final long NOW = 1_000_000L;
  private static final long TTL = 60_000L;

  private static UserEvent init(long time, String country) {
    UserEvent e = new UserEvent();
    e.setUserId("u1");
    e.setEventType("init");
    e.setTime(time);
    e.setCountryName(country);
    return e;
  }

  private static UserEvent purchase(long time, String amount) {
    UserEvent e = new UserEvent();
    e.setUserId("u1");
    e.setEventType("purchase");
    e.setTime(time);
    e.setAmount(new BigDecimal(amount));
    return e;
  }

  private static UserEvent matchPlayer(long time, String key) {
    UserEvent e = new UserEvent();
    e.setUserId("u1");
    e.setEventType("match");
    e.setTime(time);
    e.setMatchKey(key);
    return e;
  }

  private static CountryState state(String country, long expiresAt) {
    CountryState s = new CountryState();
    s.setCountryName(country);
    s.setExpiresAtMillis(expiresAt);
    return s;
  }

  @Test
  void initSetsTheCountryAndLaterPurchasesUseIt() {
    CountryTracker.Result result =
        CountryTracker.process(null, List.of(init(1, "BRAZIL"), purchase(2, "9.99")), NOW, TTL);

    assertEquals("BRAZIL", result.state().getCountryName());
    assertEquals(1, result.output().size());
    assertEquals("BRAZIL", result.output().get(0).getCountryName());
    assertEquals("purchase", result.output().get(0).getKind());
    assertEquals(new BigDecimal("9.99"), result.output().get(0).getAmount());
  }

  @Test
  void anInitAtTheSameMillisecondIsAppliedBeforeOtherEvents() {
    // The batch lists the purchase first; with equal times the init must still come first, or the
    // country would depend on the order the events reached the batch.
    CountryTracker.Result result =
        CountryTracker.process(
            null, List.of(purchase(5, "1.00"), matchPlayer(5, "k"), init(5, "BRAZIL")), NOW, TTL);

    assertEquals(2, result.output().size());
    assertEquals("BRAZIL", result.output().get(0).getCountryName());
    assertEquals("BRAZIL", result.output().get(1).getCountryName());
  }

  // UT-S-7
  @Test
  void theMostRecentInitWins() {
    CountryTracker.Result result =
        CountryTracker.process(
            state("BRAZIL", NOW + TTL), List.of(init(10, "JAPAN"), purchase(11, "1.00")), NOW, TTL);

    assertEquals("JAPAN", result.state().getCountryName());
    assertEquals("JAPAN", result.output().get(0).getCountryName());
  }

  @Test
  void eventsAreHandledInEventTimeOrderWhateverTheArrivalOrder() {
    // The purchase arrives first in the list but happened after the init.
    CountryTracker.Result result =
        CountryTracker.process(null, List.of(purchase(5, "1.00"), init(1, "BRAZIL")), NOW, TTL);

    assertEquals("BRAZIL", result.output().get(0).getCountryName());
  }

  @Test
  void aPurchaseBeforeTheInitInTimeHasNoCountry() {
    CountryTracker.Result result =
        CountryTracker.process(null, List.of(purchase(1, "1.00"), init(5, "BRAZIL")), NOW, TTL);

    assertNull(result.output().get(0).getCountryName());
    assertEquals("BRAZIL", result.state().getCountryName());
  }

  @Test
  void aUserWithoutStateHasNoCountryButIsStillEmitted() {
    CountryTracker.Result result =
        CountryTracker.process(null, List.of(purchase(1, "2.50")), NOW, TTL);

    assertNull(result.state());
    assertEquals(1, result.output().size());
    assertNull(result.output().get(0).getCountryName());
  }

  // UT-S-8
  @Test
  void anExpiredStateIsForgotten() {
    CountryTracker.Result result =
        CountryTracker.process(state("BRAZIL", NOW), List.of(purchase(1, "1.00")), NOW, TTL);

    assertNull(result.state());
    assertNull(result.output().get(0).getCountryName());
  }

  @Test
  void aStateJustBeforeExpiryIsStillUsed() {
    CountryTracker.Result result =
        CountryTracker.process(state("BRAZIL", NOW + 1), List.of(purchase(1, "1.00")), NOW, TTL);

    assertEquals("BRAZIL", result.output().get(0).getCountryName());
  }

  @Test
  void anInitRenewsTheExpiryButPurchasesDoNot() {
    CountryState renewed =
        CountryTracker.process(state("BRAZIL", NOW + 5), List.of(init(1, "BRAZIL")), NOW, TTL)
            .state();
    CountryState untouched =
        CountryTracker.process(state("BRAZIL", NOW + 5), List.of(purchase(1, "1.00")), NOW, TTL)
            .state();

    assertEquals(NOW + TTL, renewed.getExpiresAtMillis());
    assertEquals(NOW + 5, untouched.getExpiresAtMillis());
  }

  @Test
  void matchPlayersGetTheCountryAndKeepTheirMatchKey() {
    CountryTracker.Result result =
        CountryTracker.process(
            state("BRAZIL", NOW + TTL), List.of(matchPlayer(3, "3|u1|u2")), NOW, TTL);

    assertEquals("match", result.output().get(0).getKind());
    assertEquals("BRAZIL", result.output().get(0).getCountryName());
    assertEquals("3|u1|u2", result.output().get(0).getMatchKey());
    assertTrue(result.output().get(0).getEventTime().getTime() == 3);
  }

  @Test
  void anInitProducesNoOutput() {
    assertEquals(
        0, CountryTracker.process(null, List.of(init(1, "BRAZIL")), NOW, TTL).output().size());
  }
}
