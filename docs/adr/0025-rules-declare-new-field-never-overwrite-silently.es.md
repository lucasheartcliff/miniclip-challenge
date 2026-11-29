# ADR 0025: Toda regla declara si escribe un campo nuevo; un campo nuevo nunca sobrescribe

[English](0025-rules-declare-new-field-never-overwrite-silently.md) · [Português](0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #31
- Modifica: [ADR 0004](0004-declarative-quality-rules.es.md)

## Contexto

El REQ-SP-3 pide una transformación que mapee un id a un nombre (`country` a `country_name`), y el REQ-SP-4 pide que se puedan agregar otros campos y transformaciones. Hasta ahora una regla decidía implícitamente adónde iba su resultado: sin `target` sobrescribía su campo, con `target` escribía uno nuevo. Nada impedía que `target` fuera el propio campo, y una regla no se podía limitar a un tipo de evento, así que "agregar un campo para un evento dado" solo funcionaba porque los tres tipos de evento no comparten nombres de campo. El dueño del proyecto fijó la regla: cada regla debe decir explícitamente si crea un campo adicional; si lo crea, la regla nombra el campo nuevo y se conserva el valor original; si no, sobrescribe.

## Decisión

- Toda regla de `quality-rules.json` tiene un `new-field` obligatorio (true o false).
  - `new-field: false`: el resultado sobrescribe `field`; `target` está prohibido.
  - `new-field: true`: `target` es obligatorio y debe ser distinto de `field`; se conserva el campo original.
- Una regla `new-field` nunca sobrescribe. Cuando su destino ya existe en el evento (enviado por el origen o escrito por una regla anterior), el evento va sin cambios a `game-events-unknown` con `reason: target-exists`.
- Una regla puede enumerar `events` (valores de `event-type`: `init`, `match`, `in-app-purchase`). Sin la lista, se aplica a todos los tipos de evento.
- Todo esto se comprueba al cargar las reglas (`RuleValidator`): un `new-field` ausente, un `target` contradictorio, una lista `events` vacía o un tipo de evento desconocido detienen el normalizer al arrancar.
- Las reglas entregadas mantienen la misma salida que antes: `platform`, el `platform` posterior a la partida y `user-id` sobrescriben; `country` escribe `country_name`. Los jobs de Spark no cambian.

## Consecuencias

- Lo que una regla hace con el evento se puede leer solo con la regla.
- Un evento limpio ya no se puede normalizar una segunda vez con las mismas reglas: su `country_name` ya existe, así que es `target-exists`. El normalizer solo lee el tópico en bruto, así que esto no ocurre en el pipeline; las reglas que solo sobrescriben siguen siendo idempotentes.
- Los schemas oficiales prohíben campos extra en el nivel superior (`additionalProperties: false`), así que un evento en bruto que ya trae un destino en el nivel superior se rechaza antes, como `schema-invalid`. `target-exists` protege los destinos anidados, los destinos escritos por dos reglas y cualquier schema futuro que permita campos extra.
- Hay que migrar todos los archivos de reglas (una clave más por regla).

## Alternativas consideradas

- Mantener `target` opcional con "ausente significa sobrescribir" (implícito; `target == field` sigue siendo posible).
- Prohibir del todo sobrescribir, para que toda transformación escriba un campo nuevo. Rechazado por el dueño del proyecto en favor de una elección explícita por regla; además habría cambiado los campos que leen los dos jobs de Spark.
- Con un destino ya existente, conservar el valor recibido y saltar la regla. Rechazado: un valor erróneo del origen pasaría en silencio.
