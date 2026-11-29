# ADR 0004: Declarative data-quality rules with a transformation registry

**English** · [Português](0004-declarative-quality-rules.pt-BR.md) · [Español](0004-declarative-quality-rules.es.md)

- Status: accepted
- Issue: #8, #9
- Amended by: [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.md) (every rule declares `new-field`; rules can be limited to event types)

## Context

The component must apply uppercase and id-to-name transformations and be extensible with other fields and transformations (REQ-SP-1..5).

## Decision

A rule names a field, a transformation and an optional target field. Transformations are classes registered by name in a registry. A rule for a new field is configuration only; a new transformation is one class plus one registry entry. An unknown transformation name fails at startup. The engine does not depend on Kafka, so it is unit-testable alone.

## Consequences

Generic and testable. Rule ordering and idempotence must be defined and tested. The configuration is a small surface that must be validated at startup.

## Alternatives considered

Hard-coded `if` per field (not extensible). A scripting or expression language (powerful, but a large attack and maintenance surface for this scope).
