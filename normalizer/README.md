# normalizer

Data-quality component. This part is the rule engine, independent of Kafka; the Kafka Streams topology that routes events to `game-events-clean` or `game-events-unknown` is issue #9.

## Rules

Rules live in [`quality-rules.json`](src/main/resources/quality-rules.json) and run in file order:

```json
{ "field": "country", "transformation": "map-id", "mapping": "countries", "target": "country_name" }
```

| Key | Meaning |
|-----|---------|
| `field` | Path of the field to read; dots reach nested fields (`user-a-postmatch-info.platform`) |
| `transformation` | Name of a registered transformation |
| `target` | Where the result goes; the source field when absent |
| `mapping` | Name of the mapping a `map-id` rule uses |

A rule whose field is absent is skipped (the second player's post-match info is optional). The first rule that cannot be applied stops the event, which is then reported as `Unknown(reason)` with `unmapped-id` or `invalid-value`; the caller keeps the original event. A clean event is a new object, so applying the rules twice gives the same event.

| Transformation | Does |
|----------------|------|
| `uppercase` | Upper-cases text (fixed locale, so `i` is never turned into a dotted capital) |
| `map-id` | Replaces an id with its name from a mapping; an id with no entry is `unmapped-id` |
| `to-text` | Turns a string or integer into a string (`42` and `"42"` become the same user) |

## Extending it

- **A rule for a new field**: add an entry to `quality-rules.json`. No code.
- **A new transformation**: implement `Transformation` and register it by name, in one line:

```java
registry.register("trim", spec -> value -> new TransformationResult.Success(TextNode.valueOf(value.asText().trim())));
```

A rule that names an unknown transformation or mapping fails when the rules are loaded, not at run time.

## Country mapping

[`mappings/countries.csv`](src/main/resources/mappings/countries.csv) maps the 249 ISO 3166-1 alpha-2 codes to upper-case English names (`BR` -> `BRAZIL`). It was generated once from the JDK's list and is plain data: fix a name by editing the CSV. A test checks that every ISO code is present, with no duplicates.

## Run the tests

```sh
mvn verify -pl common,normalizer
```
