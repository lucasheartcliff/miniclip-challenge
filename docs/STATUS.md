# Project status

**English** · [Português](STATUS.pt-BR.md) · [Español](STATUS.es.md)

> **For:** evaluators, the project owner · **Answers:** what is delivered, how each part was checked, and what is left

Updated on 2026-11-29. It says what is done, how well each part was checked, and what is left. Numbers come from [`benchmarks.md`](benchmarks.md); the decisions behind the design are in [`adr/`](adr/README.md).

## Summary

All three levels are implemented and merged into `main` (PR #30, merge commit `08c7535`). CI passed on all four jobs (lint, test, build, end-to-end) on the GitHub runner before the merge. The end-to-end job ran the full E2E suite, **10 of 10 tests**, including the 5000 events/s load test (NF-5, 60 s). The normalizer gaps found by the gap analysis were then resolved or accepted (PRs #36, #37, #38, also merged after green CI). No branch other than `main` is left on the remote.

| Issue | What | How far it was checked |
|-------|------|------------------------|
| #2, #14 | Maven scaffold, setup script, CI; PRD, requirements, plan | CI; `setup.sh` never run end to end (see below) |
| #17 | ADRs, 5000 events/s target, AI-usage record | documents |
| #20 | CI without the dependency scan job | CI; the history of `ci.yml` was rewritten with approval |
| #5 | `common`: events, schema validation, JSON | unit tests, 97 % coverage |
| #6, #7 | `generator`: simulation core and Kafka service | unit and integration tests; a mutation check; run in Compose; survived a Kafka outage |
| #4 | Docker Compose with Kafka | smoke script, volume persistence, run in Compose |
| #8, #9 | `normalizer`: rule engine, Kafka Streams topology | integration tests; run in Compose: 347,955 events in, 347,955 out, lag 0 |
| #10 | `batch-aggregator` | integration tests; run in Compose; equal to an independent recomputation |
| #11, #12 | Streaming: user-to-country state, per-minute aggregations | unit and integration tests, including restart from the checkpoint; run in Compose; exact match with an independent recomputation on 9 closed minutes |
| #13 | ADRs, final README, E2E module, CI e2e job | E2E-1 to E2E-9 pass locally; 10 of 10 (with NF-5) pass in CI |
| #31 | Every quality rule declares `new-field`; a new field never overwrites (`target-exists`); optional `events` filter ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.md)) | unit tests; CI including E2E |
| #33, #34, #35 | Normalizer gaps: contract with the Spark jobs checked at startup; rules and mappings mounted at deploy time ([ADR 0026](adr/0026-rules-and-mappings-mounted-at-deploy-time.md)); event-level transformations and rules built in code ([ADR 0027](adr/0027-event-level-transformations.md)). Status per gap: [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) | unit tests, a mutation check, one new integration test; CI including E2E |
| #29 | Scripts that record one captioned demo video per component and one of the whole system ([`demo/README.md`](../demo/README.md)); the videos are committed in [`demo/videos/`](../demo/videos/) (#52) | all five videos recorded again on 2026-11-29 on the light profile, after `mvn verify` passed (321 tests); shellcheck in CI |
| #54 to #57 | Every document in English, Brazilian Portuguese and Spanish, with a language line under each title ([ADR 0028](adr/0028-documentation-in-three-languages.md)); the videos stay in English | `CheckDocs` in CI (links, both translations present); the anchors of the translations checked once with a script |

## Checked in real execution

Details, settings and the machine are in [`benchmarks.md`](benchmarks.md).

- Generator: about 4,800 events/s into 6 partitions; no failures while Kafka was stopped for 25 s.
- Normalizer: 347,955 events in `game-events`, 347,955 on `game-events-clean`, consumer lag 0.
- Batch job: 40 rows and 17,667 distinct users on 216,899 events, equal to a separate Python recomputation.
- Streaming job: exact match with a separate recomputation on 9 closed minutes (413,301 events), both datasets; backlog drained at about 25 thousand events/s (global) and 11.5 thousand (by country) with 2 CPUs and 1.5 GB.
- E2E suite in CI (GitHub-hosted runner): 10 of 10, NF-5 included (the normalizer routed every event of 60 s at 5000 events/s). The first CI run exposed a timing assumption in E2E-8 (a fixed 10 s pause); it now waits for the streaming job's progress log.
- Bugs that only running things found: the normalizer stayed dead after starting before its source topic existed, and the streaming job crashed on a missing topic; `close()` waited minutes for delayed events; `setTimeoutTimestamp` is invalid for processing-time timeouts; a number like `1e999` crashed the normalizer (poison pill); an `init` and an event in the same millisecond gave a country that depended on arrival order; Spark's 200 shuffle partitions kept 2 CPUs busy while idle; the non-root container could not write to a new volume; and, in the E2E module, a random Compose project name and an unhandled Spark `AnalysisException`.

## Not verified

- **A 10-minute sustained load** (NF-5 ran for 60 s only, in CI).
- **`setup.sh` end to end.** The dependency scan it runs downloads the NVD database, which takes over an hour without an API key; only the steps before the scan, and the `JAVA_VERSION` step on a copy, were tested.
- **Dependency scanning in CI.** Not in CI at all (ADR 0015); the Spark and Kafka dependencies were never scanned.
- Latency of a minute row with 8 shuffle partitions (measured only with 200: 152 to 169 s with a 120 s watermark); events delivered very late (switched off in the checks on purpose); the `Main` classes of the services (run only in Compose, so module coverage is 88 to 90 %).
- Every local measurement is a single run on a shared laptop.

## Level tags

Created on 2026-11-27 by the rule in [`test-plan.md`](test-plan.md) section 9, after the unit tests passed at each tagged commit (the E2E suite is part of the last one only, run in CI for PR #30):

| Tag | Commit | What works from there |
|-----|--------|-----------------------|
| `level-2-semi-pro` | `9130045` (#26, normalizer topology) | generator and normalizer |
| `level-1-beginner` | `e563951` (#27, batch job) | generator, normalizer and daily batch |
| `level-3-pro` | `08c7535` (#30, final merge) | the whole pipeline, E2E suite included |

The normalizer gap fixes (#33 to #35) came after `level-3-pro` and are only on `main`.

## What is left

1. **CI and security.** Decide whether to restore the dependency scan (set the `NVD_API_KEY` repository secret, then add the job back as ADR 0015 describes).
2. **Open questions to the recruiter** (`Q1` to `Q15` in [`assumptions.md`](assumptions.md)): only volume, levels, invalid events and AI use have answers; the rest are still assumptions.
3. **Optional: the 10-minute load test.** `mvn -B -ntp -pl e2e -am verify -Pe2e -Dit.test=LoadE2E -De2e.load.seconds=600`. It needs a free machine; stop the other Docker containers first.

## Resume

```sh
git checkout main && git pull
./setup.sh                      # slow the first time (dependency scan); set NVD_API_KEY in .env to speed it up
KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 \
  docker compose up -d --build kafka generator normalizer streaming-aggregator    # light run
docker compose down -v          # always when done
```

New work branches from `main`; CI runs on pull requests to `main`.
