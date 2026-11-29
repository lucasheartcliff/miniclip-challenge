# Miniclip Challenge

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** todos, primero · **Responde:** qué es el proyecto, cómo ejecutarlo y correr sus pruebas, y dónde está el resto de la documentación

Pipeline de datos en tiempo real para los eventos del juego 8ballpool (`init`, `match`, `in-app-purchase`), entregado en los tres niveles del desafío de Ingeniería de Datos: un generator, un paso de calidad de datos con Kafka Streams, un job batch diario con Spark y un job por minuto con Spark Streaming. Todo en Java 21, Maven multimódulo, y se ejecuta con Docker Compose.

## Material del desafío

- Enunciado: [`challenge/DE Task.pdf`](challenge/DE%20Task.pdf) (en inglés)
- Schemas de los eventos: [`challenge/schemas/`](challenge/schemas/)

## Alcance

| Nivel | Componente |
|-------|------------|
| Beginner | Servicio generador de eventos (producer de Kafka) + job batch de Spark (usuarios distintos diarios por país/plataforma) |
| Semi-Pro | Transformaciones de calidad de datos con Kafka Streams (mayúsculas, mapeo id -> nombre), genéricas y extensibles |
| Pro | Agregaciones por minuto con Spark Streaming (compras, ingresos, usuarios distintos, ingresos y partidas por país) |

## Arquitectura

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (diario)        --> Parquet
                                                           |                         \--> Spark streaming (por minuto) --> Parquet
                                                           \--> game-events-unknown (inspección / reprocesamiento)
```

Los dos jobs de Spark leen solo `game-events-clean`, así que los números del batch y del streaming son coherentes. Nada aguas abajo lee el tópico en bruto. Un evento va exactamente a uno de `clean` y `unknown`. Los dos jobs escriben archivos Parquet en un volumen de Docker, así que la salida sobrevive al job. Cómo se comporta el pipeline donde el enunciado queda abierto (país de una compra, eventos tardíos, tiempo, salidas) está en [`docs/assumptions.es.md`](docs/assumptions.es.md).

## Videos de demostración

Cinco videos cortos con subtítulos (en inglés) de ejecuciones reales; no hace falta configurar nada para verlos (grabados el 2026-11-29 con el perfil ligero; cómo se hacen está en [`demo/README.es.md`](demo/README.es.md)):

| # | Video | Qué muestra |
|---|-------|-------------|
| 1 | [`01-generator.mp4`](demo/videos/01-generator.mp4) | Eventos publicados en `game-events` |
| 2 | [`02-normalizer.mp4`](demo/videos/02-normalizer.mp4) | Transformaciones de calidad de datos; eventos inválidos enrutados a `game-events-unknown` |
| 3 | [`03-batch.mp4`](demo/videos/03-batch.mp4) | Usuarios distintos diarios por país y plataforma, iguales al cálculo a mano |
| 4 | [`04-streaming.mp4`](demo/videos/04-streaming.mp4) | Agregaciones por minuto sobre una entrada conocida |
| 5 | [`05-system.mp4`](demo/videos/05-system.mp4) | Todo el pipeline, con servicios matados y reiniciados |

## Inicio rápido

**Primer paso: corra `./setup.sh`.** Comprueba las herramientas necesarias (`asdf`, `docker`), instala los runtimes fijados en `.tool-versions`, crea `.env` a partir de `.env.example`, escribe `JAVA_VERSION` en `.env`, resuelve las dependencias y corre el análisis de vulnerabilidades de las dependencias. Fije `NVD_API_KEY` en `.env` (opcional) para que el primer análisis sea mucho más rápido.

```sh
./setup.sh                          # herramientas, runtimes, .env, dependencias, análisis de vulnerabilidades
mvn -B package -DskipTests          # construye los jars de los módulos; las imágenes de Docker se construyen a partir de ellos
docker compose up -d --build        # kafka, generator, normalizer, streaming-aggregator
docker compose logs -f generator normalizer streaming-aggregator   # logs JSON con contadores de progreso
docker compose --profile batch run --rm --build batch-aggregator  # job diario, bajo demanda (BATCH_DAY=yyyy-MM-dd para otro día)
docker compose down                 # conserva los volúmenes de datos; agregue -v para borrarlos
```

Para iniciar un servicio y lo que necesita:

| Servicio | Comando | Necesita |
|----------|---------|----------|
| Solo Kafka | `docker compose up -d kafka` (luego `scripts/smoke-kafka.sh`) | nada |
| Generator | `docker compose up -d --build kafka generator` | Kafka |
| Normalizer | `docker compose up -d --build kafka generator normalizer` | Kafka; el generator (o cualquier producer) lo alimenta |
| Job de streaming | `docker compose up -d --build kafka generator normalizer streaming-aggregator` | el normalizer |
| Job batch | `docker compose --profile batch run --rm --build batch-aggregator` | eventos limpios ya en Kafka |

**Ejecución ligera** (un portátil con poca memoria): menos particiones y una tasa menor (`SPARK_MASTER` y `SPARK_HEAP` también se pueden bajar; no se probaron valores menores).

```sh
KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 \
  docker compose up -d --build kafka generator normalizer streaming-aggregator
```

Los servicios tienen límites de CPU y memoria en `docker-compose.yml` (unos 3,7 GB para los cuatro de larga duración con los valores por defecto). Los valores por defecto apuntan a 5000 eventos/s ([ADR 0007](docs/adr/0007-target-volume-5000-events-per-second.es.md)).

## Salidas y dónde encontrarlas

| Salida | Dónde | Cómo mirarla |
|--------|-------|--------------|
| Eventos en bruto | tópico `game-events` | consumidor de consola de Kafka, abajo |
| Eventos limpios | tópico `game-events-clean` | igual |
| Eventos que no se pudieron limpiar (header `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed`, `processing-error`) | tópico `game-events-unknown` | igual |
| Usuarios distintos diarios por país y plataforma | Parquet `daily/day=YYYY-MM-DD/` en el volumen `parquet-output` | copie el volumen, abajo |
| Compras, ingresos y usuarios distintos por minuto | Parquet `minute_global/` en el mismo volumen | igual |
| Ingresos y partidas por país y minuto | Parquet `minute_by_country/` en el mismo volumen | igual |

```sh
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic game-events-clean --from-beginning --max-messages 5
docker compose cp streaming-aggregator:/data/output ./output   # luego lea ./output con cualquier lector de Parquet
```

Cada columna de cada dataset, y cada campo de los tópicos, está en [`docs/data-contracts.es.md`](docs/data-contracts.es.md); el diseño está en [`docs/architecture.es.md`](docs/architecture.es.md). Los jobs escriben los archivos Parquet como archivos simples; no hay capa de consulta.

## Configuración

Cada módulo lee variables de entorno; la tabla completa de cada módulo está en su README. El archivo de Compose pasa las de abajo, y `.env` (copiado de `.env.example`) guarda las del propio Compose.

| Módulo | Variables principales | Detalles |
|--------|-----------------------|----------|
| Compose / `.env` | `KAFKA_PARTITIONS` (6), `KAFKA_EXTERNAL_PORT` (29092), `JAVA_VERSION` (la fija `setup.sh`), `SPARK_MASTER` (`local[2]`), `SPARK_HEAP` (768m) | `docker-compose.yml`, `.env.example` |
| `generator` | `GENERATOR_EVENTS_PER_SECOND` (5000), `GENERATOR_SEED` (42), `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | [`generator/README.es.md`](generator/README.es.md) |
| `normalizer` | `NORMALIZER_STREAM_THREADS` (= `KAFKA_PARTITIONS`), nombres de los tópicos, `NORMALIZER_RULES_FILE` y `NORMALIZER_MAPPINGS_DIR` (reglas y mapeos montados en el despliegue, `compose.custom-rules.yml`) | [`normalizer/README.es.md`](normalizer/README.es.md) |
| `batch-aggregator` | `BATCH_DAY` (hoy, UTC), `BATCH_TOPIC`, `BATCH_OUTPUT` | [`batch-aggregator/README.es.md`](batch-aggregator/README.es.md) |
| `streaming-aggregator` | `STREAMING_WATERMARK_SECONDS` (120), `STREAMING_STATE_TTL_HOURS` (24), `STREAMING_TRIGGER_SECONDS` (10) | [`streaming-aggregator/README.es.md`](streaming-aggregator/README.es.md) |

Los servicios llegan a Kafka en `kafka:9092`; las herramientas del host usan `localhost:29092` (solo loopback, sin autenticación). Los volúmenes son `kafka-data`, `parquet-output` y `spark-checkpoints`.

## Pruebas

| Capa | Comando | Necesita |
|------|---------|----------|
| Unitarias | `mvn test` | nada |
| Unitarias + integración (Kafka real en un contenedor, Spark en modo local) | `mvn verify` | Docker |
| Un módulo | `mvn verify -pl normalizer -am` (cambie el módulo) | Docker |
| Scripts de shell | `scripts/test-java-version.sh`, `shellcheck -x setup.sh scripts/*.sh demo/*.sh demo/lib/*.sh demo/scenarios/*.sh` | `shellcheck` |
| Informe de pruebas | `java scripts/TestReport.java docs/test-report.html` después de `mvn verify` (ver [`docs/test-plan.es.md`](docs/test-plan.es.md), sección 10) | nada |
| Documentación | `java scripts/CheckDocs.java`: enlaces, ids de requisitos y pruebas, matriz de trazabilidad | nada |
| Formato | `mvn spotless:check` (`mvn spotless:apply` lo corrige) | nada |
| Punta a punta | `mvn -B package -DskipTests && mvn -B -pl e2e -am verify -Pe2e` | Docker con `docker compose` |
| Análisis de dependencias | `mvn -Psecurity verify -DskipTests` | red (NVD) |

El `mvn verify` simple no corre las pruebas E2E (lentas, necesitan Docker y los jars construidos); la CI las corre en un job separado en cada pull request. Los resultados más recientes están en [`docs/STATUS.es.md`](docs/STATUS.es.md) y en el informe de pruebas de arriba; qué cubre cada prueba está en [`e2e/README.es.md`](e2e/README.es.md) y en [`docs/test-plan.es.md`](docs/test-plan.es.md).

## Organización del repositorio

El código está organizado por componente, no por nivel, así que nada se duplica.

| Ruta | Contenido | Nivel |
|------|-----------|-------|
| `common` | Modelo de eventos, validación de schema, utilidades de JSON compartidas por todos los módulos | Beginner |
| `generator` | Servicio generador de eventos | Beginner |
| `normalizer` | Servicio de calidad de datos con Kafka Streams y motor de reglas | Semi-Pro |
| `batch-aggregator` | Job batch diario con Spark | Beginner |
| `streaming-aggregator` | Jobs por minuto con Spark Structured Streaming y estado de país | Pro |
| `e2e` | Pruebas de punta a punta sobre el stack de Compose (`-Pe2e`) | todos |
| `challenge/` | Enunciado y schemas de los eventos (los schemas se empaquetan en `common`) | |
| `docs/` | PRD, supuestos, plan de pruebas, ADR, benchmarks, uso de IA | |
| `scripts/` | `java-version.sh`, `smoke-kafka.sh`, `test-java-version.sh` | |
| `Dockerfile`, `docker-compose.yml`, `setup.sh`, `.tool-versions` | Imagen de ejecución (versión de Java tomada de `.tool-versions`), stack, bootstrap, runtimes fijados | |

El `batch-aggregator` lee `game-events-clean`, que produce el `normalizer`, así que el orden de entrega es `common` -> `generator` -> `normalizer` -> `batch-aggregator` -> `streaming-aggregator`. Una tag de nivel marca el primer commit en el que ese nivel funciona de punta a punta en el stack de Compose. El job batch de Beginner lee el tópico limpio que produce el normalizer (ADR 0013), así que no puede correr con datos reales antes de que exista el normalizer. Por eso las tags siguen el orden de entrega: `level-2-semi-pro` en el merge del normalizer (funcionan generator y normalizer), `level-1-beginner` en el merge del batch (funcionan generator, normalizer y batch) y `level-3-pro` en el merge final (job de streaming y suite E2E). `level-2-semi-pro` es, por lo tanto, ancestro de `level-1-beginner`: los niveles describen alcance, no cronología. Cómo crearlas está en [`docs/test-plan.es.md`](docs/test-plan.es.md#9-cómo-crear-las-tags-de-nivel). La evolución de la solución se ve en el historial de PR (un PR por componente).

## Documentación

Empiece por [`docs/README.es.md`](docs/README.es.md): caminos de lectura para evaluadores, desarrolladores y operadores, qué documento es dueño de qué hecho y las convenciones que sigue todo documento. Los términos y los prefijos de id están en [`docs/glossary.es.md`](docs/glossary.es.md).

## Limitaciones conocidas

- **El análisis de vulnerabilidades de las dependencias no está en la CI.** Corre en `setup.sh` y con `mvn -Psecurity verify`, porque la descarga del NVD hacía fallar los pull requests por motivos ajenos al código ([ADR 0015](docs/adr/0015-owasp-dependency-scanning.es.md)). Una dependencia vulnerable solo se detecta cuando alguien lo corre.
- **La prueba de carga de 5000 eventos/s (NF-5) corre solo 60 s** (en la CI, en un runner alojado por GitHub); no se corrió una carga sostenida de 10 minutos (ver [`docs/STATUS.es.md`](docs/STATUS.es.md)).
- **Hace falta Docker** para las pruebas de integración (Testcontainers) y para las pruebas E2E.
- **Spark corre en modo local** dentro de un contenedor, no en un clúster. Los jars incluyen Spark y son grandes (unos 270 MB para el job batch).
- **Kafka es un nodo único** con factor de replicación 1: sin tolerancia a fallos del broker. Los tópicos se crean automáticamente con `KAFKA_PARTITIONS` particiones.
- **El estado de país usa tiempo de procesamiento** para su expiración (24 h después del último `init`, [ADR 0019](docs/adr/0019-country-state-expiry-processing-time-from-last-init.es.md)): reprocesar eventos antiguos les da un TTL nuevo.
- **Los usuarios distintos son exactos** (`collect_set`), así que la memoria crece con los usuarios de un minuto abierto ([ADR 0017](docs/adr/0017-exact-distinct-users-with-collect-set.es.md)).
- **El watermark por país solo avanza con compras y partidas** de usuarios con país conocido ([ADR 0018](docs/adr/0018-by-country-watermark-advances-with-purchases-and-matches.es.md)); en un stream muy tranquilo sus minutos se cierran más tarde que los globales.
- **El job de streaming ignora los eventos con un `time` fuera de 0 al año 9999.** El schema permite cualquier entero desde 0, y un valor enorme desbordaba la conversión de timestamp de Spark y hacía que el job volviera a fallar en cada reinicio. Se descartan sin contarlos.
- **Un día pasado no se puede recalcular después de la retención de Kafka** (24 h en el broker de Compose): el job batch se niega a reemplazar un resultado existente con una entrada incompleta salvo que `BATCH_ALLOW_PARTIAL_OVERWRITE=true`.
- **Los ingresos son exactos y no se redondean** (`decimal(38,18)`, [ADR 0024](docs/adr/0024-revenue-kept-exactly-presentation-rounds.es.md)): la capa de presentación debe redondearlos y darles formato. Un único valor con más de 10 dígitos enteros se lee como ausente (la compra se cuenta, sus ingresos quedan fuera).
- **Sin deduplicación por id de evento** (los schemas no tienen uno): los duplicados se evitan con el procesamiento exactly-once, no se eliminan después ([ADR 0006](docs/adr/0006-exactly-once-no-dedup.es.md)).
- **El rendimiento medido es limitado**: ver [`docs/benchmarks.es.md`](docs/benchmarks.es.md) para qué se midió, en qué máquina y qué no (carga sostenida, el job de streaming).
