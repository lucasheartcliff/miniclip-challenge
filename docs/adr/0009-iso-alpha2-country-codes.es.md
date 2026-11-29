# ADR 0009: Códigos de país ISO 3166-1 alpha-2 mapeados a nombres

[English](0009-iso-alpha2-country-codes.md) · [Português](0009-iso-alpha2-country-codes.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #6, #8

## Contexto

El enunciado pide mapear el id de un campo a un nombre, por ejemplo `country_id` a `country_name` (REQ-SP-3), y el país debe transformarse antes de la agregación (REQ-P-4, REQ-P-5).

## Decisión

El generator emite códigos ISO 3166-1 alpha-2 en mayúsculas (`BR`). El normalizer conserva `country` y agrega `country_name` (`BRAZIL`) a partir de un archivo de mapeo del repositorio. Los informes usan `country_name`. Un código sin mapeo hace que el evento vaya a `game-events-unknown` (ADR 0005).

## Consecuencias

El archivo de mapeo debe seguir completo y sin duplicados (probado). Agregar un país es un cambio de datos.

## Alternativas consideradas

Códigos ISO numéricos (menos legibles en los eventos en bruto). Nombres de país en el evento en bruto (no deja nada que transformar).
