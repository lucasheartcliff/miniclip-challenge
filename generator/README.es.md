# generator

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** desarrolladores, operadores · **Responde:** qué simula el generator y cómo ejecutarlo y configurarlo

Simula el servidor del juego 8ballpool y publica los eventos en Kafka. Corre como servicio propio en Docker Compose.

## Cómo funciona

`GameSimulator.next()` devuelve un `ScheduledEvent`: el evento y cuánto esperar antes de enviarlo. El `time` del evento es cuándo ocurrió (tomado del `Clock` inyectado), así que un evento retrasado llega tarde y muestra el efecto del watermark del streaming.

| Regla | Cómo se garantiza |
|-------|-------------------|
| El primer evento de un usuario es `init` | Las compras y las partidas solo eligen usuarios de un grupo que llenan los eventos `init` |
| `init` se envía antes que cualquier otro evento del usuario | `init` nunca se retrasa; solo las compras y las partidas pueden llegar tarde |
| Una partida es entre dos usuarios distintos | El segundo jugador se sortea hasta que es distinto del primero |
| Los eventos validan contra `challenge/schemas/` | Lo comprueba una prueba sobre 20.000 eventos |
| Misma semilla, mismos eventos | Un único `Random` con la semilla de `GeneratorConfig.seed` |

## Configuración (`GeneratorConfig`)

| Ajuste | Por defecto | Significado |
|--------|-------------|-------------|
| `seed` | 42 | Semilla del generador aleatorio |
| `initShare` / `purchaseShare` | 0.10 / 0.15 | Parte de `init` y de compras; el resto (0.75) son partidas |
| `reinitShare` | 0.20 | Parte de los eventos `init` de usuarios que ya abrieron la app |
| `missingSecondPlayerInfoShare` | 0.10 | Parte de las partidas sin `user-b-postmatch-info` |
| `maxUsers` | 100.000 | Tamaño del grupo de usuarios |
| `countries` | 20 códigos | Códigos ISO 3166-1 alpha-2 (validados) |
| `platforms` | `android`, `ios` | En minúsculas a propósito: el normalizer los pasa a mayúsculas |
| `late.*` | 3 % tardíos (5 a 90 s), 0,5 % muy tardíos (121 a 300 s) | Los tardíos llegan dentro del watermark por defecto de 2 minutos y se corrigen; los muy tardíos llegan más allá y se descartan |

Si se cambia el watermark, ajuste los rangos de retraso en consecuencia. Una configuración inválida falla en la construcción con un mensaje claro.

## Correr las pruebas

```sh
mvn verify -pl common,generator
```

## Servicio

```sh
./setup.sh                      # fija JAVA_VERSION en .env
mvn -B package -DskipTests      # construye generator/target/generator-*.jar
docker compose up -d --build kafka generator
docker compose logs -f generator
```

Los logs son JSON, una línea por evento de interés; cada 10 s una línea `progress` lleva los contadores `sent` y `failed`.

| Variable de entorno | Por defecto | Significado |
|---------------------|-------------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` en Compose) | Dirección de Kafka |
| `GENERATOR_TOPIC` | `game-events` | Tópico de destino, creado en el primer uso |
| `GENERATOR_EVENTS_PER_SECOND` | 5000 | Tasa objetivo (ADR 0007) |
| `GENERATOR_SEED` | 42 | Semilla de la simulación |
| `GENERATOR_MAX_USERS` | 100000 | Tamaño del grupo de usuarios |
| `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | 0.03, 0.005 | Parte de eventos tardíos y muy tardíos |

Cómo envía: el producer es idempotente (`acks=all`), agrupa (`linger.ms=5`, 64 KB) y comprime (`lz4`); la clave es el id del usuario (`user-a` en una partida), así que los eventos de un usuario quedan en una partición, en orden. Un evento retrasado se programa y se envía después desde el mismo producer; al apagarse, los eventos retrasados que siguen esperando se envían enseguida, no se descartan. Al arrancar, el servicio espera a Kafka con backoff exponencial (0,5 s que se duplican hasta 10 s, 60 intentos), así que puede arrancar antes que el broker. El bucle de la tasa envía en ticks de 10 ms, así que 5000 eventos/s son 50 eventos por tick.

## Pruebas

```sh
mvn verify -pl common,generator      # pruebas unitarias, luego pruebas de integración contra un Kafka real (necesita Docker)
```
