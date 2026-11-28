# Test plan

> **For:** developers, evaluators · **Answers:** which tests exist for what (`UT`, `IT`, `CT`, `E2E`, `NF`), where each kind runs, and how to generate the test report and cut the level tags

How every component is verified on its own and how the components are verified together. Requirement ids come from [`Requirements.md`](../Requirements.md); behavior decisions from [`assumptions.md`](assumptions.md).

## 1. Strategy

Four layers, from cheap and many to expensive and few (the test pyramid):

| Layer | Scope | Dependencies | Runs |
|-------|-------|--------------|------|
| Unit (`UT`) | One class or function | None | Every build |
| Component integration (`IT`) | One module end to end against real infrastructure | Kafka in a container (Testcontainers); Spark in local mode; `TopologyTestDriver` for Kafka Streams topologies | Every build in CI |
| Contract (`CT`) | The data handed from one module to the next | JSON Schemas in `challenge/schemas/` plus the clean-event schema | Every build |
| System (`E2E`) | The whole stack as shipped | `docker compose` with all services | CI (own job) and locally before a release tag |

Rules:

- No mocks at the Kafka boundary in `IT` and `E2E`: a real broker is used (global testing standard).
- Time is injected (a `Clock`), never read from the system clock, so windows and watermarks are deterministic.
- `IT` and `E2E` assert on observable output (topic contents, Parquet rows), not on internal state.
- A test names the requirement it covers (`REQ-*`) in its display name or Javadoc.
- Coverage target for new code: 100 %, measured on unit and component tests.

## 2. Unit tests per component

### `common`

| Id | Test | Covers |
|----|------|--------|
| UT-C-1 | Each schema accepts a valid event and rejects: missing required field, wrong type, extra property | REQ-EVT-6 |
| UT-C-2 | `user-id` accepts string and integer; rejects empty and longer than 50 chars | REQ-EVT-6 |
| UT-C-3 | `match.game-tier` is read as 1..5 despite the duplicated `minimum` | assumptions |
| UT-C-4 | JSON serialization round-trips every event type without losing fields | REQ-EVT-6 |

### `generator`

| Id | Test | Covers |
|----|------|--------|
| UT-G-1 | A user's first emitted event is always `init` | REQ-EVT-2 |
| UT-G-2 | `match` only involves two distinct users that already sent `init` | REQ-EVT-3, REQ-EVT-4 |
| UT-G-3 | `in-app-purchase` is only emitted for users that already sent `init` | REQ-EVT-2, REQ-EVT-5 |
| UT-G-4 | Every generated event validates against its schema | REQ-EVT-6 |
| UT-G-5 | `time` is epoch milliseconds from the injected clock | assumptions |
| UT-G-6 | Countries are valid ISO 3166-1 alpha-2 codes | assumptions |
| UT-G-7 | Late-event rates and delay ranges follow the configuration (seeded random) | assumptions |
| UT-G-8 | Same seed produces the same event sequence | reproducibility |
| UT-G-9 | Invalid configuration (negative rate, rate > 1) fails at startup with a clear message | robustness |

### `normalizer`

| Id | Test | Covers |
|----|------|--------|
| UT-N-1 | Upper-case rule transforms a string field and leaves other fields untouched | REQ-SP-2 |
| UT-N-2 | Id -> name rule maps `BR` to `BRAZIL` into the target field and keeps the source field | REQ-SP-3 |
| UT-N-3 | Id with no mapping yields an "unmapped" result, not an exception | assumptions |
| UT-N-4 | `user-id` integer becomes a string | assumptions |
| UT-N-5 | A rule for a new field is added by configuration only, no code change | REQ-SP-4, REQ-SP-5 |
| UT-N-6 | A new transformation is added with one class plus a registry entry; unknown transformation name fails at startup | REQ-SP-4, REQ-SP-5 |
| UT-N-7 | Rules apply in a defined order; overwriting rules are idempotent when applied twice | correctness |
| UT-N-8 | The mapping file has no duplicate keys and every alpha-2 code is upper-case | data quality |
| UT-N-9 | Each rule declares `new-field`; invalid combinations of `new-field`, `target` and `events` fail at load time; a new-field rule never overwrites (`target-exists`) and an `events` list limits the rule to those event types | REQ-SP-3, REQ-SP-4, ADR 0025 |
| UT-N-10 | At startup the normalizer cleans one sample of each event type with the loaded rules and refuses to start when a field the Spark jobs read (`CleanEventContract`) is missing, has the wrong type, or the sample is rejected | data contract, gap G6 |
| UT-N-11 | A rule with `"input": "event"` computes a new field from several fields of one event type, sees fields written by earlier rules, cannot change the event, and follows `target-exists`; inconsistent `input`, `field`, `new-field` or transformation kind fail at load time; rules built with `Normalizer.of` pass the same checks | REQ-SP-4, gaps G3 and G4 |

### `batch-aggregator`

| Id | Test | Covers |
|----|------|--------|
| UT-B-1 | Counts distinct users per `(day, country_name, platform)` | REQ-B-S3 |
| UT-B-2 | A user with several `init` in the same combination counts once | assumptions |
| UT-B-3 | A user in two combinations counts once in each | assumptions |
| UT-B-4 | Day boundaries are UTC (events at 23:59:59.999 and 00:00:00.000) | assumptions |
| UT-B-5 | Only `init` events contribute; purchases and matches are ignored | assumptions |
| UT-B-6 | Empty input produces an empty result, not an error | robustness |

### `streaming-aggregator`

| Id | Test | Covers |
|----|------|--------|
| UT-S-1 | Purchases per minute count correctly | REQ-P-1 |
| UT-S-2 | Revenue sums as an exact `DECIMAL(38,18)` with no rounding (0.1 + 0.2 is 0.3; 0.999 and 12.345 are kept; ADR 0024) | REQ-P-2 |
| UT-S-3 | Distinct users per minute include `init`, purchase users and both match players, with `user-b` counted when post-match info is absent | REQ-P-3 |
| UT-S-4 | Country revenue uses the country from state | REQ-P-4 |
| UT-S-5 | A match counts once per player country; same-country players count once | REQ-P-5 |
| UT-S-6 | A user with no known country counts globally and not per country; no placeholder country | assumptions |
| UT-S-7 | The most recent `init` wins in the country state | assumptions |
| UT-S-8 | State entries expire after the TTL | assumptions |
| UT-S-9 | Windows use event time; an event beyond the configured watermark is dropped and counted | assumptions |
| UT-S-10 | Watermark value comes from configuration and changes which events are dropped | assumptions |

## 3. Component integration tests

Each one starts the real infrastructure it needs and checks the module's observable output.

| Id | Module | Test | Covers |
|----|--------|------|--------|
| IT-G-1 | `generator` | Against a real Kafka, events appear on `game-events`, all schema-valid, keyed by `user-id` | REQ-B-K2, REQ-B-K3 |
| IT-G-2 | `generator` | Consuming the topic from the start, the first record of every user is an `init` (per-partition order preserved) | REQ-EVT-2 |
| IT-G-3 | `generator` | The topic is created automatically when it does not exist | REQ-B-K4 |
| IT-G-4 | `generator` | Kafka unavailable at start: the producer retries with backoff and recovers when Kafka returns | resilience |
| IT-N-1 | `normalizer` | A raw event published to `game-events` arrives on `game-events-clean` with `platform` upper-cased and `country_name` added | REQ-SP-2, REQ-SP-3, REQ-SP-6 |
| IT-N-2 | `normalizer` | An unmapped country id arrives unchanged on `game-events-unknown` with `reason: unmapped-id` and not on `clean` | REQ-SP-6 |
| IT-N-3 | `normalizer` | A schema-invalid event goes to `unknown` with `reason: schema-invalid` | assumptions |
| IT-N-4 | `normalizer` | Bytes that are not JSON go to `unknown` with `reason: malformed` and the application keeps running | assumptions |
| IT-N-5 | `normalizer` | No event appears on both output topics, over a mixed batch of valid and invalid events | assumptions |
| IT-N-6 | `normalizer` | After a restart in the middle of a batch there are no duplicates on the output (exactly-once) | assumptions |
| IT-N-7 | `normalizer` | With `NORMALIZER_RULES_FILE` and `NORMALIZER_MAPPINGS_DIR`, the service uses the mounted rules (an extra rule with a new mapping) and a replaced country mapping | REQ-SP-4, gap G1 |
| IT-B-1 | `batch-aggregator` | Reading a known set of events from Kafka, the Parquet output has the expected rows and values | REQ-B-S3 |
| IT-B-2 | `batch-aggregator` | Running the same day twice leaves the same rows (partition overwrite, no duplicates) | assumptions |
| IT-B-3 | `batch-aggregator` | Running two different days does not touch the other day's partition | assumptions |
| IT-S-1 | `streaming-aggregator` | Known events produce the expected per-minute global rows in Parquet | REQ-P-1..3 |
| IT-S-2 | `streaming-aggregator` | Known events produce the expected per-minute country rows (revenue and matches) | REQ-P-4, REQ-P-5 |
| IT-S-3 | `streaming-aggregator` | A late event inside the watermark updates its minute before it closes; one beyond it is dropped | assumptions |
| IT-S-4 | `streaming-aggregator` | After a stop and restart from the checkpoint, the country state and the output are intact and no minute is duplicated | assumptions |
| IT-S-5 | `streaming-aggregator` | A minute with no events produces no row | assumptions |
| IT-S-6 | `streaming-aggregator` | On first start it rebuilds the country state from the retained `init` events | assumptions |

## 4. Contract tests

| Id | Producer -> consumer | Test |
|----|----------------------|------|
| CT-1 | `generator` -> `normalizer` | A large sample of generated events validates against `challenge/schemas/` |
| CT-2 | `normalizer` -> Spark jobs | Every event on `game-events-clean` validates against the clean-event schema (`platform` upper-case, `user-id` string, `country_name` present) |
| CT-3 | `normalizer` | Raw schema and clean schema differ only in the fields the rules change |
| CT-4 | Spark jobs -> readers | Parquet output schemas (column names and types) match the documented datasets in `assumptions.md` |

## 5. System tests (end to end)

Run against the full `docker compose` stack by the [`e2e`](../e2e/README.md) module (ADR 0023). Events are published with a fixed input, then results are read from the topics and from the Parquet volume. Time-dependent checks use event time, so they do not depend on wall-clock waits (the few fixed waits are listed in the module README).

**Status: E2E-1 to E2E-9 pass locally; on the GitHub runner (2026-11-25) all 10 pass, including NF-5 (load at 5000 events/s, 60 s). The first CI run failed E2E-8 on a fixed 10 s pause, now replaced by a wait on the job's progress.** The suite ran on 2026-11-24 with a light resource profile (see `docs/benchmarks.md` for the machine): one complete run of the four classes passed 9 of 9 tests in 5 min 58 s. Earlier runs of the same suite had failed, and each failure was a real defect that was fixed (listed below). Details in `e2e/README.md`.

| Id | Test | Covers | Implemented as | Status |
|----|------|--------|----------------|--------|
| E2E-1 | `docker compose up` on a clean checkout starts every service and all of them become healthy | REQ-DEL-1 | `StackSmokeE2E.e2e1_everyServiceIsUpAndStaysUp` (Kafka health check; the other services have none, so "running and not restarting") | passed (2026-11-24) |
| E2E-2 | Happy path: generated events flow to `clean`, and both Parquet datasets get rows within a bounded time | REQ-GEN-4 | `StackSmokeE2E.e2e2_generatedEventsReachBothParquetDatasetsAndTheBatch` | passed (2026-11-24) |
| E2E-3 | Known input -> exact expected output: a fixed set of `init`, `match` and purchase events produces hand-computed daily and per-minute rows | REQ-B-S3, REQ-P-* | `KnownInputE2E.e2e3_knownInputGivesTheExpectedRows` | passed (2026-11-24) |
| E2E-4 | Consistency: for the same input, the sum of per-minute purchases and revenue equals the totals computed independently from `game-events-clean` | REQ-P-1, REQ-P-2 | `KnownInputE2E.e2e4_perMinuteTotalsEqualTheTotalsFromTheCleanTopic` | passed (2026-11-24) |
| E2E-5 | Dirty data never reaches reports: injected invalid and unmappable events appear in `game-events-unknown` and in no Parquet output | REQ-GEN-3 | `KnownInputE2E.e2e5_dirtyEventsNeverReachTheReports` | passed (2026-11-24) |
| E2E-6 | Ordering: no report counts a purchase or match whose user has no `init` in the country datasets | REQ-EVT-2 | `KnownInputE2E.e2e6_usersWithoutInitAreNotInTheCountryDatasets` | passed (2026-11-24) |
| E2E-7 | Resilience: kill and restart the normalizer and the streaming job mid-run; the final output equals a run without restarts | assumptions | `ResilienceE2E.e2e7_killingTheNormalizerAndTheStreamingJobDoesNotChangeTheOutput` (Kafka is not restarted) | passed (2026-11-24) |
| E2E-8 | Configurable watermark: with a larger value, a late event that was dropped before is now counted | assumptions | `WatermarkE2E.e2e8_aLargerWatermarkCountsTheLateEvent` (two stacks: 10 s and 300 s) | passed (2026-11-24) |
| E2E-9 | Full country path: a user with `init` in `BR` produces rows labeled `BRAZIL` in the daily, revenue and match datasets | REQ-SP-3, REQ-P-4, REQ-P-5 | `KnownInputE2E.e2e9_countryNameIsUsedInEveryDataset` | passed (2026-11-24) |

Differences from the plan above: E2E-3 to E2E-9 publish fixed events instead of using the generator, so the expected rows can be computed by hand; E2E-6 is checked on the outputs (a user without `init` is in the global figures and in no country row), not by inspecting the input order.

## 6. Non-functional checks

| Id | Check | How |
|----|-------|-----|
| NF-1 | Dependencies have no high or critical vulnerabilities | OWASP dependency-check, run by `setup.sh` and `mvn -Psecurity verify`; fails at CVSS >= 7; not part of CI (ADR 0015) |
| NF-2 | Logs are JSON and contain no sensitive data | Unit test on the log layout; review |
| NF-3 | Shell scripts are valid POSIX `sh` | `shellcheck` in the lint stage |
| NF-4 | `setup.sh` is idempotent | Run twice by hand; the second run changes nothing and exits 0 (not run in CI) |
| NF-5 | Throughput at the default rate (5000 events/s) runs for 10 minutes with no growing consumer lag in the normalizer and both Spark jobs, and the output equals the input count | 60-second version in the E2E job (`LoadE2E`, not run yet); 10-minute version manual before the final tag (`-De2e.load.seconds=600`). It checks the normalizer only: every raw event is on `clean` or `unknown`. Spark does not commit offsets, so its lag is not read, and Parquet counts differ from the input by design (late events are dropped) |

## 7. Where each layer runs

| Stage in CI | Runs |
|-------------|------|
| Lint | formatting, `shellcheck` |
| Test | `UT`, `CT`, `IT` (Testcontainers needs Docker on the runner) |
| Build | compile and package the jars |
| E2E (separate job, after Build) | `E2E`, with the Compose stack: `mvn -pl e2e -am verify -Pe2e` |

The dependency vulnerability scan (NF-1) is not a CI stage: it runs in `setup.sh` and with `mvn -Psecurity verify` (ADR 0015).

E2E is a separate job because it is slow, and its tests are not part of plain `mvn verify` (ADR 0023). It must pass before a level tag is created.

## 8. Mapping to issues

Each issue lists the `UT`, `IT` and `CT` ids it must deliver in its acceptance criteria. `E2E-*` are delivered by the final integration issue, with `E2E-1` and `E2E-2` available as soon as the first two services run in Compose.

## 9. How to cut the level tags

A level tag marks the first commit where that level works end to end in the Compose stack. The Beginner batch job reads the cleaned topic that the normalizer produces (ADR 0013), so it cannot run on real data before the normalizer exists. The tags therefore follow the delivery order: `level-2-semi-pro` on the normalizer merge (generator and normalizer work), `level-1-beginner` on the batch merge (generator, normalizer and batch work) and `level-3-pro` on the final merge (streaming job and E2E suite). `level-2-semi-pro` is thus an ancestor of `level-1-beginner`: levels describe scope, not chronology.

The tags are created by the owner after the merges, not by this repository's work. Find the merge commit of each component PR and tag it in this order:

```sh
git checkout main && git pull --ff-only
git log --first-parent --oneline          # find the merge commit of each component PR

# 1. Semi-Pro: generator and normalizer work end to end
git tag -a level-2-semi-pro <merge-commit-of-the-normalizer-PR> -m "Level 2: Kafka Streams data quality"
# 2. Beginner: the daily batch job, which reads the normalizer's output
git tag -a level-1-beginner <merge-commit-of-the-batch-aggregator-PR> -m "Level 1: generator and daily batch"
# 3. Pro: the streaming job and the final integration (E2E suite, README, ADRs)
git tag -a level-3-pro <merge-commit-of-the-final-PR> -m "Level 3: Spark Streaming minute aggregations"

git push origin level-2-semi-pro level-1-beginner level-3-pro
```

Before tagging, run the checks of that point in the history. The E2E suite is only part of the last one.

## 10. Test report

[`test-report.html`](test-report.html) lists every test method found in the sources with its result from the Maven XML reports. It is generated by [`scripts/TestReport.java`](../scripts/TestReport.java), a single-file Java program (no other runtime needed):

```sh
# from a local run (results taken as current)
mvn verify
java scripts/TestReport.java docs/test-report.html

# from the CI of a commit, with integration and E2E results, without running anything heavy locally
gh run download <run-id> -n test-reports -D /tmp/reports      # unit and integration reports
gh run download <run-id> -n e2e-logs -D /tmp/reports/e2e/target   # E2E reports (the artifact is rooted at e2e/target)
java scripts/TestReport.java docs/test-report.html /tmp/reports@<commit-the-run-tested>
```

A result is **stale** when the code it exercises changed between the commit the tests ran on and the current commit.

## 11. QA review of 2026-11-24

A senior-QA review of the test list looked for missing tests. What it found, and what happened to each item:

| Priority | Missing test | Why it matters | Status |
|----------|--------------|----------------|--------|
| P0 | Regression tests for the start-up and shutdown bugs | normalizer before its topic, normalizer exit on ERROR, streaming without its topic, generator flush on SIGTERM | Partly done: `GracefulStop` and `FatalErrorPolicy` are unit-tested; the start-up order still needs Docker |
| P0 | Numbers in the generator configuration | NaN and Infinity passed the rate guard; seed and max users saturated | Done: numbers are parsed strictly (bug fixed) |
| P0 | A future-dated event poisons the watermark | one event in year 2100 moves the watermark and later normal events are dropped as late | Open: needs a product rule on how far from the clock an event time may be |
| P0 | Rerun of a day whose events are gone; first run of an empty day | the old partition stayed; a first run failed with `UNABLE_TO_INFER_SCHEMA` | Done: two bugs found by failing tests, fixed |
| P1 | Two batch runs of the same day at once | race on the partition overwrite | Open |
| P1 | Two matches of the same players in the same millisecond; a self-match | the match key is `time\|a\|b` | Done: self-match tested; the collision is a documented limit (no match id in the schema) |
| P1 | Kafka broker restart, network partition | the E2E suite only kills the normalizer and the streaming job | Open: needs Docker |
| P1 | Two normalizer instances; SIGKILL in a large batch | exactly-once only tested with one instance and small data | Open: needs Docker |
| P1 | Hostile and boundary data | length limits, unicode, huge integers, duplicate keys, 1 MB payloads, fuzzed bytes | Done at unit level (validator and normalizer, 3,000 random payloads); not through a real Kafka |
| P2 | Differential and metamorphic tests of the aggregations | a reference model against Spark on random streams | Done: batch and streaming, fixed seeds; no defect found |
| P2 | Load and soak | NF-5 at 5000 events/s for an hour or more | Partly done: NF-5 passed for 60 s in CI; no soak test |
| P2 | Test-suite quality | mutation testing, the `Main` classes, fixed sleeps | Open, except a few targeted mutation checks |

