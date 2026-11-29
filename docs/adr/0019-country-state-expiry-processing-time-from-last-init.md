# ADR 0019: Country-state expiry uses a processing-time timeout counted from the last `init`

**English** · [Português](0019-country-state-expiry-processing-time-from-last-init.pt-BR.md) · [Español](0019-country-state-expiry-processing-time-from-last-init.es.md)

- Status: accepted
- Issue: #11, #13

## Context

ADR 0008 gives the user-to-country state a TTL. The state lives in Spark (`flatMapGroupsWithState`) and Spark offers two kinds of timeout: processing time and event time.

## Decision

The state of a user expires `STREAMING_STATE_TTL_HOURS` (default 24) after the last `init`, measured in processing time. Purchases and matches do not extend it. `CountryTracker` stores the expiry instant and ignores a state whose expiry has passed; `CountryEnricher` sets the timeout with `setTimeoutDuration` to the time left until that instant, and removes the state when the timeout fires. An `init` replaces the state and restarts the countdown.

## Consequences

- Memory use is bounded: users that stop sending `init` are forgotten after the TTL.
- Because the clock is the processing clock, replaying old events (for example the first start, which reads Kafka from the earliest offset) gives every replayed `init` a fresh TTL from the moment of processing, not from the event time. Event-time results of the windows are not affected.
- The E2E suite and the integration tests can use events from any date, because the TTL does not depend on the event time.
- With a processing-time timeout Spark always schedules one more micro-batch, so `Trigger.AvailableNow` never finishes; the tests use a periodic trigger and stop the query.

## Alternatives considered

- Event-time timeout: deterministic on replays, but it needs the watermark of the stateful operator, and a quiet user would never expire while the stream is idle. `setTimeoutTimestamp` is valid only for this kind.
- Extend the TTL on every event of the user (sliding expiry): keeps active users forever, and a user who never sends `init` again would keep a stale country.
- No TTL: unbounded state.
