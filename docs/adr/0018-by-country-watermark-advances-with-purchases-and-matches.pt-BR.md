# ADR 0018: O watermark por país só avança com compras e partidas de usuários conhecidos

[English](0018-by-country-watermark-advances-with-purchases-and-matches.md) · **Português** · [Español](0018-by-country-watermark-advances-with-purchases-and-matches.es.md)

- Status: aceito
- Issue: #12, #13

## Contexto

A consulta por país lê a saída do estado de país (`CountryEnricher`). Um `init` só atualiza o estado e não produz linha. Uma compra ou partida de um usuário sem país conhecido é filtrada antes da agregação, para que nenhum país substituto apareça em um relatório (ADR 0008). Em `MinuteAggregations.byCountry` o filtro em `countryName` vem antes de `withWatermark`.

## Decisão

Manter o filtro antes do watermark. O watermark da consulta por país é, portanto, o tempo de evento mais recente das compras e dos jogadores de partidas que têm país conhecido, menos o atraso configurado (ADR 0010). A consulta global tem seu próprio watermark, que avança com todo evento.

## Consequências

- As linhas do dataset por país são finais quando escritas, como as globais.
- Em um stream muito quieto (por exemplo, só eventos `init`, ou só usuários sem país conhecido) os minutos por país fecham mais tarde que os globais, porque nada faz o watermark avançar. Com o generator rodando isso não importa, já que compras e partidas são frequentes.
- Os dois datasets podem ficar atrás do tempo real em medidas diferentes. Um teste que espera um minuto por país precisa publicar uma compra ou partida mais tardia de um usuário com país conhecido (a suíte E2E faz isso).

## Alternativas consideradas

- Mover o filtro para depois de `withWatermark`: o watermark avançaria com toda linha, mas as linhas de usuários desconhecidos ficariam no estado até o minuto fechar, ou um país substituto apareceria.
- Um watermark compartilhado para as duas consultas: o Spark mantém um watermark por consulta, então seria preciso uma única consulta escrevendo duas saídas, o que é um redesenho maior.
