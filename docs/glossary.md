# Glossary

**English** · [Português](glossary.pt-BR.md) · [Español](glossary.es.md)

> **For:** anyone reading the code or the documents · **Answers:** what a term or an id prefix means in this project

## Domain

| Term | Meaning |
|------|---------|
| 8ballpool | The pool game whose server events this pipeline processes. |
| Event | One JSON message from the game server. Its `event-type` is `init`, `match` or `in-app-purchase`; the schemas are in [`../challenge/schemas/`](../challenge/schemas/). |
| `init` | Sent when a user opens the game. The only event with `country` and `platform`. |
| `match` | A game between `user-a` and `user-b`, with the post-match info of each player (`user-b`'s is optional). |
| `in-app-purchase` | A purchase by `user-id` of `product-id` for `purchase_value` (one currency). |
| Country code, country name | `country` in an event is an ISO 3166-1 alpha-2 code (`BR`); the normalizer adds `country_name` (`BRAZIL`) from a mapping file ([ADR 0009](adr/0009-iso-alpha2-country-codes.md)). |
| Distinct users | Number of different user ids in a group (a minute, or a day, country and platform). Counted exactly, never estimated ([ADR 0017](adr/0017-exact-distinct-users-with-collect-set.md)). Who counts is defined in [`assumptions.md`](assumptions.md). |
| Revenue | Sum of `purchase_value`, kept exactly as sent (`DECIMAL(38,18)`); rounding belongs to whoever presents it ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.md)). |
| Level | One of the three parts of the challenge: Beginner (generator and daily batch), Semi-Pro (data quality with Kafka Streams), Pro (per-minute streaming). |
| Level tag | Git tag (`level-1-beginner`, `level-2-semi-pro`, `level-3-pro`) on the first commit where a level works end to end ([`test-plan.md`](test-plan.md), section 9). |

## Pipeline

| Term | Meaning |
|------|---------|
| Generator | Service that simulates the game server and publishes events to `game-events`. |
| Raw topic | `game-events`: events as the generator sent them. |
| Normalizer | Kafka Streams service that cleans every raw event or sends it to the unknown topic. |
| Clean topic | `game-events-clean`: events after the quality rules. The only input of both Spark jobs ([ADR 0013](adr/0013-spark-reads-clean-topic-only.md)). |
| Unknown topic | `game-events-unknown`: events that could not be cleaned, unchanged, with a `reason` header. Never part of a report ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.md)). |
| Reason | Kafka header on an unknown event: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed` or `processing-error`. |
| Quality rule | One entry of `quality-rules.json`: which field, which transformation, whether it writes a new field ([`../normalizer/README.md`](../normalizer/README.md)). |
| Transformation | What a rule does to a value: `uppercase`, `map-id`, `to-text`, or one registered in code. |
| Event-level transformation | A transformation that computes a new field from the whole event (`"input": "event"`, [ADR 0027](adr/0027-event-level-transformations.md)). |
| New-field rule | A rule with `new-field: true`: writes its result to `target` and keeps the original field; never overwrites ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.md)). |
| Mapping | A two-column CSV (`id,name`) a `map-id` rule looks values up in, such as `countries.csv`. |
| Clean-event contract | The fields of a clean event the Spark jobs read, by event type (`CleanEventContract`). The normalizer refuses to start if its rules break it. |
| Batch job | `batch-aggregator`: once a day, distinct users by day, country and platform. |
| Streaming job | `streaming-aggregator`: continuously, per minute, purchases, revenue and distinct users, and revenue and matches by country. |
| Country state | The streaming job's memory of each user's country, from their last `init`, kept for a TTL ([ADR 0008](adr/0008-country-state-with-ttl.md), [ADR 0019](adr/0019-country-state-expiry-processing-time-from-last-init.md)). |

## Streaming and delivery

| Term | Meaning |
|------|---------|
| Event time | The `time` field of an event (epoch milliseconds, UTC); windows use it, never the processing clock. |
| Watermark | How late an event may arrive and still count (default 2 minutes, configurable). A minute is final once the watermark passes it ([ADR 0010](adr/0010-event-time-utc-configurable-watermark.md)). |
| Late event | An event older than the watermark; dropped from the per-minute results and counted in the logs. |
| Micro-batch, trigger | Spark Structured Streaming reads new events in small batches, one per trigger interval. |
| Exactly-once | Each event affects the output once, even after a crash: idempotent producer, `exactly_once_v2` in Kafka Streams, checkpointed file sink in Spark ([ADR 0006](adr/0006-exactly-once-no-dedup.md)). |
| Message key | The Kafka key is the user id (`user-a` for a match), so one user's events stay in order in one partition ([ADR 0003](adr/0003-kafka-topic-layout.md)). |
| Dynamic partition overwrite | The batch job replaces only the partition of the day it computes ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.md)). |
| Light profile | Small CPU and memory caps used by the E2E suite and the demo, so they run on a laptop. |

## Ids

| Prefix | Means | Defined in |
|--------|-------|------------|
| `REQ-GEN-`, `REQ-EVT-`, `REQ-DEL-`, `REQ-CLR-` | Challenge requirements: general, events, delivery, recruiter clarifications | [`../Requirements.md`](../Requirements.md) |
| `REQ-B-K`, `REQ-B-S` | Beginner requirements: Kafka, Spark batch | [`../Requirements.md`](../Requirements.md) |
| `REQ-SP-` | Semi-Pro requirements | [`../Requirements.md`](../Requirements.md) |
| `REQ-P-` | Pro requirements | [`../Requirements.md`](../Requirements.md) |
| `FR-` | Functional requirements of this solution | [`PRD.md`](PRD.md) |
| `NFR-` | Non-functional requirements of this solution | [`PRD.md`](PRD.md) |
| `Q` | Questions sent to the recruiter about open points | [`assumptions.md`](assumptions.md) |
| `D-` | Decisions of the project owner that are not in the statement | [`../Requirements.md`](../Requirements.md), section 10 |
| `G` | Gaps found by the normalizer gap analysis | [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) |
| `ADR NNNN` | Architecture decision record | [`adr/`](adr/README.md) |
| `UT-<module>-` | Unit test (`C` common, `G` generator, `N` normalizer, `B` batch, `S` streaming) | [`test-plan.md`](test-plan.md) |
| `IT-<module>-` | Integration test against a real Kafka in a container | [`test-plan.md`](test-plan.md) |
| `CT-` | Contract test between two components | [`test-plan.md`](test-plan.md) |
| `E2E-` | End-to-end test on the real Compose stack | [`test-plan.md`](test-plan.md) |
| `NF-` | Non-functional check (security scan, load, idempotent setup) | [`test-plan.md`](test-plan.md) |
| `#n` | GitHub issue or pull request number | GitHub |

## Verification methods

| Letter | Method | Means |
|--------|--------|-------|
| T | Test | An automated test passes |
| I | Inspection | Reading the code or the documents shows it |
| D | Demonstration | Running the system shows it, as in the demo videos |
| A | Analysis | A measurement or a calculation shows it |

