# ADR 0014: Test strategy: unit, component integration, contract and end-to-end

**English** · [Português](0014-test-pyramid-and-testcontainers.pt-BR.md) · [Español](0014-test-pyramid-and-testcontainers.es.md)

- Status: accepted
- Issue: #13 (plan in `docs/test-plan.md`)

## Context

The goal is to prove that every component works alone and that the components work together.

## Decision

Four layers: unit tests per class; integration tests per module against a real Kafka in a container (Testcontainers), Spark in local mode and `TopologyTestDriver` for topologies; contract tests that validate the data passed between modules against the JSON schemas; and end-to-end tests on the full Docker Compose stack. Time is injected through a `Clock`. E2E runs as a separate CI job before a level tag (see ADR 0023 for how the suite is built).

## Consequences

Slower CI than unit tests alone, and Docker must be available on the runner. In exchange, no mocks at the Kafka boundary and observable assertions on topics and Parquet files.

## Alternatives considered

Unit tests with mocked Kafka (misses serialization, partitioning and exactly-once behavior). Manual testing only (not repeatable).
