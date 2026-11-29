# Architecture decision records

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** developers, evaluators · **Answers:** which design decisions were taken and where each one is explained

Each file records one decision: context, decision, consequences and alternatives considered. Decisions about open points of the challenge are summarized in [`../assumptions.md`](../assumptions.md).

| ADR | Decision |
|-----|----------|
| [0001](0001-deliver-all-three-levels.md) | Deliver all three levels |
| [0002](0002-java-maven-asdf.md) | Java 21, Maven multi-module and asdf-pinned runtimes |
| [0003](0003-kafka-topic-layout.md) | Kafka topic layout and message key |
| [0004](0004-declarative-quality-rules.md) | Declarative data-quality rules with a transformation registry |
| [0005](0005-invalid-events-to-unknown-topic.md) | Invalid, unmapped and malformed events go to a dead-letter style topic |
| [0006](0006-exactly-once-no-dedup.md) | Exactly-once delivery instead of application-level deduplication |
| [0007](0007-target-volume-5000-events-per-second.md) | Target volume of 5000+ events per second |
| [0008](0008-country-state-with-ttl.md) | User-to-country state with a TTL |
| [0009](0009-iso-alpha2-country-codes.md) | ISO 3166-1 alpha-2 country codes mapped to names |
| [0010](0010-event-time-utc-configurable-watermark.md) | Event time, UTC days and a configurable watermark |
| [0011](0011-distinct-user-definitions.md) | Distinct-user definitions for the daily and per-minute metrics |
| [0012](0012-parquet-outputs-on-docker-volume.md) | Parquet outputs on a Docker volume with partition overwrite |
| [0013](0013-spark-reads-clean-topic-only.md) | Both Spark jobs read only the cleaned topic |
| [0014](0014-test-pyramid-and-testcontainers.md) | Test strategy: unit, component integration, contract and end-to-end |
| [0015](0015-owasp-dependency-scanning.md) | Dependency scanning with OWASP dependency-check, outside CI |
| [0016](0016-ai-tools-usage-disclosure.md) | Disclose the use of AI tools |
| [0017](0017-exact-distinct-users-with-collect-set.md) | Exact distinct users per minute with `collect_set` |
| [0018](0018-by-country-watermark-advances-with-purchases-and-matches.md) | The by-country watermark advances only with purchases and matches of known users |
| [0019](0019-country-state-expiry-processing-time-from-last-init.md) | Country-state expiry uses a processing-time timeout counted from the last `init` |
| [0020](0020-spark-4-0-1.md) | Spark 4.0.1 for the batch and streaming jobs |
| [0021](0021-batch-dynamic-partition-overwrite.md) | The batch job overwrites only the computed day (dynamic partition overwrite) |
| [0022](0022-hand-built-kafka-container-for-tests.md) | A hand-built Kafka container for integration tests |
| [0023](0023-e2e-suite-compose-maven-profile.md) | End-to-end suite on the real Compose stack, outside the default build |
| [0024](0024-revenue-kept-exactly-presentation-rounds.md) | Revenue is kept exactly as sent; rounding belongs to the presentation layer |
| [0025](0025-rules-declare-new-field-never-overwrite-silently.md) | Every rule declares whether it writes a new field; a new field never overwrites |
| [0026](0026-rules-and-mappings-mounted-at-deploy-time.md) | Rules and mappings can be mounted at deploy time |
| [0027](0027-event-level-transformations.md) | Transformations that compute a new field from the whole event |
| [0028](0028-documentation-in-three-languages.md) | Documentation in English, Portuguese and Spanish |
