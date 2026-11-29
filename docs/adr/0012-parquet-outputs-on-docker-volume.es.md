# ADR 0012: Salidas en Parquet en un volumen de Docker con sobrescritura de partición

[English](0012-parquet-outputs-on-docker-volume.md) · [Português](0012-parquet-outputs-on-docker-volume.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #10, #12

## Contexto

El enunciado no dice dónde se guardan los resultados agregados.

## Decisión

Los dos jobs de Spark escriben Parquet en un volumen de Docker, para que la salida sobreviva al job y las pruebas puedan leerla de vuelta. Los ingresos son un decimal exacto, nunca un número de coma flotante; su tipo es `DECIMAL(38,18)` y nunca se redondean, ver el [ADR 0024](0024-revenue-kept-exactly-presentation-rounds.es.md) (antes era `DECIMAL(18,2)`). El job batch sobrescribe la partición del día que calcula. Un minuto sin eventos no escribe ninguna fila.

## Consecuencias

Simple, autocontenido y comprobable. No hay capa de consulta; leer significa abrir los archivos Parquet.

## Alternativas consideradas

Una base de datos como PostgreSQL (otro servicio que correr). Salida por consola (no verificable por pruebas).
