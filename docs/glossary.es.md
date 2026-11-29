# Glosario

[English](glossary.md) · [Português](glossary.pt-BR.md) · **Español**

> **Para:** quien lee el código o los documentos · **Responde:** qué significa un término o un prefijo de id en este proyecto

## Dominio

| Término | Significado |
|---------|-------------|
| 8ballpool | El juego de billar cuyos eventos de servidor procesa este pipeline. |
| Evento | Un mensaje JSON del servidor del juego. Su `event-type` es `init`, `match` o `in-app-purchase`; los schemas están en [`../challenge/schemas/`](../challenge/schemas/). |
| `init` | Se envía cuando un usuario abre el juego. El único evento con `country` y `platform`. |
| `match` | Una partida entre `user-a` y `user-b`, con la información posterior a la partida de cada jugador (la de `user-b` es opcional). |
| `in-app-purchase` | Una compra hecha por `user-id` del `product-id` por `purchase_value` (una moneda). |
| Código de país, nombre de país | `country` en un evento es un código ISO 3166-1 alpha-2 (`BR`); el normalizer agrega `country_name` (`BRAZIL`) a partir de un archivo de mapeo ([ADR 0009](adr/0009-iso-alpha2-country-codes.es.md)). |
| Usuarios distintos | Número de ids de usuario diferentes en un grupo (un minuto, o un día, país y plataforma). Se cuentan exactamente, nunca se estiman ([ADR 0017](adr/0017-exact-distinct-users-with-collect-set.es.md)). Quién cuenta está definido en [`assumptions.es.md`](assumptions.es.md). |
| Ingresos | Suma de `purchase_value`, guardada exactamente como se envió (`DECIMAL(38,18)`); redondear corresponde a quien la presenta ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.es.md)). |
| Nivel | Una de las tres partes del desafío: Beginner (generator y batch diario), Semi-Pro (calidad de datos con Kafka Streams), Pro (streaming por minuto). |
| Tag de nivel | Tag de git (`level-1-beginner`, `level-2-semi-pro`, `level-3-pro`) en el primer commit en el que un nivel funciona de punta a punta ([`test-plan.es.md`](test-plan.es.md), sección 9). |

## Pipeline

| Término | Significado |
|---------|-------------|
| Generator | Servicio que simula el servidor del juego y publica eventos en `game-events`. |
| Tópico en bruto | `game-events`: los eventos tal como los envió el generator. |
| Normalizer | Servicio de Kafka Streams que limpia cada evento en bruto o lo envía al tópico unknown. |
| Tópico limpio | `game-events-clean`: los eventos después de las reglas de calidad. La única entrada de los dos jobs de Spark ([ADR 0013](adr/0013-spark-reads-clean-topic-only.es.md)). |
| Tópico unknown | `game-events-unknown`: eventos que no se pudieron limpiar, sin cambios, con un header `reason`. Nunca forman parte de un informe ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.es.md)). |
| Reason (motivo) | Header de Kafka de un evento unknown: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed` o `processing-error`. |
| Regla de calidad | Una entrada de `quality-rules.json`: qué campo, qué transformación, si escribe un campo nuevo ([`../normalizer/README.es.md`](../normalizer/README.es.md)). |
| Transformación | Lo que una regla hace con un valor: `uppercase`, `map-id`, `to-text` o una registrada en código. |
| Transformación de evento | Una transformación que calcula un campo nuevo a partir del evento completo (`"input": "event"`, [ADR 0027](adr/0027-event-level-transformations.es.md)). |
| Regla de campo nuevo | Una regla con `new-field: true`: escribe su resultado en `target` y conserva el campo original; nunca sobrescribe ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.es.md)). |
| Mapeo | Un CSV de dos columnas (`id,name`) en el que una regla `map-id` busca valores, como `countries.csv`. |
| Contrato del evento limpio | Los campos de un evento limpio que leen los jobs de Spark, por tipo de evento (`CleanEventContract`). El normalizer se niega a arrancar si sus reglas lo rompen. |
| Job batch | `batch-aggregator`: una vez al día, usuarios distintos por día, país y plataforma. |
| Job de streaming | `streaming-aggregator`: de forma continua, por minuto, compras, ingresos y usuarios distintos, e ingresos y partidas por país. |
| Estado de país | La memoria del job de streaming sobre el país de cada usuario, tomada de su último `init`, guardada durante un TTL ([ADR 0008](adr/0008-country-state-with-ttl.es.md), [ADR 0019](adr/0019-country-state-expiry-processing-time-from-last-init.es.md)). |

## Streaming y entrega

| Término | Significado |
|---------|-------------|
| Tiempo del evento | El campo `time` de un evento (epoch en milisegundos, UTC); las ventanas lo usan, nunca el reloj de procesamiento. |
| Watermark | Cuánto puede tardar un evento en llegar y aun así contar (2 minutos por defecto, configurable). Un minuto es definitivo cuando el watermark lo pasa ([ADR 0010](adr/0010-event-time-utc-configurable-watermark.es.md)). |
| Evento tardío | Un evento más antiguo que el watermark; queda fuera de los resultados por minuto y se cuenta en los logs. |
| Micro-batch, trigger | Spark Structured Streaming lee los eventos nuevos en lotes pequeños, uno por intervalo de trigger. |
| Exactly-once | Cada evento afecta a la salida una vez, incluso después de una caída: producer idempotente, `exactly_once_v2` en Kafka Streams, sink de archivos con checkpoint en Spark ([ADR 0006](adr/0006-exactly-once-no-dedup.es.md)). |
| Clave del mensaje | La clave de Kafka es el id del usuario (`user-a` en una partida), para que los eventos de un usuario queden en orden en una partición ([ADR 0003](adr/0003-kafka-topic-layout.es.md)). |
| Sobrescritura dinámica de partición | El job batch reemplaza solo la partición del día que calcula ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.es.md)). |
| Perfil ligero | Límites pequeños de CPU y memoria que usan la suite E2E y la demo, para que corran en un portátil. |

## Ids

| Prefijo | Significa | Definido en |
|---------|-----------|-------------|
| `REQ-GEN-`, `REQ-EVT-`, `REQ-DEL-`, `REQ-CLR-` | Requisitos del desafío: generales, eventos, entrega, aclaraciones del reclutador | [`../Requirements.es.md`](../Requirements.es.md) |
| `REQ-B-K`, `REQ-B-S` | Requisitos de Beginner: Kafka, Spark batch | [`../Requirements.es.md`](../Requirements.es.md) |
| `REQ-SP-` | Requisitos de Semi-Pro | [`../Requirements.es.md`](../Requirements.es.md) |
| `REQ-P-` | Requisitos de Pro | [`../Requirements.es.md`](../Requirements.es.md) |
| `FR-` | Requisitos funcionales de esta solución | [`PRD.es.md`](PRD.es.md) |
| `NFR-` | Requisitos no funcionales de esta solución | [`PRD.es.md`](PRD.es.md) |
| `Q` | Preguntas enviadas al reclutador sobre puntos abiertos | [`assumptions.es.md`](assumptions.es.md) |
| `D-` | Decisiones del dueño del proyecto que no están en el enunciado | [`../Requirements.es.md`](../Requirements.es.md), sección 10 |
| `G` | Brechas encontradas por el análisis de brechas del normalizer | [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) |
| `ADR NNNN` | Registro de decisión de arquitectura | [`adr/`](adr/README.es.md) |
| `UT-<module>-` | Prueba unitaria (`C` common, `G` generator, `N` normalizer, `B` batch, `S` streaming) | [`test-plan.es.md`](test-plan.es.md) |
| `IT-<module>-` | Prueba de integración contra un Kafka real en un contenedor | [`test-plan.es.md`](test-plan.es.md) |
| `CT-` | Prueba de contrato entre dos componentes | [`test-plan.es.md`](test-plan.es.md) |
| `E2E-` | Prueba de punta a punta en el stack real de Compose | [`test-plan.es.md`](test-plan.es.md) |
| `NF-` | Verificación no funcional (análisis de seguridad, carga, setup idempotente) | [`test-plan.es.md`](test-plan.es.md) |
| `#n` | Número de issue o pull request de GitHub | GitHub |

## Métodos de verificación

| Letra | Método | Significa |
|-------|--------|-----------|
| T | Prueba | Una prueba automatizada pasa |
| I | Inspección | La lectura del código o de los documentos lo muestra |
| D | Demostración | Ejecutar el sistema lo muestra, como en los videos de demostración |
| A | Análisis | Una medición o un cálculo lo muestra |
