# ADR 0018: The by-country watermark advances only with purchases and matches of known users

**English** · [Português](0018-by-country-watermark-advances-with-purchases-and-matches.pt-BR.md) · [Español](0018-by-country-watermark-advances-with-purchases-and-matches.es.md)

- Status: accepted
- Issue: #12, #13

## Context

The by-country query reads the output of the country state (`CountryEnricher`). An `init` only updates the state and produces no row. A purchase or match of a user with no known country is filtered out before the aggregation, so that no placeholder country appears in a report (ADR 0008). In `MinuteAggregations.byCountry` the filter on `countryName` comes before `withWatermark`.

## Decision

Keep the filter before the watermark. The watermark of the by-country query is therefore the latest event time of the purchases and match players that have a known country, minus the configured delay (ADR 0010). The global query has its own watermark, which advances with every event.

## Consequences

- Rows of the by-country dataset are final when written, like the global ones.
- On a very quiet stream (for example only `init` events, or only users with no known country) the by-country minutes close later than the global ones, because nothing advances its watermark. With the generator running this does not matter, since purchases and matches are frequent.
- The two datasets can lag differently behind real time. A test that waits for a by-country minute must publish a later purchase or match of a user with a known country (the E2E suite does).

## Alternatives considered

- Move the filter after `withWatermark`: the watermark would advance with every row, but rows for unknown users would then be kept in state until the minute closes, or a placeholder country would appear.
- One shared watermark for both queries: Spark keeps one watermark per query, so it would need a single query writing two outputs, which is a larger redesign.
