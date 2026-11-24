# ADR 0012: Parquet outputs on a Docker volume with partition overwrite

- Status: accepted
- Issue: #10, #12

## Context

The statement does not say where the aggregated results are stored.

## Decision

Both Spark jobs write Parquet to a Docker volume, so the output outlives the job and tests can read it back. Revenue is `DECIMAL(18,2)`. The batch job overwrites the partition of the day it computes. A minute with no events writes no row.

## Consequences

Simple, self-contained and testable. There is no query layer; reading means opening the Parquet files.

## Alternatives considered

A database such as PostgreSQL (another service to run). Console output (not verifiable by tests).
