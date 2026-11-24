package com.miniclip.challenge.streaming;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import org.apache.spark.api.java.function.FlatMapGroupsWithStateFunction;
import org.apache.spark.api.java.function.MapFunction;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Encoders;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.streaming.GroupState;
import org.apache.spark.sql.streaming.GroupStateTimeout;
import org.apache.spark.sql.streaming.OutputMode;

/**
 * Gives purchases and matches the country of their user (ADR 0008). Only {@code init} carries the
 * country, so the job keeps a {@code user-id -> country} state, checkpointed by Spark. The state is
 * rebuilt from the {@code init} events still in Kafka when the job starts for the first time.
 */
public final class CountryEnricher {

  private CountryEnricher() {}

  /**
   * Enriches a stream of parsed clean events.
   *
   * @param parsed output of {@link StreamEvents#parse}, a streaming dataset
   * @param ttl how long a country is remembered after the last {@code init}
   * @return one {@link EnrichedEvent} per purchase and per match player; {@code init} events only
   *     update the state and produce nothing
   */
  public static Dataset<EnrichedEvent> enrich(Dataset<Row> parsed, Duration ttl) {
    long ttlMillis = ttl.toMillis();
    return StreamEvents.perUser(parsed)
        .as(Encoders.bean(UserEvent.class))
        .groupByKey((MapFunction<UserEvent, String>) UserEvent::getUserId, Encoders.STRING())
        .flatMapGroupsWithState(
            (FlatMapGroupsWithStateFunction<String, UserEvent, CountryState, EnrichedEvent>)
                (userId, events, state) -> step(events, state, ttlMillis),
            OutputMode.Append(),
            Encoders.bean(CountryState.class),
            Encoders.bean(EnrichedEvent.class),
            GroupStateTimeout.ProcessingTimeTimeout());
  }

  /** One call of the state function: handles an expiry or a group of new events. */
  static Iterator<EnrichedEvent> step(
      Iterator<UserEvent> events, GroupState<CountryState> state, long ttlMillis) {
    if (state.hasTimedOut()) {
      state.remove();
      return Collections.emptyIterator();
    }
    List<UserEvent> batch = new ArrayList<>();
    events.forEachRemaining(batch::add);
    CountryTracker.Result result =
        CountryTracker.process(
            state.exists() ? state.get() : null,
            batch,
            state.getCurrentProcessingTimeMs(),
            ttlMillis);
    if (result.state() == null) {
      state.remove();
    } else {
      state.update(result.state());
      // The expiry is counted from the last init, not extended by purchases and matches. Processing
      // time timeouts only take a duration, so it is the time left until the stored expiry.
      state.setTimeoutDuration(
          result.state().getExpiresAtMillis() - state.getCurrentProcessingTimeMs());
    }
    return result.output().iterator();
  }
}
