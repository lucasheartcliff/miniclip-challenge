# ADR 0025: Every rule declares whether it writes a new field; a new field never overwrites

**English** · [Português](0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md) · [Español](0025-rules-declare-new-field-never-overwrite-silently.es.md)

- Status: accepted
- Issue: #31
- Amends: [ADR 0004](0004-declarative-quality-rules.md)

## Context

REQ-SP-3 asks for a transformation that maps an id to a name (`country` to `country_name`), and REQ-SP-4 asks that other fields and transformations can be added. Until now a rule decided implicitly where its result went: without `target` it overwrote its field, with `target` it wrote a new one. Nothing stopped `target` from being the field itself, and a rule could not be limited to one event type, so "add a field for a given event" only worked because the three event types do not share field names. The project owner set the rule: each rule must say explicitly whether it creates an additional field; if it does, the rule names the new field and the original value is kept; if it does not, it overwrites.

## Decision

- Every rule in `quality-rules.json` has a required `new-field` (true or false).
  - `new-field: false`: the result overwrites `field`; `target` is forbidden.
  - `new-field: true`: `target` is required and must differ from `field`; the original field is kept.
- A `new-field` rule never overwrites. When its target already exists in the event (sent by the source, or written by an earlier rule), the event goes unchanged to `game-events-unknown` with `reason: target-exists`.
- A rule may list `events` (`event-type` values: `init`, `match`, `in-app-purchase`). Without the list it applies to every event type.
- All of this is checked when the rules are loaded (`RuleValidator`): a missing `new-field`, a contradictory `target`, an empty `events` list or an unknown event type stops the normalizer at startup.
- The shipped rules keep the same output as before: `platform`, the post-match `platform` and `user-id` overwrite; `country` writes `country_name`. The Spark jobs do not change.

## Consequences

- What a rule does to the event is readable from the rule alone.
- A clean event can no longer be normalized a second time with the same rules: its `country_name` already exists, so it is `target-exists`. The normalizer only reads the raw topic, so this does not happen in the pipeline; overwriting rules alone stay idempotent.
- The official schemas forbid extra top-level fields (`additionalProperties: false`), so a raw event that already carries a top-level target is rejected earlier as `schema-invalid`. `target-exists` protects nested targets, targets written by two rules, and any future schema that allows extra fields.
- Every rules file must be migrated (one more key per rule).

## Alternatives considered

- Keep `target` optional with "absent means overwrite" (implicit; `target == field` stays possible).
- Forbid overwriting entirely, so every transformation writes a new field. Rejected by the project owner in favor of an explicit choice per rule; it would also have changed the fields read by both Spark jobs.
- On an existing target, keep the incoming value and skip the rule. Rejected: a wrong value from the source would pass silently.
