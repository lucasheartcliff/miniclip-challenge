# ADR 0017: Exact distinct users per minute with `collect_set`

**English** · [Português](0017-exact-distinct-users-with-collect-set.pt-BR.md) · [Español](0017-exact-distinct-users-with-collect-set.es.md)

- Status: accepted
- Issue: #12, #13

## Context

The per-minute job must report the number of distinct users (REQ-P-3, ADR 0011). Spark Structured Streaming does not support `count(distinct ...)` in an aggregation over a stream.

## Decision

Each open minute keeps the set of users seen (`collect_set`) and the result is the size of the set (`MinuteAggregations.global`). The count is exact. The same technique counts matches per country: a match produces one row per player with a shared match key, and the set of match keys is counted, so a match between two players of the same country counts once.

## Consequences

- The numbers are exact, with no approximation error to explain.
- State grows with the number of distinct users per open minute (and with the number of matches per country and minute). At the target volume the set is bounded by the user pool (100,000 by default) and is released when the watermark closes the minute. It was not measured at larger scale; see `docs/benchmarks.md`.
- A much larger user pool would need an approximate sketch, which is a different decision.

## Alternatives considered

- `approx_count_distinct` (HyperLogLog): bounded memory, but an error of a few percent, which a test cannot check for equality.
- `dropDuplicates` on `(minute, user)` followed by a count: also exact, but needs two stateful operators and a second aggregation, with the same state size.
- Compute distinct users in a batch job afterwards: contradicts the per-minute streaming requirement.
