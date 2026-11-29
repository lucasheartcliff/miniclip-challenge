# normalizer

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** developers, operators · **Answers:** how the data-quality step works, how to configure it and how to extend its rules

Data-quality component, a Kafka Streams application. It reads `game-events`, applies the rules (below) and writes each event to exactly one topic:

| Topic | Content |
|-------|---------|
| `game-events-clean` | The event after every rule was applied |
| `game-events-unknown` | The event **unchanged**, with a `reason` header: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed` (bytes that are not JSON) or `processing-error` (an unexpected error while processing; the event is kept so one bad record cannot stop the application) |

Values are read as raw bytes, so a payload that is not JSON is routed as `malformed` and never stops the application. Processing is exactly-once (`exactly_once_v2`), so a restart does not duplicate events. The Kafka key is kept.

## Service

```sh
docker compose up -d --build kafka generator normalizer
docker compose logs -f normalizer     # JSON lines; "progress" has the counters clean and unknown.<reason>
```

| Environment variable | Default | Meaning |
|----------------------|---------|---------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` in Compose) | Kafka address |
| `NORMALIZER_RAW_TOPIC` / `_CLEAN_TOPIC` / `_UNKNOWN_TOPIC` | the three names above | Topics |
| `NORMALIZER_STREAM_THREADS` | 6 | Stream threads; at most one per partition is useful |
| `NORMALIZER_RULES_FILE` | unset: the shipped `quality-rules.json` | A rules file that replaces the shipped rules |
| `NORMALIZER_MAPPINGS_DIR` | unset: the shipped mappings | A directory whose `<name>.csv` files add a mapping or replace the shipped one of the same name |

### Rules and mappings at deploy time

Rules and mappings can be changed without rebuilding the image ([ADR 0026](../docs/adr/0026-rules-and-mappings-mounted-at-deploy-time.md)):

```sh
mkdir -p config/normalizer/mappings
cp normalizer/src/main/resources/quality-rules.json config/normalizer/   # then edit it
cp normalizer/src/main/resources/mappings/countries.csv config/normalizer/mappings/   # optional
docker compose -f docker-compose.yml -f compose.custom-rules.yml up -d --build normalizer
```

The files are read once at startup, so restart the normalizer after a change; the change applies to events processed after the restart. A missing file, an invalid rule or mapping, a mapping no one provides, or rules that break the contract with the Spark jobs (see below) stop the service with a message. The `starting` log line says where the rules and mappings came from (`image` or the path).

Measured in Compose with the generator at 5000 events/s: 347,955 events in, 347,955 on `game-events-clean`, consumer lag 0.

## Rules

Rules live in [`quality-rules.json`](src/main/resources/quality-rules.json) and run in file order:

```json
{ "field": "platform", "events": ["init"], "transformation": "uppercase", "new-field": false },
{ "field": "country", "events": ["init"], "transformation": "map-id", "mapping": "countries",
  "new-field": true, "target": "country_name" }
```

| Key | Meaning |
|-----|---------|
| `input` | Optional. `field` (default): the transformation receives the value of `field`. `event`: it receives a copy of the whole event and the rule must have no `field` and `new-field: true` ([ADR 0027](../docs/adr/0027-event-level-transformations.md)) |
| `field` | Path of the field to read; dots reach nested fields (`user-a-postmatch-info.platform`). Required unless `input` is `event` |
| `transformation` | Name of a registered transformation |
| `new-field` | Required. `false`: the result overwrites `field`. `true`: the result goes to `target` and `field` is kept |
| `target` | Name (path) of the new field; required when `new-field` is true, forbidden when it is false, must differ from `field` |
| `events` | Optional list of `event-type` values the rule applies to (`init`, `match`, `in-app-purchase`); every type when absent |
| `mapping` | Name of the mapping a `map-id` rule uses |

A rule whose field is absent, or whose `events` list does not name the event's type, is skipped (the second player's post-match info is optional). A `new-field` rule never overwrites: if its target already exists the event is `Unknown(target-exists)`. The first rule that cannot be applied stops the event, which is then reported as `Unknown(reason)` with `unmapped-id`, `invalid-value` or `target-exists`; the caller keeps the original event. A clean event is a new object. Invalid rules (missing `new-field`, a `target` that contradicts it, an empty `events` list or an unknown event type) fail when the rules are loaded ([ADR 0025](../docs/adr/0025-rules-declare-new-field-never-overwrite-silently.md)).

| Transformation | Does |
|----------------|------|
| `uppercase` | Upper-cases text (fixed locale, so `i` is never turned into a dotted capital) |
| `map-id` | Replaces an id with its name from a mapping; an id with no entry is `unmapped-id` |
| `to-text` | Turns a string or integer into a string (`42` and `"42"` become the same user) |

## Startup check against the Spark jobs

The Spark jobs read some fields of a clean event by name (`CleanEventContract` in `common`: for example `country_name` and `platform` of an `init`, `user-a` and `user-b` of a `match`). Before it starts, the normalizer cleans one valid sample of each event type ([`contract-samples.json`](src/main/resources/contract-samples.json)) with the loaded rules and checks the result against that contract. A rule that renames or drops one of those fields, leaves one with the wrong type (for example an integer `user-id`), or rejects a valid sample stops the service with a message that names each problem:

```
The rules break the clean-event contract the Spark jobs rely on: init: missing country_name
```

## Extending it

- **A rule for a new field**: add an entry to `quality-rules.json`. No code.
- **A new transformation**: implement `Transformation` and register it by name, in one line:

```java
registry.register("trim", spec -> value -> new TransformationResult.Success(TextNode.valueOf(value.asText().trim())));
```

- **A new field computed from the whole event** (several fields, or fields written by earlier rules): implement `EventTransformation`, register it with `registerEventLevel`, and add a rule with `"input": "event"`. Such a rule must write a new field, and it receives a copy of the event, so it cannot change other fields:

```java
registry.registerEventLevel("big-gold-purchase", spec -> event ->
    new TransformationResult.Success(BooleanNode.valueOf(
        event.path("purchase_value").asDouble() >= 20
            && event.path("product-id").asText().endsWith("-gold"))));
```

```json
{ "input": "event", "events": ["in-app-purchase"], "transformation": "big-gold-purchase",
  "new-field": true, "target": "big_gold_purchase" }
```

- **Rules written in code**: `Normalizer.of(List<RuleSpec>, registry)` runs the same checks as a rules file.

A rule that names an unknown transformation or mapping, or a transformation of the wrong kind for its `input`, fails when the rules are loaded, not at run time. A new transformation of either kind is code, so it is registered in `TransformationRegistry.standard` and ships with the image; rules mounted at deploy time can use it.

## Country mapping

[`mappings/countries.csv`](src/main/resources/mappings/countries.csv) maps the 249 ISO 3166-1 alpha-2 codes to upper-case English names (`BR` -> `BRAZIL`). It was generated once from the JDK's list and is plain data: fix a name by editing the CSV. A test checks that every ISO code is present, with no duplicates.

## Run the tests

```sh
mvn verify -pl common,normalizer
```
