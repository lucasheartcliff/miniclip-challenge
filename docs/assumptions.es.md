# Supuestos y comportamiento

[English](assumptions.md) · [Português](assumptions.pt-BR.md) · **Español**

> **Para:** evaluadores, desarrolladores · **Responde:** cómo se comporta el pipeline donde el enunciado del desafío queda abierto (`Q*`)

El enunciado del desafío deja varios puntos abiertos. Este documento registra cómo se comporta el pipeline en cada uno. Cada decisión de abajo es un supuesto de trabajo que también se envió al reclutador como pregunta (`Q1`–`Q15`); si una respuesta cambia alguno, actualice aquí la entrada en el mismo commit que el código.

## El pipeline de un vistazo

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (diario)        --> Parquet
                                                           |                         \--> Spark streaming (por minuto) --> Parquet
                                                           \--> game-events-unknown (inspección / reprocesamiento)
```

Los dos jobs de Spark leen solo `game-events-clean`. Nada aguas abajo lee el tópico en bruto.

## País de una compra o de una partida (Q1, Q2, Q3)

| Tema | Comportamiento |
|------|----------------|
| Origen del país | Solo `init` trae `country`. El job de streaming mantiene un estado `user-id -> country` construido a partir de los eventos `init` y lo usa para las compras y las partidas. |
| Vida del estado | El estado tiene checkpoint en disco y expira después de un TTL (24 h por defecto, configurable), contado en tiempo de procesamiento desde el último `init` del usuario; las compras y las partidas no lo extienden (ADR 0019). Un usuario cuyo estado expiró no tiene país hasta el siguiente `init`. |
| `init` repetido | En el estado gana el `init` más reciente de un usuario. |
| Partida entre dos países | La partida cuenta una vez para el país de cada jugador. Una partida entre dos jugadores del mismo país cuenta una vez para ese país. Por lo tanto, la suma entre países puede superar el número de partidas. |
| Usuario sin país conocido | Las compras y las partidas siguen contando en las métricas globales y quedan fuera de las métricas por país. Ningún país sustituto (como `UNKNOWN`) aparece en un informe. |
| Ids de país | El generator emite códigos ISO 3166-1 alpha-2 como strings de 2 letras mayúsculas (por ejemplo `"BR"`). El normalizer los mapea a nombres en inglés en mayúsculas (`BRAZIL`) con un archivo de mapeo incluido en el repositorio. |

## Schema del evento limpio (calidad de datos)

El normalizer convierte un evento en bruto en un evento limpio y lo escribe en `game-events-clean`:

| Campo en bruto | Resultado limpio |
|----------------|------------------|
| `platform: "android"` | `platform: "ANDROID"` (en mayúsculas) |
| `country: "BR"` | `country` conservado, `country_name: "BRAZIL"` agregado |
| `user-id: 42` (entero) | `user-id: "42"` (siempre un string, así que `42` y `"42"` son el mismo usuario) |

Las reglas son declarativas: una regla nombra un campo, una transformación, si escribe un campo nuevo (`new-field`, obligatorio) y, en ese caso, el nombre de ese campo (`target`); se puede limitar a algunos tipos de evento (`events`). Una regla que escribe un campo nuevo conserva el original y nunca sobrescribe un campo existente ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.es.md)). Una transformación nueva es una clase más una entrada en el registro, y una regla para un campo nuevo es solo configuración.

## Eventos que no se pueden limpiar (Q14)

| Caso | Comportamiento |
|------|----------------|
| Evento que no valida contra el schema | Se envía sin cambios a `game-events-unknown` con el header de Kafka `reason: schema-invalid`. |
| Id sin mapeo (por ejemplo, un id de país desconocido) | Se envía sin cambios a `game-events-unknown` con `reason: unmapped-id`. Los códigos de país se comparan exactamente, así que un `br` en minúsculas también queda sin mapeo; una regla `uppercase` antes de `map-id`, en un archivo de reglas montado en el despliegue (ADR 0026), los acepta sin código. |
| Una regla encuentra un valor que no puede tratar (por ejemplo, un campo que debe ser texto pero es un número) | Se envía sin cambios a `game-events-unknown` con `reason: invalid-value`. |
| Una regla que escribe un campo nuevo encuentra ese campo ya presente en el evento | Se envía sin cambios a `game-events-unknown` con `reason: target-exists`; no se sobrescribe nada. |
| Bytes que no son JSON válido | El valor se lee como bytes en bruto, así que no detiene la aplicación de Kafka Streams. Los bytes originales van a `game-events-unknown` con `reason: malformed`. |
| Excepción inesperada al enrutar un evento | Se captura para que un registro malo no detenga la aplicación; el evento va sin cambios a `game-events-unknown` con `reason: processing-error`. |

Un evento va a `game-events-clean` o a `game-events-unknown`, nunca a los dos. Los eventos de `game-events-unknown` nunca forman parte de ningún informe.

## Tiempo (Q6)

- `time` es epoch en milisegundos.
- Un "día" es un día UTC.
- Las ventanas usan el tiempo del evento, nunca el reloj de procesamiento.

## Usuarios distintos (Q7, Q8)

| Métrica | Quién cuenta |
|---------|--------------|
| Por minuto | Conteo exacto (`collect_set`, ADR 0017) de cualquier `user-id` visto en `init` o `in-app-purchase`, más `user-a` y `user-b` de toda `match`. `user-b` cuenta incluso cuando falta `user-b-postmatch-info`. |
| Batch diario | Usuarios solo de los eventos `init`, porque solo `init` tiene país y plataforma. La plataforma es `init.platform`, nunca la de la información posterior a la partida. |
| Varios `init` en un día | Un usuario se cuenta una vez por cada combinación `(day, country_name, platform)` en la que aparece, así que las filas pueden solaparse y su suma puede superar el número de usuarios distintos del día. |

## Eventos tardíos y duplicados (Q5)

| Tema | Comportamiento |
|------|----------------|
| Watermark | Retraso configurable para el job por minuto (2 minutos por defecto). Una ventana se cierra cuando el watermark la pasa, así que una fila es definitiva una vez emitida. Un valor mayor acepta eventos más tardíos, pero retrasa en la misma medida la salida de cada minuto. |
| Watermark por país | La consulta por país descarta los eventos de usuarios sin país conocido antes del watermark, así que su watermark solo avanza con compras y partidas de usuarios con país conocido (ADR 0018). |
| Eventos más allá del watermark | Quedan fuera de la agregación y se cuentan en una métrica que el job registra en el log. |
| Duplicados | Se evitan con el procesamiento exactly-once: producer idempotente, `exactly_once_v2` en Kafka Streams y un sink de archivos con checkpoint en Spark. No hay id de evento en los schemas, así que no hay deduplicación en Spark. |
| Clave del mensaje | La clave de Kafka es el `user-id` (`user-a` en una partida), así que los eventos de un usuario quedan en una partición y en orden. |
| Generator | Retrasa alrededor del 3 % de los eventos de 5 a 90 segundos (dentro del watermark por defecto) y alrededor del 0,5 % más de 2 minutos (más allá), para que la corrección y el descarte sean visibles. Las tasas y los rangos de retraso son configurables; si se cambia el watermark, ajuste los rangos de retraso en consecuencia. |

## Notas sobre los schemas (Q4, Q9, Q10)

- `match.json` declara `minimum` dos veces en `game-tier`. Se lee como `minimum: 1` y `maximum: 5`.
- `purchase_value` está en una sola moneda. Los ingresos se suman como un decimal exacto, `DECIMAL(38,18)`, nunca como número de coma flotante y nunca redondeados: los valores se guardan tal como se enviaron y la capa de presentación los redondea y les da formato ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.es.md)).
- Se acepta un usuario que nunca envió `init`. Sus eventos cuentan en las métricas globales y no en las métricas por país.

## Salidas (Q4, Q11)

Los dos jobs escriben archivos Parquet en un volumen de Docker.

| Dataset | Granularidad | Columnas |
|---------|--------------|----------|
| Batch diario | día, país, plataforma | `day`, `country_name`, `platform`, `distinct_users` |
| Por minuto, global | minuto | `minute`, `purchases`, `revenue`, `distinct_users` |
| Por minuto, por país | minuto, país | `minute`, `country_name`, `revenue`, `matches` |

| Tema | Comportamiento |
|------|----------------|
| Volver a correr el batch | Sobrescribe la partición del día que calcula (sobrescritura dinámica de partición, ADR 0021), así que una nueva ejecución nunca duplica filas. |
| Minuto sin eventos | No se escribe ninguna fila. Un minuto que falta significa que no hubo actividad. |
| Primer arranque del job de streaming | Lee desde el offset más antiguo, lo que reconstruye el estado de país a partir de los eventos `init` que Kafka todavía retiene. Los arranques siguientes continúan desde el checkpoint. |

## Alcance y volumen de la demo (Q12)

Los tres niveles se entregan en Java 21 y arrancan con un único `docker compose up`. El reclutador confirmó un volumen objetivo de 5000+ eventos por segundo, así que el generator usa por defecto 5000 eventos por segundo (configurable) y todos los componentes están dimensionados para ello (ver el [ADR 0007](adr/0007-target-volume-5000-events-per-second.es.md)).
