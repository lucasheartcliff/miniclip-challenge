# e2e

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** desarrolladores · **Responde:** qué comprueba la suite de punta a punta, cómo ejecutarla y qué encontraron sus ejecuciones

Pruebas de punta a punta de todo el pipeline sobre el `docker-compose.yml` real.

**Estado: E2E-1 a E2E-9 pasan en local; en el runner de GitHub (2026-11-25) pasan las 10, NF-5 (5000 eventos/s) incluida. La primera ejecución en la CI falló en E2E-8 por una suposición de tiempo, ya corregida (ver Esperas).** La suite corrió el 2026-11-24 con un perfil de recursos ligero (ver `docs/benchmarks.md` para la máquina): una ejecución completa de las cuatro clases pasó 9 de 9 pruebas en 5 min 58 s. Ejecuciones anteriores de la misma suite habían fallado, y cada fallo fue un defecto real que se corrigió (enumerados abajo). Un video de demostración de esa ejecución se hizo con las herramientas de `~/projects/e2e-demo-tools` (fuera del repositorio). Ver [`docs/STATUS.md`](../docs/STATUS.es.md).

## Cómo funciona

- El `ComposeContainer` de Testcontainers (versión del BOM del POM padre) levanta el archivo compose real en modo local: la CLI de Docker del host construye las imágenes a partir de los jars de los módulos y corre los servicios. Cada clase de prueba levanta su propio stack y elimina sus volúmenes al final (`down -v`), así que las clases no ven los datos de las demás.
- Las pruebas publican eventos conocidos en `game-events` con un producer de Kafka en el host (`localhost:29092`, el listener EXTERNAL, solo loopback) y leen de vuelta `game-events-clean` y `game-events-unknown`.
- La salida Parquet se copia fuera del volumen con `docker compose cp streaming-aggregator:/data/output ...` y se lee con Spark en modo local dentro de la JVM de prueba. La copia se repite hasta que existen las filas esperadas (una copia tomada mientras el job escribe puede ser incoherente; el polling reintenta).
- Todo lo demás que necesitan los escenarios (matar e iniciar servicios, correr el job batch, guardar logs) es un comando `docker compose -p miniclip-e2e ...` simple, porque `ComposeContainer` solo inicia y detiene.
- Las comprobaciones usan el **tiempo del evento**: los eventos llevan timestamps fijos de 2026, y un evento final mucho posterior cierra los minutos bajo prueba. Las pruebas no esperan minutos de reloj. Las únicas esperas fijas se enumeran en "Esperas" abajo.
- Escala pequeña: 3 particiones, generator a 20 eventos/s (5000 solo en la prueba de carga), trigger de streaming de 2 s, los límites de memoria y CPU del archivo compose.
- El módulo no depende de los demás módulos: solo habla con Kafka y con los archivos Parquet.

## Ejecutar

Necesita Docker con el plugin `docker compose`, Java 21 y Maven (`./setup.sh` instala los runtimes). Los jars de los módulos deben existir antes, porque el archivo compose construye sus imágenes a partir de ellos.

```sh
mvn -B -ntp package -DskipTests          # construye los jars que necesitan las imágenes (grandes: incluyen Spark)
mvn -B -ntp -pl e2e -am verify -Pe2e     # corre las pruebas E2E
```

`-am` solo agrega el POM padre (este módulo no depende de ningún otro), así que no corren pruebas de otros módulos. El `mvn verify` simple no corre estas pruebas: sus nombres terminan en `E2E`, que Surefire y Failsafe no seleccionan, y solo el profile `e2e` incluye `**/*E2E.java`.

`JAVA_VERSION` se lee del entorno, o de `.tool-versions` a través de `scripts/java-version.sh` (el archivo compose lo exige). Los logs de todos los servicios de todas las clases se guardan en `e2e/target/e2e-logs/<class-stack>.log`.

| Propiedad | Por defecto | Significado |
|-----------|-------------|-------------|
| `-De2e.load.seconds=600` | 60 | Duración de la verificación de carga (NF-5); use 600 a mano antes de la tag final |

## Pruebas

| Id | Prueba | Clase y método | Estado |
|----|--------|----------------|--------|
| E2E-1 | Todos los servicios están en marcha, el broker sano, ningún contenedor se reinició | `StackSmokeE2E.e2e1_everyServiceIsUpAndStaysUp` | pasó (2026-11-24) |
| E2E-2 | Los eventos generados llegan a `clean`, los dos datasets por minuto reciben filas, el batch diario de hoy los lee | `StackSmokeE2E.e2e2_generatedEventsReachBothParquetDatasetsAndTheBatch` | pasó (2026-11-24) |
| E2E-3 | Una entrada conocida da las filas diarias y por minuto calculadas a mano | `KnownInputE2E.e2e3_knownInputGivesTheExpectedRows` | pasó (2026-11-24) |
| E2E-4 | Las compras y los ingresos por minuto son iguales a los totales calculados a partir de `game-events-clean` | `KnownInputE2E.e2e4_perMinuteTotalsEqualTheTotalsFromTheCleanTopic` | pasó (2026-11-24) |
| E2E-5 | Los eventos inválidos según el schema, sin mapeo y malformados están en `game-events-unknown` con su motivo y en ningún informe | `KnownInputE2E.e2e5_dirtyEventsNeverReachTheReports` | pasó (2026-11-24) |
| E2E-6 | Un usuario sin `init` cuenta en el global y en ninguna fila por país | `KnownInputE2E.e2e6_usersWithoutInitAreNotInTheCountryDatasets` | pasó (2026-11-24) |
| E2E-7 | Normalizer y job de streaming matados a mitad de la ejecución: la salida es igual a la de la ejecución sin reinicios, sin duplicados en `clean` | `ResilienceE2E.e2e7_killingTheNormalizerAndTheStreamingJobDoesNotChangeTheOutput` | pasó (2026-11-24) |
| E2E-8 | Un watermark mayor cuenta un evento tardío que uno pequeño descarta (dos stacks, 10 s y 300 s) | `WatermarkE2E.e2e8_aLargerWatermarkCountsTheLateEvent` | pasó (2026-11-24) |
| E2E-9 | Un usuario con `init` en `BR` aparece como `BRAZIL` en los datasets diario, de ingresos y de partidas | `KnownInputE2E.e2e9_countryNameIsUsedInEveryDataset` | pasó (2026-11-24) |
| NF-5 | Carga a 5000 eventos/s: el normalizer enruta todos los eventos de entrada | `LoadE2E.nf5_theNormalizerRoutesEveryEventOfTheLoad` | pasó en el runner de GitHub (2026-11-25, 60 s), nunca se corrió en local |

La entrada calculada a mano y las filas esperadas están documentadas en el Javadoc de [`KnownScenario`](src/test/java/com/miniclip/challenge/e2e/KnownScenario.java).

## Qué no se cubre, y por qué

- **"Sano" de E2E-1**: solo Kafka tiene health check en `docker-compose.yml`. Para los demás servicios la prueba comprueba "en marcha y sin reiniciarse"; su funcionamiento lo demuestra E2E-2. Agregarles health checks sería un cambio del archivo compose fuera de esta issue.
- **Texto "los dos datasets Parquet" de E2E-2**: la prueba comprueba los dos datasets por minuto del stream y, después de correr el job batch de hoy, el dataset diario.
- **E2E-3 y E2E-9 sobre la salida del generator**: usan eventos fijos publicados, no la salida del generator, para que las filas esperadas se puedan calcular a mano. La validez del generator la cubren las pruebas de `generator` y E2E-2.
- **NF-5, lag del job de streaming**: Spark Structured Streaming no confirma offsets en un grupo de consumidores, así que Kafka no tiene lag que leer de él. La prueba comprueba el normalizer (todo evento en bruto está en `clean` o en `unknown`, y ninguno en `unknown`). No se implementó una comprobación de que los conteos de filas en Parquet igualen la entrada: el generator envía eventos tardíos que el job de streaming descarta por diseño, así que la igualdad no se cumple.
- **NF-5, job batch**: no forma parte de la prueba de carga.
- **E2E-7, reinicio de Kafka**: no se cubre; solo se matan el normalizer y el job de streaming.

## Esperas

Donde existe una señal, las pruebas hacen polling con timeout (`Wait.until`). Quedan esperas fijas en dos lugares: una ventana de 20 s en E2E-1 para que un bucle de caídas aparezca en el conteo de reinicios, y la duración de la carga en NF-5. E2E-8 hacía una pausa de 10 s para que el evento tardío lo leyera un micro-batch posterior al que movió el watermark; en el runner de GitHub el job de Spark todavía estaba arrancando a los 10 s, un batch leyó los dos eventos y el tardío se contó. Ahora espera a que el propio log de progreso del job (escrito al final de cada batch) muestre que los eventos anteriores se leyeron.

## Qué encontraron las ejecuciones reales

Las primeras ejecuciones de esta suite encontraron defectos, todos corregidos. La mayoría estaban en la suite; tres estaban en el producto:

- **Suite:** Testcontainers le da al proyecto de Compose un sufijo aleatorio (las utilidades usaban un nombre fijo y no encontraban nada); una carpeta Parquet todavía sin archivos lanza una `AnalysisException` de Spark, que no es una `RuntimeException` y escapaba del reintento; y un dataset de streaming copiado no se podía leer en el host, porque el log `_spark_metadata` del sink de archivos enumera las rutas absolutas **del contenedor**, así que Spark no encontraba ninguno de los archivos (ahora el log se elimina de la copia desechable antes de leer).
- **Producto, arranque en frío (E2E-1 y E2E-2):** el normalizer arrancaba antes de que el generator hubiera creado `game-events`, pasaba a `ERROR` (`MissingSourceTopic`) y seguía vivo sin hacer nada, así que Docker nunca lo reiniciaba; y el job de streaming se caía cuando `game-events-clean` todavía no existía. Los dos esperan ahora a su tópico de origen, y el normalizer sale ante un error fatal para que Docker lo reinicie.

## Uso de recursos

La suite usa un perfil ligero a propósito (el portátil en el que se escribió se sobrecarga con facilidad): límites pequeños de CPU y memoria por servicio (ver `Stack.java`), Spark en `local[1]`, 4 particiones de shuffle y una JVM de prueba de 512 MB. Los picos medidos durante la ejecución que pasó están en [`docs/benchmarks.md`](../docs/benchmarks.es.md). Corra una clase a la vez con `-Dit.test=<Class>`; omita `LoadE2E` salvo que la máquina esté libre.
