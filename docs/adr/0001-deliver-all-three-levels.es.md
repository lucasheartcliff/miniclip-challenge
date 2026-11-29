# ADR 0001: Entregar los tres niveles

[English](0001-deliver-all-three-levels.md) · [Português](0001-deliver-all-three-levels.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #1, #13

## Contexto

El reclutador dijo que completar Beginner, Semi-Pro y Pro depende de la comodidad del candidato (REQ-CLR-1).

## Decisión

Entregar los tres niveles en un único repositorio, organizado por componente y no por nivel, para que no se duplique código. Cada nivel corresponde a módulos y se marca con una tag (`level-1-beginner`, `level-2-semi-pro`, `level-3-pro`). El orden de entrega sigue el flujo de los datos: `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`.

## Consecuencias

Más alcance que revisar y probar. PRs más pequeños, de un componente cada uno, mantienen pequeña cada revisión. Una tag de nivel marca el primer commit en el que ese nivel funciona de punta a punta en el stack de Compose. El job batch de Beginner lee el tópico limpio que produce el normalizer (ADR 0013), así que no puede correr con datos reales antes de que exista el normalizer. Por eso las tags siguen el orden de entrega: `level-2-semi-pro` en el merge del normalizer (funcionan generator y normalizer), `level-1-beginner` en el merge del batch (funcionan generator, normalizer y batch) y `level-3-pro` en el merge final (job de streaming y suite E2E). `level-2-semi-pro` es, por lo tanto, ancestro de `level-1-beginner`: los niveles describen alcance, no cronología.

## Alternativas consideradas

Detenerse en Beginner o en Semi-Pro (menos que revisar, pero faltarían los requisitos de Pro). Una carpeta por nivel (duplica el generator y el normalizer).
