# ADR 0004: Regras declarativas de qualidade de dados com um registro de transformações

[English](0004-declarative-quality-rules.md) · **Português** · [Español](0004-declarative-quality-rules.es.md)

- Status: aceito
- Issue: #8, #9
- Alterado por: [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md) (toda regra declara `new-field`; regras podem ser limitadas a tipos de evento)

## Contexto

O componente precisa aplicar as transformações de maiúsculas e de id para nome e ser extensível com outros campos e transformações (REQ-SP-1..5).

## Decisão

Uma regra nomeia um campo, uma transformação e um campo de destino opcional. As transformações são classes registradas por nome em um registro. Uma regra para um campo novo é só configuração; uma transformação nova é uma classe mais uma entrada no registro. Um nome de transformação desconhecido falha na inicialização. O motor não depende do Kafka, então pode ser testado unitariamente sozinho.

## Consequências

Genérico e testável. A ordem das regras e a idempotência precisam ser definidas e testadas. A configuração é uma superfície pequena que precisa ser validada na inicialização.

## Alternativas consideradas

Um `if` fixo por campo (não extensível). Uma linguagem de script ou de expressões (poderosa, mas uma superfície grande de ataque e de manutenção para este escopo).
