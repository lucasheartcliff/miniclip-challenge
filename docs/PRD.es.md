# Documento de requisitos del producto: pipeline de datos en tiempo real de 8ballpool

[English](PRD.md) · [Português](PRD.pt-BR.md) · **Español**

> **Para:** desarrolladores, evaluadores · **Responde:** los objetivos, lo que no es objetivo y el alcance de esta solución, sus requisitos funcionales (`FR-*`), riesgos e hitos

Estado: borrador para discusión. La fuente de verdad del texto del desafío es [`Requirements.md`](../Requirements.es.md); las decisiones de comportamiento para los puntos abiertos están en [`assumptions.es.md`](assumptions.es.md).

## 1. Problema

El servidor del juego 8ballpool emite eventos `init`, `match` e `in-app-purchase`. Los analistas necesitan informes ya limpios y agregados, con actualización por minuto de compras, ingresos, usuarios y partidas, y una vista diaria de los usuarios distintos por país y plataforma.

## 2. Objetivos

1. Ingerir los eventos del juego en tiempo real en Kafka, respetando las reglas de orden del juego (REQ-EVT-*, REQ-B-K*).
2. Limpiar los eventos en tránsito con un componente de Kafka Streams genérico y guiado por reglas (REQ-SP-*).
3. Producir una agregación batch diaria de usuarios distintos por país y plataforma (REQ-B-S*).
4. Producir agregaciones en streaming por minuto (REQ-P-*).
5. Ejecutar el sistema completo con un único `docker compose up` (REQ-DEL-1).

## 3. Lo que no es objetivo

- Una interfaz, dashboards o una capa de consulta sobre los resultados. Las salidas son archivos Parquet.
- Datos reales de pagos o de usuarios; todos los eventos son simulados.
- Despliegue en producción, autoescalado o Kafka con varios brokers.
- Conversión de moneda: `purchase_value` está en una sola moneda.

## 4. Usuarios

| Usuario | Necesidad |
|---------|-----------|
| Evaluador del desafío | Clonar, correr un comando, ver el pipeline funcionando, leer el código y las decisiones detrás de él. |
| Analista de datos (simulado) | Agregados fiables sin tener que lidiar con eventos sucios. |

## 5. Visión general del sistema

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (diario)        --> Parquet
                                                           |                         \--> Spark streaming (por minuto) --> Parquet
                                                           \--> game-events-unknown
```

| Módulo | Responsabilidad | Nivel |
|--------|-----------------|-------|
| `common` | Modelo de eventos, validación de schema, serialización JSON, configuración compartida | Beginner |
| `generator` | Simula el servidor del juego y publica eventos | Beginner |
| `normalizer` | Calidad de datos guiada por reglas; enruta a `clean` o `unknown` | Semi-Pro |
| `batch-aggregator` | Usuarios distintos diarios por país y plataforma | Beginner |
| `streaming-aggregator` | Agregaciones por minuto con estado de país y watermark | Pro |

Orden de entrega: `common` -> `generator` -> `normalizer` -> `batch-aggregator` -> `streaming-aggregator`.

## 6. Requisitos funcionales

| Id | Requisito | Cubre |
|----|-----------|-------|
| FR-1 | El generator emite eventos válidos según el schema de forma continua (5000 eventos/s por defecto, configurable), siempre con un `init` antes de cualquier otro evento del mismo usuario, y `match` solo entre usuarios que ya enviaron `init`. | REQ-EVT-*, REQ-B-K* |
| FR-2 | El generator usa códigos de país ISO 3166-1 alpha-2 y simula eventos tardíos con tasas configurables. | supuestos |
| FR-3 | El normalizer aplica reglas declarativas (mayúsculas, mapeo de id -> nombre) y se extiende agregando una clase más una entrada en el registro, o solo configuración para un campo nuevo. | REQ-SP-* |
| FR-4 | Un evento va a `game-events-clean` o a `game-events-unknown`, nunca a los dos. Los eventos unknown conservan el payload original y un header `reason`. | REQ-SP-6 |
| FR-5 | El job batch escribe `day, country_name, platform, distinct_users`, sobrescribiendo la partición que calcula. | REQ-B-S3 |
| FR-6 | El job de streaming escribe, por minuto: compras, ingresos, usuarios distintos (global), e ingresos y partidas por país. | REQ-P-1..5 |
| FR-7 | El watermark del streaming es configurable (2 minutos por defecto). | supuestos |

## 7. Requisitos no funcionales

| Id | Área | Requisito |
|----|------|-----------|
| NFR-1 | Entrega | Java 21, Maven multimódulo, Docker Compose, `setup.sh`, versiones fijadas en `.tool-versions` |
| NFR-2 | Rendimiento | Sostener 5000+ eventos/s de punta a punta sin lag de consumidor creciente (respuesta del reclutador, ADR 0007) |
| NFR-3 | Corrección | Procesamiento exactly-once (producer idempotente, `exactly_once_v2`, sink de Spark con checkpoint); ingresos como un `DECIMAL(38,18)` exacto, nunca redondeado (ADR 0024) |
| NFR-4 | Calidad | Meta del 100 % de cobertura para el código nuevo; pruebas de integración contra Kafka y Spark en contenedores |
| NFR-5 | Seguridad | Ningún secreto en el repositorio; escáner de dependencias (OWASP dependency-check, que falla con CVSS >= 7) ejecutado por `setup.sh`, no por la CI (ADR 0015); ningún dato sensible en los logs |
| NFR-6 | Observabilidad | Logs JSON estructurados; contadores de eventos procesados, enrutados a unknown y descartados por tardíos |
| NFR-7 | Documentación | Javadoc en la API pública, README por módulo, ADR para las decisiones de arquitectura |
| NFR-8 | CI | GitHub Actions: lint, test, build, en ese orden, fallando rápido |

## 8. Criterios de éxito

- `./setup.sh` seguido de `docker compose up` levanta el pipeline en un checkout limpio.
- Después de un minuto en marcha, `game-events-clean` tiene eventos, y los datasets Parquet por minuto y diario tienen filas.
- Los eventos inválidos y sin mapeo inyectados aparecen en `game-events-unknown` y en ningún informe.
- Todas las etapas de la CI pasan en `main`.

## 9. Riesgos

| Riesgo | Mitigación |
|--------|------------|
| El país solo está en `init`, así que las compras y las partidas no lo tienen | Estado `user-id -> country` con checkpoint y TTL; comportamiento documentado cuando falta |
| Los eventos tardíos distorsionan los agregados por minuto | Watermark configurable; eventos tardíos descartados y contados |
| 5000+ eventos/s en una sola máquina (Kafka + Spark en Docker) | Varias particiones por tópico, producer con agrupamiento y compresión, Spark en modo local dimensionado al host, verificación de carga en el plan de pruebas (NF-5) |
| Alcance mayor que un desafío | Un PR pequeño por componente; cada nivel con tag |

## 10. Hitos

| Tag | Se entrega cuando |
|-----|-------------------|
| `level-2-semi-pro` | `common`, `generator` y `normalizer` con merge: Semi-Pro funciona de punta a punta |
| `level-1-beginner` | `batch-aggregator` con merge: necesita la salida del normalizer para correr con datos reales |
| `level-3-pro` | `streaming-aggregator` con merge, junto con la suite E2E |

Las tags siguen el orden de entrega, así que `level-2-semi-pro` es ancestro de `level-1-beginner`: los niveles describen alcance, no cronología (ADR 0001).

## 11. Preguntas abiertas

- Respuestas del reclutador recibidas hasta ahora: completar los tres niveles depende de la comodidad del candidato; el tratamiento de los eventos inválidos y duplicados es decisión del candidato; el volumen es de 5000+ eventos/s; las herramientas de IA están permitidas si se describe su uso ([`ai-usage.es.md`](ai-usage.es.md)). Las respuestas a las demás preguntas (`Q1`-`Q15`) siguen pendientes; si una cambia un supuesto, actualice `assumptions.md` y el ADR.

Las decisiones están registradas en [`adr/`](adr/README.es.md).
