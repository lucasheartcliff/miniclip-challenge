# ADR 0006: Entrega exactly-once en lugar de deduplicación en la aplicación

[English](0006-exactly-once-no-dedup.md) · [Português](0006-exactly-once-no-dedup.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #7, #9, #12

## Contexto

El reclutador dejó el tratamiento de los eventos duplicados a criterio del candidato (REQ-CLR-2). Los schemas no tienen id de evento.

## Decisión

Evitar duplicados en el origen y en cada salto: producer idempotente, `exactly_once_v2` en Kafka Streams y un sink de archivos con checkpoint en Spark. Sin deduplicación por contenido, porque sin un id de evento no se pueden distinguir dos eventos idénticos de dos eventos reales (por ejemplo, dos compras iguales).

## Consecuencias

Los replays y los reinicios no crean duplicados dentro del pipeline. Un duplicado producido por el propio servidor del juego se cuenta como dos eventos; así se indica en los supuestos.

## Alternativas consideradas

Deduplicar por el hash del payload (descartaría eventos idénticos legítimos). Deduplicar en Spark con un watermark (necesita un id que no existe).
