# DE Tech Task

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

## Scope

| Level | Component |
|-------|-----------|
| Beginner | Kafka event producer + Spark batch job (daily distinct users by country/platform) |
| Semi-Pro | Kafka Streams data-quality transformations (uppercase, id -> name mapping), generic and extensible |
| Pro | Spark Streaming minute aggregations (purchases, revenue, distinct users, revenue and matches by country) |

## Status

Repository bootstrapped with the challenge files. Implementation pending.
