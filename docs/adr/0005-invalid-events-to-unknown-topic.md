# ADR 0005: Invalid, unmapped and malformed events go to a dead-letter style topic

- Status: accepted
- Issue: #9

## Context

The recruiter left it to the candidate whether invalid events are dropped, logged, dead-lettered or reprocessed (REQ-CLR-2).

## Decision

An event that cannot be fully cleaned is sent **unchanged** to `game-events-unknown` with a Kafka header `reason`: `schema-invalid`, `unmapped-id` or `malformed` (bytes that are not JSON, handled by a deserialization error handler so the app keeps running). An event goes to exactly one of `clean` or `unknown`. Nothing in `unknown` is part of any report.

## Consequences

Nothing is silently lost and events can be inspected or reprocessed after a mapping is fixed. Reports stay clean. Operators must watch the `unknown` topic; a counter is logged.

## Alternatives considered

Drop (loses data, hides bugs). Log only (not reprocessable). Fix automatically with a placeholder such as `UNKNOWN` (pollutes the reports).
