# ADR 0007: Target volume of 5000+ events per second

**English** · [Português](0007-target-volume-5000-events-per-second.pt-BR.md) · [Español](0007-target-volume-5000-events-per-second.es.md)

- Status: accepted
- Issue: #6, #7, #13

## Context

The recruiter said the system is designed for 5000+ events per second (REQ-CLR-3). An earlier draft assumed about 50 events per second.

## Decision

The generator defaults to 5000 events per second and the rate is configurable. Sizing rules: topics have several partitions (default 6) so the normalizer can run one stream thread per partition; the producer batches and compresses (`linger.ms`, `batch.size`, `lz4`); Spark runs in local mode with all host cores; a load check (NF-5) verifies there is no growing consumer lag, with a 60-second version in the E2E job and a 10-minute version before the final tag.

## Consequences

The design must prove throughput, not only correctness. Several partitions mean ordering is per user only. Exact distinct counts per minute need bounded state in Spark; the streaming issue must choose an approach that works on streaming data and document it. A single laptop is the limit; the numbers are measured and reported, not promised.

## Alternatives considered

Keep 50 events/s (contradicts the recruiter). Scale out with more brokers and Spark workers (out of scope for a self-contained submission).
