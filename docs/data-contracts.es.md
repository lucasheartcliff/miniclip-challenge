# Contratos de datos

[English](data-contracts.md) · [Português](data-contracts.pt-BR.md) · **Español**

> **Para:** desarrolladores, quien consume las salidas · **Responde:** cada campo de cada evento y cada columna de cada salida, con su tipo y su significado, en cada paso del pipeline

El comportamiento en los puntos abiertos, como qué usuarios cuentan como distintos o de dónde sale el país de una compra, le corresponde a [`assumptions.es.md`](assumptions.es.md). Este documento es dueño de los formatos.

## Eventos en bruto (`game-events`)

JSON, un evento por mensaje de Kafka, clave = el id del usuario (`user-a` en una partida). Los schemas son los del desafío, en [`../challenge/schemas/`](../challenge/schemas/), y nunca se editan. `time` es epoch en milisegundos, UTC.

### `init`

| Campo | Tipo | Restricciones |
|-------|------|---------------|
| `event-type` | string | `"init"` |
| `time` | integer | ≥ 0 |
| `user-id` | string o integer | 1–50 caracteres, o un entero ≥ 0 |
| `country` | string | 1–100 caracteres; se espera un código ISO 3166-1 alpha-2 en mayúsculas ([ADR 0009](adr/0009-iso-alpha2-country-codes.es.md)) |
| `platform` | string | 1–100 caracteres |

### `match`

| Campo | Tipo | Restricciones |
|-------|------|---------------|
| `event-type` | string | `"match"` |
| `time` | integer | ≥ 0 |
| `user-a`, `user-b` | string | 1–50 caracteres |
| `user-a-postmatch-info` | object | obligatorio; ver abajo |
| `user-b-postmatch-info` | object | opcional; mismos campos |
| `winner` | string | 1–50 caracteres |
| `game-tier` | integer | 1 a 5 (el schema declara `minimum` dos veces, leído como `minimum: 1`, `maximum: 5`) |
| `duration` | integer | ≥ 0 |

Información posterior a la partida: `coin-balance-after-match` (entero ≥ 0), `level-after-match` (entero ≥ 0), `device` (string, 1–200), `platform` (string, 1–10).

### `in-app-purchase`

| Campo | Tipo | Restricciones |
|-------|------|---------------|
| `event-type` | string | `"in-app-purchase"` |
| `time` | integer | ≥ 0 |
| `purchase_value` | number | ≥ 0; una moneda |
| `user-id` | string o integer | como en `init` |
| `product-id` | string | 1–100 caracteres |

No se permiten campos extra (`additionalProperties: false`): un evento con un campo desconocido es `schema-invalid`.

## Eventos limpios (`game-events-clean`)

El evento en bruto después de las reglas de calidad de [`../normalizer/src/main/resources/quality-rules.json`](../normalizer/src/main/resources/quality-rules.json). Misma clave. Todos los demás campos se copian sin cambios.

| Cambio | Tipos de evento | Regla | Ejemplo |
|--------|-----------------|-------|---------|
| `platform` en mayúsculas (sobrescrito) | `init` | `uppercase`, `new-field: false` | `"android"` → `"ANDROID"` |
| `user-a-postmatch-info.platform`, `user-b-postmatch-info.platform` en mayúsculas | `match` | `uppercase`, `new-field: false` | `"ios"` → `"IOS"` |
| `country_name` **agregado**, `country` conservado | `init` | `map-id` con `countries.csv`, `new-field: true` | `"BR"` → `country_name: "BRAZIL"` |
| `user-id` convertido en texto (sobrescrito) | `init`, `in-app-purchase` | `to-text`, `new-field: false` | `42` → `"42"` |

### Campos que leen los jobs de Spark

`CleanEventContract` en `common` los enumera. El normalizer se niega a arrancar cuando sus reglas eliminarían uno, le cambiarían el nombre o lo dejarían con el tipo equivocado ([`../normalizer/README.es.md`](../normalizer/README.es.md)).

| Tipo de evento | Campo | Tipo JSON | Lo lee |
|----------------|-------|-----------|--------|
| todos | `event-type` | texto | los dos jobs |
| todos | `time` | número | los dos jobs |
| `init` | `user-id` | texto | los dos jobs |
| `init` | `country_name` | texto | los dos jobs (estado de país, filas diarias) |
| `init` | `platform` | texto | job batch |
| `match` | `user-a`, `user-b` | texto | job de streaming |
| `in-app-purchase` | `user-id` | texto | job de streaming |
| `in-app-purchase` | `purchase_value` | número | job de streaming, leído como `DECIMAL(28,18)` por valor |

## Eventos unknown (`game-events-unknown`)

Los **bytes originales** del mensaje en bruto, sin cambios, con la misma clave y un header de Kafka `reason`:

| `reason` | Significado |
|----------|-------------|
| `malformed` | Los bytes no son JSON |
| `schema-invalid` | JSON válido que no coincide con el schema de su `event-type` (o tiene un `event-type` desconocido) |
| `unmapped-id` | Una regla `map-id` no encontró entrada, por ejemplo un código de país desconocido |
| `invalid-value` | Una regla encontró un valor que no puede transformar, por ejemplo un número donde se exige texto |
| `target-exists` | El destino de una regla `new-field` ya existe en el evento; no se sobrescribe nada |
| `processing-error` | Una excepción inesperada al enrutar el evento; se captura para que un registro no detenga el servicio |

Nada de este tópico forma parte de ningún informe ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.es.md)).

## Salidas (Parquet)

Todas en el volumen de Docker `parquet-output`, montado en `/data/output` en los contenedores de los jobs. Archivos Parquet simples, sin capa de consulta. Quién cuenta en cada métrica está definido en [`assumptions.es.md`](assumptions.es.md#usuarios-distintos-q7-q8).

### `daily/` (job batch)

Particionado por `day` (`daily/day=YYYY-MM-DD/`). Una fila por día, país y plataforma que tuvieron eventos `init`. Una ejecución reemplaza solo la partición de su día.

| Columna | Tipo | Significado |
|---------|------|-------------|
| `day` | date (columna de partición) | El día UTC |
| `country_name` | string | Nombre del país tomado del `init` limpio (`BRAZIL`) |
| `platform` | string | Plataforma en mayúsculas tomada del `init` limpio (`ANDROID`) |
| `distinct_users` | long | `user-id` distintos con un `init` en ese día, país y plataforma |

### `minute_global/` (job de streaming)

Una fila por minuto que tuvo eventos. Una fila se escribe una vez, después de que el watermark pasa el final de su minuto, y es definitiva.

| Columna | Tipo | Significado |
|---------|------|-------------|
| `minute` | timestamp | Inicio del minuto (tiempo del evento, UTC) |
| `purchases` | long | Número de eventos `in-app-purchase` |
| `revenue` | decimal(38,18) | Suma exacta de `purchase_value`; nunca se redondea ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.es.md)) |
| `distinct_users` | long | Usuarios distintos en `init`, `in-app-purchase` y los dos jugadores de `match` |

### `minute_by_country/` (job de streaming)

Una fila por minuto y país con actividad de usuarios cuyo país se conoce. El país de un usuario sale de su último `init`.

| Columna | Tipo | Significado |
|---------|------|-------------|
| `minute` | timestamp | Inicio del minuto (tiempo del evento, UTC) |
| `country_name` | string | País del usuario que compró o jugó |
| `revenue` | decimal(38,18) | Suma exacta de las compras de los usuarios de ese país |
| `matches` | long | Partidas con al menos un jugador de ese país; una partida entre dos países cuenta una vez para cada uno |

Los eventos más tardíos que el watermark quedan fuera de los dos datasets por minuto y se cuentan en los logs del job (`droppedAsLate`).
