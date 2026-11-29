# ADR 0012: Parquet outputs on a Docker volume with partition overwrite

**English** · [Português](0012-parquet-outputs-on-docker-volume.pt-BR.md) · [Español](0012-parquet-outputs-on-docker-volume.es.md)

- Status: accepted
- Issue: #10, #12

## Context

The statement does not say where the aggregated results are stored.

## Decision

Both Spark jobs write Parquet to a Docker volume, so the output outlives the job and tests can read it back. Revenue is an exact decimal, never a floating-point number; its type is `DECIMAL(38,18)` and it is never rounded, see [ADR 0024](0024-revenue-kept-exactly-presentation-rounds.md) (it was `DECIMAL(18,2)` before). The batch job overwrites the partition of the day it computes. A minute with no events writes no row.

## Consequences

Simple, self-contained and testable. There is no query layer; reading means opening the Parquet files.

## Alternatives considered

A database such as PostgreSQL (another service to run). Console output (not verifiable by tests).
