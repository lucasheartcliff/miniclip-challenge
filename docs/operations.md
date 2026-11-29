# Operations

**English** · [Português](operations.pt-BR.md) · [Español](operations.es.md)

> **For:** whoever runs the pipeline · **Answers:** how to start, stop and reset it, every setting and where it is explained, how to look inside it, and what to do when something goes wrong

Commands run from the repository root, after `./setup.sh` (it writes `JAVA_VERSION` to `.env`, which `docker-compose.yml` needs) and `mvn -B package -DskipTests` (the images are built from the module jars). The parts and the data are described in [`architecture.md`](architecture.md) and [`data-contracts.md`](data-contracts.md).

## Lifecycle

| Task | Command |
|------|---------|
| Start everything that runs continuously | `docker compose up -d --build` (kafka, generator, normalizer, streaming-aggregator) |
| Start on a small machine | `KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 docker compose up -d --build kafka generator normalizer streaming-aggregator` |
| Follow the logs | `docker compose logs -f generator normalizer streaming-aggregator` |
| Run the daily batch for today (UTC) | `docker compose --profile batch run --rm --build batch-aggregator` |
| Run it for another day | `BATCH_DAY=2026-11-26 docker compose --profile batch run --rm batch-aggregator` |
| Restart one service | `docker compose restart normalizer` |
| Stop, keeping topics, outputs and checkpoints | `docker compose down` |
| Stop and delete everything (topics, Parquet, checkpoints) | `docker compose down -v` |
| Use rules and mappings from `./config/normalizer` | `docker compose -f docker-compose.yml -f compose.custom-rules.yml up -d --build` ([`../normalizer/README.md`](../normalizer/README.md)) |

The streaming job resumes from its checkpoint after a restart; the normalizer resumes from its committed offsets; both keep exactly-once results ([ADR 0006](adr/0006-exactly-once-no-dedup.md)). Kafka keeps events for 24 hours.

## Settings

### Resources and topology (Compose)

Read by `docker-compose.yml` from the shell or from `.env`.

| Variable | Default | Meaning |
|----------|---------|---------|
| `JAVA_VERSION` | set by `setup.sh` from `.tool-versions` | Base image of the service containers; required |
| `KAFKA_PARTITIONS` | 6 | Partitions of every topic; also the normalizer's stream threads |
| `KAFKA_EXTERNAL_PORT` | 29092 | Kafka port on the host, bound to `127.0.0.1` |
| `KAFKA_CPUS`, `KAFKA_MEMORY`, `KAFKA_HEAP` | 1.5, `1g`, `512m` | Kafka container caps and JVM heap |
| `GENERATOR_CPUS`, `GENERATOR_MEMORY`, `GENERATOR_HEAP` | 0.5, `384m`, `256m` | Generator caps and heap |
| `NORMALIZER_CPUS`, `NORMALIZER_MEMORY`, `NORMALIZER_HEAP` | 1, `768m`, `512m` | Normalizer caps and heap |
| `STREAMING_CPUS`, `STREAMING_MEMORY` | 2, `1536m` | Streaming job caps |
| `BATCH_CPUS`, `BATCH_MEMORY` | 2, `1536m` | Batch job caps |
| `SPARK_HEAP` | `768m` | JVM heap of both Spark jobs |

At the defaults the four long-running services take about 3.7 GB. The defaults target 5000 events/s ([ADR 0007](adr/0007-target-volume-5000-events-per-second.md)).

### Service settings

Each service reads its own variables at startup and stops with a message that names a wrong one. Each variable is explained, with its default, in the README of its service:

| Service | Variables | Explained in |
|---------|-----------|--------------|
| all | `KAFKA_BOOTSTRAP_SERVERS` | every module README |
| generator | `GENERATOR_TOPIC`, `GENERATOR_EVENTS_PER_SECOND`, `GENERATOR_SEED`, `GENERATOR_MAX_USERS`, `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | [`../generator/README.md`](../generator/README.md) |
| normalizer | `NORMALIZER_RAW_TOPIC`, `NORMALIZER_CLEAN_TOPIC`, `NORMALIZER_UNKNOWN_TOPIC`, `NORMALIZER_STREAM_THREADS`, `NORMALIZER_RULES_FILE`, `NORMALIZER_MAPPINGS_DIR` | [`../normalizer/README.md`](../normalizer/README.md) |
| streaming-aggregator | `STREAMING_TOPIC`, `STREAMING_WATERMARK_SECONDS`, `STREAMING_STATE_TTL_HOURS`, `STREAMING_OUTPUT`, `STREAMING_CHECKPOINTS`, `STREAMING_TRIGGER_SECONDS`, `STREAMING_SHUFFLE_PARTITIONS`, `SPARK_MASTER` | [`../streaming-aggregator/README.md`](../streaming-aggregator/README.md) |
| batch-aggregator | `BATCH_TOPIC`, `BATCH_DAY`, `BATCH_OUTPUT`, `BATCH_ALLOW_PARTIAL_OVERWRITE`, `SPARK_MASTER` | [`../batch-aggregator/README.md`](../batch-aggregator/README.md) |

## Looking inside

### Topics

```sh
# a few clean events
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic game-events-clean --from-beginning --max-messages 5

# unknown events with their reason header
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic game-events-unknown --from-beginning --max-messages 5 --property print.headers=true

# consumer lag of the normalizer (the streaming job commits no offsets, so it has no lag to show)
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
  --describe --group normalizer
```

End offsets of `game-events-clean` and `game-events-unknown` over-count their records: the normalizer writes in transactions, and each commit marker takes an offset. Count records by reading them, not by subtracting offsets.

### Progress logs

Every service writes JSON lines with a `progress` message:
- the generator, every 10 s: events `sent` and `failed`;
- the normalizer, every 10 s: `clean` and `unknown.<reason>` counters;
- the streaming job, once per micro-batch and query (`minute_global`, `minute_by_country`): `inputRows`, `inputRowsPerSecond` and `droppedAsLate`.

### Parquet outputs

The outputs are in the volume `<project>_parquet-output`, where the project name is the directory name by default (`miniclip-challenge`). For the columns, see [`data-contracts.md`](data-contracts.md#outputs-parquet).

```sh
# copy them out and use any Parquet reader
docker compose cp streaming-aggregator:/data/output ./output

# or query them in place with DuckDB
docker run --rm -v miniclip-challenge_parquet-output:/data:ro duckdb/duckdb:latest duckdb -c \
  "SELECT * FROM read_parquet('/data/minute_global/*.parquet') ORDER BY minute DESC LIMIT 5"
```

## Troubleshooting

| Symptom | Cause | What to do |
|---------|-------|------------|
| `docker compose` says `run ./setup.sh first` | `JAVA_VERSION` is not in `.env` | Run `./setup.sh` |
| Normalizer exits at startup: `The rules break the clean-event contract the Spark jobs rely on: …` | The rules rename, drop or mistype a field the Spark jobs read | Fix the rules file; the message names each field ([`../normalizer/README.md`](../normalizer/README.md)) |
| Normalizer exits at startup: `Rule for '…' …` or `NORMALIZER_RULES_FILE is not a readable file` | An invalid rule, or a mounted file that is missing | Fix the rule or the mount; nothing was processed |
| Normalizer logs `source topic not found, retrying` | It started before the generator created `game-events` | Nothing: it waits up to about 20 minutes, then exits |
| Many `target-exists` in the unknown counters | A `new-field` rule writes a field the events already have | Change the rule's `target` ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.md)) |
| No rows in `minute_global/` yet | A minute is written only after the watermark passes its end, by default 2 minutes after the newest event | Wait about 2 to 3 minutes, or lower `STREAMING_WATERMARK_SECONDS` for a demo |
| Streaming job fails after changing `STREAMING_SHUFFLE_PARTITIONS` | The checkpoint keeps the old value | `docker compose down`, `docker volume rm miniclip-challenge_spark-checkpoints`, start again; the job rebuilds from the earliest offset Kafka still holds |
| Batch refuses to overwrite a past day | Kafka no longer holds the start of that day (24 h retention), so the result would be incomplete | Keep the existing result, or set `BATCH_ALLOW_PARTIAL_OVERWRITE=true` knowingly |
| The machine slows down | The defaults target 5000 events/s | Use the small-machine command above, or lower the caps in the table |
| Port 29092 already in use | Another Kafka on the host | Set `KAFKA_EXTERNAL_PORT` |

## Recomputing results

- **A day of the daily dataset**: run the batch with `BATCH_DAY`. Only that day's partition is replaced ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.md)). It works while Kafka still holds the whole day, which is at most 24 hours.
- **The minute datasets**: they are final once written and are not recomputed. To rebuild them from what Kafka still holds:
  1. stop the stack;
  2. delete the `spark-checkpoints` volume and the `minute_global/` and `minute_by_country/` folders;
  3. start the stack again.
  Minutes older than Kafka's retention are lost.
