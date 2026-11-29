# Data contracts

**English** · [Português](data-contracts.pt-BR.md) · [Español](data-contracts.es.md)

> **For:** developers, anyone consuming the outputs · **Answers:** every field of every event and every column of every output, with its type and meaning, at each step of the pipeline

Behavior on open points, such as which users count as distinct or where a purchase's country comes from, is owned by [`assumptions.md`](assumptions.md). This document owns the shapes.

## Raw events (`game-events`)

JSON, one event per Kafka message, key = the user id (`user-a` for a match). The schemas are the challenge's, in [`../challenge/schemas/`](../challenge/schemas/), and are never edited. `time` is epoch milliseconds, UTC.

### `init`

| Field | Type | Constraints |
|-------|------|-------------|
| `event-type` | string | `"init"` |
| `time` | integer | ≥ 0 |
| `user-id` | string or integer | 1–50 characters, or an integer ≥ 0 |
| `country` | string | 1–100 characters; ISO 3166-1 alpha-2 upper-case code expected ([ADR 0009](adr/0009-iso-alpha2-country-codes.md)) |
| `platform` | string | 1–100 characters |

### `match`

| Field | Type | Constraints |
|-------|------|-------------|
| `event-type` | string | `"match"` |
| `time` | integer | ≥ 0 |
| `user-a`, `user-b` | string | 1–50 characters |
| `user-a-postmatch-info` | object | required; see below |
| `user-b-postmatch-info` | object | optional; same fields |
| `winner` | string | 1–50 characters |
| `game-tier` | integer | 1 to 5 (the schema declares `minimum` twice, read as `minimum: 1`, `maximum: 5`) |
| `duration` | integer | ≥ 0 |

Post-match info: `coin-balance-after-match` (integer ≥ 0), `level-after-match` (integer ≥ 0), `device` (string, 1–200), `platform` (string, 1–10).

### `in-app-purchase`

| Field | Type | Constraints |
|-------|------|-------------|
| `event-type` | string | `"in-app-purchase"` |
| `time` | integer | ≥ 0 |
| `purchase_value` | number | ≥ 0; one currency |
| `user-id` | string or integer | as in `init` |
| `product-id` | string | 1–100 characters |

Extra fields are not allowed (`additionalProperties: false`): an event with an unknown field is `schema-invalid`.

## Clean events (`game-events-clean`)

The raw event after the quality rules in [`../normalizer/src/main/resources/quality-rules.json`](../normalizer/src/main/resources/quality-rules.json). Same key. Every other field is copied unchanged.

| Change | Event types | Rule | Example |
|--------|-------------|------|---------|
| `platform` upper-cased (overwritten) | `init` | `uppercase`, `new-field: false` | `"android"` → `"ANDROID"` |
| `user-a-postmatch-info.platform`, `user-b-postmatch-info.platform` upper-cased | `match` | `uppercase`, `new-field: false` | `"ios"` → `"IOS"` |
| `country_name` **added**, `country` kept | `init` | `map-id` with `countries.csv`, `new-field: true` | `"BR"` → `country_name: "BRAZIL"` |
| `user-id` turned into text (overwritten) | `init`, `in-app-purchase` | `to-text`, `new-field: false` | `42` → `"42"` |

### Fields the Spark jobs read

`CleanEventContract` in `common` lists them. The normalizer refuses to start when its rules would drop one, rename one or leave one with the wrong type ([`../normalizer/README.md`](../normalizer/README.md)).

| Event type | Field | JSON type | Read by |
|------------|-------|-----------|---------|
| all | `event-type` | text | both jobs |
| all | `time` | number | both jobs |
| `init` | `user-id` | text | both jobs |
| `init` | `country_name` | text | both jobs (country state, daily rows) |
| `init` | `platform` | text | batch job |
| `match` | `user-a`, `user-b` | text | streaming job |
| `in-app-purchase` | `user-id` | text | streaming job |
| `in-app-purchase` | `purchase_value` | number | streaming job, read as `DECIMAL(28,18)` per value |

## Unknown events (`game-events-unknown`)

The **original bytes** of the raw message, unchanged, with the same key and a Kafka header `reason`:

| `reason` | Meaning |
|----------|---------|
| `malformed` | The bytes are not JSON |
| `schema-invalid` | Valid JSON that does not match the schema of its `event-type` (or has an unknown `event-type`) |
| `unmapped-id` | A `map-id` rule found no entry, for example an unknown country code |
| `invalid-value` | A rule met a value it cannot transform, for example a number where text is required |
| `target-exists` | A `new-field` rule's target already exists in the event; nothing is overwritten |
| `processing-error` | An unexpected exception while routing the event; caught so one record cannot stop the service |

Nothing in this topic is part of any report ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.md)).

## Outputs (Parquet)

All in the Docker volume `parquet-output`, mounted at `/data/output` in the job containers. Plain Parquet files, no query layer. Who counts in each metric is defined in [`assumptions.md`](assumptions.md#distinct-users-q7-q8).

### `daily/` (batch job)

Partitioned by `day` (`daily/day=YYYY-MM-DD/`). One row per day, country and platform that had `init` events. A run replaces only the partition of its day.

| Column | Type | Meaning |
|--------|------|---------|
| `day` | date (partition column) | The UTC day |
| `country_name` | string | Country name from the clean `init` (`BRAZIL`) |
| `platform` | string | Upper-cased platform from the clean `init` (`ANDROID`) |
| `distinct_users` | long | Distinct `user-id`s with an `init` in that day, country and platform |

### `minute_global/` (streaming job)

One row per minute that had events. A row is written once, after the watermark passes the end of its minute, and is final.

| Column | Type | Meaning |
|--------|------|---------|
| `minute` | timestamp | Start of the minute (event time, UTC) |
| `purchases` | long | Number of `in-app-purchase` events |
| `revenue` | decimal(38,18) | Exact sum of `purchase_value`; never rounded ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.md)) |
| `distinct_users` | long | Distinct users in `init`, `in-app-purchase` and both players of `match` |

### `minute_by_country/` (streaming job)

One row per minute and country with activity from users whose country is known. A user's country comes from their last `init`.

| Column | Type | Meaning |
|--------|------|---------|
| `minute` | timestamp | Start of the minute (event time, UTC) |
| `country_name` | string | Country of the user who bought or played |
| `revenue` | decimal(38,18) | Exact sum of the purchases of that country's users |
| `matches` | long | Matches with at least one player of that country; a match between two countries counts once for each |

Events later than the watermark are left out of both minute datasets and counted in the job's logs (`droppedAsLate`).
