# Miniclip Challenge

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** everyone, first · **Answers:** what the project is, how to run it and its tests, and where the rest of the documentation is

Real-time data pipeline for 8ballpool game events (`init`, `match`, `in-app-purchase`), delivered at all three levels of the Data Engineering challenge: a generator, a Kafka Streams data-quality step, a daily Spark batch job and a per-minute Spark Streaming job. Everything is Java 21, Maven multi-module, and runs with Docker Compose.

## Challenge material

- Statement: [`challenge/DE Task.pdf`](challenge/DE%20Task.pdf)
- Event schemas: [`challenge/schemas/`](challenge/schemas/)

## Scope

| Level | Component |
|-------|-----------|
| Beginner | Event generator service (Kafka producer) + Spark batch job (daily distinct users by country/platform) |
| Semi-Pro | Kafka Streams data-quality transformations (uppercase, id -> name mapping), generic and extensible |
| Pro | Spark Streaming minute aggregations (purchases, revenue, distinct users, revenue and matches by country) |

## Architecture

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (daily)       --> Parquet
                                                           |                         \--> Spark streaming (per minute) --> Parquet
                                                           \--> game-events-unknown (inspection / reprocessing)
```

Both Spark jobs read only from `game-events-clean`, so batch and streaming numbers are consistent. Nothing downstream reads the raw topic. An event goes to exactly one of `clean` and `unknown`. Both jobs write Parquet files to a Docker volume, so the output outlives the job. How the pipeline behaves wherever the statement is open (country of a purchase, late events, time, outputs) is in [`docs/assumptions.md`](docs/assumptions.md).

## Demo videos

Five short captioned videos of real runs, no setup needed to watch them (recorded on 2026-11-29 on the light profile; how they are made is in [`demo/README.md`](demo/README.md)):

| # | Video | What it shows |
|---|-------|---------------|
| 1 | [`01-generator.mp4`](demo/videos/01-generator.mp4) | Events published to `game-events` |
| 2 | [`02-normalizer.mp4`](demo/videos/02-normalizer.mp4) | Data-quality transformations; invalid events routed to `game-events-unknown` |
| 3 | [`03-batch.mp4`](demo/videos/03-batch.mp4) | Daily distinct users by country and platform, equal to the hand computation |
| 4 | [`04-streaming.mp4`](demo/videos/04-streaming.mp4) | Per-minute aggregations on known input |
| 5 | [`05-system.mp4`](demo/videos/05-system.mp4) | The whole pipeline, with services killed and restarted |

## Quick start

**First step: run `./setup.sh`.** It checks the required tools (`asdf`, `docker`), installs the runtimes pinned in `.tool-versions`, creates `.env` from `.env.example`, writes `JAVA_VERSION` into `.env`, resolves dependencies and runs the dependency vulnerability scan. Set `NVD_API_KEY` in `.env` (optional) to make the first scan much faster.

```sh
./setup.sh                          # tools, runtimes, .env, dependencies, vulnerability scan
mvn -B package -DskipTests          # builds the module jars; the Docker images are built from them
docker compose up -d --build        # kafka, generator, normalizer, streaming-aggregator
docker compose logs -f generator normalizer streaming-aggregator   # JSON logs with progress counters
docker compose --profile batch run --rm --build batch-aggregator  # daily job, on demand (BATCH_DAY=yyyy-MM-dd for another day)
docker compose down                 # keeps the data volumes; add -v to delete them
```

Start one service and what it needs:

| Service | Command | Needs |
|---------|---------|-------|
| Kafka only | `docker compose up -d kafka` (then `scripts/smoke-kafka.sh`) | nothing |
| Generator | `docker compose up -d --build kafka generator` | Kafka |
| Normalizer | `docker compose up -d --build kafka generator normalizer` | Kafka; the generator (or any producer) feeds it |
| Streaming job | `docker compose up -d --build kafka generator normalizer streaming-aggregator` | the normalizer |
| Batch job | `docker compose --profile batch run --rm --build batch-aggregator` | clean events already in Kafka |

**Light run** (a laptop with little memory): fewer partitions and a lower rate (`SPARK_MASTER` and `SPARK_HEAP` can also be lowered; smaller values were not tested).

```sh
KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 \
  docker compose up -d --build kafka generator normalizer streaming-aggregator
```

The services have CPU and memory caps in `docker-compose.yml` (about 3.7 GB for the four long-running ones at their defaults). The defaults target 5000 events/s ([ADR 0007](docs/adr/0007-target-volume-5000-events-per-second.md)).

## Outputs and where to find them

| Output | Where | How to look |
|--------|-------|-------------|
| Raw events | topic `game-events` | Kafka console consumer, below |
| Clean events | topic `game-events-clean` | same |
| Events that could not be cleaned (header `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed`, `processing-error`) | topic `game-events-unknown` | same |
| Daily distinct users by country and platform | Parquet `daily/day=YYYY-MM-DD/` in volume `parquet-output` | copy the volume, below |
| Per-minute purchases, revenue, distinct users | Parquet `minute_global/` in the same volume | same |
| Per-minute revenue and matches by country | Parquet `minute_by_country/` in the same volume | same |

```sh
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic game-events-clean --from-beginning --max-messages 5
docker compose cp streaming-aggregator:/data/output ./output   # then read ./output with any Parquet reader
```

Every column of every dataset, and every field of the topics, is in [`docs/data-contracts.md`](docs/data-contracts.md); the design is in [`docs/architecture.md`](docs/architecture.md). The Parquet files are written by the jobs as plain files; there is no query layer.

## Configuration

Each module reads environment variables; the full table of each module is in its README. The Compose file passes the ones below, and `.env` (copied from `.env.example`) holds the ones for Compose itself.

| Module | Main variables | Details |
|--------|----------------|---------|
| Compose / `.env` | `KAFKA_PARTITIONS` (6), `KAFKA_EXTERNAL_PORT` (29092), `JAVA_VERSION` (set by `setup.sh`), `SPARK_MASTER` (`local[2]`), `SPARK_HEAP` (768m) | `docker-compose.yml`, `.env.example` |
| `generator` | `GENERATOR_EVENTS_PER_SECOND` (5000), `GENERATOR_SEED` (42), `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | [`generator/README.md`](generator/README.md) |
| `normalizer` | `NORMALIZER_STREAM_THREADS` (= `KAFKA_PARTITIONS`), topic names, `NORMALIZER_RULES_FILE` and `NORMALIZER_MAPPINGS_DIR` (rules and mappings mounted at deploy time, `compose.custom-rules.yml`) | [`normalizer/README.md`](normalizer/README.md) |
| `batch-aggregator` | `BATCH_DAY` (today, UTC), `BATCH_TOPIC`, `BATCH_OUTPUT` | [`batch-aggregator/README.md`](batch-aggregator/README.md) |
| `streaming-aggregator` | `STREAMING_WATERMARK_SECONDS` (120), `STREAMING_STATE_TTL_HOURS` (24), `STREAMING_TRIGGER_SECONDS` (10) | [`streaming-aggregator/README.md`](streaming-aggregator/README.md) |

Services reach Kafka at `kafka:9092`; tools on the host use `localhost:29092` (loopback only, no authentication). The volumes are `kafka-data`, `parquet-output` and `spark-checkpoints`.

## Tests

| Layer | Command | Needs |
|-------|---------|-------|
| Unit | `mvn test` | nothing |
| Unit + integration (real Kafka in a container, Spark in local mode) | `mvn verify` | Docker |
| One module | `mvn verify -pl normalizer -am` (replace the module) | Docker |
| Shell scripts | `scripts/test-java-version.sh`, `shellcheck -x setup.sh scripts/*.sh demo/*.sh demo/lib/*.sh demo/scenarios/*.sh` | `shellcheck` |
| Test report | `java scripts/TestReport.java docs/test-report.html` after `mvn verify` (see [`docs/test-plan.md`](docs/test-plan.md), section 10) | nothing |
| Documentation | `java scripts/CheckDocs.java`: links, requirement and test ids, traceability matrix | nothing |
| Formatting | `mvn spotless:check` (`mvn spotless:apply` fixes it) | nothing |
| End to end | `mvn -B package -DskipTests && mvn -B -pl e2e -am verify -Pe2e` | Docker with `docker compose` |
| Dependency scan | `mvn -Psecurity verify -DskipTests` | network (NVD) |

Plain `mvn verify` does not run the E2E tests (slow, need Docker and built jars); the CI runs them in a separate job on every pull request. The latest results are in [`docs/STATUS.md`](docs/STATUS.md) and the test report below; what each test covers is in [`e2e/README.md`](e2e/README.md) and [`docs/test-plan.md`](docs/test-plan.md).

## Repository layout

The code is organized by component, not by level, so nothing is duplicated.

| Path | Content | Level |
|------|---------|-------|
| `common` | Event model, schema validation, JSON helpers shared by all modules | Beginner |
| `generator` | Event generator service | Beginner |
| `normalizer` | Kafka Streams data-quality service and rule engine | Semi-Pro |
| `batch-aggregator` | Spark daily batch job | Beginner |
| `streaming-aggregator` | Spark Structured Streaming per-minute jobs and country state | Pro |
| `e2e` | End-to-end tests on the Compose stack (`-Pe2e`) | all |
| `challenge/` | Statement and event schemas (the schemas are packaged into `common`) | |
| `docs/` | PRD, assumptions, test plan, ADRs, benchmarks, AI usage | |
| `scripts/` | `java-version.sh`, `smoke-kafka.sh`, `test-java-version.sh` | |
| `Dockerfile`, `docker-compose.yml`, `setup.sh`, `.tool-versions` | Runtime image (Java version from `.tool-versions`), stack, bootstrap, pinned runtimes | |

The `batch-aggregator` reads `game-events-clean`, which the `normalizer` produces, so delivery order is `common` -> `generator` -> `normalizer` -> `batch-aggregator` -> `streaming-aggregator`. A level tag marks the first commit where that level works end to end in the Compose stack. The Beginner batch job reads the cleaned topic that the normalizer produces (ADR 0013), so it cannot run on real data before the normalizer exists. The tags therefore follow the delivery order: `level-2-semi-pro` on the normalizer merge (generator and normalizer work), `level-1-beginner` on the batch merge (generator, normalizer and batch work) and `level-3-pro` on the final merge (streaming job and E2E suite). `level-2-semi-pro` is thus an ancestor of `level-1-beginner`: levels describe scope, not chronology. How to cut them is in [`docs/test-plan.md`](docs/test-plan.md#9-how-to-cut-the-level-tags). The evolution of the solution is visible in the PR history (one PR per component).

## Documentation

Start with [`docs/README.md`](docs/README.md): reading paths for evaluators, developers and operators, which document owns which fact, and the conventions every document follows. Terms and id prefixes are in [`docs/glossary.md`](docs/glossary.md).

## Known limitations

- **The dependency vulnerability scan is not in CI.** It runs in `setup.sh` and with `mvn -Psecurity verify`, because the NVD download made pull requests fail for reasons unrelated to the code ([ADR 0015](docs/adr/0015-owasp-dependency-scanning.md)). A vulnerable dependency is caught only when someone runs it.
- **The 5000 events/s load test (NF-5) runs for 60 s only** (in CI, on a GitHub-hosted runner); a 10-minute sustained load has not been run (see [`docs/STATUS.md`](docs/STATUS.md)).
- **Docker is needed** for the integration tests (Testcontainers) and the E2E tests.
- **Spark runs in local mode** inside one container, not on a cluster. The jars bundle Spark and are large (about 270 MB for the batch job).
- **Kafka is a single node** with replication factor 1: no fault tolerance for the broker. The topics are auto-created with `KAFKA_PARTITIONS` partitions.
- **The country state uses processing time** for its expiry (24 h after the last `init`, [ADR 0019](docs/adr/0019-country-state-expiry-processing-time-from-last-init.md)): replaying old events gives them a fresh TTL.
- **Distinct users are exact** (`collect_set`), so memory grows with the users of an open minute ([ADR 0017](docs/adr/0017-exact-distinct-users-with-collect-set.md)).
- **The by-country watermark only advances with purchases and matches** of users with a known country ([ADR 0018](docs/adr/0018-by-country-watermark-advances-with-purchases-and-matches.md)); on a very quiet stream its minutes close later than the global ones.
- **Events with a `time` outside 0 to the year 9999 are ignored by the streaming job.** The schema allows any integer from 0, and a huge value overflowed Spark's timestamp conversion and made the job fail again on every restart. They are dropped without a count.
- **A past day cannot be recomputed after Kafka's retention** (24 h in the Compose broker): the batch job refuses to replace an existing result with incomplete input unless `BATCH_ALLOW_PARTIAL_OVERWRITE=true`.
- **Revenue is exact and unrounded** (`decimal(38,18)`, [ADR 0024](docs/adr/0024-revenue-kept-exactly-presentation-rounds.md)): the presentation layer must round and format it. A single value with more than 10 integer digits is read as missing (the purchase is counted, its revenue is left out).
- **No dedup by event id** (the schemas have none): duplicates are prevented by exactly-once processing, not removed afterwards ([ADR 0006](docs/adr/0006-exactly-once-no-dedup.md)).
- **Measured performance is limited**: see [`docs/benchmarks.md`](docs/benchmarks.md) for what was measured, on which machine, and what was not (sustained load, the streaming job).
