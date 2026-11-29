# batch-aggregator

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** developers, operators · **Answers:** what the daily job computes, how to run and configure it

Spark batch job: the number of distinct users per day, country and platform. It reads `game-events-clean`, computes one UTC day and writes Parquet.

## What it computes

| Column | Type | Meaning |
|--------|------|---------|
| `day` | date | The UTC day (partition column) |
| `country_name` | string | From the clean event, for example `BRAZIL` |
| `platform` | string | `init.platform`, upper-case |
| `distinct_users` | long | Users with an `init` in that day, country and platform |

Only `init` events count, because only they carry country and platform. A user with several `init` in the same combination counts once; a user seen with two platforms counts in both rows, so the rows can overlap and their sum can exceed the distinct users of the day (ADR 0011). A day is a UTC day (ADR 0010).

## Run

```sh
docker compose up -d kafka generator normalizer      # produce some clean events
docker compose --profile batch run --rm --build batch-aggregator
```

| Environment variable | Default | Meaning |
|----------------------|---------|---------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` in Compose) | Kafka address |
| `BATCH_TOPIC` | `game-events-clean` | Source topic (never the raw one, ADR 0013) |
| `BATCH_DAY` | the current UTC day | The day to compute, `yyyy-MM-dd` |
| `BATCH_OUTPUT` | `/data/output/daily` | Parquet folder, a Docker volume in Compose |
| `BATCH_ALLOW_PARTIAL_OVERWRITE` | `false` | Lets a rerun replace the result of a **past** day even when Kafka no longer holds the start of that day |
| `SPARK_MASTER` | `local[*]` (`local[2]` in Compose) | Spark master |

The job reads the topic from the earliest offset to the latest and keeps the events of the chosen day, so recomputing an older day works as long as Kafka still retains its events (24 h in the Compose broker).

**Rerunning an old day after Kafka's retention is refused.** The job recomputes from whatever the topic still holds (24 h in the Compose broker), so a late rerun would replace a complete result with a partial one. If the day is in the past, its partition already exists and the oldest record of the topic is newer than the start of the day, the job stops with an error instead; set `BATCH_ALLOW_PARTIAL_OVERWRITE=true` to replace it anyway. The check reads the output folder through the local file system, so it does not apply to a remote output path, and the current day is never refused.

Output is `<BATCH_OUTPUT>/day=YYYY-MM-DD/part-*.parquet`. **Rerunning a day replaces only that day's partition** (dynamic partition overwrite), so it never duplicates rows and never touches other days.

## Checked against an independent calculation

With the generator at 5000 events/s for about a minute, 216,899 clean events gave 40 rows (20 countries x 2 platforms) and 17,667 distinct users in total. The same numbers were recomputed from the topic with a separate Python script and matched exactly.

## Java 21

Spark needs some JDK packages opened. The tests get them from `spark.jvm.args` in the parent POM, and the executable jar carries them in its manifest (`Add-Opens`), so `java -jar` needs no extra flags. The jar is large (about 270 MB) because it bundles Spark.

## Tests

```sh
mvn verify -pl batch-aggregator -am    # unit tests (local Spark), then integration tests against a real Kafka
```
