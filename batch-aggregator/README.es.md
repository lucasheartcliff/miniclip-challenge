# batch-aggregator

[English](README.md) · [Português](README.pt-BR.md) · **Español**

> **Para:** desarrolladores, operadores · **Responde:** qué calcula el job diario y cómo ejecutarlo y configurarlo

Job batch de Spark: el número de usuarios distintos por día, país y plataforma. Lee `game-events-clean`, calcula un día UTC y escribe Parquet.

## Qué calcula

| Columna | Tipo | Significado |
|---------|------|-------------|
| `day` | date | El día UTC (columna de partición) |
| `country_name` | string | Tomado del evento limpio, por ejemplo `BRAZIL` |
| `platform` | string | `init.platform`, en mayúsculas |
| `distinct_users` | long | Usuarios con un `init` en ese día, país y plataforma |

Solo cuentan los eventos `init`, porque solo ellos traen país y plataforma. Un usuario con varios `init` en la misma combinación cuenta una vez; un usuario visto con dos plataformas cuenta en las dos filas, así que las filas pueden solaparse y su suma puede superar los usuarios distintos del día (ADR 0011). Un día es un día UTC (ADR 0010).

## Ejecutar

```sh
docker compose up -d kafka generator normalizer      # produce algunos eventos limpios
docker compose --profile batch run --rm --build batch-aggregator
```

| Variable de entorno | Por defecto | Significado |
|---------------------|-------------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` en Compose) | Dirección de Kafka |
| `BATCH_TOPIC` | `game-events-clean` | Tópico de origen (nunca el en bruto, ADR 0013) |
| `BATCH_DAY` | el día UTC actual | El día que se calcula, `yyyy-MM-dd` |
| `BATCH_OUTPUT` | `/data/output/daily` | Carpeta del Parquet, un volumen de Docker en Compose |
| `BATCH_ALLOW_PARTIAL_OVERWRITE` | `false` | Permite que una nueva ejecución reemplace el resultado de un día **pasado** aunque Kafka ya no guarde el comienzo de ese día |
| `SPARK_MASTER` | `local[*]` (`local[2]` en Compose) | Master de Spark |

El job lee el tópico desde el offset más antiguo hasta el más reciente y se queda con los eventos del día elegido, así que recalcular un día anterior funciona mientras Kafka todavía retenga sus eventos (24 h en el broker de Compose).

**Se rechaza volver a correr un día antiguo después de la retención de Kafka.** El job recalcula a partir de lo que el tópico todavía guarda (24 h en el broker de Compose), así que una nueva ejecución tardía reemplazaría un resultado completo por uno parcial. Si el día está en el pasado, su partición ya existe y el registro más antiguo del tópico es posterior al comienzo del día, el job se detiene con un error; fije `BATCH_ALLOW_PARTIAL_OVERWRITE=true` para reemplazarlo de todos modos. La comprobación lee la carpeta de salida a través del sistema de archivos local, así que no se aplica a una ruta de salida remota, y el día actual nunca se rechaza.

La salida es `<BATCH_OUTPUT>/day=YYYY-MM-DD/part-*.parquet`. **Volver a correr un día reemplaza solo la partición de ese día** (sobrescritura dinámica de partición), así que nunca duplica filas y nunca toca otros días.

## Comprobado frente a un cálculo independiente

Con el generator a 5000 eventos/s durante alrededor de un minuto, 216.899 eventos limpios dieron 40 filas (20 países x 2 plataformas) y 17.667 usuarios distintos en total. Los mismos números se recalcularon a partir del tópico con un script de Python aparte y coincidieron exactamente.

## Java 21

Spark necesita que se abran algunos paquetes del JDK. Las pruebas los reciben de `spark.jvm.args` en el POM padre, y el jar ejecutable los lleva en su manifiesto (`Add-Opens`), así que `java -jar` no necesita flags extra. El jar es grande (unos 270 MB) porque incluye Spark.

## Pruebas

```sh
mvn verify -pl batch-aggregator -am    # pruebas unitarias (Spark local), luego pruebas de integración contra un Kafka real
```
