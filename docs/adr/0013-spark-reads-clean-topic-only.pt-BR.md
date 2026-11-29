# ADR 0013: Os dois jobs Spark leem só o tópico limpo

[English](0013-spark-reads-clean-topic-only.md) · **Português** · [Español](0013-spark-reads-clean-topic-only.es.md)

- Status: aceito
- Issue: #10, #12

## Contexto

O enunciado diz que os dados que chegam aos relatórios já precisam estar limpos (REQ-GEN-3) e que o país é transformado antes da agregação.

## Decisão

Os dois jobs leem `game-events-clean`. Nada depois disso lê o tópico bruto ou `game-events-unknown`. O Spark roda em modo local dentro do seu container.

## Consequências

Os números do batch e do streaming são consistentes porque compartilham uma fonte. Os jobs Spark dependem de o normalizer estar no ar.

## Alternativas consideradas

Ler o tópico bruto e limpar dentro do Spark (duplica as regras de qualidade de dados e quebra o requisito do Semi-Pro).
