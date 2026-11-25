package com.miniclip.challenge.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.apache.spark.api.java.Optional;
import org.apache.spark.sql.streaming.GroupStateTimeout;
import org.apache.spark.sql.streaming.TestGroupState;
import org.junit.jupiter.api.Test;

/** The Spark state function, with Spark's own test double for the group state. */
class CountryEnricherStepTest {

  private static final long NOW = 1_000_000L;
  private static final long TTL = 60_000L;

  private static UserEvent event(String type, long time, String country) {
    UserEvent e = new UserEvent();
    e.setUserId("u1");
    e.setEventType(type);
    e.setTime(time);
    e.setCountryName(country);
    return e;
  }

  private static <T> List<T> drain(Iterator<T> it) {
    List<T> list = new ArrayList<>();
    it.forEachRemaining(list::add);
    return list;
  }

  private static TestGroupState<CountryState> group(CountryState state, boolean timedOut) {
    return TestGroupState.create(
        state == null ? Optional.<CountryState>empty() : Optional.of(state),
        GroupStateTimeout.ProcessingTimeTimeout(),
        NOW,
        Optional.<Object>empty(),
        timedOut);
  }

  @Test
  void anInitStoresTheStateWithAnExpiryAtLastInitPlusTtl() {
    TestGroupState<CountryState> group = group(null, false);

    List<EnrichedEvent> out =
        drain(CountryEnricher.step(List.of(event("init", 1, "BRAZIL")).iterator(), group, TTL));

    assertTrue(out.isEmpty());
    assertEquals("BRAZIL", group.get().getCountryName());
    assertEquals(NOW + TTL, group.get().getExpiresAtMillis());
    assertTrue(group.getTimeoutTimestampMs().isPresent());
    assertEquals(NOW + TTL, group.getTimeoutTimestampMs().get());
  }

  @Test
  void whenTheTimeoutFiresTheStateIsRemoved() {
    CountryState old = new CountryState();
    old.setCountryName("BRAZIL");
    old.setExpiresAtMillis(NOW - 1);
    TestGroupState<CountryState> group = group(old, true);

    List<EnrichedEvent> out =
        drain(CountryEnricher.step(List.<UserEvent>of().iterator(), group, TTL));

    assertTrue(out.isEmpty());
    assertTrue(group.isRemoved());
  }

  @Test
  void aPurchaseAfterExpiryHasNoCountryAndTheStateIsRemoved() {
    CountryState old = new CountryState();
    old.setCountryName("BRAZIL");
    old.setExpiresAtMillis(NOW - 1);
    TestGroupState<CountryState> group = group(old, false);

    List<EnrichedEvent> out =
        drain(CountryEnricher.step(List.of(event("purchase", 2, null)).iterator(), group, TTL));

    assertEquals(1, out.size());
    assertEquals(null, out.get(0).getCountryName());
    assertTrue(group.isRemoved());
    assertFalse(group.exists());
  }
}
