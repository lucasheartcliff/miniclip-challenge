# Plan de pruebas

[English](test-plan.md) · [Português](test-plan.pt-BR.md) · **Español**

> **Para:** desarrolladores, evaluadores · **Responde:** qué pruebas existen para qué (`UT`, `IT`, `CT`, `E2E`, `NF`), dónde corre cada tipo y cómo generar el informe de pruebas y crear las tags de nivel

Cómo se verifica cada componente por sí solo y cómo se verifican los componentes juntos. Los ids de requisito vienen de [`Requirements.md`](../Requirements.es.md); las decisiones de comportamiento, de [`assumptions.es.md`](assumptions.es.md).

## 1. Estrategia

Cuatro capas, de las baratas y numerosas a las caras y escasas (la pirámide de pruebas):

| Capa | Alcance | Dependencias | Corre |
|------|---------|--------------|-------|
| Unitaria (`UT`) | Una clase o función | Ninguna | Cada build |
| Integración de componente (`IT`) | Un módulo de punta a punta contra infraestructura real | Kafka en un contenedor (Testcontainers); Spark en modo local; `TopologyTestDriver` para las topologías de Kafka Streams | Cada build en la CI |
| Contrato (`CT`) | Los datos que un módulo entrega al siguiente | JSON Schemas en `challenge/schemas/` más el schema del evento limpio | Cada build |
| Sistema (`E2E`) | Todo el stack tal como se entrega | `docker compose` con todos los servicios | CI (job propio) y en local antes de una tag de release |

Reglas:

- Ningún mock en la frontera de Kafka en `IT` y `E2E`: se usa un broker real (estándar global de pruebas).
- El tiempo se inyecta (un `Clock`), nunca se lee del reloj del sistema, para que las ventanas y los watermarks sean deterministas.
- `IT` y `E2E` hacen aserciones sobre la salida observable (contenido de los tópicos, filas Parquet), no sobre el estado interno.
- Una prueba nombra el requisito que cubre (`REQ-*`) en su nombre visible o en su Javadoc.
- Meta de cobertura para el código nuevo: 100 %, medida en las pruebas unitarias y de componente.

## 2. Pruebas unitarias por componente

### `common`

| Id | Prueba | Cubre |
|----|--------|-------|
| UT-C-1 | Cada schema acepta un evento válido y rechaza: campo obligatorio ausente, tipo equivocado, propiedad extra | REQ-EVT-6 |
| UT-C-2 | `user-id` acepta string y entero; rechaza vacío y de más de 50 caracteres | REQ-EVT-6 |
| UT-C-3 | `match.game-tier` se lee como 1..5 a pesar del `minimum` duplicado | supuestos |
| UT-C-4 | La serialización JSON hace ida y vuelta de cada tipo de evento sin perder campos | REQ-EVT-6 |

### `generator`

| Id | Prueba | Cubre |
|----|--------|-------|
| UT-G-1 | El primer evento emitido de un usuario es siempre `init` | REQ-EVT-2 |
| UT-G-2 | `match` solo involucra a dos usuarios distintos que ya enviaron `init` | REQ-EVT-3, REQ-EVT-4 |
| UT-G-3 | `in-app-purchase` solo se emite para usuarios que ya enviaron `init` | REQ-EVT-2, REQ-EVT-5 |
| UT-G-4 | Todo evento generado valida contra su schema | REQ-EVT-6 |
| UT-G-5 | `time` es epoch en milisegundos tomado del reloj inyectado | supuestos |
| UT-G-6 | Los países son códigos ISO 3166-1 alpha-2 válidos | supuestos |
| UT-G-7 | Las tasas de eventos tardíos y los rangos de retraso siguen la configuración (aleatorio con semilla) | supuestos |
| UT-G-8 | La misma semilla produce la misma secuencia de eventos | reproducibilidad |
| UT-G-9 | Una configuración inválida (tasa negativa, tasa > 1) falla al arrancar con un mensaje claro | robustez |

### `normalizer`

| Id | Prueba | Cubre |
|----|--------|-------|
| UT-N-1 | La regla de mayúsculas transforma un campo string y deja intactos los demás campos | REQ-SP-2 |
| UT-N-2 | La regla de id -> nombre mapea `BR` a `BRAZIL` en el campo de destino y conserva el campo de origen | REQ-SP-3 |
| UT-N-3 | Un id sin mapeo produce un resultado "unmapped", no una excepción | supuestos |
| UT-N-4 | Un `user-id` entero se convierte en string | supuestos |
| UT-N-5 | Una regla para un campo nuevo se agrega solo con configuración, sin cambio de código | REQ-SP-4, REQ-SP-5 |
| UT-N-6 | Una transformación nueva se agrega con una clase más una entrada en el registro; un nombre de transformación desconocido falla al arrancar | REQ-SP-4, REQ-SP-5 |
| UT-N-7 | Las reglas se aplican en un orden definido; las reglas que sobrescriben son idempotentes cuando se aplican dos veces | corrección |
| UT-N-8 | El archivo de mapeo no tiene claves duplicadas y todo código alpha-2 está en mayúsculas | calidad de datos |
| UT-N-9 | Cada regla declara `new-field`; las combinaciones inválidas de `new-field`, `target` y `events` fallan al cargar; una regla de campo nuevo nunca sobrescribe (`target-exists`) y una lista `events` limita la regla a esos tipos de evento | REQ-SP-3, REQ-SP-4, ADR 0025 |
| UT-N-10 | Al arrancar, el normalizer limpia una muestra de cada tipo de evento con las reglas cargadas y se niega a arrancar cuando un campo que leen los jobs de Spark (`CleanEventContract`) falta, tiene el tipo equivocado, o la muestra se rechaza | contrato de datos, brecha G6 |
| UT-N-11 | Una regla con `"input": "event"` calcula un campo nuevo a partir de varios campos de un tipo de evento, ve los campos escritos por reglas anteriores, no puede cambiar el evento y sigue `target-exists`; `input`, `field`, `new-field` o tipo de transformación incoherentes fallan al cargar; las reglas construidas con `Normalizer.of` pasan las mismas comprobaciones | REQ-SP-4, brechas G3 y G4 |

### `batch-aggregator`

| Id | Prueba | Cubre |
|----|--------|-------|
| UT-B-1 | Cuenta usuarios distintos por `(day, country_name, platform)` | REQ-B-S3 |
| UT-B-2 | Un usuario con varios `init` en la misma combinación cuenta una vez | supuestos |
| UT-B-3 | Un usuario en dos combinaciones cuenta una vez en cada una | supuestos |
| UT-B-4 | Los límites del día son UTC (eventos a las 23:59:59.999 y a las 00:00:00.000) | supuestos |
| UT-B-5 | Solo contribuyen los eventos `init`; las compras y las partidas se ignoran | supuestos |
| UT-B-6 | Una entrada vacía produce un resultado vacío, no un error | robustez |

### `streaming-aggregator`

| Id | Prueba | Cubre |
|----|--------|-------|
| UT-S-1 | Las compras por minuto se cuentan correctamente | REQ-P-1 |
| UT-S-2 | Los ingresos se suman como un `DECIMAL(38,18)` exacto, sin redondeo (0.1 + 0.2 es 0.3; 0.999 y 12.345 se conservan; ADR 0024) | REQ-P-2 |
| UT-S-3 | Los usuarios distintos por minuto incluyen `init`, los usuarios de compras y los dos jugadores de la partida, con `user-b` contado cuando falta la información posterior a la partida | REQ-P-3 |
| UT-S-4 | Los ingresos por país usan el país del estado | REQ-P-4 |
| UT-S-5 | Una partida cuenta una vez por país de jugador; los jugadores del mismo país cuentan una vez | REQ-P-5 |
| UT-S-6 | Un usuario sin país conocido cuenta en el global y no por país; ningún país sustituto | supuestos |
| UT-S-7 | En el estado de país gana el `init` más reciente | supuestos |
| UT-S-8 | Las entradas del estado expiran después del TTL | supuestos |
| UT-S-9 | Las ventanas usan el tiempo del evento; un evento más allá del watermark configurado se descarta y se cuenta | supuestos |
| UT-S-10 | El valor del watermark viene de la configuración y cambia qué eventos se descartan | supuestos |

## 3. Pruebas de integración de componente

Cada una levanta la infraestructura real que necesita y comprueba la salida observable del módulo.

| Id | Módulo | Prueba | Cubre |
|----|--------|--------|-------|
| IT-G-1 | `generator` | Contra un Kafka real, los eventos aparecen en `game-events`, todos válidos según el schema, con clave `user-id` | REQ-B-K2, REQ-B-K3 |
| IT-G-2 | `generator` | Consumiendo el tópico desde el principio, el primer registro de cada usuario es un `init` (se preserva el orden por partición) | REQ-EVT-2 |
| IT-G-3 | `generator` | El tópico se crea automáticamente cuando no existe | REQ-B-K4 |
| IT-G-4 | `generator` | Kafka no disponible al inicio: el producer reintenta con backoff y se recupera cuando Kafka vuelve | resiliencia |
| IT-N-1 | `normalizer` | Un evento en bruto publicado en `game-events` llega a `game-events-clean` con `platform` en mayúsculas y `country_name` agregado | REQ-SP-2, REQ-SP-3, REQ-SP-6 |
| IT-N-2 | `normalizer` | Un id de país sin mapeo llega sin cambios a `game-events-unknown` con `reason: unmapped-id`, y no a `clean` | REQ-SP-6 |
| IT-N-3 | `normalizer` | Un evento inválido según el schema va a `unknown` con `reason: schema-invalid` | supuestos |
| IT-N-4 | `normalizer` | Los bytes que no son JSON van a `unknown` con `reason: malformed` y la aplicación sigue en marcha | supuestos |
| IT-N-5 | `normalizer` | Ningún evento aparece en los dos tópicos de salida, en un lote mixto de eventos válidos e inválidos | supuestos |
| IT-N-6 | `normalizer` | Después de un reinicio a mitad de un lote no hay duplicados en la salida (exactly-once) | supuestos |
| IT-N-7 | `normalizer` | Con `NORMALIZER_RULES_FILE` y `NORMALIZER_MAPPINGS_DIR`, el servicio usa las reglas montadas (una regla extra con un mapeo nuevo) y un mapeo de países reemplazado | REQ-SP-4, brecha G1 |
| IT-B-1 | `batch-aggregator` | Leyendo de Kafka un conjunto conocido de eventos, la salida Parquet tiene las filas y los valores esperados | REQ-B-S3 |
| IT-B-2 | `batch-aggregator` | Correr el mismo día dos veces deja las mismas filas (sobrescritura de partición, sin duplicados) | supuestos |
| IT-B-3 | `batch-aggregator` | Correr dos días distintos no toca la partición del otro día | supuestos |
| IT-S-1 | `streaming-aggregator` | Eventos conocidos producen las filas globales por minuto esperadas en Parquet | REQ-P-1..3 |
| IT-S-2 | `streaming-aggregator` | Eventos conocidos producen las filas por país y minuto esperadas (ingresos y partidas) | REQ-P-4, REQ-P-5 |
| IT-S-3 | `streaming-aggregator` | Un evento tardío dentro del watermark actualiza su minuto antes de que se cierre; uno más allá se descarta | supuestos |
| IT-S-4 | `streaming-aggregator` | Después de detener y reiniciar desde el checkpoint, el estado de país y la salida están intactos y ningún minuto se duplica | supuestos |
| IT-S-5 | `streaming-aggregator` | Un minuto sin eventos no produce fila | supuestos |
| IT-S-6 | `streaming-aggregator` | En el primer arranque reconstruye el estado de país a partir de los eventos `init` retenidos | supuestos |

## 4. Pruebas de contrato

| Id | Productor -> consumidor | Prueba |
|----|-------------------------|--------|
| CT-1 | `generator` -> `normalizer` | Una muestra grande de eventos generados valida contra `challenge/schemas/` |
| CT-2 | `normalizer` -> jobs de Spark | Todo evento en `game-events-clean` valida contra el schema del evento limpio (`platform` en mayúsculas, `user-id` string, `country_name` presente) |
| CT-3 | `normalizer` | El schema en bruto y el schema limpio solo difieren en los campos que cambian las reglas |
| CT-4 | jobs de Spark -> lectores | Los schemas de la salida Parquet (nombres y tipos de columnas) coinciden con los datasets documentados en `assumptions.md` |

## 5. Pruebas de sistema (punta a punta)

Corren contra el stack completo de `docker compose` desde el módulo [`e2e`](../e2e/README.es.md) (ADR 0023). Los eventos se publican con una entrada fija y luego los resultados se leen de los tópicos y del volumen de Parquet. Las verificaciones que dependen del tiempo usan el tiempo del evento, así que no dependen de esperas de reloj (las pocas esperas fijas se enumeran en el README del módulo).

Sus resultados más recientes están en [`test-report.html`](test-report.html) y [`STATUS.es.md`](STATUS.es.md); este plan dice qué cubre cada prueba, no si pasó.

| Id | Prueba | Cubre | Implementada como |
|----|--------|-------|-------------------|
| E2E-1 | `docker compose up` en un checkout limpio levanta todos los servicios y todos quedan sanos | REQ-DEL-1 | `StackSmokeE2E.e2e1_everyServiceIsUpAndStaysUp` (health check de Kafka; los demás servicios no tienen, así que "en marcha y sin reiniciarse") |
| E2E-2 | Camino feliz: los eventos generados fluyen a `clean`, y los dos datasets Parquet reciben filas dentro de un tiempo acotado | REQ-GEN-4 | `StackSmokeE2E.e2e2_generatedEventsReachBothParquetDatasetsAndTheBatch` |
| E2E-3 | Entrada conocida -> salida esperada exacta: un conjunto fijo de eventos `init`, `match` y de compra produce filas diarias y por minuto calculadas a mano | REQ-B-S3, REQ-P-* | `KnownInputE2E.e2e3_knownInputGivesTheExpectedRows` |
| E2E-4 | Coherencia: para la misma entrada, la suma de las compras y de los ingresos por minuto es igual a los totales calculados de forma independiente a partir de `game-events-clean` | REQ-P-1, REQ-P-2 | `KnownInputE2E.e2e4_perMinuteTotalsEqualTheTotalsFromTheCleanTopic` |
| E2E-5 | Los datos sucios nunca llegan a los informes: los eventos inválidos y sin mapeo inyectados aparecen en `game-events-unknown` y en ninguna salida Parquet | REQ-GEN-3 | `KnownInputE2E.e2e5_dirtyEventsNeverReachTheReports` |
| E2E-6 | Orden: ningún informe cuenta, en los datasets por país, una compra o una partida cuyo usuario no tiene `init` | REQ-EVT-2 | `KnownInputE2E.e2e6_usersWithoutInitAreNotInTheCountryDatasets` |
| E2E-7 | Resiliencia: matar y reiniciar el normalizer y el job de streaming a mitad de la ejecución; la salida final es igual a la de una ejecución sin reinicios | supuestos | `ResilienceE2E.e2e7_killingTheNormalizerAndTheStreamingJobDoesNotChangeTheOutput` (Kafka no se reinicia) |
| E2E-8 | Watermark configurable: con un valor mayor, un evento tardío que antes se descartaba ahora se cuenta | supuestos | `WatermarkE2E.e2e8_aLargerWatermarkCountsTheLateEvent` (dos stacks: 10 s y 300 s) |
| E2E-9 | Camino completo del país: un usuario con `init` en `BR` produce filas etiquetadas `BRAZIL` en los datasets diario, de ingresos y de partidas | REQ-SP-3, REQ-P-4, REQ-P-5 | `KnownInputE2E.e2e9_countryNameIsUsedInEveryDataset` |

Diferencias con el plan de arriba: de E2E-3 a E2E-9 se publican eventos fijos en lugar de usar el generator, para que las filas esperadas se puedan calcular a mano; E2E-6 se comprueba en las salidas (un usuario sin `init` está en las cifras globales y en ninguna fila por país), no inspeccionando el orden de la entrada.

## 6. Verificaciones no funcionales

| Id | Verificación | Cómo |
|----|--------------|------|
| NF-1 | Las dependencias no tienen vulnerabilidades altas ni críticas | OWASP dependency-check, ejecutado por `setup.sh` y por `mvn -Psecurity verify`; falla con CVSS >= 7; no forma parte de la CI (ADR 0015) |
| NF-2 | Los logs son JSON y no contienen datos sensibles | Prueba unitaria del formato del log; revisión |
| NF-3 | Los scripts de shell son `sh` POSIX válido | `shellcheck` en la etapa de lint |
| NF-4 | `setup.sh` es idempotente | Correrlo dos veces a mano; la segunda ejecución no cambia nada y sale con 0 (no corre en la CI) |
| NF-5 | El rendimiento a la tasa por defecto (5000 eventos/s) se mantiene 10 minutos sin lag de consumidor creciente en el normalizer ni en los dos jobs de Spark, y la salida es igual al conteo de entrada | Versión de 60 segundos en el job E2E (`LoadE2E`, corre en la CI); versión de 10 minutos manual antes de la tag final (`-De2e.load.seconds=600`). Solo comprueba el normalizer: todo evento en bruto está en `clean` o en `unknown`. Spark no confirma offsets, así que su lag no se lee, y los conteos en Parquet difieren de la entrada por diseño (los eventos tardíos se descartan) |

## 7. Dónde corre cada capa

| Etapa en la CI | Corre |
|----------------|-------|
| Lint | formato, `shellcheck` |
| Test | `UT`, `CT`, `IT` (Testcontainers necesita Docker en el runner) |
| Build | compilar y empaquetar los jars |
| E2E (job separado, después de Build) | `E2E`, con el stack de Compose: `mvn -pl e2e -am verify -Pe2e` |

El análisis de vulnerabilidades de las dependencias (NF-1) no es una etapa de la CI: corre en `setup.sh` y con `mvn -Psecurity verify` (ADR 0015).

E2E es un job separado porque es lento, y sus pruebas no forman parte del `mvn verify` simple (ADR 0023). Debe pasar antes de crear una tag de nivel.

## 8. Correspondencia con las issues

Cada issue enumera en sus criterios de aceptación los ids `UT`, `IT` y `CT` que debe entregar. Los `E2E-*` los entrega la issue de integración final, con `E2E-1` y `E2E-2` disponibles en cuanto los dos primeros servicios corren en Compose.

## 9. Cómo crear las tags de nivel

Una tag de nivel marca el primer commit en el que ese nivel funciona de punta a punta en el stack de Compose. El job batch de Beginner lee el tópico limpio que produce el normalizer (ADR 0013), así que no puede correr con datos reales antes de que exista el normalizer. Por eso las tags siguen el orden de entrega: `level-2-semi-pro` en el merge del normalizer (funcionan generator y normalizer), `level-1-beginner` en el merge del batch (funcionan generator, normalizer y batch) y `level-3-pro` en el merge final (job de streaming y suite E2E). `level-2-semi-pro` es, por lo tanto, ancestro de `level-1-beginner`: los niveles describen alcance, no cronología.

Las tags las crea el dueño después de los merges, no el trabajo de este repositorio. Busque el commit de merge de cada PR de componente y márquelo en este orden:

```sh
git checkout main && git pull --ff-only
git log --first-parent --oneline          # busque el commit de merge de cada PR de componente

# 1. Semi-Pro: generator y normalizer funcionan de punta a punta
git tag -a level-2-semi-pro <merge-commit-of-the-normalizer-PR> -m "Level 2: Kafka Streams data quality"
# 2. Beginner: el job batch diario, que lee la salida del normalizer
git tag -a level-1-beginner <merge-commit-of-the-batch-aggregator-PR> -m "Level 1: generator and daily batch"
# 3. Pro: el job de streaming y la integración final (suite E2E, README, ADR)
git tag -a level-3-pro <merge-commit-of-the-final-PR> -m "Level 3: Spark Streaming minute aggregations"

git push origin level-2-semi-pro level-1-beginner level-3-pro
```

Antes de crear la tag, corra las verificaciones de ese punto del historial. La suite E2E solo forma parte del último.

## 10. Informe de pruebas

[`test-report.html`](test-report.html) enumera cada método de prueba encontrado en el código con su resultado tomado de los informes XML de Maven. Lo genera [`scripts/TestReport.java`](../scripts/TestReport.java), un programa Java de un solo archivo (no necesita otro runtime):

```sh
# a partir de una ejecución local (resultados tomados como actuales)
mvn verify
java scripts/TestReport.java docs/test-report.html

# a partir de la CI de un commit, con resultados de integración y E2E, sin correr nada pesado en local
gh run download <run-id> -n test-reports -D /tmp/reports      # informes unitarios y de integración
gh run download <run-id> -n e2e-logs -D /tmp/reports/e2e/target   # informes del E2E (el artefacto tiene raíz en e2e/target)
java scripts/TestReport.java docs/test-report.html /tmp/reports@<commit-the-run-tested>
```

Un resultado está **desactualizado** cuando el código que ejercita cambió entre el commit en el que corrieron las pruebas y el commit actual.

## 11. Revisión de QA del 2026-11-24

Una revisión de QA sénior de la lista de pruebas buscó pruebas que faltaban. Lo que encontró, y qué pasó con cada punto:

| Prioridad | Prueba que falta | Por qué importa | Estado |
|-----------|------------------|-----------------|--------|
| P0 | Pruebas de regresión para los bugs de arranque y de apagado | normalizer antes de su tópico, salida del normalizer en ERROR, streaming sin su tópico, flush del generator en SIGTERM | Hecho en parte: `GracefulStop` y `FatalErrorPolicy` tienen pruebas unitarias; el orden de arranque todavía necesita Docker |
| P0 | Números en la configuración del generator | NaN e Infinity pasaban la protección de la tasa; la semilla y el máximo de usuarios se saturaban | Hecho: los números se interpretan de forma estricta (bug corregido) |
| P0 | Un evento con fecha futura envenena el watermark | un evento en el año 2100 mueve el watermark y los eventos normales siguientes se descartan como tardíos | Abierto: necesita una regla de producto sobre cuánto puede alejarse del reloj el tiempo de un evento |
| P0 | Nueva ejecución de un día cuyos eventos ya no están; primera ejecución de un día vacío | la partición anterior se quedaba; una primera ejecución fallaba con `UNABLE_TO_INFER_SCHEMA` | Hecho: dos bugs encontrados por pruebas que fallaban, corregidos |
| P1 | Dos ejecuciones del batch del mismo día a la vez | condición de carrera en la sobrescritura de la partición | Abierto |
| P1 | Dos partidas de los mismos jugadores en el mismo milisegundo; una partida contra sí mismo | la clave de la partida es `time\|a\|b` | Hecho: partida contra sí mismo probada; la colisión es un límite documentado (no hay id de partida en el schema) |
| P1 | Reinicio del broker de Kafka, partición de red | la suite E2E solo mata el normalizer y el job de streaming | Abierto: necesita Docker |
| P1 | Dos instancias del normalizer; SIGKILL en un lote grande | exactly-once solo se probó con una instancia y pocos datos | Abierto: necesita Docker |
| P1 | Datos hostiles y de límite | límites de longitud, unicode, enteros enormes, claves duplicadas, payloads de 1 MB, bytes aleatorios | Hecho a nivel unitario (validador y normalizer, 3.000 payloads aleatorios); no a través de un Kafka real |
| P2 | Pruebas diferenciales y metamórficas de las agregaciones | un modelo de referencia frente a Spark sobre streams aleatorios | Hecho: batch y streaming, semillas fijas; ningún defecto encontrado |
| P2 | Carga y larga duración | NF-5 a 5000 eventos/s durante una hora o más | Hecho en parte: NF-5 pasó durante 60 s en la CI; ninguna prueba de larga duración |
| P2 | Calidad de la suite de pruebas | pruebas de mutación, las clases `Main`, pausas fijas | Abierto, salvo algunas verificaciones de mutación puntuales |
