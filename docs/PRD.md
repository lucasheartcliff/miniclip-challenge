# Product Requirements Document: 8ballpool real-time data pipeline

**English** · [Português](PRD.pt-BR.md) · [Español](PRD.es.md)

> **For:** developers, evaluators · **Answers:** the goals, non-goals and scope of this solution, its functional requirements (`FR-*`), risks and milestones

Status: draft for discussion. Source of truth for the challenge text is [`Requirements.md`](../Requirements.md); behavior decisions for open points are in [`assumptions.md`](assumptions.md).

## 1. Problem

The 8ballpool game server emits `init`, `match` and `in-app-purchase` events. Analysts need reports that are already cleaned and aggregated, with minute-level freshness for purchases, revenue, users and matches, and a daily view of distinct users by country and platform.

## 2. Goals

1. Ingest game events in real time into Kafka, respecting the ordering rules of the game (REQ-EVT-*, REQ-B-K*).
2. Clean events in flight with a generic, rule-driven Kafka Streams component (REQ-SP-*).
3. Produce a daily batch aggregation of distinct users by country and platform (REQ-B-S*).
4. Produce per-minute streaming aggregations (REQ-P-*).
5. Run the whole system with a single `docker compose up` (REQ-DEL-1).

## 3. Non-goals

- A UI, dashboards or a query layer over the results. Outputs are Parquet files.
- Real payment or user data; all events are simulated.
- Production deployment, autoscaling or multi-broker Kafka.
- Currency conversion: `purchase_value` is a single currency.

## 4. Users

| User | Need |
|------|------|
| Challenge reviewer | Clone, run one command, see the pipeline working, read the code and the decisions behind it. |
| Data analyst (simulated) | Trustworthy aggregates without handling dirty events. |

## 5. System overview

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (daily)       --> Parquet
                                                           |                         \--> Spark streaming (per minute) --> Parquet
                                                           \--> game-events-unknown
```

| Module | Responsibility | Level |
|--------|----------------|-------|
| `common` | Event model, schema validation, JSON serialization, shared config | Beginner |
| `generator` | Simulates the game server and publishes events | Beginner |
| `normalizer` | Rule-driven data quality; routes to `clean` or `unknown` | Semi-Pro |
| `batch-aggregator` | Daily distinct users by country and platform | Beginner |
| `streaming-aggregator` | Minute aggregations with country state and watermark | Pro |

Delivery order: `common` -> `generator` -> `normalizer` -> `batch-aggregator` -> `streaming-aggregator`.

## 6. Functional requirements

| Id | Requirement | Covers |
|----|-------------|--------|
| FR-1 | The generator emits schema-valid events continuously (5000 events/s by default, configurable), with an `init` always before any other event of the same user, and `match` only between users that already sent `init`. | REQ-EVT-*, REQ-B-K* |
| FR-2 | The generator uses ISO 3166-1 alpha-2 country codes and simulates late events at configurable rates. | assumptions |
| FR-3 | The normalizer applies declarative rules (upper-case, id -> name mapping) and is extended by adding a class plus a registry entry, or configuration only for a new field. | REQ-SP-* |
| FR-4 | An event goes to `game-events-clean` or `game-events-unknown`, never both. Unknown events keep the original payload and a `reason` header. | REQ-SP-6 |
| FR-5 | The batch job writes `day, country_name, platform, distinct_users`, overwriting the partition it computes. | REQ-B-S3 |
| FR-6 | The streaming job writes, per minute: purchases, revenue, distinct users (global), and revenue and matches by country. | REQ-P-1..5 |
| FR-7 | The streaming watermark is configurable (default 2 minutes). | assumptions |

## 7. Non-functional requirements

| Id | Area | Requirement |
|----|------|-------------|
| NFR-1 | Delivery | Java 21, Maven multi-module, Docker Compose, `setup.sh`, versions pinned in `.tool-versions` |
| NFR-2 | Throughput | Sustain 5000+ events/s end to end with no growing consumer lag (recruiter answer, ADR 0007) |
| NFR-3 | Correctness | Exactly-once processing (idempotent producer, `exactly_once_v2`, checkpointed Spark sink); revenue as an exact `DECIMAL(38,18)`, never rounded (ADR 0024) |
| NFR-4 | Quality | 100 % coverage target for new code; integration tests against containerized Kafka and Spark |
| NFR-5 | Security | No secrets in the repository; dependency scanner (OWASP dependency-check, failing on CVSS >= 7) run by `setup.sh`, not by CI (ADR 0015); no sensitive data in logs |
| NFR-6 | Observability | Structured JSON logs; counters for events processed, routed to unknown and dropped as late |
| NFR-7 | Docs | Javadoc on public API, per-module README, ADRs for architectural decisions |
| NFR-8 | CI | GitHub Actions: lint, test, build, in that order, fail fast |

## 8. Success criteria

- `./setup.sh` followed by `docker compose up` brings the pipeline up on a clean checkout.
- After one minute of running, `game-events-clean` has events, and the per-minute and daily Parquet datasets have rows.
- Injected invalid and unmappable events appear in `game-events-unknown` and in no report.
- All CI stages pass on `main`.

## 9. Risks

| Risk | Mitigation |
|------|------------|
| Country is only in `init`, so purchases and matches lack it | Checkpointed `user-id -> country` state with TTL; documented behavior when it is missing |
| Late events skew minute aggregates | Configurable watermark; late events dropped and counted |
| 5000+ events/s on a single machine (Kafka + Spark in Docker) | Several partitions per topic, batched and compressed producer, Spark local mode sized to the host, load check in the test plan (NF-5) |
| Scope larger than a challenge | One small PR per component; each level tagged |

## 10. Milestones

| Tag | Delivered when |
|-----|----------------|
| `level-2-semi-pro` | `common`, `generator` and `normalizer` merged: Semi-Pro works end to end |
| `level-1-beginner` | `batch-aggregator` merged: it needs the output of the normalizer to run on real data |
| `level-3-pro` | `streaming-aggregator` merged, with the E2E suite |

The tags follow the delivery order, so `level-2-semi-pro` is an ancestor of `level-1-beginner`: levels describe scope, not chronology (ADR 0001).

## 11. Open questions

- Recruiter answers received so far: all three levels depend on the candidate's comfort; handling of invalid and duplicated events is the candidate's decision; volume is 5000+ events/s; AI tools are allowed if their use is described ([`ai-usage.md`](ai-usage.md)). Answers to the other questions (`Q1`-`Q15`) are still pending; if one changes an assumption, update `assumptions.md` and the ADR.

Decisions are recorded in [`adr/`](adr/README.md).
