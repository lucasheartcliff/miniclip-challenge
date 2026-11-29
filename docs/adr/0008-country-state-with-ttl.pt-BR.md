# ADR 0008: Estado de usuário para país com TTL

[English](0008-country-state-with-ttl.md) · **Português** · [Español](0008-country-state-with-ttl.es.md)

- Status: aceito
- Issue: #11

## Contexto

Só o `init` traz `country`, mas compras e partidas precisam ser agregadas por país (REQ-P-4, REQ-P-5).

## Decisão

O job de streaming mantém um estado `user-id -> country` construído a partir dos eventos `init`, e o `init` mais recente prevalece. O estado tem checkpoint e expira depois de um TTL (padrão 24 h, configurável). Uma partida conta uma vez para o país de cada jogador (uma vez só quando os dois são do mesmo país). Um usuário sem país conhecido conta nas métricas globais e em nenhuma métrica por país; nenhum país substituto aparece. Na primeira inicialização o estado é reconstruído a partir dos eventos `init` ainda retidos no Kafka.

## Consequências

Os números por país existem sem mudar os schemas. A soma entre países pode passar do número de partidas. Um usuário cujo estado expirou fica fora dos números por país até o próximo `init`.

## Alternativas consideradas

Enriquecer no generator ou no normalizer (muda o schema e acopla componentes). Fazer join com uma tabela estática (essa tabela não existe). Atribuir usuários desconhecidos a `UNKNOWN` (polui os relatórios).
