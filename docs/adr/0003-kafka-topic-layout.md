# ADR 0003: Kafka topic layout and message key

**English** · [Português](0003-kafka-topic-layout.pt-BR.md) · [Español](0003-kafka-topic-layout.es.md)

- Status: accepted
- Issue: #4, #7, #9

## Context

The statement asks for events to be sent to a topic and for the data-quality output to go to another queue (REQ-B-K3, REQ-SP-6).

## Decision

Three topics: `game-events` (raw, from the generator), `game-events-clean` (after all rules succeeded) and `game-events-unknown` (events that could not be fully cleaned). The message key is the `user-id` (`user-a` for a match), so one user's events stay in one partition, in order. Topics have several partitions (ADR 0007).

## Consequences

Per-user ordering is guaranteed, which the `init`-first rule needs. Ordering across users is not. The partition count caps consumer parallelism.

## Alternatives considered

One topic per event type (loses cross-type per-user ordering). No key (random partitions break `init`-first ordering).
