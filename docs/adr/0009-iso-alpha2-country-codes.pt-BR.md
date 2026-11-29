# ADR 0009: Códigos de país ISO 3166-1 alpha-2 mapeados para nomes

[English](0009-iso-alpha2-country-codes.md) · **Português** · [Español](0009-iso-alpha2-country-codes.es.md)

- Status: aceito
- Issue: #6, #8

## Contexto

O enunciado pede para mapear o id de um campo para um nome, por exemplo `country_id` para `country_name` (REQ-SP-3), e o país precisa ser transformado antes da agregação (REQ-P-4, REQ-P-5).

## Decisão

O generator emite códigos ISO 3166-1 alpha-2 em maiúsculas (`BR`). O normalizer mantém `country` e adiciona `country_name` (`BRAZIL`) a partir de um arquivo de mapeamento no repositório. Os relatórios usam `country_name`. Um código sem mapeamento faz o evento ir para `game-events-unknown` (ADR 0005).

## Consequências

O arquivo de mapeamento precisa continuar completo e sem duplicatas (testado). Adicionar um país é uma mudança de dados.

## Alternativas consideradas

Códigos ISO numéricos (menos legíveis nos eventos brutos). Nomes de país no evento bruto (não deixa nada para transformar).
