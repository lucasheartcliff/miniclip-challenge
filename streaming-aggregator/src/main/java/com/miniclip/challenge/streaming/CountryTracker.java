package com.miniclip.challenge.streaming;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The rules of the user-to-country state (ADR 0008), free of Spark so they are easy to test.
 *
 * <p>An {@code init} sets the country and the most recent one wins. A purchase or a match player
 * takes the country in the state, or none when the user is unknown or the state expired. The state
 * expires {@code ttl} after the last {@code init}.
 */
final class CountryTracker {

  /** The state to keep (null to forget it) and the events to emit. */
  record Result(CountryState state, List<EnrichedEvent> output) {}

  private CountryTracker() {}

  /**
   * Processes the events of one user.
   *
   * @param state the stored state, or null
   * @param events the user's new events, in any order; they are handled in event-time order
   * @param nowMillis the current time, to decide whether the state has expired
   * @param ttlMillis how long a country is remembered after an {@code init}
   * @return the new state and the enriched events
   */
  static Result process(
      CountryState state, List<UserEvent> events, long nowMillis, long ttlMillis) {
    CountryState current = state != null && state.getExpiresAtMillis() > nowMillis ? state : null;
    List<UserEvent> ordered = new ArrayList<>(events);
    // At the same millisecond an init goes first, so the country does not depend on arrival order.
    ordered.sort(
        Comparator.comparingLong(UserEvent::getTime)
            .thenComparing(event -> !"init".equals(event.getEventType())));
    List<EnrichedEvent> output = new ArrayList<>();
    for (UserEvent event : ordered) {
      switch (event.getEventType()) {
        case "init" -> {
          current = new CountryState();
          current.setCountryName(event.getCountryName());
          current.setExpiresAtMillis(nowMillis + ttlMillis);
        }
        default -> output.add(enrich(event, current));
      }
    }
    return new Result(current, output);
  }

  private static EnrichedEvent enrich(UserEvent event, CountryState state) {
    EnrichedEvent enriched = new EnrichedEvent();
    enriched.setEventTime(new Timestamp(event.getTime()));
    enriched.setKind(event.getEventType());
    enriched.setCountryName(state == null ? null : state.getCountryName());
    enriched.setAmount(event.getAmount());
    enriched.setMatchKey(event.getMatchKey());
    return enriched;
  }
}
