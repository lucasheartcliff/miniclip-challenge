# Benchmarks

[English](benchmarks.md) · [Português](benchmarks.pt-BR.md) · **Español**

> **Para:** evaluadores, operadores · **Responde:** qué se midió, en qué máquina, con qué configuración, y qué no se midió

Cada número de abajo se midió en la máquina descrita aquí. Los resultados en otro hardware serán distintos; cuando eso ocurra, vuelva a correr los comandos y actualice este archivo (con la nueva máquina).

## Máquina

| Elemento | Valor |
|----------|-------|
| CPU | Intel Core i7-13650HX, 10 núcleos / 20 hilos, 24 MiB de L3 |
| Memoria | unos 7,6 GiB visibles para el entorno (VM de WSL2), 2 GiB de swap |
| SO | Ubuntu 24.04.4 LTS en WSL2 (kernel 6.6.87.2-microsoft-standard-WSL2), x86_64, host Windows |
| Docker | Docker Desktop, engine 29.5.2, 20 CPU y 8 GB disponibles para los contenedores |
| Java / Maven | OpenJDK 21.0.2, Maven 3.9.9 |
| Disco | ext4 en un disco virtual (1 TB, 60 GB usados) |

Advertencias: la máquina tiene una CPU de portátil que corre todo en una VM de WSL2 y además corría contenedores ajenos durante las mediciones, así que las cifras tienen ruido y una ejecución limpia puede ser más rápida. Kafka, el generator, el normalizer y los jobs de Spark compartieron los mismos 20 hilos y 8 GB. Son ejecuciones únicas, no promedios.

## Resultados

| Qué | Configuración | Resultado | Cómo se midió |
|-----|---------------|-----------|---------------|
| Rendimiento del generator | `generator` + Kafka de nodo único en Compose, objetivo de 5000 eventos/s, 6 particiones | unos 4.800 eventos/s enviados, `failed` se mantiene en 0 | contador `sent` del log `progress` a lo largo de 10 s |
| El generator sobrevive a una caída de Kafka | Kafka detenido 25 s y luego iniciado | `failed` se mantiene en 0, el envío se reanuda | log `progress` antes y después |
| El normalizer da abasto | generator a 5000 eventos/s, luego detenido | 347.955 eventos en `game-events`, 347.955 en `game-events-clean`, lag de consumidor 0 | offsets finales de los tópicos, contador de progreso del `normalizer` y `kafka-consumer-groups` |
| Job batch | 216.899 eventos limpios (alrededor de 1 minuto de salida del generator), Spark en modo local en un contenedor | 40 filas en unos 10 s, 17.667 usuarios distintos en total, igual a un recálculo independiente en Python | log `done` del job y un script aparte sobre el tópico |
| Corrección del job de streaming | Stack ligero: generator a 100 eventos/s (parte muy tardía 0), 2 particiones de Kafka, unos 6 minutos; después 413.301 eventos reprocesados desde el offset más antiguo | 9 minutos cerrados: todas las filas de `minute_global` y `minute_by_country` (180) iguales a un recálculo independiente en Python (compras, ingresos decimales, usuarios distintos, partidas por país) | stack de `docker compose`; tópico exportado con `kafka-console-consumer`, Parquet copiado fuera del volumen, comparado solo en los minutos que Spark había emitido |
| Vaciado del backlog por el job de streaming | 413.301 eventos ya en `game-events-clean` (generator a unos 2000 eventos/s durante unos 3,5 minutos), job iniciado desde un checkpoint limpio, `local[2]`, límite de 2 CPU y 1,5 GB, 8 particiones de shuffle, trigger de 10 s | todo el backlog en un micro-batch: `minute_global` listo 16 s después de iniciar la consulta (unos 25.000 eventos/s), `minute_by_country` listo 36 s después (unos 11.500 eventos/s, 1.239.903 filas después de dividir la partida por jugador); las dos consultas comparten las mismas 2 CPU | líneas del log `progress` y horas de `query started` |
| CPU del job de streaming inactivo | mismo contenedor, sin eventos nuevos | alrededor del 0,5 % de una CPU con 8 particiones de shuffle; alrededor del 200 % (todo el límite) con el valor por defecto de Spark, 200 | `docker stats --no-stream`, el mismo job antes y después del ajuste |
| Latencia del job de streaming | ejecución en vivo a 100 eventos/s, 200 particiones de shuffle | la fila de un minuto aparece de 152 a 169 s después del final de ese minuto: el watermark de 120 s más 30 a 50 s de trigger y de tiempo de batch | hora de modificación de los archivos Parquet frente al final del minuto |

## Configuración de las ejecuciones de streaming

- `JAVA_VERSION=21 KAFKA_PARTITIONS=2 GENERATOR_VERY_LATE_SHARE=0`; `GENERATOR_EVENTS_PER_SECOND=100` para las ejecuciones de corrección y latencia, `2000` para llenar el backlog.
- Límites de Compose tal como están en el repositorio: Kafka 1,5 CPU y 1 GB, generator 0,5 CPU y 384 MB, normalizer 1 CPU y 768 MB, streaming-aggregator 2 CPU y 1,5 GB (`-Xmx768m`, `local[2]`).
- Watermark de 120 s, trigger de 10 s. Cada cifra es una ejecución en un portátil que también corría contenedores ajenos, así que tome los números como un orden de magnitud.
- La CPU del job de streaming inactivo la descubrió este benchmark: con el valor por defecto de 200 particiones de shuffle, `minute_by_country` tenía 134 entradas (archivos Parquet diminutos) después de vaciar el backlog, y 15 con 8 particiones.
- La primera ejecución de corrección (100 eventos/s, 39.377 eventos, 5 minutos cerrados) mostró 2 diferencias por país de una partida en el primer minuto: un `init` y una partida en el mismo milisegundo. Se corrigieron tratando primero el `init`, y el reprocesamiento de arriba es la nueva verificación.
- Memoria vista en `docker stats`: streaming-aggregator de 0,7 a 1,0 GB, Kafka unos 0,55 a 0,7 GB, normalizer unos 0,14 GB, generator unos 0,1 GB.

## Ejecución E2E, perfil de recursos ligero

Una ejecución completa de las cuatro clases E2E el 2026-11-24, en la máquina de arriba, con el perfil ligero del E2E: Kafka 1 CPU y 768 MB, normalizer 0,5 CPU y 512 MB, job de streaming 1 CPU y 1,25 GB con Spark `local[1]` y 4 particiones de shuffle, generator 0,25 CPU y 256 MB, job batch 1 CPU y 1,25 GB; 3 particiones, generator a 20 eventos/s; la JVM de prueba limitada a 512 MB. La prueba de carga de 5000 eventos/s (NF-5) no formó parte de ella.

| Resultado | Valor |
|-----------|-------|
| Pruebas | 9 de 9 pasaron (E2E-1 a E2E-9) |
| Tiempo total de la ejecución | 5 min 58 s: `KnownInputE2E` 64 s, `StackSmokeE2E` 89 s, `WatermarkE2E` 90 s, `ResilienceE2E` 110 s |

Picos muestreados con `docker stats` cada 10 s (69 muestras; un pico más corto puede pasar inadvertido). La CPU es un porcentaje de un núcleo, así que 104 % es alrededor de un núcleo:

| Servicio | Pico de CPU | Pico de memoria |
|----------|-------------|-----------------|
| kafka | 104 % | 450 MiB |
| streaming-aggregator | 104 % | 557 MiB |
| batch-aggregator (ejecutado bajo demanda) | 99 % | 376 MiB |
| normalizer | 50 % | 123 MiB |
| generator | 24 % | 72 MiB |

Ejecución única en un portátil compartido. La misma suite con los límites por defecto (más pesados) no se midió, porque dejaba la máquina demasiado lenta para usarla.

## NF-5 en la CI, runner alojado por GitHub

La prueba de carga de la suite E2E (`LoadE2E`, NF-5) en GitHub Actions, ejecución de CI `45741205167` para el commit `62225eb`. Corrió el 2026-11-26.

| Máquina | Valor |
|---------|-------|
| Runner | `ubuntu-latest` alojado por GitHub, imagen `ubuntu-26.04` versión 20261122.9.1, un runner estándar de un repositorio privado |
| Memoria | 7.931 MB, según informó Docker a Testcontainers |
| CPU | 2 vCPU, según la documentación de GitHub para ese tamaño de runner. No medido |
| Java | 21.0.2, de `.tool-versions` |

La prueba hace lo siguiente:
- levanta Kafka, el generator, el normalizer y el job de streaming con los límites ligeros del E2E (ver `Stack.java` en `e2e/`), con 6 particiones y el generator configurado a 5000 eventos/s;
- lo deja correr 60 s y detiene el generator;
- comprueba que todo evento de `game-events` llega a `game-events-clean` o a `game-events-unknown`, y que ninguno es unknown.

| Resultado | Valor |
|-----------|-------|
| Desenlace | pasó: todos los eventos en bruto se enrutaron, ninguno a `unknown` |
| Tiempo de la prueba | 86,9 s, incluidos el arranque, los 60 s de carga y el vaciado |
| Eventos producidos y la tasa que alcanzó el generator | la prueba no los registró |

Es una ejecución única en un runner de CI compartido, así que tómela como una comprobación de que el pipeline da abasto durante 60 s, no como una medición de rendimiento.

## Todavía sin medir

- Carga sostenida durante 10 minutos (NF-5 en el [plan de pruebas](test-plan.es.md)), y la tasa que el generator alcanza realmente en la CI.
- El job de streaming bajo una carga en vivo sostenida por encima de 100 eventos/s (por encima de eso solo se midió el vaciado del backlog), y su latencia con 8 particiones de shuffle.
- El comportamiento en más de una máquina o con el broker de Kafka en hardware separado.
