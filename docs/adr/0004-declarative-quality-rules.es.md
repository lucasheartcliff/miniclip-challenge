# ADR 0004: Reglas declarativas de calidad de datos con un registro de transformaciones

[English](0004-declarative-quality-rules.md) · [Português](0004-declarative-quality-rules.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #8, #9
- Modificado por: [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.es.md) (toda regla declara `new-field`; las reglas se pueden limitar a tipos de evento)

## Contexto

El componente debe aplicar las transformaciones de mayúsculas y de id a nombre y ser extensible con otros campos y transformaciones (REQ-SP-1..5).

## Decisión

Una regla nombra un campo, una transformación y un campo de destino opcional. Las transformaciones son clases registradas por nombre en un registro. Una regla para un campo nuevo es solo configuración; una transformación nueva es una clase más una entrada en el registro. Un nombre de transformación desconocido falla al arrancar. El motor no depende de Kafka, así que se puede probar unitariamente por sí solo.

## Consecuencias

Genérico y comprobable. El orden de las reglas y la idempotencia deben definirse y probarse. La configuración es una superficie pequeña que debe validarse al arrancar.

## Alternativas consideradas

Un `if` fijo por campo (no extensible). Un lenguaje de scripts o de expresiones (potente, pero una superficie grande de ataque y de mantenimiento para este alcance).
