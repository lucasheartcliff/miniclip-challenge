# DE Tech Task

Real-time data pipeline for 8ballpool game events (`init`, `match`, `in-app-purchase`).

## Challenge material

- Statement: [`challenge/DE Task.pdf`](challenge/DE%20Task.pdf)
- Event schemas: [`challenge/schemas/`](challenge/schemas/)

## Modules

| Module | Level | Purpose |
|--------|-------|---------|
| `common` | – | Event types and Kafka topic names shared by all components |
| `producer` | Beginner | Sends `init`, `match` and `in-app-purchase` events to Kafka |
| `spark-batch` | Beginner | Daily distinct users by country and platform |
| `data-quality` | Semi-Pro | Kafka Streams rules (uppercase, id -> name mapping) from `events.raw` to `events.clean`; generic and extensible |
| `spark-streaming` | Pro | Minute aggregations: purchases, revenue, distinct users, revenue and matches by country |

Status: project scaffold only; component logic is still to be implemented.

## Getting started

Run `setup.sh` first. It checks for `asdf` and `docker`, installs the runtimes from `.tool-versions`, creates `.env` from `.env.example`, builds all modules and runs the vulnerability scan when `NVD_API_KEY` is set.

```sh
./setup.sh
docker compose up -d        # Kafka (KRaft) on localhost:29092
```

Run the application containers (currently stubs that print their description):

```sh
docker compose --profile apps up --build
```

## Running tests

```sh
mvn verify
```

## Vulnerability scan

```sh
NVD_API_KEY=<key> mvn -Psecurity -DskipTests verify   # fails on CVSS >= 7
```

There is no CI pipeline in this project; run the scan manually before delivering.

## Environment variables

| Variable | Purpose |
|----------|---------|
| `JAVA_VERSION`, `MAVEN_VERSION` | Docker build args, synced from `.tool-versions` by `setup.sh` |
| `NVD_API_KEY` | Optional; enables the vulnerability scan in `setup.sh` |
| `KAFKA_BOOTSTRAP_SERVERS` | Set by Compose (`kafka:9092`) for application containers |

## Architecture decisions

- [0001 - Java 21, Maven multi-module and Kafka in KRaft mode](docs/adr/0001-java-maven-multimodule-kafka-kraft.md)
