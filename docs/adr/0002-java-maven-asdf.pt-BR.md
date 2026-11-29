# ADR 0002: Java 21, Maven multi-módulo e runtimes fixados com asdf

[English](0002-java-maven-asdf.md) · **Português** · [Español](0002-java-maven-asdf.es.md)

- Status: aceito
- Issue: #2

## Contexto

O enunciado permite qualquer linguagem e sugere Java, Scala ou Python. A tarefa precisa de Kafka, Kafka Streams e Spark, todos de primeira classe na JVM.

## Decisão

Usar Java 21 com um build Maven multi-módulo (`common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`). As versões dos runtimes ficam fixadas em `.tool-versions` e são instaladas com asdf; o `setup.sh` e o CI tiram as versões apenas desse arquivo.

## Consequências

Uma linguagem e um build para todos os componentes; o Kafka Streams só existe em Java, o que torna Java a escolha natural. Quem contribui precisa de asdf e Docker. O Spark no Java 21 precisa das flags de abertura de módulos na configuração de execução.

## Alternativas consideradas

Scala (amigável ao Spark, mas o Kafka Streams e as ferramentas do Maven são mais simples em Java). Python (o PySpark é simples, mas não há Kafka Streams).
