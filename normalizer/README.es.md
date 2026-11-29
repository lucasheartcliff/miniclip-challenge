# normalizer

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** desarrolladores, operadores · **Responde:** cómo funciona el paso de calidad de datos, cómo configurarlo y cómo extender sus reglas

Componente de calidad de datos, una aplicación de Kafka Streams. Lee `game-events`, aplica las reglas (abajo) y escribe cada evento exactamente en un tópico:

| Tópico | Contenido |
|--------|-----------|
| `game-events-clean` | El evento después de aplicar todas las reglas |
| `game-events-unknown` | El evento **sin cambios**, con un header `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed` (bytes que no son JSON) o `processing-error` (un error inesperado durante el procesamiento; el evento se conserva para que un registro malo no detenga la aplicación) |

Los valores se leen como bytes en bruto, así que un payload que no es JSON se enruta como `malformed` y nunca detiene la aplicación. El procesamiento es exactly-once (`exactly_once_v2`), así que un reinicio no duplica eventos. La clave de Kafka se conserva.

## Servicio

```sh
docker compose up -d --build kafka generator normalizer
docker compose logs -f normalizer     # líneas JSON; "progress" lleva los contadores clean y unknown.<reason>
```

| Variable de entorno | Por defecto | Significado |
|---------------------|-------------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` en Compose) | Dirección de Kafka |
| `NORMALIZER_RAW_TOPIC` / `_CLEAN_TOPIC` / `_UNKNOWN_TOPIC` | los tres nombres de arriba | Tópicos |
| `NORMALIZER_STREAM_THREADS` | 6 | Stream threads; como mucho uno por partición es útil |
| `NORMALIZER_RULES_FILE` | sin definir: el `quality-rules.json` entregado | Un archivo de reglas que reemplaza las reglas entregadas |
| `NORMALIZER_MAPPINGS_DIR` | sin definir: los mapeos entregados | Un directorio cuyos archivos `<name>.csv` agregan un mapeo o reemplazan el entregado con el mismo nombre |

### Reglas y mapeos en el despliegue

Las reglas y los mapeos se pueden cambiar sin reconstruir la imagen ([ADR 0026](../docs/adr/0026-rules-and-mappings-mounted-at-deploy-time.es.md)):

```sh
mkdir -p config/normalizer/mappings
cp normalizer/src/main/resources/quality-rules.json config/normalizer/   # luego edítelo
cp normalizer/src/main/resources/mappings/countries.csv config/normalizer/mappings/   # opcional
docker compose -f docker-compose.yml -f compose.custom-rules.yml up -d --build normalizer
```

Los archivos se leen una vez al arrancar, así que reinicie el normalizer después de un cambio; el cambio se aplica a los eventos procesados después del reinicio. Un archivo que falta, una regla o un mapeo inválido, un mapeo que nadie proporciona o unas reglas que rompen el contrato con los jobs de Spark (ver abajo) detienen el servicio con un mensaje. La línea de log `starting` dice de dónde vinieron las reglas y los mapeos (`image` o la ruta).

Medido en Compose con el generator a 5000 eventos/s: 347.955 eventos de entrada, 347.955 en `game-events-clean`, lag de consumidor 0.

## Reglas

Las reglas viven en [`quality-rules.json`](src/main/resources/quality-rules.json) y se ejecutan en el orden del archivo:

```json
{ "field": "platform", "events": ["init"], "transformation": "uppercase", "new-field": false },
{ "field": "country", "events": ["init"], "transformation": "map-id", "mapping": "countries",
  "new-field": true, "target": "country_name" }
```

| Clave | Significado |
|-------|-------------|
| `input` | Opcional. `field` (por defecto): la transformación recibe el valor de `field`. `event`: recibe una copia del evento completo y la regla no debe tener `field` y debe tener `new-field: true` ([ADR 0027](../docs/adr/0027-event-level-transformations.es.md)) |
| `field` | Ruta del campo que se lee; los puntos llegan a campos anidados (`user-a-postmatch-info.platform`). Obligatorio salvo que `input` sea `event` |
| `transformation` | Nombre de una transformación registrada |
| `new-field` | Obligatorio. `false`: el resultado sobrescribe `field`. `true`: el resultado va a `target` y se conserva `field` |
| `target` | Nombre (ruta) del campo nuevo; obligatorio cuando `new-field` es true, prohibido cuando es false, debe ser distinto de `field` |
| `events` | Lista opcional de valores de `event-type` a los que se aplica la regla (`init`, `match`, `in-app-purchase`); todos los tipos si falta |
| `mapping` | Nombre del mapeo que usa una regla `map-id` |

Una regla cuyo campo falta, o cuya lista `events` no nombra el tipo del evento, se salta (la información posterior a la partida del segundo jugador es opcional). Una regla `new-field` nunca sobrescribe: si su destino ya existe, el evento es `Unknown(target-exists)`. La primera regla que no se puede aplicar detiene el evento, que entonces se informa como `Unknown(reason)` con `unmapped-id`, `invalid-value` o `target-exists`; quien llama conserva el evento original. Un evento limpio es un objeto nuevo. Las reglas inválidas (`new-field` ausente, un `target` que lo contradice, una lista `events` vacía o un tipo de evento desconocido) fallan al cargar las reglas ([ADR 0025](../docs/adr/0025-rules-declare-new-field-never-overwrite-silently.es.md)).

| Transformación | Hace |
|----------------|------|
| `uppercase` | Pasa el texto a mayúsculas (locale fijo, así que la `i` nunca se convierte en una mayúscula con punto) |
| `map-id` | Cambia un id por su nombre según un mapeo; un id sin entrada es `unmapped-id` |
| `to-text` | Convierte un string o un entero en string (`42` y `"42"` pasan a ser el mismo usuario) |

## Comprobación al arrancar frente a los jobs de Spark

Los jobs de Spark leen algunos campos de un evento limpio por su nombre (`CleanEventContract` en `common`: por ejemplo `country_name` y `platform` de un `init`, `user-a` y `user-b` de una `match`). Antes de arrancar, el normalizer limpia una muestra válida de cada tipo de evento ([`contract-samples.json`](src/main/resources/contract-samples.json)) con las reglas cargadas y comprueba el resultado contra ese contrato. Una regla que renombra o elimina uno de esos campos, deja uno con el tipo equivocado (por ejemplo un `user-id` entero) o rechaza una muestra válida detiene el servicio con un mensaje que nombra cada problema:

```
The rules break the clean-event contract the Spark jobs rely on: init: missing country_name
```

## Cómo extenderlo

- **Una regla para un campo nuevo**: agregue una entrada a `quality-rules.json`. Sin código.
- **Una transformación nueva**: implemente `Transformation` y regístrela por nombre, en una línea:

```java
registry.register("trim", spec -> value -> new TransformationResult.Success(TextNode.valueOf(value.asText().trim())));
```

- **Un campo nuevo calculado a partir del evento completo** (varios campos, o campos escritos por reglas anteriores): implemente `EventTransformation`, regístrela con `registerEventLevel` y agregue una regla con `"input": "event"`. Esa regla debe escribir un campo nuevo y recibe una copia del evento, así que no puede cambiar otros campos:

```java
registry.registerEventLevel("big-gold-purchase", spec -> event ->
    new TransformationResult.Success(BooleanNode.valueOf(
        event.path("purchase_value").asDouble() >= 20
            && event.path("product-id").asText().endsWith("-gold"))));
```

```json
{ "input": "event", "events": ["in-app-purchase"], "transformation": "big-gold-purchase",
  "new-field": true, "target": "big_gold_purchase" }
```

- **Reglas escritas en código**: `Normalizer.of(List<RuleSpec>, registry)` hace las mismas comprobaciones que un archivo de reglas.

Una regla que nombra una transformación o un mapeo desconocido, o una transformación del tipo equivocado para su `input`, falla al cargar las reglas, no durante la ejecución. Una transformación nueva de cualquiera de los dos tipos es código, así que se registra en `TransformationRegistry.standard` y se entrega con la imagen; las reglas montadas en el despliegue pueden usarla.

## Mapeo de países

[`mappings/countries.csv`](src/main/resources/mappings/countries.csv) mapea los 249 códigos ISO 3166-1 alpha-2 a nombres en inglés en mayúsculas (`BR` -> `BRAZIL`). Se generó una vez a partir de la lista del JDK y son solo datos: corrija un nombre editando el CSV. Una prueba comprueba que están todos los códigos ISO, sin duplicados.

## Correr las pruebas

```sh
mvn verify -pl common,normalizer
```
