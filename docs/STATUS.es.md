# Estado del proyecto

[English](STATUS.md) · [Português](STATUS.pt-BR.md) · **Español**

> **Para:** evaluadores, el dueño del proyecto · **Responde:** qué se entregó, cómo se verificó cada parte y qué falta

Actualizado el 2026-11-29. Dice qué está hecho, qué tan bien se verificó cada parte y qué falta. Los números vienen de [`benchmarks.es.md`](benchmarks.es.md); las decisiones detrás del diseño están en [`adr/`](adr/README.es.md).

## Resumen

Los tres niveles están implementados y con merge en `main` (PR #30, commit de merge `08c7535`). La CI pasó en los cuatro jobs (lint, test, build, end-to-end) en el runner de GitHub antes del merge. El job end-to-end corrió la suite E2E completa, **10 de 10 pruebas**, incluida la prueba de carga de 5000 eventos/s (NF-5, 60 s). Las brechas del normalizer que encontró el análisis de brechas se resolvieron o se aceptaron después (PR #36, #37, #38, también con merge tras una CI en verde). No queda ninguna rama aparte de `main` en el remoto.

| Issue | Qué | Hasta dónde se verificó |
|-------|-----|-------------------------|
| #2, #14 | Estructura inicial de Maven, script de setup, CI; PRD, requisitos, plan | CI; `setup.sh` nunca corrió de punta a punta (ver abajo) |
| #17 | ADR, objetivo de 5000 eventos/s, registro del uso de IA | documentos |
| #20 | CI sin el job de análisis de dependencias | CI; el historial de `ci.yml` se reescribió con aprobación |
| #5 | `common`: eventos, validación de schema, JSON | pruebas unitarias, 97 % de cobertura |
| #6, #7 | `generator`: núcleo de la simulación y servicio de Kafka | pruebas unitarias y de integración; una verificación por mutación; corrió en Compose; sobrevivió a una caída de Kafka |
| #4 | Docker Compose con Kafka | script de smoke, persistencia de los volúmenes, corrió en Compose |
| #8, #9 | `normalizer`: motor de reglas, topología de Kafka Streams | pruebas de integración; corrió en Compose: 347.955 eventos de entrada, 347.955 de salida, lag 0 |
| #10 | `batch-aggregator` | pruebas de integración; corrió en Compose; igual a un recálculo independiente |
| #11, #12 | Streaming: estado de usuario a país, agregaciones por minuto | pruebas unitarias y de integración, incluido el reinicio desde el checkpoint; corrió en Compose; coincidencia exacta con un recálculo independiente en 9 minutos cerrados |
| #13 | ADR, README final, módulo E2E, job e2e en la CI | E2E-1 a E2E-9 pasan en local; 10 de 10 (con NF-5) pasan en la CI |
| #31 | Toda regla de calidad declara `new-field`; un campo nuevo nunca sobrescribe (`target-exists`); filtro opcional `events` ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.es.md)) | pruebas unitarias; CI incluido el E2E |
| #33, #34, #35 | Brechas del normalizer: contrato con los jobs de Spark comprobado al arrancar; reglas y mapeos montados en el despliegue ([ADR 0026](adr/0026-rules-and-mappings-mounted-at-deploy-time.es.md)); transformaciones de evento y reglas construidas en código ([ADR 0027](adr/0027-event-level-transformations.es.md)). Estado por brecha: [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) | pruebas unitarias, una verificación por mutación, una prueba de integración nueva; CI incluido el E2E |
| #29 | Scripts que graban un video de demostración con subtítulos por componente y uno del sistema completo ([`demo/README.md`](../demo/README.es.md)); los videos están en el repositorio en [`demo/videos/`](../demo/videos/) (#52) | los cinco videos grabados de nuevo el 2026-11-29 con el perfil ligero, después de que `mvn verify` pasara (321 pruebas); shellcheck en la CI |
| #54 a #57 | Todo documento en inglés, portugués de Brasil y español, con una línea de idiomas debajo de cada título ([ADR 0028](adr/0028-documentation-in-three-languages.es.md)); los videos siguen en inglés | `CheckDocs` en la CI (enlaces, las dos traducciones presentes); las anclas de las traducciones revisadas una vez con un script |

## Verificado en ejecución real

Los detalles, la configuración y la máquina están en [`benchmarks.es.md`](benchmarks.es.md).

- Generator: unos 4.800 eventos/s en 6 particiones; ningún fallo mientras Kafka estuvo detenido 25 s.
- Normalizer: 347.955 eventos en `game-events`, 347.955 en `game-events-clean`, lag de consumidor 0.
- Job batch: 40 filas y 17.667 usuarios distintos sobre 216.899 eventos, igual a un recálculo aparte en Python.
- Job de streaming: coincidencia exacta con un recálculo aparte en 9 minutos cerrados (413.301 eventos), en los dos datasets; backlog vaciado a unos 25 mil eventos/s (global) y 11,5 mil (por país) con 2 CPU y 1,5 GB.
- Suite E2E en la CI (runner alojado por GitHub): 10 de 10, NF-5 incluida (el normalizer enrutó todos los eventos de 60 s a 5000 eventos/s). La primera ejecución en la CI expuso una suposición de tiempo en E2E-8 (una pausa fija de 10 s); ahora espera el log de progreso del job de streaming.
- Bugs que solo encontró ejecutar las cosas: el normalizer quedaba muerto si arrancaba antes de que existiera su tópico de origen, y el job de streaming se caía con un tópico ausente; `close()` esperaba minutos por eventos retrasados; `setTimeoutTimestamp` no es válido para timeouts en tiempo de procesamiento; un número como `1e999` tumbaba el normalizer (poison pill); un `init` y un evento en el mismo milisegundo daban un país que dependía del orden de llegada; las 200 particiones de shuffle de Spark mantenían ocupadas 2 CPU incluso en reposo; el contenedor sin root no podía escribir en un volumen nuevo; y, en el módulo E2E, un nombre de proyecto de Compose aleatorio y una `AnalysisException` de Spark sin tratar.

## Sin verificar

- **Una carga sostenida de 10 minutos** (NF-5 corrió solo 60 s, en la CI).
- **`setup.sh` de punta a punta.** El análisis de dependencias que corre descarga la base del NVD, lo que tarda más de una hora sin clave de API; solo se probaron los pasos anteriores al análisis, y el paso de `JAVA_VERSION` sobre una copia.
- **Análisis de dependencias en la CI.** No está en la CI (ADR 0015); las dependencias de Spark y de Kafka nunca se analizaron.
- La latencia de una fila de minuto con 8 particiones de shuffle (medida solo con 200: de 152 a 169 s con un watermark de 120 s); eventos entregados muy tarde (desactivados a propósito en las verificaciones); las clases `Main` de los servicios (ejecutadas solo en Compose, así que la cobertura de los módulos es del 88 al 90 %).
- Toda medición local es una ejecución única en un portátil compartido.

## Tags de nivel

Creadas el 2026-11-27 según la regla de la sección 9 de [`test-plan.es.md`](test-plan.es.md), después de que las pruebas unitarias pasaran en cada commit marcado (la suite E2E solo forma parte del último, ejecutada en la CI para el PR #30):

| Tag | Commit | Qué funciona desde ahí |
|-----|--------|------------------------|
| `level-2-semi-pro` | `9130045` (#26, topología del normalizer) | generator y normalizer |
| `level-1-beginner` | `e563951` (#27, job batch) | generator, normalizer y batch diario |
| `level-3-pro` | `08c7535` (#30, merge final) | todo el pipeline, suite E2E incluida |

Las correcciones de las brechas del normalizer (#33 a #35) llegaron después de `level-3-pro` y solo están en `main`.

## Qué falta

1. **CI y seguridad.** Decidir si se restaura el análisis de dependencias (configurar el secret de repositorio `NVD_API_KEY` y luego volver a agregar el job, como describe el ADR 0015).
2. **Preguntas abiertas al reclutador** (`Q1` a `Q15` en [`assumptions.es.md`](assumptions.es.md)): solo el volumen, los niveles, los eventos inválidos y el uso de IA tienen respuesta; el resto siguen siendo supuestos.
3. **Opcional: la prueba de carga de 10 minutos.** `mvn -B -ntp -pl e2e -am verify -Pe2e -Dit.test=LoadE2E -De2e.load.seconds=600`. Necesita una máquina libre; detenga antes los demás contenedores de Docker.

## Retomar

```sh
git checkout main && git pull
./setup.sh                      # lento la primera vez (análisis de dependencias); fije NVD_API_KEY en .env para acelerarlo
KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 \
  docker compose up -d --build kafka generator normalizer streaming-aggregator    # ejecución ligera
docker compose down -v          # siempre al terminar
```

El trabajo nuevo sale de `main`; la CI corre en los pull requests a `main`.
