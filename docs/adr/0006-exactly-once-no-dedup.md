# ADR 0006: Exactly-once delivery instead of application-level deduplication

**English** · [Português](0006-exactly-once-no-dedup.pt-BR.md) · [Español](0006-exactly-once-no-dedup.es.md)

- Status: accepted
- Issue: #7, #9, #12

## Context

The recruiter left the handling of duplicated events to the candidate (REQ-CLR-2). The schemas have no event id.

## Decision

Prevent duplicates at the source and in each hop: idempotent producer, Kafka Streams `exactly_once_v2`, and a checkpointed file sink in Spark. No content-based deduplication, because without an event id two identical events cannot be told apart from two real ones (for example two equal purchases).

## Consequences

Replays and restarts do not create duplicates inside the pipeline. A duplicate produced by the game server itself is counted as two events; this is stated in the assumptions.

## Alternatives considered

Deduplicate by hashing the payload (would drop legitimate identical events). Deduplicate in Spark with a watermark (needs an id that does not exist).
