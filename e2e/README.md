# e2e

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** developers · **Answers:** what the end-to-end suite checks, how to run it, and what its runs found

End-to-end tests of the whole pipeline on the real `docker-compose.yml`.

**Status: E2E-1 to E2E-9 pass locally; on the GitHub runner (2026-11-25) all 10 pass, NF-5 (5000 events/s) included. The first CI run failed E2E-8 on a timing assumption, now fixed (see Waits).** The suite ran on 2026-11-24 with a light resource profile (see `docs/benchmarks.md` for the machine): one complete run of the four classes passed 9 of 9 tests in 5 min 58 s. Earlier runs of the same suite had failed, and each failure was a real defect that was fixed (listed below). A recorded demo video of that run was made with the tools in `~/projects/e2e-demo-tools` (outside the repository). See [`docs/STATUS.md`](../docs/STATUS.md).

## How it works

- Testcontainers `ComposeContainer` (version from the parent POM BOM) starts the real compose file in local mode: the Docker CLI of the host builds the images from the module jars and runs the services. Each test class starts its own stack and removes its volumes at the end (`down -v`), so classes do not see each other's data.
- Tests publish known events to `game-events` with a Kafka producer on the host (`localhost:29092`, the EXTERNAL listener, loopback only) and read `game-events-clean` and `game-events-unknown` back.
- Parquet output is copied out of the volume with `docker compose cp streaming-aggregator:/data/output ...` and read with Spark in local mode inside the test JVM. The copy is repeated until the expected rows exist (a copy taken while the job writes can be inconsistent; the poll retries).
- Everything else the scenarios need (kill and start services, run the batch job, save logs) is a plain `docker compose -p miniclip-e2e ...` command, because `ComposeContainer` only starts and stops.
- Checks use **event time**: events carry fixed 2026 timestamps, and a final event much later closes the minutes under test. The tests do not wait for wall-clock minutes. The only fixed waits are listed under "Waits" below.
- Small scale: 3 partitions, generator at 20 events/s (5000 only in the load test), streaming trigger of 2 s, the memory and CPU caps of the compose file.
- The module does not depend on the other modules: it only talks to Kafka and the Parquet files.

## Run

Needs Docker with the `docker compose` plugin, Java 21 and Maven (`./setup.sh` installs the runtimes). The module jars must exist first, because the compose file builds its images from them.

```sh
mvn -B -ntp package -DskipTests          # builds the jars the images need (large: they bundle Spark)
mvn -B -ntp -pl e2e -am verify -Pe2e     # runs the E2E tests
```

`-am` only adds the parent POM (this module depends on no other module), so no other module's tests run. Plain `mvn verify` does not run these tests: their names end in `E2E`, which Surefire and Failsafe do not select, and only the `e2e` profile includes `**/*E2E.java`.

`JAVA_VERSION` is read from the environment, or from `.tool-versions` through `scripts/java-version.sh` (the compose file requires it). Logs of every service of every class are saved to `e2e/target/e2e-logs/<class-stack>.log`.

| Property | Default | Meaning |
|----------|---------|---------|
| `-De2e.load.seconds=600` | 60 | Length of the load check (NF-5); use 600 by hand before the final tag |

## Tests

| Id | Test | Class and method | Status |
|----|------|------------------|--------|
| E2E-1 | Every service is running, the broker healthy, no container restarted | `StackSmokeE2E.e2e1_everyServiceIsUpAndStaysUp` | passed (2026-11-24) |
| E2E-2 | Generated events reach `clean`, both per-minute datasets get rows, the daily batch of today reads them | `StackSmokeE2E.e2e2_generatedEventsReachBothParquetDatasetsAndTheBatch` | passed (2026-11-24) |
| E2E-3 | Known input gives the hand-computed daily and per-minute rows | `KnownInputE2E.e2e3_knownInputGivesTheExpectedRows` | passed (2026-11-24) |
| E2E-4 | Per-minute purchases and revenue equal the totals computed from `game-events-clean` | `KnownInputE2E.e2e4_perMinuteTotalsEqualTheTotalsFromTheCleanTopic` | passed (2026-11-24) |
| E2E-5 | Schema-invalid, unmapped and malformed events are in `game-events-unknown` with their reason and in no report | `KnownInputE2E.e2e5_dirtyEventsNeverReachTheReports` | passed (2026-11-24) |
| E2E-6 | A user with no `init` counts globally and in no country row | `KnownInputE2E.e2e6_usersWithoutInitAreNotInTheCountryDatasets` | passed (2026-11-24) |
| E2E-7 | Normalizer and streaming job killed mid-run: output equals the run without restarts, no duplicates on `clean` | `ResilienceE2E.e2e7_killingTheNormalizerAndTheStreamingJobDoesNotChangeTheOutput` | passed (2026-11-24) |
| E2E-8 | A larger watermark counts a late event that a small one drops (two stacks, 10 s and 300 s) | `WatermarkE2E.e2e8_aLargerWatermarkCountsTheLateEvent` | passed (2026-11-24) |
| E2E-9 | A user with `init` in `BR` appears as `BRAZIL` in the daily, revenue and match datasets | `KnownInputE2E.e2e9_countryNameIsUsedInEveryDataset` | passed (2026-11-24) |
| NF-5 | Load at 5000 events/s: the normalizer routes every input event | `LoadE2E.nf5_theNormalizerRoutesEveryEventOfTheLoad` | passed on the GitHub runner (2026-11-25, 60 s), never run locally |

The hand-computed input and expected rows are documented in the Javadoc of [`KnownScenario`](src/test/java/com/miniclip/challenge/e2e/KnownScenario.java).

## What is not covered, and why

- **E2E-1 "healthy"**: only Kafka has a health check in `docker-compose.yml`. For the other services the test checks "running and not restarting"; their function is proved by E2E-2. Adding health checks to them would be a change of the compose file outside this issue.
- **E2E-2 wording "both Parquet datasets"**: the test checks both per-minute datasets from the stream and, after running the batch job for today, the daily dataset.
- **E2E-3 and E2E-9 on the generator's output**: they use fixed published events, not generator output, so the expected rows can be computed by hand. The generator's validity is covered by `generator` tests and E2E-2.
- **NF-5, streaming job lag**: Spark Structured Streaming does not commit offsets to a consumer group, so Kafka has no lag to read for it. The test checks the normalizer (every raw event is on `clean` or `unknown`, and none on `unknown`). A check that the Parquet row counts equal the input is not implemented: the generator sends late events that the streaming job drops by design, so equality does not hold.
- **NF-5, batch job**: not part of the load test.
- **E2E-7, restart of Kafka**: not covered; only the normalizer and the streaming job are killed.

## Waits

Where a signal exists the tests poll with a timeout (`Wait.until`). Fixed waits remain in two places: a 20 s window in E2E-1 so a crash loop can show in the restart count, and the load duration in NF-5. E2E-8 used to pause 10 s so the late event would be read by a later micro-batch than the one that moved the watermark; on the GitHub runner the Spark job was still starting after 10 s, one batch read both events and the late one was counted. It now waits for the job's own progress log (written at the end of each batch) to show that the earlier events were read.

## What the real runs found

The first runs of this suite found defects, all fixed. Most were in the suite; three were in the product:

- **Suite:** Testcontainers gives the Compose project a random suffix (the helpers used a fixed name and found nothing); a Parquet folder with no file yet raises a Spark `AnalysisException`, which is not a `RuntimeException` and escaped the retry; and a copied streaming dataset could not be read on the host, because the file sink's `_spark_metadata` log lists the **container's** absolute paths, so Spark found none of the files (the log is now removed from the throwaway copy before reading).
- **Product, cold start (E2E-1 and E2E-2):** the normalizer started before the generator had created `game-events`, went to `ERROR` (`MissingSourceTopic`) and stayed alive doing nothing, so Docker never restarted it; and the streaming job crashed when `game-events-clean` did not exist yet. Both now wait for their source topic, and the normalizer exits on a fatal error so Docker restarts it.

## Resource use

The suite uses a light profile on purpose (the laptop it was written on is easily overloaded): small CPU and memory caps per service (see `Stack.java`), Spark in `local[1]`, 4 shuffle partitions, and a 512 MB test JVM. Peaks measured during the passing run are in [`docs/benchmarks.md`](../docs/benchmarks.md). Run one class at a time with `-Dit.test=<Class>`; skip `LoadE2E` unless the machine is free.
