# Operación

[English](operations.md) · [Português](operations.pt-BR.md) · **Español**

> **Para:** quien ejecuta el pipeline · **Responde:** cómo iniciarlo, detenerlo y reiniciarlo desde cero, cada configuración y dónde se explica, cómo mirar por dentro y qué hacer cuando algo sale mal

Los comandos se ejecutan desde la raíz del repositorio, después de `./setup.sh` (escribe `JAVA_VERSION` en `.env`, que necesita `docker-compose.yml`) y de `mvn -B package -DskipTests` (las imágenes se construyen a partir de los jars de los módulos). Las partes y los datos se describen en [`architecture.es.md`](architecture.es.md) y [`data-contracts.es.md`](data-contracts.es.md).

## Ciclo de vida

| Tarea | Comando |
|-------|---------|
| Iniciar todo lo que corre de forma continua | `docker compose up -d --build` (kafka, generator, normalizer, streaming-aggregator) |
| Iniciar en una máquina pequeña | `KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 docker compose up -d --build kafka generator normalizer streaming-aggregator` |
| Seguir los logs | `docker compose logs -f generator normalizer streaming-aggregator` |
| Correr el batch diario de hoy (UTC) | `docker compose --profile batch run --rm --build batch-aggregator` |
| Correrlo para otro día | `BATCH_DAY=2026-11-26 docker compose --profile batch run --rm batch-aggregator` |
| Reiniciar un servicio | `docker compose restart normalizer` |
| Detener, conservando tópicos, salidas y checkpoints | `docker compose down` |
| Detener y borrar todo (tópicos, Parquet, checkpoints) | `docker compose down -v` |
| Usar reglas y mapeos de `./config/normalizer` | `docker compose -f docker-compose.yml -f compose.custom-rules.yml up -d --build` ([`../normalizer/README.es.md`](../normalizer/README.es.md)) |

El job de streaming continúa desde su checkpoint después de un reinicio; el normalizer continúa desde sus offsets confirmados; los dos mantienen resultados exactly-once ([ADR 0006](adr/0006-exactly-once-no-dedup.es.md)). Kafka guarda los eventos 24 horas.

## Configuración

### Recursos y topología (Compose)

`docker-compose.yml` las lee del shell o de `.env`.

| Variable | Por defecto | Significado |
|----------|-------------|-------------|
| `JAVA_VERSION` | la fija `setup.sh` a partir de `.tool-versions` | Imagen base de los contenedores de los servicios; obligatoria |
| `KAFKA_PARTITIONS` | 6 | Particiones de todos los tópicos; también los stream threads del normalizer |
| `KAFKA_EXTERNAL_PORT` | 29092 | Puerto de Kafka en el host, enlazado a `127.0.0.1` |
| `KAFKA_CPUS`, `KAFKA_MEMORY`, `KAFKA_HEAP` | 1.5, `1g`, `512m` | Límites del contenedor de Kafka y heap de la JVM |
| `GENERATOR_CPUS`, `GENERATOR_MEMORY`, `GENERATOR_HEAP` | 0.5, `384m`, `256m` | Límites y heap del generator |
| `NORMALIZER_CPUS`, `NORMALIZER_MEMORY`, `NORMALIZER_HEAP` | 1, `768m`, `512m` | Límites y heap del normalizer |
| `STREAMING_CPUS`, `STREAMING_MEMORY` | 2, `1536m` | Límites del job de streaming |
| `BATCH_CPUS`, `BATCH_MEMORY` | 2, `1536m` | Límites del job batch |
| `SPARK_HEAP` | `768m` | Heap de la JVM de los dos jobs de Spark |

Con los valores por defecto, los cuatro servicios de larga duración ocupan unos 3,7 GB. Los valores por defecto apuntan a 5000 eventos/s ([ADR 0007](adr/0007-target-volume-5000-events-per-second.es.md)).

### Configuración de los servicios

Cada servicio lee sus propias variables al arrancar y se detiene con un mensaje que nombra la variable incorrecta. Cada variable se explica, con su valor por defecto, en el README de su servicio:

| Servicio | Variables | Se explican en |
|----------|-----------|----------------|
| todos | `KAFKA_BOOTSTRAP_SERVERS` | todos los README de módulo |
| generator | `GENERATOR_TOPIC`, `GENERATOR_EVENTS_PER_SECOND`, `GENERATOR_SEED`, `GENERATOR_MAX_USERS`, `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | [`../generator/README.es.md`](../generator/README.es.md) |
| normalizer | `NORMALIZER_RAW_TOPIC`, `NORMALIZER_CLEAN_TOPIC`, `NORMALIZER_UNKNOWN_TOPIC`, `NORMALIZER_STREAM_THREADS`, `NORMALIZER_RULES_FILE`, `NORMALIZER_MAPPINGS_DIR` | [`../normalizer/README.es.md`](../normalizer/README.es.md) |
| streaming-aggregator | `STREAMING_TOPIC`, `STREAMING_WATERMARK_SECONDS`, `STREAMING_STATE_TTL_HOURS`, `STREAMING_OUTPUT`, `STREAMING_CHECKPOINTS`, `STREAMING_TRIGGER_SECONDS`, `STREAMING_SHUFFLE_PARTITIONS`, `SPARK_MASTER` | [`../streaming-aggregator/README.es.md`](../streaming-aggregator/README.es.md) |
| batch-aggregator | `BATCH_TOPIC`, `BATCH_DAY`, `BATCH_OUTPUT`, `BATCH_ALLOW_PARTIAL_OVERWRITE`, `SPARK_MASTER` | [`../batch-aggregator/README.es.md`](../batch-aggregator/README.es.md) |

## Mirar por dentro

### Tópicos

```sh
# algunos eventos limpios
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic game-events-clean --from-beginning --max-messages 5

# eventos unknown con su header de motivo
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic game-events-unknown --from-beginning --max-messages 5 --property print.headers=true

# lag de consumidor del normalizer (el job de streaming no confirma offsets, así que no tiene lag que mostrar)
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
  --describe --group normalizer
```

Los offsets finales de `game-events-clean` y `game-events-unknown` cuentan de más sus registros: el normalizer escribe en transacciones, y cada marcador de commit ocupa un offset. Cuente los registros leyéndolos, no restando offsets.

### Logs de progreso

Cada servicio escribe líneas JSON con un mensaje `progress`:
- el generator, cada 10 s: eventos `sent` y `failed`;
- el normalizer, cada 10 s: los contadores `clean` y `unknown.<reason>`;
- el job de streaming, una vez por micro-batch y por consulta (`minute_global`, `minute_by_country`): `inputRows`, `inputRowsPerSecond` y `droppedAsLate`.

### Salidas en Parquet

Las salidas están en el volumen `<project>_parquet-output`, donde el nombre del proyecto es, por defecto, el nombre del directorio (`miniclip-challenge`). Para las columnas, ver [`data-contracts.es.md`](data-contracts.es.md#salidas-parquet).

```sh
# cópielas fuera y use cualquier lector de Parquet
docker compose cp streaming-aggregator:/data/output ./output

# o consúltelas en el sitio con DuckDB
docker run --rm -v miniclip-challenge_parquet-output:/data:ro duckdb/duckdb:latest duckdb -c \
  "SELECT * FROM read_parquet('/data/minute_global/*.parquet') ORDER BY minute DESC LIMIT 5"
```

## Resolución de problemas

| Síntoma | Causa | Qué hacer |
|---------|-------|-----------|
| `docker compose` dice `run ./setup.sh first` | `JAVA_VERSION` no está en `.env` | Corra `./setup.sh` |
| El normalizer sale al arrancar: `The rules break the clean-event contract the Spark jobs rely on: …` | Las reglas renombran, eliminan o cambian el tipo de un campo que leen los jobs de Spark | Corrija el archivo de reglas; el mensaje nombra cada campo ([`../normalizer/README.es.md`](../normalizer/README.es.md)) |
| El normalizer sale al arrancar: `Rule for '…' …` o `NORMALIZER_RULES_FILE is not a readable file` | Una regla inválida, o un archivo montado que falta | Corrija la regla o el montaje; no se procesó nada |
| El normalizer registra `source topic not found, retrying` | Arrancó antes de que el generator creara `game-events` | Nada: espera hasta unos 20 minutos y luego sale |
| Muchos `target-exists` en los contadores de unknown | Una regla `new-field` escribe un campo que los eventos ya tienen | Cambie el `target` de la regla ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.es.md)) |
| Todavía no hay filas en `minute_global/` | Un minuto solo se escribe después de que el watermark pasa su final, por defecto 2 minutos después del evento más reciente | Espere unos 2 a 3 minutos, o baje `STREAMING_WATERMARK_SECONDS` para una demo |
| El job de streaming falla después de cambiar `STREAMING_SHUFFLE_PARTITIONS` | El checkpoint guarda el valor anterior | `docker compose down`, `docker volume rm miniclip-challenge_spark-checkpoints`, vuelva a iniciar; el job reconstruye desde el offset más antiguo que Kafka todavía guarda |
| El batch se niega a sobrescribir un día pasado | Kafka ya no guarda el comienzo de ese día (retención de 24 h), así que el resultado quedaría incompleto | Conserve el resultado existente, o fije `BATCH_ALLOW_PARTIAL_OVERWRITE=true` a sabiendas |
| La máquina se vuelve lenta | Los valores por defecto apuntan a 5000 eventos/s | Use el comando para máquinas pequeñas de arriba, o baje los límites de la tabla |
| El puerto 29092 ya está en uso | Otro Kafka en el host | Fije `KAFKA_EXTERNAL_PORT` |

## Recalcular resultados

- **Un día del dataset diario**: corra el batch con `BATCH_DAY`. Solo se reemplaza la partición de ese día ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.es.md)). Funciona mientras Kafka todavía guarde el día entero, que es como máximo 24 horas.
- **Los datasets por minuto**: son definitivos una vez escritos y no se recalculan. Para reconstruirlos a partir de lo que Kafka todavía guarda:
  1. detenga el stack;
  2. borre el volumen `spark-checkpoints` y las carpetas `minute_global/` y `minute_by_country/`;
  3. vuelva a iniciar el stack.
  Los minutos más antiguos que la retención de Kafka se pierden.
