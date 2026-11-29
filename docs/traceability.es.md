# Matriz de trazabilidad

[English](traceability.md) · [Português](traceability.pt-BR.md) · **Español**

> **Para:** evaluadores, desarrolladores · **Responde:** para cada requisito y decisión, dónde se decidió, dónde está implementado, qué lo verifica y si se cumple

Una fila por requisito de [`Requirements.md`](../Requirements.es.md) (`REQ-*`, y las decisiones del dueño `D-*`) y del [PRD](PRD.es.md) (`FR-*`, `NFR-*`). El método de verificación (T prueba, I inspección, D demostración, A análisis) está definido en `Requirements.md`. Los ids de prueba están definidos en [`test-plan.es.md`](test-plan.es.md); sus resultados más recientes están en [`test-report.html`](test-report.html) y [`STATUS.es.md`](STATUS.es.md).

`scripts/CheckDocs.java` corre en la CI y falla si un requisito no tiene fila, si una fila cita un id que no está definido o si una fila no tiene evidencia. Lee la versión en inglés de esta matriz.

**Estado**: **Cumplido** significa que la evidencia pasa. **Cumplido en parte** significa que parte del requisito no está verificada o no está hecha, y la nota dice qué parte.

## Desafío: visión general y eventos

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| REQ-GEN-1 | ADR 0001 | todos los módulos | E2E-2 | Cumplido |
| REQ-GEN-2 | ADR 0004, ADR 0010 | `normalizer`, `streaming-aggregator` | IT-N-1, IT-S-1 | Cumplido |
| REQ-GEN-3 | ADR 0005, ADR 0013 | `normalizer`, los dos jobs de Spark | E2E-5, IT-N-2 | Cumplido |
| REQ-GEN-4 | ADR 0001, ADR 0003 | el stack de Compose | E2E-2 | Cumplido |
| REQ-EVT-1 | `assumptions.md` | `generator` | UT-G-1 | Cumplido |
| REQ-EVT-2 | `assumptions.md` | `generator` | UT-G-1, UT-G-3, IT-G-2, E2E-6 | Cumplido |
| REQ-EVT-3 | `assumptions.md` | `generator` | UT-G-2 | Cumplido |
| REQ-EVT-4 | `assumptions.md` | `generator` | UT-G-2 | Cumplido |
| REQ-EVT-5 | `assumptions.md` | `generator` | UT-G-3 | Cumplido |
| REQ-EVT-6 | ADR 0004 | `common` (validación de schema), `generator` | UT-C-1, UT-C-2, UT-C-3, UT-G-4, CT-1 | Cumplido |

## Desafío: entrega y restricciones

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| REQ-DEL-1 | ADR 0002 | `docker-compose.yml`, `setup.sh` | E2E-1; inspección del inicio rápido en `README.md` | Cumplido |
| REQ-DEL-2 | NFR-7 | todos los módulos | Inspección: Javadoc en toda clase y método públicos (NFR-7) | Cumplido |
| REQ-DEL-3 | — | este repositorio | Inspección: todo componente se construye desde el código con `mvn package` | Cumplido |
| REQ-DEL-4 | ADR 0002 | Java 21, Maven | Inspección de `.tool-versions` | Cumplido |
| REQ-DEL-5 | `assumptions.md` | `docs/assumptions.md`, `docs/adr/` | Inspección: cada punto abierto tiene un comportamiento registrado | Cumplido |
| REQ-DEL-6 | `assumptions.md` | preguntas `Q1` a `Q15` | Inspección: las preguntas se enviaron; cuatro tienen respuesta (REQ-CLR-1 a REQ-CLR-4) | Cumplido |

## Beginner

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| REQ-B-K1 | ADR 0002, ADR 0003 | `docker-compose.yml` (Kafka 3.9.0) | E2E-1; las pruebas de integración levantan un Kafka real (ADR 0022) | Cumplido |
| REQ-B-K2 | ADR 0003 | `generator` | IT-G-1 | Cumplido |
| REQ-B-K3 | ADR 0003 | `generator` | IT-G-1 | Cumplido |
| REQ-B-K4 | ADR 0003 | creación automática de tópicos de Kafka | IT-G-3 | Cumplido |
| REQ-B-S1 | ADR 0020 | `batch-aggregator` (Spark 4.0.1 embebido) | IT-B-1 | Cumplido |
| REQ-B-S2 | ADR 0011, ADR 0021 | `batch-aggregator` | UT-B-1, IT-B-1 | Cumplido |
| REQ-B-S3 | ADR 0011, ADR 0017, ADR 0021 | `batch-aggregator` | UT-B-1, UT-B-2, UT-B-3, UT-B-4, UT-B-5, IT-B-1, IT-B-2, E2E-3, CT-4 | Cumplido |

## Semi-Pro

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| REQ-SP-1 | ADR 0004, ADR 0025 | reglas del `normalizer`, `quality-rules.json` | UT-N-1, UT-N-7, UT-N-9 | Cumplido |
| REQ-SP-2 | ADR 0004 | transformación `uppercase` | UT-N-1, IT-N-1 | Cumplido |
| REQ-SP-3 | ADR 0004, ADR 0009 | transformación `map-id`, `countries.csv` | UT-N-2, UT-N-3, UT-N-8, IT-N-1, E2E-9 | Cumplido |
| REQ-SP-4 | ADR 0004, ADR 0025, ADR 0026, ADR 0027 | `TransformationRegistry`, `RulesLoader`, `EventTransformation` | UT-N-5, UT-N-6, UT-N-9, UT-N-10, UT-N-11, IT-N-7 | Cumplido |
| REQ-SP-5 | ADR 0004, ADR 0027 | motor de reglas del `normalizer` | UT-N-5, UT-N-6, UT-N-11 | Cumplido |
| REQ-SP-6 | ADR 0003, ADR 0005, ADR 0006 | topología de Kafka Streams del `normalizer` | IT-N-1, IT-N-2, IT-N-3, IT-N-4, IT-N-5, CT-2 | Cumplido |

## Pro

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| REQ-P-1 | ADR 0010 | `MinuteAggregations.global` | UT-S-1, IT-S-1, E2E-3, E2E-4 | Cumplido |
| REQ-P-2 | ADR 0024 | `MinuteAggregations.global` | UT-S-2, IT-S-1, E2E-4 | Cumplido |
| REQ-P-3 | ADR 0011, ADR 0017 | `MinuteAggregations.global` | UT-S-3, IT-S-1, E2E-3 | Cumplido |
| REQ-P-4 | ADR 0008, ADR 0018, ADR 0019 | `CountryEnricher`, `MinuteAggregations.byCountry` | UT-S-4, UT-S-6, UT-S-7, UT-S-8, IT-S-2, E2E-9 | Cumplido |
| REQ-P-5 | ADR 0008, ADR 0018 | `MinuteAggregations.byCountry` | UT-S-5, IT-S-2, E2E-9 | Cumplido |

## Aclaraciones del reclutador

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| REQ-CLR-1 | ADR 0001 | los tres niveles | Inspección: las tags de nivel en `STATUS.md` | Cumplido |
| REQ-CLR-2 | ADR 0005, ADR 0006 | `normalizer`, configuración exactly-once | E2E-5, IT-N-2, IT-N-6 | Cumplido |
| REQ-CLR-3 | ADR 0007 | tasa, particiones y límites por defecto | NF-5 (60 s en la CI); `benchmarks.md` | Cumplido en parte: 60 s verificados; no se corrió una carga sostenida de 10 minutos |
| REQ-CLR-4 | ADR 0016 | `docs/ai-usage.md` | Inspección | Cumplido |

## Requisitos funcionales de la solución

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| FR-1 | ADR 0007 | `generator` | UT-G-1, UT-G-2, UT-G-3, IT-G-1, IT-G-2, CT-1 | Cumplido |
| FR-2 | ADR 0009 | `generator` | UT-G-6, UT-G-7 | Cumplido |
| FR-3 | ADR 0004, ADR 0025 | `normalizer` | UT-N-1, UT-N-2, UT-N-5, UT-N-6 | Cumplido |
| FR-4 | ADR 0005 | `normalizer` | IT-N-2, IT-N-5, E2E-5 | Cumplido |
| FR-5 | ADR 0021 | `batch-aggregator` | UT-B-1, IT-B-1, IT-B-2, IT-B-3 | Cumplido |
| FR-6 | ADR 0010, ADR 0017, ADR 0024 | `streaming-aggregator` | UT-S-1, UT-S-2, UT-S-3, UT-S-4, UT-S-5, IT-S-1, IT-S-2 | Cumplido |
| FR-7 | ADR 0010 | `STREAMING_WATERMARK_SECONDS` | UT-S-9, UT-S-10, IT-S-3, E2E-8 | Cumplido |

## Requisitos no funcionales de la solución

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| NFR-1 | ADR 0002 | `.tool-versions`, `setup.sh`, `docker-compose.yml` | E2E-1, NF-4 | Cumplido en parte: `setup.sh` nunca corrió de punta a punta (`STATUS.md`) |
| NFR-2 | ADR 0007 | tasa, particiones y límites por defecto | NF-5; `benchmarks.md` | Cumplido en parte: 60 s verificados en la CI; ninguna ejecución de 10 minutos |
| NFR-3 | ADR 0006 | producer idempotente, `exactly_once_v2`, checkpoints de Spark | IT-N-6, IT-S-4, E2E-7 | Cumplido |
| NFR-4 | ADR 0014 | pruebas unitarias y de integración | la suite de pruebas en la CI; informes de cobertura (artefacto `coverage-reports`) | Cumplido en parte: la cobertura de los módulos es del 88 al 90 % porque las clases `Main` solo corren en Compose |
| NFR-5 | ADR 0015 | `.gitignore`, `setup.sh`, `mvn -Psecurity verify` | NF-1 | Cumplido en parte: el análisis de dependencias no está en la CI (ADR 0015) |
| NFR-6 | `PRD.md` | `JsonLog` de `common`, líneas de log `progress` | NF-2 | Cumplido |
| NFR-7 | `PRD.md` | Javadoc, README de los módulos, `docs/adr/` | Inspección; esta matriz | Cumplido |
| NFR-8 | ADR 0002, ADR 0015 | `.github/workflows/ci.yml` | NF-3; la CI corre lint, test, build y E2E en cada pull request | Cumplido |

## Decisiones del dueño del proyecto

| Id | Decidido en | Implementado en | Verificado por | Estado |
|----|------------|----------------|-------------|--------|
| D-1 | ADR 0009 | `countries.csv`, regla `map-id` | UT-N-2, UT-N-8, E2E-9 | Cumplido |
| D-2 | ADR 0025 | `RuleValidator`, `quality-rules.json` | UT-N-9 | Cumplido |
| D-3 | ADR 0025 | `Normalizer` (`target-exists`) | UT-N-9, UT-N-11 | Cumplido |
| D-4 | ADR 0025 | lista `events` en una regla | UT-N-9, UT-N-11 | Cumplido |
| D-5 | ADR 0026, ADR 0027 | `Normalizer.of`, `EventTransformation`, `RulesLoader` | UT-N-11, IT-N-7 | Cumplido |
| D-6 | ADR 0010 | `STREAMING_WATERMARK_SECONDS` | UT-S-10, E2E-8 | Cumplido |
| D-7 | ADR 0024 | entrada `DECIMAL(28,18)`, sumas `DECIMAL(38,18)` | UT-S-2 | Cumplido |
| D-8 | ADR 0028 | copias `.pt-BR.md` y `.es.md` de cada documento | `scripts/CheckDocs.java` en la CI (cada documento tiene las dos traducciones); inspección | Cumplido |
