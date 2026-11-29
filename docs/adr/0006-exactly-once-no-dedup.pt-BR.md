# ADR 0006: Entrega exactly-once em vez de deduplicação na aplicação

[English](0006-exactly-once-no-dedup.md) · **Português** · [Español](0006-exactly-once-no-dedup.es.md)

- Status: aceito
- Issue: #7, #9, #12

## Contexto

O recrutador deixou o tratamento de eventos duplicados a critério do candidato (REQ-CLR-2). Os schemas não têm id de evento.

## Decisão

Evitar duplicatas na origem e em cada etapa: producer idempotente, `exactly_once_v2` no Kafka Streams e um sink de arquivos com checkpoint no Spark. Sem deduplicação por conteúdo, porque sem um id de evento não dá para distinguir dois eventos idênticos de dois eventos reais (por exemplo, duas compras iguais).

## Consequências

Replays e reinícios não criam duplicatas dentro do pipeline. Uma duplicata produzida pelo próprio servidor do jogo é contada como dois eventos; isso está dito nas premissas.

## Alternativas consideradas

Deduplicar pelo hash do payload (descartaria eventos idênticos legítimos). Deduplicar no Spark com um watermark (precisa de um id que não existe).
