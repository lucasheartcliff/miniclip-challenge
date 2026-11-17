# DE Tech Task

Real-time data pipeline for 8ballpool game events (`init`, `match`, `in-app-purchase`).

## Challenge material

- Statement: [`challenge/DE Task.pdf`](challenge/DE%20Task.pdf)
- Event schemas: [`challenge/schemas/`](challenge/schemas/)

## Scope

| Level | Component |
|-------|-----------|
| Beginner | Kafka event producer + Spark batch job (daily distinct users by country/platform) |
| Semi-Pro | Kafka Streams data-quality transformations (uppercase, id -> name mapping), generic and extensible |
| Pro | Spark Streaming minute aggregations (purchases, revenue, distinct users, revenue and matches by country) |

## Status

Repository bootstrapped with the challenge files. Implementation pending.
