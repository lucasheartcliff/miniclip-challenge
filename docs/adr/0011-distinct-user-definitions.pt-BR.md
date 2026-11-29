# ADR 0011: Definições de usuários distintos para as métricas diárias e por minuto

[English](0011-distinct-user-definitions.md) · **Português** · [Español](0011-distinct-user-definitions.es.md)

- Status: aceito
- Issue: #10, #12

## Contexto

"Número de usuários distintos" é usado pelos dois jobs, mas as fontes são diferentes: só o `init` tem país e plataforma.

## Decisão

Batch diário: usuários apenas de eventos `init`, contados uma vez por `(day, country_name, platform)`, usando `init.platform`. Por minuto: qualquer `user-id` em `init` ou `in-app-purchase`, mais `user-a` e `user-b` de toda `match` (`user-b` conta mesmo sem informação pós-partida).

## Consequências

As linhas diárias podem se sobrepor (um usuário com `init` em duas plataformas conta nas duas), então a soma delas pode passar dos usuários distintos do dia. Os dois jobs respondem perguntas diferentes e podem, legitimamente, divergir.

## Alternativas consideradas

Usar todo tipo de evento no job diário (plataforma e país faltariam na maioria dos eventos). Usar só `init` por minuto (perde usuários ativos que não abriram o app naquele minuto).
