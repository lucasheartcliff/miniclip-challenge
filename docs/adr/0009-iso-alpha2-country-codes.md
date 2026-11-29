# ADR 0009: ISO 3166-1 alpha-2 country codes mapped to names

**English** · [Português](0009-iso-alpha2-country-codes.pt-BR.md) · [Español](0009-iso-alpha2-country-codes.es.md)

- Status: accepted
- Issue: #6, #8

## Context

The statement asks to map a field id to a name, for example `country_id` to `country_name` (REQ-SP-3), and the country must be transformed before aggregation (REQ-P-4, REQ-P-5).

## Decision

The generator emits ISO 3166-1 alpha-2 codes in upper case (`BR`). The normalizer keeps `country` and adds `country_name` (`BRAZIL`) from a mapping file in the repository. Reports use `country_name`. A code with no mapping makes the event go to `game-events-unknown` (ADR 0005).

## Consequences

The mapping file must stay complete and free of duplicates (tested). Adding a country is a data change.

## Alternatives considered

Numeric ISO codes (less readable in raw events). Country names in the raw event (leaves nothing to transform).
