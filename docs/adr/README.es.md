# Registros de decisiones de arquitectura

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** desarrolladores, evaluadores · **Responde:** qué decisiones de diseño se tomaron y dónde se explica cada una

Cada archivo registra una decisión: contexto, decisión, consecuencias y alternativas consideradas. Las decisiones sobre los puntos abiertos del desafío se resumen en [`../assumptions.es.md`](../assumptions.es.md).

| ADR | Decisión |
|-----|----------|
| [0001](0001-deliver-all-three-levels.es.md) | Entregar los tres niveles |
| [0002](0002-java-maven-asdf.es.md) | Java 21, Maven multimódulo y runtimes fijados con asdf |
| [0003](0003-kafka-topic-layout.es.md) | Organización de los tópicos de Kafka y clave de los mensajes |
| [0004](0004-declarative-quality-rules.es.md) | Reglas declarativas de calidad de datos con un registro de transformaciones |
| [0005](0005-invalid-events-to-unknown-topic.es.md) | Los eventos inválidos, sin mapeo y malformados van a un tópico estilo dead-letter |
| [0006](0006-exactly-once-no-dedup.es.md) | Entrega exactly-once en lugar de deduplicación en la aplicación |
| [0007](0007-target-volume-5000-events-per-second.es.md) | Volumen objetivo de 5000+ eventos por segundo |
| [0008](0008-country-state-with-ttl.es.md) | Estado de usuario a país con TTL |
| [0009](0009-iso-alpha2-country-codes.es.md) | Códigos de país ISO 3166-1 alpha-2 mapeados a nombres |
| [0010](0010-event-time-utc-configurable-watermark.es.md) | Tiempo del evento, días en UTC y un watermark configurable |
| [0011](0011-distinct-user-definitions.es.md) | Definiciones de usuarios distintos para las métricas diarias y por minuto |
| [0012](0012-parquet-outputs-on-docker-volume.es.md) | Salidas en Parquet en un volumen de Docker con sobrescritura de partición |
| [0013](0013-spark-reads-clean-topic-only.es.md) | Los dos jobs de Spark leen solo el tópico limpio |
| [0014](0014-test-pyramid-and-testcontainers.es.md) | Estrategia de pruebas: unitarias, integración de componente, contrato y punta a punta |
| [0015](0015-owasp-dependency-scanning.es.md) | Análisis de dependencias con OWASP dependency-check, fuera de la CI |
| [0016](0016-ai-tools-usage-disclosure.es.md) | Declarar el uso de herramientas de IA |
| [0017](0017-exact-distinct-users-with-collect-set.es.md) | Usuarios distintos exactos por minuto con `collect_set` |
| [0018](0018-by-country-watermark-advances-with-purchases-and-matches.es.md) | El watermark por país solo avanza con compras y partidas de usuarios conocidos |
| [0019](0019-country-state-expiry-processing-time-from-last-init.es.md) | La expiración del estado de país usa un timeout en tiempo de procesamiento contado desde el último `init` |
| [0020](0020-spark-4-0-1.es.md) | Spark 4.0.1 para los jobs batch y streaming |
| [0021](0021-batch-dynamic-partition-overwrite.es.md) | El job batch sobrescribe solo el día calculado (sobrescritura dinámica de partición) |
| [0022](0022-hand-built-kafka-container-for-tests.es.md) | Un contenedor de Kafka armado a mano para las pruebas de integración |
| [0023](0023-e2e-suite-compose-maven-profile.es.md) | Suite de punta a punta en el stack real de Compose, fuera del build por defecto |
| [0024](0024-revenue-kept-exactly-presentation-rounds.es.md) | Los ingresos se guardan exactamente como se enviaron; redondear corresponde a la capa de presentación |
| [0025](0025-rules-declare-new-field-never-overwrite-silently.es.md) | Toda regla declara si escribe un campo nuevo; un campo nuevo nunca sobrescribe |
| [0026](0026-rules-and-mappings-mounted-at-deploy-time.es.md) | Las reglas y los mapeos se pueden montar en el momento del despliegue |
| [0027](0027-event-level-transformations.es.md) | Transformaciones que calculan un campo nuevo a partir del evento completo |
| [0028](0028-documentation-in-three-languages.es.md) | Documentación en inglés, portugués y español |
