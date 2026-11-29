# common

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** desarrolladores · **Responde:** qué ofrece el módulo compartido a los demás módulos

Modelo de eventos, validación de schema y serialización JSON compartidos por todos los módulos.

## Qué ofrece

| Clase | Propósito |
|-------|-----------|
| `event.GameEvent` (`InitEvent`, `MatchEvent`, `InAppPurchaseEvent`) | Records inmutables para los tres tipos de evento; el campo JSON `event-type` elige el record |
| `event.EventType` | Los tres tipos, con el nombre que se usa en los mensajes y el recurso del schema |
| `event.CleanEventContract` | Los campos de un evento limpio que leen los jobs de Spark, por tipo de evento; el normalizer comprueba sus reglas contra él al arrancar y los schemas de Spark toman de él los nombres de los campos |
| `json.EventJson` | Serializar y deserializar eventos; interpretar bytes en bruto como un árbol |
| `schema.EventSchemaValidator` | Validar un payload JSON contra los schemas del desafío y devolver las violaciones |

## Schemas

El validador lee los schemas de [`challenge/schemas/`](../challenge/schemas/); Maven los empaqueta en `schemas/` en el classpath, así que no hay copia que mantener sincronizada. Los schemas son JSON Schema draft-03, que las bibliotecas actuales no admiten, así que el validador implementa las palabras clave que usan (`type`, `enum`, `required`, `minimum`, `maximum`, `minLength`, `maxLength`, `properties`, `additionalProperties`).

`match.json` declara `minimum` dos veces en `game-tier`. El cargador lee el segundo valor, el mayor, como `maximum`, así que el tier va de 1 a 5 (ver [`docs/assumptions.md`](../docs/assumptions.es.md)).

## Uso

```java
EventSchemaValidator validator = EventSchemaValidator.fromClasspath();
ValidationResult result = validator.validate(EventJson.readTree(bytes));
if (result.isValid()) {
  GameEvent event = EventJson.fromJson(new String(bytes, StandardCharsets.UTF_8));
}
```

`user-id` es un string en el modelo; un entero en el payload se acepta y se lee como string.

## Correr las pruebas

```sh
mvn verify -pl common
```

El informe de cobertura está en `common/target/site/jacoco/`.
