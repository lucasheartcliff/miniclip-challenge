# ADR 0003: Organização dos tópicos Kafka e chave das mensagens

[English](0003-kafka-topic-layout.md) · **Português** · [Español](0003-kafka-topic-layout.es.md)

- Status: aceito
- Issue: #4, #7, #9

## Contexto

O enunciado pede que os eventos sejam enviados a um tópico e que a saída da qualidade de dados vá para outra fila (REQ-B-K3, REQ-SP-6).

## Decisão

Três tópicos: `game-events` (bruto, vindo do generator), `game-events-clean` (depois que todas as regras deram certo) e `game-events-unknown` (eventos que não puderam ser limpos por completo). A chave da mensagem é o `user-id` (`user-a` em uma partida), para que os eventos de um usuário fiquem em uma partição, em ordem. Os tópicos têm várias partições (ADR 0007).

## Consequências

A ordem por usuário é garantida, e a regra de `init` primeiro precisa dela. A ordem entre usuários não é. O número de partições limita o paralelismo dos consumidores.

## Alternativas consideradas

Um tópico por tipo de evento (perde a ordem por usuário entre tipos). Sem chave (partições aleatórias quebram a ordem de `init` primeiro).
