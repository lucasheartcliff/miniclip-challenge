# ADR 0013: Los dos jobs de Spark leen solo el tópico limpio

[English](0013-spark-reads-clean-topic-only.md) · [Português](0013-spark-reads-clean-topic-only.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #10, #12

## Contexto

El enunciado dice que los datos que llegan a los informes ya deben estar limpios (REQ-GEN-3) y que el país se transforma antes de la agregación.

## Decisión

Los dos jobs leen `game-events-clean`. Nada aguas abajo lee el tópico en bruto ni `game-events-unknown`. Spark corre en modo local dentro de su contenedor.

## Consecuencias

Los números del batch y del streaming son coherentes porque comparten una fuente. Los jobs de Spark dependen de que el normalizer esté en marcha.

## Alternativas consideradas

Leer el tópico en bruto y limpiar dentro de Spark (duplica las reglas de calidad de datos y rompe el requisito de Semi-Pro).
