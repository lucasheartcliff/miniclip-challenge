# Mapa de la documentación

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** quien abre el proyecto por primera vez · **Responde:** por dónde empezar, qué documento responde qué pregunta y las convenciones que sigue todo documento

El proyecto es un pipeline de datos en tiempo real para los eventos de un juego de billar (8ballpool): un generator, un paso de calidad de datos con Kafka Streams, un job batch diario con Spark y un job por minuto con Spark Streaming, todo en Java 21 y ejecutado con Docker Compose. Responde a un desafío de Ingeniería de Datos de tres niveles. El [README de la raíz](../README.es.md) tiene la visión general y el inicio rápido.

## Empiece aquí

Elija el camino que corresponda al motivo por el que está aquí. Cada camino está en orden de lectura.

### Evaluando el desafío (unos 10 minutos)

1. [`../README.es.md`](../README.es.md): qué se construyó y cómo ejecutarlo.
2. [`architecture.es.md`](architecture.es.md): las partes y cómo las recorre un evento.
3. [`../Requirements.es.md`](../Requirements.es.md): qué pide el enunciado del desafío, requisito por requisito (`REQ-*`).
4. [`STATUS.es.md`](STATUS.es.md): qué se entregó, cómo se verificó cada parte, qué falta.
5. [`traceability.es.md`](traceability.es.md): cada requisito con lo que lo verifica y si se cumple.
6. [`assumptions.es.md`](assumptions.es.md): cómo se comporta el pipeline donde el enunciado queda abierto.
7. [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) y [`test-report.html`](test-report.html): requisitos frente a la implementación, y cada prueba con su resultado (ábralos en un navegador; están en inglés).
8. [`../demo/README.es.md`](../demo/README.es.md): los videos de demostración, uno por componente y uno del sistema completo (los archivos `.mp4` están en [`../demo/videos/`](../demo/videos/)).

### Desarrollando (primer día)

1. [`../README.es.md`](../README.es.md): inicio rápido, organización del repositorio, cómo correr las pruebas.
2. [`architecture.es.md`](architecture.es.md): las partes, el camino de un evento, las garantías.
3. [`data-contracts.es.md`](data-contracts.es.md): cada campo y columna en cada paso.
4. [`PRD.es.md`](PRD.es.md): objetivos, lo que no es objetivo y los requisitos funcionales (`FR-*`).
5. [`adr/README.es.md`](adr/README.es.md): cada decisión de diseño con sus motivos; lea las del módulo que va a cambiar.
6. El README del módulo que va a cambiar: [`common`](../common/README.es.md), [`generator`](../generator/README.es.md), [`normalizer`](../normalizer/README.es.md), [`batch-aggregator`](../batch-aggregator/README.es.md), [`streaming-aggregator`](../streaming-aggregator/README.es.md), [`e2e`](../e2e/README.es.md).
7. [`test-plan.es.md`](test-plan.es.md): qué pruebas existen para qué, y dónde corre cada tipo.

### Ejecutando y operando

1. [`../README.es.md`](../README.es.md): inicio rápido y salidas.
2. [`operations.es.md`](operations.es.md): ciclo de vida, cada configuración y dónde se explica, cómo mirar dentro de los tópicos y las salidas, resolución de problemas, recálculo de resultados.
3. [`benchmarks.es.md`](benchmarks.es.md): rendimiento medido, con la máquina en la que se midió.

## Qué documento es dueño de qué hecho

Cada hecho tiene un único lugar. Los demás documentos enlazan a él en lugar de repetirlo, así que un cambio se hace en un solo sitio y nada queda desactualizado.

| Hecho | Dueño |
|-------|-------|
| Qué pide el desafío (`REQ-*`), respuestas del reclutador | [`../Requirements.es.md`](../Requirements.es.md) |
| Objetivos, alcance, requisitos funcionales (`FR-*`) y no funcionales (`NFR-*`) | [`PRD.es.md`](PRD.es.md) |
| Comportamiento donde el enunciado queda abierto (`Q*`) | [`assumptions.es.md`](assumptions.es.md) |
| Las partes del sistema, cómo se conectan, qué garantizan | [`architecture.es.md`](architecture.es.md) |
| Campos de cada tópico, columnas de cada salida | [`data-contracts.es.md`](data-contracts.es.md) |
| Por qué se eligió un diseño y qué se descartó (`ADR`) | [`adr/`](adr/README.es.md) |
| Las decisiones del dueño del proyecto (`D-*`) | [`../Requirements.es.md`](../Requirements.es.md), sección 10 |
| Para cada requisito: sus decisiones, código, pruebas y estado | [`traceability.es.md`](traceability.es.md) |
| Las brechas del normalizer (`G*`) | [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) |
| Qué pruebas existen y qué cubre cada una (`UT`, `IT`, `CT`, `E2E`, `NF`) | [`test-plan.es.md`](test-plan.es.md) |
| Resultados de las pruebas | [`test-report.html`](test-report.html) (generado) y [`STATUS.es.md`](STATUS.es.md) |
| Números de rendimiento y la máquina detrás de ellos | [`benchmarks.es.md`](benchmarks.es.md) |
| Qué está hecho, cómo se verificó, qué falta | [`STATUS.es.md`](STATUS.es.md) |
| Cómo ejecutar, inspeccionar y resolver problemas del stack completo; configuración de Compose | [`operations.es.md`](operations.es.md) |
| Cómo configurar y ejecutar un componente | el README del módulo |
| Cómo se usaron las herramientas de IA | [`ai-usage.es.md`](ai-usage.es.md) |
| Términos y prefijos de id | [`glossary.es.md`](glossary.es.md) |

## Convenciones

### Encabezado del documento

Todo documento, salvo los ADR (que tienen su propio encabezado), empieza con una línea debajo del título:

```markdown
> **For:** <who reads it> · **Answers:** <the questions it answers>
```

En las traducciones, la misma línea usa **Para:** y **Responde:**.

### Ids

Los ids son estables: una vez usado en un documento, una issue o un commit, un id nunca se reutiliza para otra cosa. Los prefijos están definidos en [`glossary.es.md`](glossary.es.md#ids).

### Idioma y estilo

Escrito en inglés, con frases simples y cortas, sin palabras de marketing. Todo documento existe también en portugués de Brasil (`.pt-BR.md`) y en español (`.es.md`), enlazados desde una línea debajo del título; el inglés es la fuente de verdad, y los ids, el código, los comandos y los mensajes literales nunca se traducen ([ADR 0028](adr/0028-documentation-in-three-languages.es.md)). Los números siempre llevan su unidad; los números de rendimiento siempre llevan la máquina que los produjo ([`benchmarks.es.md`](benchmarks.es.md)).

### Mantener los documentos al día

- Un cambio de comportamiento actualiza sus documentos, **en sus tres idiomas**, **en el mismo commit**: el README del módulo, [`assumptions.es.md`](assumptions.es.md) si cambió el comportamiento en un punto abierto, [`test-plan.es.md`](test-plan.es.md) si se agregaron pruebas.
- Una decisión con alternativas recibe un ADR ([`adr/README.es.md`](adr/README.es.md) tiene la plantilla y el índice).
- [`STATUS.es.md`](STATUS.es.md) se actualiza cuando algo se entrega, se verifica o se decide, y [`traceability.es.md`](traceability.es.md) cuando cambia un requisito, una prueba o un estado. `java scripts/CheckDocs.java` comprueba los enlaces, los ids y que todo documento tenga sus dos traducciones; la CI lo ejecuta.
- Los informes HTML se generan o se reescriben enteros: [`test-report.html`](test-report.html) con `scripts/TestReport.java` ([`test-plan.es.md`](test-plan.es.md), sección 10).
