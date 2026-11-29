# streaming-aggregator

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** desarrolladores, operadores · **Responde:** qué calcula el job por minuto y cómo ejecutarlo y configurarlo

Job de Spark Structured Streaming sobre `game-events-clean`. Escribe dos datasets Parquet de solo anexado con las agregaciones por minuto y usa el estado de usuario a país descrito abajo.

## Datasets por minuto

Un minuto es un minuto UTC del **tiempo del evento**. Dos consultas leen el tópico y cada una escribe en su propia carpeta dentro de `STREAMING_OUTPUT`, con su propio checkpoint dentro de `STREAMING_CHECKPOINTS`.

| Dataset | Columnas | Significado |
|---------|----------|-------------|
| `minute_global` | `minute` (timestamp), `purchases` (long), `revenue` (decimal 38,18, exacto), `distinct_users` (long) | Todos los países. Los usuarios distintos son los usuarios de `init` y de compras, y los dos jugadores de cada partida (ADR 0011) |
| `minute_by_country` | `minute`, `country_name`, `revenue` (decimal 38,18, exacto), `matches` (long) | Una partida cuenta una vez para el país de cada jugador, y una vez cuando los dos comparten país. Los usuarios sin país conocido quedan fuera; no aparece ningún país sustituto |

Los eventos cuyo `time` está fuera de 0 a 9999-12-31 se ignoran: el schema permite cualquier entero, y un valor enorme desbordaba la conversión de timestamp y tumbaba el job en cada reinicio. **Los ingresos nunca se redondean** (ADR 0024): `purchase_value` se guarda exactamente como se envió, con hasta 10 dígitos enteros y 18 decimales por compra (la suma tiene 20 dígitos enteros), así que la columna es `decimal(38,18)` y quien lee ve una escala fija de 18 (`7.000000000000000000`). Redondear y dar formato corresponden a la capa de presentación, que está fuera de este sistema. Un minuto sin eventos no tiene fila. Las filas se escriben una vez, cuando el watermark pasa el final del minuto, así que una fila es definitiva. Los eventos más tardíos que el watermark se descartan y se cuentan: el campo `droppedAsLate` de la línea de log `progress`.

Los usuarios distintos exactos no pueden usar `count(distinct)` sobre un stream, así que cada minuto abierto guarda el conjunto de usuarios vistos (`collect_set`); a 5000 eventos/s eso está acotado por el grupo de usuarios y cabe en memoria.

El watermark de la consulta por país solo avanza con compras y partidas de usuarios con país conocido (un `init` no produce fila ahí, y las filas sin país se filtran antes del watermark; ADR 0018). Esto solo importa en streams muy tranquilos.

## Ejecutar

```sh
docker compose up -d --build kafka generator normalizer streaming-aggregator
docker compose logs -f streaming-aggregator
```

| Variable de entorno | Por defecto | Significado |
|---------------------|-------------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` en Compose) | Dirección de Kafka |
| `STREAMING_TOPIC` | `game-events-clean` | Tópico de origen |
| `STREAMING_WATERMARK_SECONDS` | 120 | Cuánto puede tardar un evento y aun así contarse (configurable, ADR 0010) |
| `STREAMING_STATE_TTL_HOURS` | 24 | Expiración del estado de país |
| `STREAMING_OUTPUT` / `STREAMING_CHECKPOINTS` | `/data/output` / `/data/checkpoints` | Carpetas de Parquet y de checkpoints (volúmenes de Docker) |
| `STREAMING_TRIGGER_SECONDS` | 10 | Intervalo del micro-batch |
| `STREAMING_SHUFFLE_PARTITIONS` | 8 | Particiones de cada shuffle y state store. El valor por defecto de Spark, 200, mantenía ocupadas dos CPU con el stream inactivo y escribía muchos archivos diminutos. No puede cambiar una vez que existe un checkpoint: borre antes el volumen `spark-checkpoints` |
| `SPARK_MASTER` | `local[*]` (`local[2]` en Compose) | Master de Spark |

Los servicios de Compose tienen límites de CPU y memoria (ver `docker-compose.yml`) para que el stack quepa en un portátil. Para una ejecución local ligera: `KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 docker compose up -d --build kafka generator normalizer streaming-aggregator`.

## Estado de usuario a país (ADR 0008)

Solo `init` trae el país, pero las compras y las partidas deben contarse por país. `CountryEnricher` mantiene un estado `user-id -> country` en Spark (`flatMapGroupsWithState`, con checkpoint) y da a cada compra y a cada jugador de partida el país de su usuario.

| Regla | Comportamiento |
|-------|----------------|
| `init` repetido | Gana el `init` más reciente (los eventos se tratan en orden de tiempo de evento dentro de un batch) |
| Expiración | El estado expira 24 h (configurable) después del **último `init`**; las compras y las partidas no lo extienden |
| Usuario sin estado | La compra o la partida se sigue emitiendo, sin país; cuenta en las métricas globales y en ninguna métrica por país. No se inventa ningún país sustituto |
| Primer arranque | El job lee Kafka desde el offset más antiguo, así que el estado se reconstruye a partir de los eventos `init` que todavía se retienen |
| Reinicio | El estado sale del checkpoint; los eventos ya procesados no se procesan de nuevo |

Una partida produce una fila por jugador, todas con la misma clave de partida, para que la agregación pueda contarla una vez para el país de cada jugador y una vez cuando los dos son del mismo país.

## Notas de diseño

- Las reglas viven en `CountryTracker`, que no usa Spark, así que tienen pruebas unitarias directas. `CountryEnricher` es la capa fina de Spark.
- La expiración es un timeout en tiempo de procesamiento, fijado a partir de la expiración guardada con `setTimeoutDuration` (una prueba unitaria detectó que `setTimeoutTimestamp` solo vale para timeouts en tiempo de evento).
- Con un timeout en tiempo de procesamiento Spark siempre programa un micro-batch más, así que `Trigger.AvailableNow` nunca termina; las pruebas corren la consulta con un trigger periódico y la detienen.
- Los eventos de un usuario en el mismo milisegundo se tratan con el `init` primero, así que una compra o una partida nunca recibe un país que dependa del orden de llegada.
- Una agregación por ventana puede ir después de esta función de estado en modo append; se comprobó con un prototipo desechable antes de fijar el diseño.

## Pruebas

```sh
mvn verify -pl streaming-aggregator -am    # pruebas unitarias, luego pruebas de integración contra un Kafka real
```
