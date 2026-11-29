# ADR 0008: User-to-country state with a TTL

**English** · [Português](0008-country-state-with-ttl.pt-BR.md) · [Español](0008-country-state-with-ttl.es.md)

- Status: accepted
- Issue: #11

## Context

Only `init` carries `country`, but purchases and matches must be aggregated by country (REQ-P-4, REQ-P-5).

## Decision

The streaming job keeps a `user-id -> country` state built from `init` events, with the most recent `init` winning. The state is checkpointed and expires after a TTL (default 24 h, configurable). A match counts once for each player's country (once when both are from the same country). A user with no known country counts in global metrics and in no per-country metric; no placeholder country appears. On first start the state is rebuilt from the `init` events still retained in Kafka.

## Consequences

Per-country figures exist without changing the schemas. The sum over countries can exceed the number of matches. A user whose state expired is excluded from per-country figures until the next `init`.

## Alternatives considered

Enrich in the generator or the normalizer (changes the schema and couples components). Join with a static table (no such table exists). Attribute unknown users to `UNKNOWN` (pollutes reports).
