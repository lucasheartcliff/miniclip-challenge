# ADR 0027: Transformations that compute a new field from the whole event

**English** · [Português](0027-event-level-transformations.pt-BR.md) · [Español](0027-event-level-transformations.es.md)

- Status: accepted
- Issue: #35
- Builds on: [ADR 0004](0004-declarative-quality-rules.md), [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.md)

## Context

A `Transformation` receives the value of one field. A new field could therefore only be derived from one field. Two kinds of field were impossible: one computed from several fields (for example "a purchase of 20 or more of a gold product" from `purchase_value` and `product-id`), and one computed from the fields earlier rules wrote. Rules could also only be built from JSON. These are gaps G3 and G4 of `docs/gap-analysis-normalizer.html`.

## Decision

- **A second interface, `EventTransformation`.** It receives a copy of the whole event, as the earlier rules left it, and returns the value of the new field or a failure. It is registered with `TransformationRegistry.registerEventLevel(name, factory)`. Field and event-level transformations share one set of names.
- **A rule uses it with `"input": "event"`.** Such a rule:
  - names no `field`;
  - must have `new-field: true` and a `target`, because it has no source field to overwrite;
  - can be limited with `events`;
  - follows the same protection as other new-field rules (`target-exists`).
- **Rules default to `"input": "field"`**, the behavior so far.
- **The input must match the transformation.** A field rule cannot name an event-level transformation, and an event rule cannot name a field transformation.
- **Every mismatch is found when the rules are loaded:** an unknown `input`, an event rule with a `field`, an event rule without `new-field: true`, a field rule without a `field`, or a transformation of the wrong kind.
- **The transformation gets a copy of the event**, so a buggy implementation cannot change fields other than its target.
- **`Normalizer.of(List<RuleSpec>, registry)` builds rules in code.** It runs the same checks as rules read from a file, which now go through it.
- **No event-level transformation is shipped.** The challenge's rules do not need one.

## Consequences

- Any field derivable from one event can be added. That takes one class, one `registerEventLevel` call and one rule.
- An event-level transformation is code, so it ships with the image. Rules mounted at deploy time (ADR 0026) can use the event-level transformations the image registers, but cannot define new ones (gap G2, accepted).
- Copying the event costs one small allocation per event-level rule per event. Nothing is copied when no such rule exists, which is the case for the shipped rules.
- The rule format gains one optional key, so existing rule files keep working.

## Alternatives considered

- **Give `Transformation` a second, optional parameter with the event.** Rejected: it would blur the two kinds of rules, and a field rule could read other fields without saying so.
- **An expression language in the rules file** (for example `purchase_value >= 20 && ...`). Rejected for the same reason as in ADR 0004: a large maintenance and security surface for this scope.
- **Transformations configurable from JSON** (a generic `params` map, built-ins such as `constant` or `concat`). Not needed now; the project owner chose the code-only interface.
