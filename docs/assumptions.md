# Assumptions and behavior

**English** · [Português](assumptions.pt-BR.md) · [Español](assumptions.es.md)

> **For:** evaluators, developers · **Answers:** how the pipeline behaves wherever the challenge statement is open (`Q*`)

The challenge statement leaves several points open. This document records how the pipeline behaves in each of them. Every decision below is a working assumption that was also sent to the recruiter as a question (`Q1`–`Q15`); if an answer changes one of them, update the entry here in the same commit as the code.

## Pipeline at a glance

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (daily)       --> Parquet
                                                           |                         \--> Spark streaming (per minute) --> Parquet
                                                           \--> game-events-unknown (inspection / reprocessing)
```

Both Spark jobs read only `game-events-clean`. Nothing downstream reads the raw topic.

## Country of a purchase or a match (Q1, Q2, Q3)

| Topic | Behavior |
|-------|----------|
| Source of the country | Only `init` carries `country`. The streaming job keeps a `user-id -> country` state built from `init` events and uses it for purchases and matches. |
| State lifetime | The state is checkpointed to disk and expires after a TTL (default 24 h, configurable), counted in processing time from the user's last `init`; purchases and matches do not extend it (ADR 0019). A user whose state expired has no country until the next `init`. |
| Repeated `init` | The most recent `init` of a user wins in the state. |
| Match between two countries | The match counts once for each player's country. A match between two players of the same country counts once for that country. The sum over countries can therefore exceed the number of matches. |
| User with no known country | Purchases and matches still count in the global metrics and are left out of the per-country metrics. No placeholder country (such as `UNKNOWN`) appears in a report. |
| Country ids | The generator emits ISO 3166-1 alpha-2 codes as 2-letter upper-case strings (for example `"BR"`). The normalizer maps them to upper-case English names (`BRAZIL`) with a mapping file shipped in the repository. |

## Clean event schema (data quality)

The normalizer turns a raw event into a clean event and writes it to `game-events-clean`:

| Raw field | Clean result |
|-----------|--------------|
| `platform: "android"` | `platform: "ANDROID"` (upper-cased) |
| `country: "BR"` | `country` kept, `country_name: "BRAZIL"` added |
| `user-id: 42` (integer) | `user-id: "42"` (always a string, so `42` and `"42"` are the same user) |

Rules are declarative: a rule names a field, a transformation, whether it writes a new field (`new-field`, required) and, if so, the name of that field (`target`); it can be limited to some event types (`events`). A rule that writes a new field keeps the original and never overwrites an existing field ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.md)). A new transformation is one class plus one registry entry, and a rule for a new field is configuration only.

## Events that cannot be cleaned (Q14)

| Case | Behavior |
|------|----------|
| Event that does not validate against the schema | Sent unchanged to `game-events-unknown` with the Kafka header `reason: schema-invalid`. |
| Id with no mapping (for example an unknown country id) | Sent unchanged to `game-events-unknown` with `reason: unmapped-id`. Country codes are matched exactly, so a lower-case `br` is unmapped too; an `uppercase` rule before `map-id`, in a rules file mounted at deploy time (ADR 0026), accepts them without code. |
| A rule meets a value it cannot handle (for example a field that must be text but is a number) | Sent unchanged to `game-events-unknown` with `reason: invalid-value`. |
| A rule that writes a new field finds that field already in the event | Sent unchanged to `game-events-unknown` with `reason: target-exists`; nothing is overwritten. |
| Bytes that are not valid JSON | The value is read as raw bytes, so it does not stop the Kafka Streams application. The original bytes go to `game-events-unknown` with `reason: malformed`. |
| Unexpected exception while routing an event | Caught so one bad record cannot stop the application; the event goes unchanged to `game-events-unknown` with `reason: processing-error`. |

An event goes either to `game-events-clean` or to `game-events-unknown`, never to both. Events in `game-events-unknown` are never part of any report.

## Time (Q6)

- `time` is epoch milliseconds.
- A "day" is a UTC day.
- Windows use event time, never the processing clock.

## Distinct users (Q7, Q8)

| Metric | Who counts |
|--------|------------|
| Per minute | Exact count (`collect_set`, ADR 0017) of any `user-id` seen in `init` or `in-app-purchase`, plus `user-a` and `user-b` of every `match`. `user-b` counts even when `user-b-postmatch-info` is absent. |
| Daily batch | Users from `init` events only, because only `init` has country and platform. The platform is `init.platform`, never the one inside the match post-match info. |
| Several `init` in a day | A user is counted once for each `(day, country_name, platform)` combination they appear in, so rows can overlap and their sum can exceed the number of distinct users in the day. |

## Late and duplicated events (Q5)

| Topic | Behavior |
|-------|----------|
| Watermark | Configurable delay for the per-minute job (default 2 minutes). A window closes when the watermark passes it, so a row is final once emitted. A larger value accepts later events but delays the output of each minute by the same amount. |
| By-country watermark | The by-country query drops events of users with no known country before the watermark, so its watermark advances only with purchases and matches of users with a known country (ADR 0018). |
| Events beyond the watermark | Dropped from the aggregation and counted in a metric that the job logs. |
| Duplicates | Prevented by exactly-once processing: idempotent producer, `exactly_once_v2` in Kafka Streams, and a checkpointed file sink in Spark. There is no event id in the schemas, so there is no deduplication in Spark. |
| Message key | The Kafka key is the `user-id` (`user-a` for a match), so the events of one user stay in one partition and in order. |
| Generator | Delays about 3 % of events by 5 to 90 seconds (inside the default watermark) and about 0.5 % by more than 2 minutes (beyond it), so the correction and the drop are both visible. Rates and delay ranges are configurable; if the watermark is changed, adjust the delay ranges to match. |

## Schema notes (Q4, Q9, Q10)

- `match.json` declares `minimum` twice on `game-tier`. It is read as `minimum: 1` and `maximum: 5`.
- `purchase_value` is a single currency. Revenue is summed as an exact decimal, `DECIMAL(38,18)`, never as a floating-point number and never rounded: values are kept as sent and the presentation layer rounds and formats them ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.md)).
- A user who never sent `init` is accepted. Their events count in the global metrics and not in the per-country metrics.

## Outputs (Q4, Q11)

Both jobs write Parquet files to a Docker volume.

| Dataset | Grain | Columns |
|---------|-------|---------|
| Daily batch | day, country, platform | `day`, `country_name`, `platform`, `distinct_users` |
| Per minute, global | minute | `minute`, `purchases`, `revenue`, `distinct_users` |
| Per minute, by country | minute, country | `minute`, `country_name`, `revenue`, `matches` |

| Topic | Behavior |
|-------|----------|
| Rerunning the batch | Overwrites the partition of the day it computes (dynamic partition overwrite, ADR 0021), so a rerun never duplicates rows. |
| Minute with no events | No row is written. A missing minute means no activity. |
| First start of the streaming job | Reads from the earliest offset, which rebuilds the country state from the `init` events still retained in Kafka. Later starts resume from the checkpoint. |

## Scope and demo volume (Q12)

All three levels are delivered in Java 21 and start with a single `docker compose up`. The recruiter confirmed a target volume of 5000+ events per second, so the generator defaults to 5000 events per second (configurable) and every component is sized for it (see [ADR 0007](adr/0007-target-volume-5000-events-per-second.md)).
