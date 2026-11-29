# Architecture

**English** · [Português](architecture.pt-BR.md) · [Español](architecture.es.md)

> **For:** developers, evaluators · **Answers:** which parts the system has, how an event travels through them, what each part guarantees, and where each design choice is explained

The *why* of each choice is in the ADRs linked below; the fields and columns at each step are in [`data-contracts.md`](data-contracts.md); how to run and configure it is in [`operations.md`](operations.md) and the module READMEs.

## Context

```mermaid
flowchart LR
  game["Game server (simulated by the generator)"] -->|JSON events| pipeline["Event pipeline<br/>(this repository)"]
  pipeline -->|Parquet files| consumer["Reports and dashboards<br/>(outside this system)"]
```

The system receives the events of a pool game, cleans them, and computes two kinds of aggregate: a daily one and a per-minute one. The game server is simulated by the `generator`, since the challenge has no real one. Whoever reads the Parquet outputs (a dashboard, a notebook) is outside the system, and so is the presentation of numbers: rounding revenue, for example ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.md)).

## Containers

```mermaid
flowchart LR
  gen["generator<br/>Java, Kafka producer"] -->|"key: user id"| raw[("game-events")]
  raw --> norm["normalizer<br/>Kafka Streams"]
  norm --> clean[("game-events-clean")]
  norm --> unknown[("game-events-unknown<br/>header: reason")]
  clean --> stream["streaming-aggregator<br/>Spark Structured Streaming"]
  clean --> batch["batch-aggregator<br/>Spark batch, on demand"]
  stream --> mg[/"minute_global/"/]
  stream --> mc[/"minute_by_country/"/]
  batch --> daily[/"daily/day=YYYY-MM-DD/"/]
  stream -.-> ckpt[("spark-checkpoints volume")]
```

| Container | Technology | Role | Runs |
|-----------|------------|------|------|
| `kafka` | Apache Kafka 3.9.0, single node, KRaft | Holds the three topics; 24 h retention; partitions from `KAFKA_PARTITIONS` (default 6) | always |
| `generator` | Java 21, Kafka producer (idempotent) | Simulates the game server: users start with `init`, then play matches and buy; some events are sent late on purpose | always |
| `normalizer` | Java 21, Kafka Streams (`exactly_once_v2`) | Validates each raw event against its schema, applies the quality rules, and routes it to `clean` or `unknown` | always |
| `streaming-aggregator` | Java 21, Spark 4.0.1 Structured Streaming in local mode | Per minute: purchases, revenue and distinct users; revenue and matches by country. Keeps each user's country from their `init` | always |
| `batch-aggregator` | Java 21, Spark 4.0.1 batch in local mode | For one UTC day: distinct users by country and platform | on demand (`--profile batch`) |

All of them are in [`../docker-compose.yml`](../docker-compose.yml), with CPU and memory caps. The Parquet outputs go to the `parquet-output` volume and the streaming checkpoints to `spark-checkpoints`. Spark runs inside each job's container, not on a cluster.

## Modules

| Maven module | Used by | Holds |
|--------------|---------|-------|
| `common` | all | Event records, JSON schema validation, JSON helpers, `CleanEventContract`, Kafka wait helper, JSON logs |
| `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator` | their container | One service each, with its `Main`, its config record and its README |
| `e2e` | CI | End-to-end tests on the real Compose stack ([ADR 0023](adr/0023-e2e-suite-compose-maven-profile.md)) |

## The path of one event

Take an `in-app-purchase` sent by the generator:

1. **Generator.** Publishes it to `game-events` with the user id as key, so all events of a user land in one partition, in order ([ADR 0003](adr/0003-kafka-topic-layout.md)). By default about 3 % of purchases and matches are held back 5 to 90 s (inside the 2-minute watermark) and 0.5 % for 121 to 300 s (beyond it), to exercise late data; `init` is never delayed.
2. **Normalizer.** Reads it and does three things, in a single Kafka transaction:
   - validates it against the challenge schema;
   - applies the quality rules (upper-case platforms, country code to name, user id to text; [ADR 0004](adr/0004-declarative-quality-rules.md), [ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.md));
   - writes the result to `game-events-clean`, or the unchanged bytes to `game-events-unknown` with a `reason` header ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.md)).
3. **Streaming job.** Reads `game-events-clean` in micro-batches:
   - looks up the user's country in its state, filled from `init` events ([ADR 0008](adr/0008-country-state-with-ttl.md), [ADR 0019](adr/0019-country-state-expiry-processing-time-from-last-init.md));
   - adds the purchase to the minute of its event time;
   - writes the minute's row once the watermark passes the end of the minute ([ADR 0010](adr/0010-event-time-utc-configurable-watermark.md)).
4. **Batch job.** When run for a day, reads the clean topic, keeps that day's `init` events, and replaces that day's partition of `daily/` ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.md)). A purchase does not count there: daily users come from `init` only ([ADR 0011](adr/0011-distinct-user-definitions.md)).

## Guarantees

| Property | How it is obtained | Decision |
|----------|--------------------|----------|
| No event lost or counted twice | Idempotent producer; `exactly_once_v2` in Kafka Streams; checkpointed file sink in Spark. No deduplication by id: the schemas have no event id | [ADR 0006](adr/0006-exactly-once-no-dedup.md) |
| Every raw event ends up somewhere | Exactly one of `clean` and `unknown`; unexpected exceptions also go to `unknown` (`processing-error`) | [ADR 0005](adr/0005-invalid-events-to-unknown-topic.md) |
| The Spark jobs agree with each other | Both read only the clean topic | [ADR 0013](adr/0013-spark-reads-clean-topic-only.md) |
| A rule change cannot silently break the Spark jobs | The normalizer checks its rules against `CleanEventContract` at startup | [`data-contracts.md`](data-contracts.md#clean-events-game-events-clean) |
| Results use event time | UTC days, one-minute windows on `time`, configurable watermark | [ADR 0010](adr/0010-event-time-utc-configurable-watermark.md) |
| Exact counts and money | `collect_set` for distinct users; `DECIMAL(38,18)` for revenue | [ADR 0017](adr/0017-exact-distinct-users-with-collect-set.md), [ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.md) |
| Rerunning the batch for a day is safe | Only that day's partition is replaced; a rerun with incomplete input is refused | [ADR 0021](adr/0021-batch-dynamic-partition-overwrite.md) |
| Target volume | 5000 events/s by default, 6 partitions | [ADR 0007](adr/0007-target-volume-5000-events-per-second.md), [`benchmarks.md`](benchmarks.md) |

## Extension points

- **A new field or a new quality rule**: configuration only, even at deploy time ([ADR 0026](adr/0026-rules-and-mappings-mounted-at-deploy-time.md)).
- **A new transformation**: one class and one registration; for a field computed from the whole event, an event-level transformation ([ADR 0027](adr/0027-event-level-transformations.md)).
- **A new output**: a new query in the streaming job or a new batch job reading `game-events-clean`. If it reads a field the contract does not list yet, add the field to `CleanEventContract`.

## Limits of this design

They come from the scope of a challenge on one machine and are listed, with their consequences, under "Known limitations" in the [root README](../README.md#known-limitations): a single Kafka broker, Spark in local mode, exact distinct counts held in memory per open minute, processing-time expiry of the country state, and no recomputation after Kafka's 24 h retention.
