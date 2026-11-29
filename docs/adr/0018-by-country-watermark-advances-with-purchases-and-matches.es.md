# ADR 0018: El watermark por país solo avanza con compras y partidas de usuarios conocidos

[English](0018-by-country-watermark-advances-with-purchases-and-matches.md) · [Português](0018-by-country-watermark-advances-with-purchases-and-matches.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #12, #13

## Contexto

La consulta por país lee la salida del estado de país (`CountryEnricher`). Un `init` solo actualiza el estado y no produce fila. Una compra o una partida de un usuario sin país conocido se filtra antes de la agregación, para que no aparezca ningún país sustituto en un informe (ADR 0008). En `MinuteAggregations.byCountry` el filtro sobre `countryName` va antes de `withWatermark`.

## Decisión

Mantener el filtro antes del watermark. El watermark de la consulta por país es, por lo tanto, el tiempo de evento más reciente de las compras y de los jugadores de partidas que tienen país conocido, menos el retraso configurado (ADR 0010). La consulta global tiene su propio watermark, que avanza con cada evento.

## Consecuencias

- Las filas del dataset por país son definitivas al escribirse, como las globales.
- En un stream muy tranquilo (por ejemplo, solo eventos `init`, o solo usuarios sin país conocido) los minutos por país se cierran más tarde que los globales, porque nada hace avanzar su watermark. Con el generator en marcha esto no importa, ya que las compras y las partidas son frecuentes.
- Los dos datasets pueden quedar detrás del tiempo real en medidas distintas. Una prueba que espera un minuto por país debe publicar una compra o una partida posterior de un usuario con país conocido (la suite E2E lo hace).

## Alternativas consideradas

- Mover el filtro después de `withWatermark`: el watermark avanzaría con cada fila, pero las filas de usuarios desconocidos se quedarían en el estado hasta que se cierre el minuto, o aparecería un país sustituto.
- Un watermark compartido para las dos consultas: Spark mantiene un watermark por consulta, así que haría falta una sola consulta que escriba dos salidas, lo que es un rediseño mayor.
