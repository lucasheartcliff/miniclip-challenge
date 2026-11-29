# common

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** developers · **Answers:** what the shared module provides to the other modules

Event model, schema validation and JSON serialization shared by every module.

## What it provides

| Class | Purpose |
|-------|---------|
| `event.GameEvent` (`InitEvent`, `MatchEvent`, `InAppPurchaseEvent`) | Immutable records for the three event types; the JSON field `event-type` picks the record |
| `event.EventType` | The three types with their wire name and schema resource |
| `event.CleanEventContract` | The fields of a clean event the Spark jobs read, by event type; the normalizer checks its rules against it at startup and the Spark schemas take their field names from it |
| `json.EventJson` | Serialize and deserialize events; parse raw bytes to a tree |
| `schema.EventSchemaValidator` | Validate a JSON payload against the challenge schemas and return the violations |

## Schemas

The validator reads the schemas from [`challenge/schemas/`](../challenge/schemas/); Maven packages them under `schemas/` on the classpath, so there is no copy to keep in sync. The schemas are JSON Schema draft-03, which current libraries do not support, so the validator implements the keywords they use (`type`, `enum`, `required`, `minimum`, `maximum`, `minLength`, `maxLength`, `properties`, `additionalProperties`).

`match.json` declares `minimum` twice on `game-tier`. The loader reads the second, larger value as `maximum`, so the tier is 1 to 5 (see [`docs/assumptions.md`](../docs/assumptions.md)).

## Use

```java
EventSchemaValidator validator = EventSchemaValidator.fromClasspath();
ValidationResult result = validator.validate(EventJson.readTree(bytes));
if (result.isValid()) {
  GameEvent event = EventJson.fromJson(new String(bytes, StandardCharsets.UTF_8));
}
```

`user-id` is a string in the model; an integer in the payload is accepted and read as a string.

## Run the tests

```sh
mvn verify -pl common
```

The coverage report is in `common/target/site/jacoco/`.
