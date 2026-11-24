# streaming-aggregator

Spark Structured Streaming job on `game-events-clean`. This part is the **user-to-country state**; the per-minute aggregations built on it are issue #12.

## User-to-country state (ADR 0008)

Only `init` carries the country, but purchases and matches must be counted by country. `CountryEnricher` keeps a `user-id -> country` state in Spark (`flatMapGroupsWithState`, checkpointed) and gives every purchase and every match player the country of their user.

| Rule | Behavior |
|------|----------|
| Repeated `init` | The most recent `init` wins (events are handled in event-time order within a batch) |
| Expiry | The state expires 24 h (configurable) after the **last `init`**; purchases and matches do not extend it |
| User without state | The purchase or match is still emitted, with no country; it counts in global metrics and in no per-country metric. No placeholder country is invented |
| First start | The job reads Kafka from the earliest offset, so the state is rebuilt from the `init` events still retained |
| Restart | The state comes from the checkpoint; events already processed are not processed again |

A match produces one row per player, all with the same match key, so the aggregation can count it once for each player's country and once when both are from the same country.

## Design notes

- The rules live in `CountryTracker`, which does not use Spark, so they are unit-tested directly. `CountryEnricher` is the thin Spark wrapper.
- The expiry is a processing-time timeout, set from the stored expiry with `setTimeoutDuration` (a unit test caught that `setTimeoutTimestamp` is only valid for event-time timeouts).
- With a processing-time timeout Spark always schedules one more micro-batch, so `Trigger.AvailableNow` never finishes; the tests run the query with a periodic trigger and stop it.
- A window aggregation can follow this state function in append mode; this was checked with a throwaway prototype before the design was fixed.

## Tests

```sh
mvn verify -pl streaming-aggregator -am    # unit tests, then integration tests against a real Kafka
```
