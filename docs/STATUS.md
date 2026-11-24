# Project status

Written on 2026-11-24 to hand the work over. It says what is done, how well each part was checked, and what is left. Numbers come from [`benchmarks.md`](benchmarks.md); the decisions behind the design are in [`adr/`](adr/README.md).

## Summary

All three levels are implemented. The Beginner and Semi-Pro parts and the Pro streaming job were run for real in Docker Compose and checked against an independent calculation. The E2E suite is written and compiles, but **no complete E2E run has finished yet**, so it counts as unverified. Nothing but the scaffold and the first documents is merged into `main`.

| Issue | What | Branch (PR) | How far it was checked |
|-------|------|-------------|------------------------|
| #2, #14 | Maven scaffold, setup script, CI; PRD, requirements, plan | merged (#16, #15) | merged; `setup.sh` never run end to end (see below) |
| #17 | 16 ADRs, 5000 events/s target, AI-usage record | `17-docs-adrs` (#18, open) | documents |
| #20 | CI without the dependency scan job | `20-ci-remove-security` (#21, open, stacked on #18) | CI file parses; the history of `ci.yml` was rewritten with approval |
| #5 | `common`: events, schema validation, JSON | `5-common-event-model` (#19, open) | unit tests, 97 % coverage |
| #6 | `generator` simulation core | `6-generator-core` (#23, open, stacked on #19) | unit tests; a mutation check |
| #4 | Docker Compose with Kafka | `4-compose-kafka` (#22, open) | smoke script, volume persistence, run in Compose |
| #7 | `generator` Kafka service | `7-generator-kafka` (#24) | integration tests; run in Compose; survived a Kafka outage |
| #8, #9 | `normalizer`: rule engine, Kafka Streams topology | `8-normalizer-rules` (#25), `9-normalizer-topology` (#26) | integration tests; run in Compose: 347,955 events in, 347,955 out, lag 0 |
| #10 | `batch-aggregator` | `10-batch-aggregator` (#27) | integration tests; run in Compose; equal to an independent recomputation |
| #11 | Streaming user-to-country state | `11-streaming-state` (#28) | unit and integration tests, including restart from the checkpoint |
| #12 | Streaming per-minute aggregations | `12-streaming-minute` (not in a PR) | integration tests; run in Compose; exact match with an independent recomputation on 9 closed minutes |
| #13 | ADRs, final README, E2E module, CI e2e job | `13-e2e-final` (not in a PR) | documents; the E2E module **compiles, never completed a run** |

PRs #24 to #28 show as "merged" only because their branches were merged into the `integration` branch (a GitHub effect); a person has not reviewed or merged them into `main`.

The branch to validate everything is **`integration`**: it contains every branch above.

## Checked in real execution

Details, settings and the machine are in [`benchmarks.md`](benchmarks.md).

- Generator: about 4,800 events/s into 6 partitions; no failures while Kafka was stopped for 25 s.
- Normalizer: 347,955 events in `game-events`, 347,955 on `game-events-clean`, consumer lag 0.
- Batch job: 40 rows and 17,667 distinct users on 216,899 events, equal to a separate Python recomputation.
- Streaming job: exact match with a separate recomputation on 9 closed minutes (413,301 events), both datasets; backlog drained at about 25 thousand events/s (global) and 11.5 thousand (by country) with 2 CPUs and 1.5 GB.
- Bugs that only running things found: `close()` waited minutes for delayed events; `setTimeoutTimestamp` is invalid for processing-time timeouts; a number like `1e999` crashed the normalizer (poison pill); an `init` and an event in the same millisecond gave a country that depended on arrival order; Spark's 200 shuffle partitions kept 2 CPUs busy while idle; the non-root container could not write to a new volume; and, in the E2E module, a random Compose project name and an unhandled Spark `AnalysisException`.

## Not verified

- **E2E suite (`e2e/`).** Three attempts were started. They found and fixed two bugs in the module (random project name, Spark exception while the Parquet folder is empty), then were stopped because the machine became too slow. No class has finished, so none of E2E-1 to E2E-9 or NF-5 has a result. See "Resume" below.
- **`setup.sh` end to end.** The dependency scan it runs downloads the NVD database, which takes over an hour without an API key; only the steps before the scan, and the `JAVA_VERSION` step on a copy, were tested.
- **CI.** It only runs on pull requests to `main`, so the stacked PRs had no checks. The dependency scan is not in CI at all (ADR 0015); the Spark and Kafka dependencies were never scanned.
- Latency of a minute row with 8 shuffle partitions (measured only with 200: 152 to 169 s with a 120 s watermark); sustained load for 10 minutes (NF-5); events delivered very late (switched off in the checks on purpose); the `Main` classes of the services (run only in Compose, so module coverage is 88 to 90 %).
- Every measurement is a single run on a shared laptop.

## What is left

1. **Finish the E2E run, lightly.** Run one class at a time, with the other Docker containers on the machine stopped:
   ```sh
   mvn -B -ntp package -DskipTests                  # jars the images need
   mvn -B -ntp -pl e2e -am verify -Pe2e -Dit.test=KnownInputE2E
   ```
   Then `StackSmokeE2E`, `ResilienceE2E` and `WatermarkE2E` (about 5 minutes each). Skip `LoadE2E` (5000 events/s) unless the machine is free. Lower the CPU caps in `docker-compose.yml` first if the machine struggles. Expect to fix more details of the module on the way (the copy of the Parquet folder out of the volume, the three fixed waits). When a class passes, change its status in `e2e/README.md` and `docs/test-plan.md`.
2. **Demo video.** Tools are outside the repository, in `~/projects/e2e-demo-tools` (see its README). They need one complete run, and `make-video.js` has never run yet.
3. **Review and merge.** There are 10 open or stacked branches. Merge order: #18, #19, #21, #22, #23, then the `integration` chain (#7 to #13). Alternatively open one pull request from `integration` to `main`. Nobody except the owner should merge.
4. **Tags.** Not created. Rule and commands: [`test-plan.md`](test-plan.md) section 9 (`level-2-semi-pro` on the normalizer merge, `level-1-beginner` on the batch merge, `level-3-pro` on the final merge).
5. **CI and security.** Decide whether to restore the dependency scan (set the `NVD_API_KEY` repository secret, then add the job back as ADR 0015 describes) and make CI run on pull requests to the branches of the chain.
6. **Open questions to the recruiter** (`Q1` to `Q15` in [`assumptions.md`](assumptions.md)): only volume, levels, invalid events and AI use have answers; the rest are still assumptions.
7. **Clean up.** The old `2-java-scaffold` branch (closed PR #3) still exists on the remote, and a broken worktree is registered at `~/2-java-scaffold`. About 14 local worktrees under `~/projects/` can be removed after the merges.

## Resume

```sh
git fetch && git checkout integration
./setup.sh                      # slow the first time (dependency scan); set NVD_API_KEY in .env to speed it up
KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 \
  docker compose up -d --build kafka generator normalizer streaming-aggregator    # light run
docker compose down -v          # always when done
```

Local state at the time of writing: `integration` and `13-e2e-final` had commits that were **not pushed** (the two E2E fixes and this document); push them before anything else.
