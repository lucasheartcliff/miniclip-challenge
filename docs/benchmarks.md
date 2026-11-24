# Benchmarks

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

## Not measured yet

- Sustained load for 10 minutes (NF-5 in the [test plan](test-plan.md)).
- The streaming job's throughput and latency.
- Behavior on more than one machine or with the Kafka broker on separate hardware.
