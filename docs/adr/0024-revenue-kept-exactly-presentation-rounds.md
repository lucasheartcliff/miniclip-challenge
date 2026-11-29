# ADR 0024: Revenue is kept exactly as sent; rounding belongs to the presentation layer

**English** · [Português](0024-revenue-kept-exactly-presentation-rounds.pt-BR.md) · [Español](0024-revenue-kept-exactly-presentation-rounds.es.md)

- Status: accepted (replaces the "`DECIMAL(18,2)`" part of [ADR 0012](0012-parquet-outputs-on-docker-volume.md))
- Issue: #13

## Context

The `purchase_value` of an `in-app-purchase` event is only constrained by the challenge schema to be a number that is not negative: there is no limit on its decimal places. The streaming job used to read it as `DECIMAL(18,2)`. Probing that job (a QA review of the tests) showed what this does to values with more than two places, which the schema accepts:

| Value sent | Revenue written |
|------------|-----------------|
| `0.999` | `1.00` (rounded up) |
| `0.005` | `0.01` |
| `12.345` | `12.35` |
| `12345678901234567.89`, `1e20` | `0.00`, while the purchase was still counted |

The generator of this project only sends prices with two places (0.99, 4.99, 9.99, 14.99, 19.99), so the pipeline never produced such values by itself. A real producer could: a currency with three decimals (dinar of Kuwait or Bahrain), a price after tax or conversion, or a rounding error on the sender's side. The owner decided that the pipeline must keep the values as they are, and that rounding and formatting are a concern of the presentation layer, which is not part of this system (and not part of Spark).

## Decision

The pipeline keeps `purchase_value` at full precision and never rounds it or rejects it for its number of decimals.

- The normalizer already keeps decimals exact: JSON trees are read with `BigDecimal` (`EventJson`), so a value with many digits leaves `game-events-clean` as it entered.
- The streaming job reads each value as `DECIMAL(28,18)` (10 integer digits, 18 decimals) and sums it as `DECIMAL(38,18)` (20 integer digits, 18 decimals). The Parquet column `revenue` of `minute_global` and `minute_by_country` is therefore `decimal(38,18)`. The narrower input leaves the sum 10 digits of headroom: with 20 integer digits on input, two large values in the same minute overflow the sum, which fails under Spark's ANSI mode and would make the job fail again on the same offset after every restart (a poison pill, flagged by the automated security review of this change).
- Readers of the datasets get a fixed scale of 18 (`7.000000000000000000`). Rounding to the currency's number of places, and any formatting, is done by whoever presents the data.

## Consequences

- The revenue of a minute is exactly the sum of the values of its events, for values within the representable range.
- The type of the `revenue` column changed from `decimal(18,2)` to `decimal(38,18)`. No reader in this repository depends on the old type (tests and the E2E reader were updated); a reader outside it must be updated.
- The datasets no longer look like money on their own: a consumer that shows `revenue` as is will show 18 decimals. This is the intended split of responsibilities, and the presentation layer has to be built to do it.
- Not representable: a single value with more than 10 integer digits (ten billion), or with more than 18 decimals (the 19th and later round). Such a value is read as missing, so the purchase is counted and its revenue is left out; nothing fails. It is not a realistic price and is accepted as a limit, stated here so nobody assumes otherwise. A sum of up to about 10^10 purchases of the largest accepted value fits.
- A purchase with a very large number of decimals is still a valid event: nothing is sent to `game-events-unknown` for it.

## Alternatives considered

- **Keep `DECIMAL(18,2)`** (the earlier behavior): rounds without any notice, against the owner's decision and against the claim of ADR 0012 that revenue is exact.
- **Reject values with more than two decimals into `game-events-unknown`**: safe for accounting, but it removes real purchases from the reports and fixes the currency's decimals inside the pipeline.
- **Integer minor units** (cents): needs the currency's exponent, which the events do not carry.
- **Double**: loses exactness (0.1 + 0.2), which ADR 0012 forbids.
- **A `maximum` on `purchase_value` in the normalizer** (route absurd values to `game-events-unknown`): would stop the inconsistency of a counted purchase with no revenue, but it adds a business rule to the pipeline; left as a possible follow-up.
- **Strings plus a presentation-side sum**: pushes the aggregation, which is the job of this system, to the consumer.
