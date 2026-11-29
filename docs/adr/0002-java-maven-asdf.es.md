# ADR 0002: Java 21, Maven multimódulo y runtimes fijados con asdf

[English](0002-java-maven-asdf.md) · [Português](0002-java-maven-asdf.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #2

## Contexto

El enunciado permite cualquier lenguaje y sugiere Java, Scala o Python. La tarea necesita Kafka, Kafka Streams y Spark, todos de primera clase en la JVM.

## Decisión

Usar Java 21 con un build Maven multimódulo (`common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`). Las versiones de los runtimes se fijan en `.tool-versions` y se instalan con asdf; `setup.sh` y la CI toman las versiones solo de ese archivo.

## Consecuencias

Un lenguaje y un build para todos los componentes; Kafka Streams solo existe en Java, lo que hace de Java la elección natural. Quien contribuye necesita asdf y Docker. Spark en Java 21 necesita las flags de apertura de módulos en la configuración de ejecución.

## Alternativas consideradas

Scala (amigable con Spark, pero Kafka Streams y las herramientas de Maven son más simples en Java). Python (PySpark es simple, pero no hay Kafka Streams).
