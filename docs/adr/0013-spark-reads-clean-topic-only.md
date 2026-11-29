# ADR 0013: Both Spark jobs read only the cleaned topic

**English** · [Português](0013-spark-reads-clean-topic-only.pt-BR.md) · [Español](0013-spark-reads-clean-topic-only.es.md)

- Status: accepted
- Issue: #10, #12

## Context

The statement says the data that reaches the reports must already be cleaned (REQ-GEN-3) and that the country is transformed before aggregation.

## Decision

Both jobs read `game-events-clean`. Nothing downstream reads the raw topic or `game-events-unknown`. Spark runs in local mode inside its container.

## Consequences

Batch and streaming numbers are consistent because they share one source. The Spark jobs depend on the normalizer being up.

## Alternatives considered

Read the raw topic and clean inside Spark (duplicates the data-quality rules and breaks the Semi-Pro requirement).
