# ADR 0016: Declarar el uso de herramientas de IA

[English](0016-ai-tools-usage-disclosure.md) · [Português](0016-ai-tools-usage-disclosure.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #17

## Contexto

Las herramientas de IA están permitidas en la evaluación, siempre que el candidato diga cómo, dónde y en qué contexto se usaron (REQ-CLR-4).

## Decisión

La asistencia de IA está permitida y se declara en `docs/ai-usage.md`, que enumera la herramienta, las actividades, las partes del repositorio involucradas y cómo se verificó la salida. Todo commit hecho con ayuda de IA lleva un trailer `Co-Authored-By`. El candidato revisa y asume cada cambio.

## Consecuencias

Transparente para quienes evalúan. El documento debe mantenerse actualizado a medida que avanza el trabajo.

## Alternativas consideradas

No declararlo (rompe la condición puesta por el reclutador).
