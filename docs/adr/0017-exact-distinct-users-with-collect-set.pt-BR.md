# ADR 0017: Usuários distintos exatos por minuto com `collect_set`

[English](0017-exact-distinct-users-with-collect-set.md) · **Português** · [Español](0017-exact-distinct-users-with-collect-set.es.md)

- Status: aceito
- Issue: #12, #13

## Contexto

O job por minuto precisa informar o número de usuários distintos (REQ-P-3, ADR 0011). O Spark Structured Streaming não aceita `count(distinct ...)` em uma agregação sobre um stream.

## Decisão

Cada minuto aberto guarda o conjunto de usuários vistos (`collect_set`), e o resultado é o tamanho do conjunto (`MinuteAggregations.global`). A contagem é exata. A mesma técnica conta as partidas por país: uma partida produz uma linha por jogador com uma chave de partida compartilhada, e o conjunto de chaves de partida é contado, então uma partida entre dois jogadores do mesmo país conta uma vez.

## Consequências

- Os números são exatos, sem erro de aproximação para explicar.
- O estado cresce com o número de usuários distintos por minuto aberto (e com o número de partidas por país e minuto). No volume-alvo o conjunto é limitado pelo grupo de usuários (100.000 por padrão) e é liberado quando o watermark fecha o minuto. Não foi medido em escala maior; veja `docs/benchmarks.md`.
- Um grupo de usuários muito maior precisaria de um sketch aproximado, o que é outra decisão.

## Alternativas consideradas

- `approx_count_distinct` (HyperLogLog): memória limitada, mas com um erro de alguns por cento, que um teste não consegue verificar por igualdade.
- `dropDuplicates` em `(minute, user)` seguido de uma contagem: também exato, mas precisa de dois operadores com estado e uma segunda agregação, com o mesmo tamanho de estado.
- Calcular os usuários distintos depois, em um job batch: contradiz o requisito de streaming por minuto.
