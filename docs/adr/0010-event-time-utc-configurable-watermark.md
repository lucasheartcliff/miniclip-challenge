# ADR 0010: Event time, UTC days and a configurable watermark

**English** · [Português](0010-event-time-utc-configurable-watermark.pt-BR.md) · [Español](0010-event-time-utc-configurable-watermark.es.md)

- Status: accepted
- Issue: #10, #12

## Context

Windows and days must be well defined, and events can arrive late.

## Decision

`time` is epoch milliseconds. A day is a UTC day. Windows use event time, never the processing clock. The per-minute job uses a watermark whose delay is configurable (default 2 minutes); a window closes when the watermark passes it, so an emitted row is final. Events beyond the watermark are dropped from the aggregation and counted in a logged metric. The generator delays a small share of events, inside and beyond the watermark, so both behaviors are visible.

## Consequences

Results are reproducible and independent of when the job runs. A larger watermark accepts later events and delays each minute's output by the same amount.

## Alternatives considered

Processing time (non-reproducible). Allow late updates to emitted rows (consumers would see rows change).
