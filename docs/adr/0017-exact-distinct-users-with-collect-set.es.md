# ADR 0017: Usuarios distintos exactos por minuto con `collect_set`

[English](0017-exact-distinct-users-with-collect-set.md) · [Português](0017-exact-distinct-users-with-collect-set.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #12, #13

## Contexto

El job por minuto debe informar el número de usuarios distintos (REQ-P-3, ADR 0011). Spark Structured Streaming no admite `count(distinct ...)` en una agregación sobre un stream.

## Decisión

Cada minuto abierto guarda el conjunto de usuarios vistos (`collect_set`) y el resultado es el tamaño del conjunto (`MinuteAggregations.global`). El conteo es exacto. La misma técnica cuenta las partidas por país: una partida produce una fila por jugador con una clave de partida compartida, y se cuenta el conjunto de claves de partida, así que una partida entre dos jugadores del mismo país cuenta una vez.

## Consecuencias

- Los números son exactos, sin error de aproximación que explicar.
- El estado crece con el número de usuarios distintos por minuto abierto (y con el número de partidas por país y minuto). En el volumen objetivo el conjunto está acotado por el grupo de usuarios (100.000 por defecto) y se libera cuando el watermark cierra el minuto. No se midió a mayor escala; ver `docs/benchmarks.md`.
- Un grupo de usuarios mucho mayor necesitaría un sketch aproximado, que es otra decisión.

## Alternativas consideradas

- `approx_count_distinct` (HyperLogLog): memoria acotada, pero con un error de algunos puntos porcentuales, que una prueba no puede comprobar por igualdad.
- `dropDuplicates` sobre `(minute, user)` seguido de un conteo: también exacto, pero necesita dos operadores con estado y una segunda agregación, con el mismo tamaño de estado.
- Calcular los usuarios distintos después, en un job batch: contradice el requisito de streaming por minuto.
