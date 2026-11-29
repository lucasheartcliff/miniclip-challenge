# streaming-aggregator

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** developers, operators · **Answers:** what the per-minute job computes, how to run and configure it

Spark Structured Streaming job on `game-events-clean`. It writes two append-only Parquet datasets with the per-minute aggregations, and uses the user-to-country state described below.

## Per-minute datasets

A minute is a UTC minute of the **event time**. Two queries read the topic and each writes to its own folder under `STREAMING_OUTPUT`, with its own checkpoint under `STREAMING_CHECKPOINTS`.

| Dataset | Columns | Meaning |
|---------|---------|---------|
| `minute_global` | `minute` (timestamp), `purchases` (long), `revenue` (decimal 38,18, exact), `distinct_users` (long) | All countries. Distinct users are the users of `init` and purchases, and both players of every match (ADR 0011) |
| `minute_by_country` | `minute`, `country_name`, `revenue` (decimal 38,18, exact), `matches` (long) | A match counts once for each player's country, and once when both share a country. Users with no known country are left out; no placeholder country appears |

Events whose `time` is outside 0 to 9999-12-31 are ignored: the schema allows any integer, and a huge value overflowed the timestamp conversion and crashed the job on every restart. **Revenue is never rounded** (ADR 0024): `purchase_value` is kept exactly as sent, with up to 10 integer digits and 18 decimals per purchase (the sum has 20 integer digits), so the column is `decimal(38,18)` and a reader sees a fixed scale of 18 (`7.000000000000000000`). Rounding and formatting belong to the presentation layer, which is outside this system. A minute with no events has no row. Rows are written once, when the watermark passes the end of the minute, so a row is final. Events later than the watermark are dropped and counted: the `droppedAsLate` field of the `progress` log line.

Exact distinct users cannot use `count(distinct)` on a stream, so each open minute keeps the set of users seen (`collect_set`); at 5000 events/s that is bounded by the user pool and fits in memory.

The watermark of the by-country query advances only with purchases and matches of users with a known country (an `init` produces no row there, and rows without a country are filtered out before the watermark; ADR 0018). This only matters on very quiet streams.

## Run

```sh
docker compose up -d --build kafka generator normalizer streaming-aggregator
docker compose logs -f streaming-aggregator
```

| Environment variable | Default | Meaning |
|----------------------|---------|---------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` in Compose) | Kafka address |
| `STREAMING_TOPIC` | `game-events-clean` | Source topic |
| `STREAMING_WATERMARK_SECONDS` | 120 | How late an event may be and still be counted (configurable, ADR 0010) |
| `STREAMING_STATE_TTL_HOURS` | 24 | Expiry of the country state |
| `STREAMING_OUTPUT` / `STREAMING_CHECKPOINTS` | `/data/output` / `/data/checkpoints` | Parquet and checkpoint folders (Docker volumes) |
| `STREAMING_TRIGGER_SECONDS` | 10 | Micro-batch interval |
| `STREAMING_SHUFFLE_PARTITIONS` | 8 | Partitions of every shuffle and state store. Spark's default of 200 kept two CPUs busy on an idle stream and wrote many tiny files. It cannot change once a checkpoint exists: delete the `spark-checkpoints` volume first |
| `SPARK_MASTER` | `local[*]` (`local[2]` in Compose) | Spark master |

The Compose services have CPU and memory caps (see `docker-compose.yml`) so the stack fits on a laptop. For a light local run: `KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 docker compose up -d --build kafka generator normalizer streaming-aggregator`.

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
- Events of one user with the same millisecond are handled with the `init` first, so a purchase or match never gets a country that depends on arrival order.
- A window aggregation can follow this state function in append mode; this was checked with a throwaway prototype before the design was fixed.

## Tests

```sh
mvn verify -pl streaming-aggregator -am    # unit tests, then integration tests against a real Kafka
```
