# ADR 0002: Java 21, Maven multi-module and asdf-pinned runtimes

**English** · [Português](0002-java-maven-asdf.pt-BR.md) · [Español](0002-java-maven-asdf.es.md)

- Status: accepted
- Issue: #2

## Context

The statement allows any language and suggests Java, Scala or Python. The task needs Kafka, Kafka Streams and Spark, all first-class on the JVM.

## Decision

Use Java 21 with a Maven multi-module build (`common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`). Runtime versions are pinned in `.tool-versions` and installed with asdf; `setup.sh` and CI derive versions from that file only.

## Consequences

One language and one build for every component; Kafka Streams is Java-only, which makes Java the natural choice. Contributors need asdf and Docker. Spark on Java 21 needs the module-opening flags in the run configuration.

## Alternatives considered

Scala (Spark-friendly, but Kafka Streams and Maven tooling are plainer in Java). Python (PySpark is simple, but no Kafka Streams).
