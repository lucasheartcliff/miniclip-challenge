# Benchmarks

**English** · [Português](benchmarks.pt-BR.md) · [Español](benchmarks.es.md)

> **For:** evaluators, operators · **Answers:** what was measured, on which machine, with which settings, and what was not measured

Every number below was measured on the machine described here. Results on other hardware will differ; re-run the commands and update this file (with the new machine) when that happens.

## Machine

| Item | Value |
|------|-------|
| CPU | Intel Core i7-13650HX, 10 cores / 20 threads, 24 MiB L3 |
| Memory | about 7.6 GiB visible to the environment (WSL2 VM), 2 GiB swap |
| OS | Ubuntu 24.04.4 LTS on WSL2 (kernel 6.6.87.2-microsoft-standard-WSL2), x86_64, Windows host |
| Docker | Docker Desktop, engine 29.5.2, 20 CPUs and 8 GB available to containers |
| Java / Maven | OpenJDK 21.0.2, Maven 3.9.9 |
| Disk | ext4 on a virtual disk (1 TB, 60 GB used) |

Caveats: the machine is a laptop-class CPU running everything in one WSL2 VM, and it also ran unrelated containers during the measurements, so figures are noisy and a clean run may be faster. Kafka, the generator, the normalizer and the Spark jobs all shared the same 20 threads and 8 GB. These are single runs, not averages.

## Results

| What | Setup | Result | How it was measured |
|------|-------|--------|---------------------|
| Generator throughput | `generator` + single-node Kafka in Compose, target 5000 events/s, 6 partitions | about 4,800 events/s sent, `failed` stays 0 | `sent` counter of the `progress` log over 10 s |
| Generator survives a Kafka outage | Kafka stopped 25 s then started | `failed` stays 0, sending resumes | `progress` log before and after |
| Normalizer keeps up | generator at 5000 events/s, then stopped | 347,955 events in `game-events`, 347,955 on `game-events-clean`, consumer lag 0 | topic end offsets, `normalizer` progress counter and `kafka-consumer-groups` |
| Batch job | 216,899 clean events (about 1 minute of generator output), Spark local mode in a container | 40 rows in about 10 s, 17,667 distinct users in total, equal to an independent Python recomputation | job `done` log and a separate script over the topic |
| Streaming job correctness | Light stack: generator 100 events/s (very-late share 0), 2 Kafka partitions, about 6 minutes; then 413,301 events replayed from the earliest offset | 9 closed minutes: all `minute_global` and `minute_by_country` rows (180) equal an independent Python recomputation (purchases, decimal revenue, distinct users, matches per country) | `docker compose` stack; topic exported with `kafka-console-consumer`, Parquet copied out of the volume, compared only on the minutes Spark had emitted |
| Streaming job backlog drain | 413,301 events already on `game-events-clean` (generator at about 2000 events/s for about 3.5 minutes), job started from a clean checkpoint, `local[2]`, 2 CPUs and 1.5 GB cap, 8 shuffle partitions, 10 s trigger | whole backlog in one micro-batch: `minute_global` done 16 s after the query started (about 25,000 events/s), `minute_by_country` done 36 s after (about 11,500 events/s, 1,239,903 rows after the match is split per player); both queries share the same 2 CPUs | `progress` log lines and `query started` timestamps |
| Streaming job idle CPU | same container, no new events | about 0.5 % of one CPU with 8 shuffle partitions; about 200 % (the whole cap) with Spark's default of 200 | `docker stats --no-stream`, same job before and after the setting |
| Streaming job latency | live run at 100 events/s, 200 shuffle partitions | a minute row appears 152 to 169 s after the end of that minute: the 120 s watermark plus 30 to 50 s of trigger and batch time | modification time of the Parquet files against the minute end |

## Settings of the streaming runs

- `JAVA_VERSION=21 KAFKA_PARTITIONS=2 GENERATOR_VERY_LATE_SHARE=0`; `GENERATOR_EVENTS_PER_SECOND=100` for the correctness and latency runs, `2000` to fill the backlog.
- Compose caps as committed: Kafka 1.5 CPU and 1 GB, generator 0.5 CPU and 384 MB, normalizer 1 CPU and 768 MB, streaming-aggregator 2 CPUs and 1.5 GB (`-Xmx768m`, `local[2]`).
- Watermark 120 s, trigger 10 s. Each figure is one run on a laptop that was also running unrelated containers, so treat the numbers as an order of magnitude.
- The idle CPU of the streaming job was found by this benchmark: with the default of 200 shuffle partitions `minute_by_country` held 134 entries (tiny Parquet files) after the backlog drain, and 15 with 8 partitions.
- The first correctness run (100 events/s, 39,377 events, 5 closed minutes) showed 2 by-country differences of one match in the first minute: an `init` and a match with the same millisecond. They were fixed by handling the `init` first and the replay above is the re-verification.
- Memory seen in `docker stats`: streaming-aggregator 0.7 to 1.0 GB, Kafka about 0.55 to 0.7 GB, normalizer about 0.14 GB, generator about 0.1 GB.

## E2E run, light resource profile

One complete run of the four E2E classes on 2026-11-24, on the machine above, with the E2E light profile: Kafka 1 CPU and 768 MB, normalizer 0.5 CPU and 512 MB, streaming job 1 CPU and 1.25 GB with Spark `local[1]` and 4 shuffle partitions, generator 0.25 CPU and 256 MB, batch job 1 CPU and 1.25 GB; 3 partitions, generator at 20 events/s; the test JVM limited to 512 MB. The 5000 events/s load test (NF-5) was not part of it.

| Result | Value |
|--------|-------|
| Tests | 9 of 9 passed (E2E-1 to E2E-9) |
| Wall time of the run | 5 min 58 s: `KnownInputE2E` 64 s, `StackSmokeE2E` 89 s, `WatermarkE2E` 90 s, `ResilienceE2E` 110 s |

Peaks sampled with `docker stats` every 10 s (69 samples; a shorter peak can be missed). CPU is a percentage of one core, so 104 % is about one core:

| Service | Peak CPU | Peak memory |
|---------|----------|-------------|
| kafka | 104 % | 450 MiB |
| streaming-aggregator | 104 % | 557 MiB |
| batch-aggregator (run on demand) | 99 % | 376 MiB |
| normalizer | 50 % | 123 MiB |
| generator | 24 % | 72 MiB |

Single run on a shared laptop. The same suite on the default (heavier) caps was not measured, because it made the machine too slow to use.

## NF-5 in CI, GitHub-hosted runner

The load test of the E2E suite (`LoadE2E`, NF-5) on GitHub Actions, CI run `45741205167` for commit `62225eb`. It ran on 2026-11-26.

| Machine | Value |
|---------|-------|
| Runner | GitHub-hosted `ubuntu-latest`, image `ubuntu-26.04` version 20261122.9.1, a standard runner of a private repository |
| Memory | 7,931 MB, as reported by Docker to Testcontainers |
| CPU | 2 vCPUs, from GitHub's documentation for this runner size. Not measured |
| Java | 21.0.2, from `.tool-versions` |

The test does the following:
- starts Kafka, the generator, the normalizer and the streaming job on the E2E light caps (see `Stack.java` in `e2e/`), with 6 partitions and the generator set to 5000 events/s;
- lets it run for 60 s and stops the generator;
- checks that every event on `game-events` reaches `game-events-clean` or `game-events-unknown`, and that none is unknown.

| Result | Value |
|--------|-------|
| Outcome | passed: every raw event was routed, none to `unknown` |
| Test time | 86.9 s, including start-up, the 60 s of load and the drain |
| Events produced, and the rate the generator reached | not recorded by the test |

It is a single run on a shared CI runner, so treat it as a check that the pipeline keeps up for 60 s, not as a throughput measurement.

## Not measured yet

- Sustained load for 10 minutes (NF-5 in the [test plan](test-plan.md)), and the rate the generator actually reaches in CI.
- The streaming job under a sustained live load above 100 events/s (only the backlog drain was measured above that), and its latency with 8 shuffle partitions.
- Behavior on more than one machine or with the Kafka broker on separate hardware.
