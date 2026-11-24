# Miniclip Challenge

Real-time data pipeline for 8ballpool game events (`init`, `match`, `in-app-purchase`).

## Challenge material

- Statement: [`challenge/DE Task.pdf`](challenge/DE%20Task.pdf)
- Event schemas: [`challenge/schemas/`](challenge/schemas/)

## Getting started

Run `./setup.sh` first. It checks the required tools (`asdf`, `docker`), installs the runtimes pinned in `.tool-versions`, creates `.env` from `.env.example`, resolves dependencies and runs the dependency vulnerability scan.

```sh
./setup.sh
mvn verify   # build and test all modules
```

Set `NVD_API_KEY` in `.env` (optional) to make the first vulnerability scan much faster.

## Local runtime

```sh
docker compose up -d kafka     # single-node Kafka (KRaft); topics are created on first use
scripts/smoke-kafka.sh         # broker healthy, topic auto-created, message round trip
docker compose down            # keeps the data volumes; add -v to delete them
```

| Setting (`.env`) | Default | Purpose |
|------------------|---------|---------|
| `KAFKA_PARTITIONS` | 6 | Partitions of auto-created topics (several are needed for 5000+ events/s) |
| `KAFKA_EXTERNAL_PORT` | 29092 | Broker port for tools and tests running on the host (`localhost:29092`) |
| `JAVA_VERSION` | from `.tool-versions` | Set by `setup.sh`; Docker builds use it, so the Dockerfile has no Java version |

Services reach Kafka at `kafka:9092`. The volumes `kafka-data`, `parquet-output` and `spark-checkpoints` are declared in `docker-compose.yml`; Docker creates the last two when the first Spark service mounts them.

## Scope

| Level | Component |
|-------|-----------|
| Beginner | Event generator service (Kafka producer) + Spark batch job (daily distinct users by country/platform) |
| Semi-Pro | Kafka Streams data-quality transformations (uppercase, id -> name mapping), generic and extensible |
| Pro | Spark Streaming minute aggregations (purchases, revenue, distinct users, revenue and matches by country) |

## Repository layout

The code is organized by component, not by level, so nothing is duplicated. Each level maps to one or more modules:

| Level | Modules | Tag |
|-------|---------|-----|
| Beginner | `common`, `generator`, `batch-aggregator` | `level-1-beginner` |
| Semi-Pro | `normalizer` | `level-2-semi-pro` |
| Pro | `streaming-aggregator` | `level-3-pro` |

The `batch-aggregator` reads `game-events-clean`, which the `normalizer` produces, so delivery order is `common` -> `generator` -> `normalizer` -> `batch-aggregator` -> `streaming-aggregator`. Consequently `level-1-beginner` is tagged once the `normalizer` is merged. The evolution of the solution is visible in the PR history (one PR per component) and in the tags above.

## Event generator service (Beginner)

A dedicated, containerized service that simulates the 8ballpool game server and publishes events to Kafka.

Acceptance criteria:

- Runs as its own service in Docker Compose and emits events continuously.
- Generates `init`, `match` and `in-app-purchase` events that validate against `challenge/schemas/`.
- Respects ordering: a user's `init` is always sent before any other event of that user.
- `match` events are emitted only at the end of a match, between two users that already sent `init`.
- Publishes JSON to a Kafka topic (auto-created by Kafka).
- Event `time` is epoch milliseconds.

## Data quality topics (Semi-Pro)

| Topic | Content |
|-------|---------|
| `game-events` | Raw events from the generator |
| `game-events-clean` | Events after all data-quality rules were applied successfully |
| `game-events-unknown` | Events that could not be fully transformed (e.g. an id with no mapping). Sent unchanged, so they can be inspected and reprocessed |

An event never goes to both output topics.

## Data flow

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (daily)       --> Parquet
                                                           |                         \--> Spark streaming (per minute) --> Parquet
                                                           \--> game-events-unknown (inspection / reprocessing)
```

Both Spark jobs read only from `game-events-clean`, so batch and streaming numbers are consistent. Nothing downstream reads the raw topic. Both jobs write their results as Parquet files to a Docker volume, so the output outlives the job and integration tests can read it back.

## Documentation

- [`Requirements.md`](Requirements.md): every requirement of the challenge statement, with ids (`REQ-*`).
- [`docs/PRD.md`](docs/PRD.md): goals, non-goals, modules, functional and non-functional requirements, risks.
- [`docs/test-plan.md`](docs/test-plan.md): unit, integration, contract and end-to-end tests per component.
- [`docs/adr/`](docs/adr/README.md): architecture decision records, one per decision and per recruiter answer.
- [`docs/ai-usage.md`](docs/ai-usage.md): how AI tools were used in this project.
- [`docs/assumptions.md`](docs/assumptions.md): how the pipeline behaves wherever the challenge statement is open (country attribution, late and duplicate events, outputs, time handling).

## Status

Repository bootstrapped with the challenge files and planning documents. Implementation pending; work is tracked in GitHub issues.
