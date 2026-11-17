# 0001. Java 21, Maven multi-module and Kafka in KRaft mode

- Issue: #2
- Status: accepted

## Context

The challenge statement leaves the language open (Java, Scala or Python suggested) and requires a self-contained system with Kafka, Kafka Streams and Spark.

## Decision

- Java 21 with Maven, one module per challenge component (`producer`, `spark-batch`, `data-quality`, `spark-streaming`) plus a `common` module for the event model and topic names.
- Runtime versions live only in `.tool-versions`; `setup.sh` syncs them into `.env`, which feeds the Docker build args.
- Kafka runs as a single-node KRaft broker (no Zookeeper) through Docker Compose. Spark runs in embedded local mode.
- Application services are behind the `apps` Compose profile so `docker compose up` starts only Kafka.
- Dependency vulnerabilities are scanned with `dependency-check-maven`, failing on CVSS >= 7.

## Consequences

- Kafka Streams and the embedded Spark runtime share the JVM toolchain, so one build and one Dockerfile serve every module.
- The generic Dockerfile runs a classpath of `common` plus the module jar; when modules gain third-party dependencies it must switch to fat jars (shade) or copied dependencies.
- The local vulnerability scan needs an NVD API key; without it `setup.sh` skips the scan.
- No CI pipeline is configured, by decision of the project owner; checks run locally.

## Alternatives considered

- **Gradle:** equivalent here; Maven chosen for the first-class OWASP plugin and simpler multi-module layout.
- **Python/PySpark:** fewer lines, but Kafka Streams is JVM-only, so the Semi-Pro level would need a different library.
- **Zookeeper-based Kafka:** unnecessary extra container.
