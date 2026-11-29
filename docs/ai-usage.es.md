# Uso de herramientas de IA

[English](ai-usage.md) · [Português](ai-usage.pt-BR.md) · **Español**

> **Para:** evaluadores · **Responde:** qué herramienta de IA se usó, para qué y cómo se controló su trabajo

El reclutador permite herramientas de IA en esta evaluación si se describe su uso. Este documento dice qué se usó, dónde y cómo. Se actualiza a medida que avanza el trabajo.

## Herramienta

Claude Code (el agente de línea de comandos de Anthropic), guiado de forma interactiva por el candidato en la terminal, con las instrucciones del proyecto en el `CLAUDE.md` global del candidato (issue antes del trabajo, worktree por issue, pruebas, documentación, sin push salvo que se pida).

## Cómo se usó

| Área | Actividad | Dónde |
|------|-----------|-------|
| Planificación | Leer el PDF del desafío, enumerar los requisitos, redactar el PRD, el plan de pruebas y la división en issues de unas 400 líneas | `Requirements.md`, `docs/PRD.md`, `docs/test-plan.md`, issues de GitHub |
| Decisiones | Proponer opciones y compromisos para los puntos abiertos del enunciado; el candidato eligió | `docs/assumptions.md`, `docs/adr/` |
| Estructura inicial | Escribir los POM de Maven, `setup.sh` y el workflow de CI; depurar fallos de la CI (versión de la action de asdf, versión de dependency-check) | `pom.xml`, `setup.sh`, `.github/workflows/ci.yml` |
| Implementación | Escribir el código y las pruebas de los componentes, una issue y un pull request a la vez | `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator` |
| Integración final | Escribir el módulo `e2e` (pruebas sobre Compose), el README final, los ADR 0017-0023 y el mapeo del plan de pruebas; correr la suite con un perfil ligero y corregir lo que encontró | `e2e`, `README.md`, `docs/adr/`, `docs/test-plan.md` |
| Revisión y QA | Revisión de código de la rama de integración, una pasada de QA sénior sobre la lista de pruebas, pruebas de propiedades, diferenciales y de límites; corrección de los defectos que expusieron | todos los módulos, `docs/test-plan.md` |
| Reglas del normalizer | Implementar la regla del dueño de que cada regla de calidad declara si escribe un campo nuevo, un análisis de brechas de los requisitos de Semi-Pro y el cierre de las brechas (contrato con los jobs de Spark, reglas montadas en el despliegue, transformaciones de evento), ADR 0024-0027 | `normalizer`, `common`, `docs/gap-analysis-normalizer.html`, `docs/adr/` |
| Demo e informes | Scripts que graban los videos de demostración, el generador del informe de pruebas, el trabajo de estado y de documentación | `demo/`, `scripts/TestReport.java`, `docs/` |
| Trabajo en el repositorio | Crear labels, issues, ramas, worktrees y pull requests con las CLI `gh` y `git` | GitHub |

## Control

- El candidato decide el alcance y la arquitectura, responde las preguntas abiertas y aprueba cada paso; los merges se hacen por instrucción del candidato.
- Todo cambio pasa por un pull request y por la CI antes del merge.
- Los commits hechos con ayuda de IA llevan un trailer `Co-Authored-By: Claude`, así que se pueden encontrar con `git log --grep "Co-Authored-By: Claude"`.
- Las afirmaciones sobre el comportamiento se respaldan con pruebas o con la salida de comandos, no solo con la palabra del asistente. Donde algo no se pudo verificar, el pull request lo dice (por ejemplo, el análisis de dependencias sin una clave de API del NVD).
