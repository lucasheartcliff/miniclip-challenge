# ADR 0005: Invalid, unmapped and malformed events go to a dead-letter style topic

**English** · [Português](0005-invalid-events-to-unknown-topic.pt-BR.md) · [Español](0005-invalid-events-to-unknown-topic.es.md)

- Status: accepted (amended: two more reason codes, issue #13)
- Issue: #9, #13

## Context

The recruiter left it to the candidate whether invalid events are dropped, logged, dead-lettered or reprocessed (REQ-CLR-2).

## Decision

An event that cannot be fully cleaned is sent **unchanged** to `game-events-unknown` with a Kafka header `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `processing-error` or `malformed`. `target-exists` is a rule declared as writing a new field whose target already exists ([ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.md)). `malformed` is a payload that is not JSON: the value is read as raw bytes and parsed by the routing step, so the app keeps running. `invalid-value` is a rule that cannot be applied to the value it found (for example a field that must be text but is not). `processing-error` is an unexpected exception while routing an event: it is caught so that one bad record cannot stop the application (the same record would be read again after every restart), and the event is kept unchanged. An event goes to exactly one of `clean` or `unknown`. Nothing in `unknown` is part of any report.

## Consequences

Nothing is silently lost and events can be inspected or reprocessed after a mapping is fixed. Reports stay clean. Operators must watch the `unknown` topic; a counter is logged.

## Alternatives considered

Drop (loses data, hides bugs). Log only (not reprocessable). Fix automatically with a placeholder such as `UNKNOWN` (pollutes the reports).
