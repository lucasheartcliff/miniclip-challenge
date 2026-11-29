# Arquitectura

[English](architecture.md) · [Português](architecture.pt-BR.md) · **Español**

> **Para:** desarrolladores, evaluadores · **Responde:** qué partes tiene el sistema, cómo las recorre un evento, qué garantiza cada parte y dónde se explica cada elección de diseño

El *porqué* de cada elección está en los ADR enlazados abajo; los campos y columnas en cada paso están en [`data-contracts.es.md`](data-contracts.es.md); cómo ejecutarlo y configurarlo está en [`operations.es.md`](operations.es.md) y en los README de los módulos.

## Contexto

```mermaid
flowchart LR
  game["Servidor del juego (simulado por el generator)"] -->|eventos JSON| pipeline["Pipeline de eventos<br/>(este repositorio)"]
  pipeline -->|archivos Parquet| consumer["Informes y dashboards<br/>(fuera de este sistema)"]
```

El sistema recibe los eventos de un juego de billar, los limpia y calcula dos tipos de agregado: uno diario y uno por minuto. El servidor del juego lo simula el `generator`, ya que el desafío no tiene uno real. Quien lee las salidas en Parquet (un dashboard, un notebook) está fuera del sistema, y también la presentación de los números: redondear los ingresos, por ejemplo ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.es.md)).

## Contenedores

```mermaid
flowchart LR
  gen["generator<br/>Java, producer de Kafka"] -->|"clave: id del usuario"| raw[("game-events")]
  raw --> norm["normalizer<br/>Kafka Streams"]
  norm --> clean[("game-events-clean")]
  norm --> unknown[("game-events-unknown<br/>header: reason")]
  clean --> stream["streaming-aggregator<br/>Spark Structured Streaming"]
  clean --> batch["batch-aggregator<br/>Spark batch, bajo demanda"]
  stream --> mg[/"minute_global/"/]
  stream --> mc[/"minute_by_country/"/]
  batch --> daily[/"daily/day=YYYY-MM-DD/"/]
  stream -.-> ckpt[("volumen spark-checkpoints")]
```

| Contenedor | Tecnología | Papel | Corre |
|------------|------------|-------|-------|
| `kafka` | Apache Kafka 3.9.0, nodo único, KRaft | Contiene los tres tópicos; retención de 24 h; particiones según `KAFKA_PARTITIONS` (6 por defecto) | siempre |
| `generator` | Java 21, producer de Kafka (idempotente) | Simula el servidor del juego: los usuarios empiezan con `init`, luego juegan partidas y compran; algunos eventos se envían tarde a propósito | siempre |
| `normalizer` | Java 21, Kafka Streams (`exactly_once_v2`) | Valida cada evento en bruto contra su schema, aplica las reglas de calidad y lo enruta a `clean` o `unknown` | siempre |
| `streaming-aggregator` | Java 21, Spark 4.0.1 Structured Streaming en modo local | Por minuto: compras, ingresos y usuarios distintos; ingresos y partidas por país. Guarda el país de cada usuario a partir de su `init` | siempre |
| `batch-aggregator` | Java 21, Spark 4.0.1 batch en modo local | Para un día UTC: usuarios distintos por país y plataforma | bajo demanda (`--profile batch`) |

Todos están en [`../docker-compose.yml`](../docker-compose.yml), con límites de CPU y memoria. Las salidas en Parquet van al volumen `parquet-output` y los checkpoints del streaming a `spark-checkpoints`. Spark corre dentro del contenedor de cada job, no en un clúster.

## Módulos

| Módulo de Maven | Lo usa | Contiene |
|-----------------|--------|----------|
| `common` | todos | Records de los eventos, validación de schema JSON, utilidades de JSON, `CleanEventContract`, utilidad de espera de Kafka, logs JSON |
| `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator` | su contenedor | Un servicio cada uno, con su `Main`, su record de configuración y su README |
| `e2e` | CI | Pruebas de punta a punta en el stack real de Compose ([ADR 0023](adr/0023-e2e-suite-compose-maven-profile.es.md)) |

## El camino de un evento

Tome un `in-app-purchase` enviado por el generator:

1. **Generator.** Lo publica en `game-events` con el id del usuario como clave, así que todos los eventos de un usuario caen en una partición, en orden ([ADR 0003](adr/0003-kafka-topic-layout.es.md)). Por defecto alrededor del 3 % de las compras y las partidas se retienen de 5 a 90 s (dentro del watermark de 2 minutos) y el 0,5 % de 121 a 300 s (más allá), para ejercitar los datos tardíos; `init` nunca se retrasa.
2. **Normalizer.** Lo lee y hace tres cosas, en una sola transacción de Kafka:
   - lo valida contra el schema del desafío;
   - aplica las reglas de calidad (plataformas en mayúsculas, código de país a nombre, id de usuario a texto; [ADR 0004](adr/0004-declarative-quality-rules.es.md), [ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.es.md));
   - escribe el resultado en `game-events-clean`, o los bytes sin cambios en `game-events-unknown` con un header `reason` ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.es.md)).
3. **Job de streaming.** Lee `game-events-clean` en micro-batches:
   - busca el país del usuario en su estado, alimentado por los eventos `init` ([ADR 0008](adr/0008-country-state-with-ttl.es.md), [ADR 0019](adr/0019-country-state-expiry-processing-time-from-last-init.es.md));
   - suma la compra al minuto de su tiempo de evento;
   - escribe la fila del minuto cuando el watermark pasa el final del minuto ([ADR 0010](adr/0010-event-time-utc-configurable-watermark.es.md)).
4. **Job batch.** Cuando corre para un día, lee el tópico limpio, se queda con los eventos `init` de ese día y reemplaza la partición de ese día en `daily/` ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.es.md)). Una compra no cuenta ahí: los usuarios diarios salen solo de `init` ([ADR 0011](adr/0011-distinct-user-definitions.es.md)).

## Garantías

| Propiedad | Cómo se obtiene | Decisión |
|-----------|-----------------|----------|
| Ningún evento se pierde ni se cuenta dos veces | Producer idempotente; `exactly_once_v2` en Kafka Streams; sink de archivos con checkpoint en Spark. Sin deduplicación por id: los schemas no tienen id de evento | [ADR 0006](adr/0006-exactly-once-no-dedup.es.md) |
| Todo evento en bruto termina en algún lugar | Exactamente uno de `clean` y `unknown`; las excepciones inesperadas también van a `unknown` (`processing-error`) | [ADR 0005](adr/0005-invalid-events-to-unknown-topic.es.md) |
| Los jobs de Spark concuerdan entre sí | Los dos leen solo el tópico limpio | [ADR 0013](adr/0013-spark-reads-clean-topic-only.es.md) |
| Un cambio de regla no puede romper los jobs de Spark en silencio | El normalizer comprueba sus reglas contra `CleanEventContract` al arrancar | [`data-contracts.es.md`](data-contracts.es.md#eventos-limpios-game-events-clean) |
| Los resultados usan el tiempo del evento | Días UTC, ventanas de un minuto sobre `time`, watermark configurable | [ADR 0010](adr/0010-event-time-utc-configurable-watermark.es.md) |
| Conteos y dinero exactos | `collect_set` para los usuarios distintos; `DECIMAL(38,18)` para los ingresos | [ADR 0017](adr/0017-exact-distinct-users-with-collect-set.es.md), [ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.es.md) |
| Volver a correr el batch de un día es seguro | Solo se reemplaza la partición de ese día; se rechaza una nueva ejecución con entrada incompleta | [ADR 0021](adr/0021-batch-dynamic-partition-overwrite.es.md) |
| Volumen objetivo | 5000 eventos/s por defecto, 6 particiones | [ADR 0007](adr/0007-target-volume-5000-events-per-second.es.md), [`benchmarks.es.md`](benchmarks.es.md) |

## Puntos de extensión

- **Un campo nuevo o una regla de calidad nueva**: solo configuración, incluso en el momento del despliegue ([ADR 0026](adr/0026-rules-and-mappings-mounted-at-deploy-time.es.md)).
- **Una transformación nueva**: una clase y un registro; para un campo calculado a partir del evento completo, una transformación de evento ([ADR 0027](adr/0027-event-level-transformations.es.md)).
- **Una salida nueva**: una nueva consulta en el job de streaming o un nuevo job batch que lea `game-events-clean`. Si lee un campo que el contrato todavía no enumera, agregue el campo a `CleanEventContract`.

## Límites de este diseño

Vienen del alcance de un desafío en una sola máquina y se enumeran, con sus consecuencias, en "Limitaciones conocidas" del [README de la raíz](../README.es.md#limitaciones-conocidas): un único broker de Kafka, Spark en modo local, conteos exactos de distintos guardados en memoria por minuto abierto, expiración del estado de país en tiempo de procesamiento y ningún recálculo después de la retención de 24 h de Kafka.
