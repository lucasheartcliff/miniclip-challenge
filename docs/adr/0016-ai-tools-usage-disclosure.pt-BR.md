# ADR 0016: Declarar o uso de ferramentas de IA

[English](0016-ai-tools-usage-disclosure.md) · **Português** · [Español](0016-ai-tools-usage-disclosure.es.md)

- Status: aceito
- Issue: #17

## Contexto

Ferramentas de IA são permitidas na avaliação, desde que o candidato diga como, onde e em que contexto foram usadas (REQ-CLR-4).

## Decisão

A assistência de IA é permitida e declarada em `docs/ai-usage.md`, que lista a ferramenta, as atividades, as partes do repositório envolvidas e como a saída foi verificada. Todo commit feito com ajuda de IA leva um trailer `Co-Authored-By`. O candidato revisa e assume cada mudança.

## Consequências

Transparente para quem avalia. O documento precisa ser mantido atualizado conforme o trabalho continua.

## Alternativas consideradas

Não declarar (quebra a condição definida pelo recrutador).
