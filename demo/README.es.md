# Videos de demostración

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** evaluadores · **Responde:** qué muestran los videos de demostración y cómo grabarlos

Scripts que graban videos cortos y con subtítulos del pipeline para quien solo los va a mirar: un video por componente y uno del sistema completo. Los videos publicados están en el repositorio en [`videos/`](videos/); las salidas de trabajo de una grabación (`out/`) las ignora git. Los subtítulos de los videos están en inglés.

## Los videos

Los videos del repositorio se grabaron el 2026-11-29. Haga clic en un archivo para verlo.

| # | Video | Comando | Qué muestra |
|---|-------|---------|-------------|
| 1 | [`01-generator.mp4`](videos/01-generator.mp4) | `demo/record.sh generator` | Eventos publicados en `game-events`: todo usuario empieza con `init`, clave por id de usuario, tasa constante, logs de progreso en JSON |
| 2 | [`02-normalizer.mp4`](videos/02-normalizer.mp4) | `demo/record.sh normalizer` | Eventos válidos y sucios escritos a mano: `country_name` agregado, mayúsculas, id numérico a string; eventos `schema-invalid`, `unmapped-id` y `malformed` en `game-events-unknown` con su header `reason` |
| 3 | [`03-batch.mp4`](videos/03-batch.mp4) | `demo/record.sh batch` | El job diario de Spark sobre una entrada conocida: usuarios distintos por país y plataforma iguales al cálculo a mano, y un día sin eventos |
| 4 | [`04-streaming.mp4`](videos/04-streaming.mp4) | `demo/record.sh streaming` | El job por minuto sobre una entrada conocida: compras, ingresos, usuarios distintos, ingresos y partidas por país; un usuario sin `init` no tiene fila por país; un evento tardío se descarta |
| 5 | [`05-system.mp4`](videos/05-system.mp4) | `demo/record.sh system` | Todo a la vez, con el generator como única fuente; uso de recursos de los contenedores; el normalizer y el job de streaming matados y reiniciados (clean + unknown igual al bruto); el batch diario de hoy |

`demo/record.sh` sin argumento graba los cinco, uno tras otro. Cada video abre con una pantalla de título (qué hace el componente, dónde está en el flujo de datos) y las especificaciones de la máquina que lo ejecutó, y cierra con un resumen.

## Qué es real y qué no

Los comandos corren de verdad sobre un stack real de Docker Compose, y cada línea del video es salida de esos comandos (mensajes de Kafka, filas Parquet leídas con DuckDB, estadísticas de los contenedores). No es una grabación de pantalla: la salida se registra con marcas de tiempo en un archivo cast (`demo/out/<name>.cast.tsv`) y se reproduce en una página renderizada como video, así que las esperas se acortan y cada bloque se mantiene lo suficiente para leerlo. El reloj en pantalla muestra el tiempo transcurrido **real**. Solo los subtítulos (qué mirar, y los valores esperados calculados a mano para la entrada conocida) están escritos a mano.

La escala es pequeña a propósito (el portátil en el que se hizo se sobrecarga con facilidad): 3 particiones, 20 eventos/s (50 en el video 5), los límites ligeros de CPU y memoria de la suite E2E, un stack a la vez, eliminado con sus volúmenes al final de cada escenario. El objetivo de 5000 eventos/s **no** se muestra. En el video 5 el watermark del streaming es de 20 s en lugar de 120 s, para que las primeras filas aparezcan en minutos; la pantalla de título lo dice.

## Cómo grabarlos

Necesita Docker con el plugin compose, Node 18+ y `ffmpeg`, además de los jars de los módulos (las imágenes se construyen a partir de ellos). El script instala Playwright en `demo/node_modules` (ignorado por git). Los archivos Parquet se leen con la imagen `duckdb/duckdb`, que se descarga en el primer uso.

```sh
mvn -B package -DskipTests      # construye los jars de los módulos
demo/record.sh                  # todos los videos, en demo/out/<scenario>.mp4 (y .webm)
demo/record.sh normalizer       # o uno: generator | normalizer | batch | streaming | system
cp demo/out/*.mp4 demo/videos/  # para publicar una grabación nueva: reemplaza los videos del repositorio
```

Mantenga baja la carga: no corra otros contenedores pesados al mismo tiempo.

## Archivos

| Ruta | Papel |
|------|-------|
| `record.sh` | Punto de entrada: comprueba las herramientas y los jars, corre un escenario, renderiza su video |
| `scenarios/*.sh` | Un script por video: títulos, subtítulos y los comandos reales |
| `lib/cast.sh` | Utilidades: perfil ligero, levantar y bajar el stack, producer y consumer de Kafka, DuckDB sobre el volumen de Parquet, registros del cast |
| `render.js`, `page.html` | Convierten un cast en video (Playwright y `ffmpeg`) |
| `data/` | La entrada conocida: los mismos eventos y resultados calculados a mano que `e2e/` (`KnownScenario`) |
| `videos/` | Los videos publicados (`.mp4`), en el repositorio |
| `out/` | Casts, logs y videos de la última grabación (ignorados por git) |

## Video anterior

`e2e-demo.mp4` (si existe en su copia) es una reproducción de 90 segundos de una ejecución de la suite E2E que pasó, hecha con herramientas fuera del repositorio (`~/projects/e2e-demo-tools`, ver [`docs/STATUS.md`](../docs/STATUS.es.md)). Los scripts de arriba no lo reemplazan: muestran los propios componentes.
