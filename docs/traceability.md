# Traceability matrix

**English** · [Português](traceability.pt-BR.md) · [Español](traceability.es.md)

> **For:** evaluators, developers · **Answers:** for every requirement and decision, where it was decided, where it is implemented, what verifies it, and whether it is met

One row per requirement of [`Requirements.md`](../Requirements.md) (`REQ-*`, and the owner's decisions `D-*`) and of the [PRD](PRD.md) (`FR-*`, `NFR-*`). The verification method (T test, I inspection, D demonstration, A analysis) is defined in `Requirements.md`. Test ids are defined in [`test-plan.md`](test-plan.md); their latest results are in [`test-report.html`](test-report.html) and [`STATUS.md`](STATUS.md).

`scripts/CheckDocs.java` runs in CI and fails if a requirement has no row, if a row cites an id that is not defined, or if a row has no evidence.

**Status**: **Met** means the evidence passes. **Partly met** means part of the requirement is not verified or not done, and the note says which part.

## Challenge: overview and events

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| REQ-GEN-1 | ADR 0001 | all modules | E2E-2 | Met |
| REQ-GEN-2 | ADR 0004, ADR 0010 | `normalizer`, `streaming-aggregator` | IT-N-1, IT-S-1 | Met |
| REQ-GEN-3 | ADR 0005, ADR 0013 | `normalizer`, both Spark jobs | E2E-5, IT-N-2 | Met |
| REQ-GEN-4 | ADR 0001, ADR 0003 | the Compose stack | E2E-2 | Met |
| REQ-EVT-1 | `assumptions.md` | `generator` | UT-G-1 | Met |
| REQ-EVT-2 | `assumptions.md` | `generator` | UT-G-1, UT-G-3, IT-G-2, E2E-6 | Met |
| REQ-EVT-3 | `assumptions.md` | `generator` | UT-G-2 | Met |
| REQ-EVT-4 | `assumptions.md` | `generator` | UT-G-2 | Met |
| REQ-EVT-5 | `assumptions.md` | `generator` | UT-G-3 | Met |
| REQ-EVT-6 | ADR 0004 | `common` (schema validation), `generator` | UT-C-1, UT-C-2, UT-C-3, UT-G-4, CT-1 | Met |

## Challenge: delivery and constraints

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| REQ-DEL-1 | ADR 0002 | `docker-compose.yml`, `setup.sh` | E2E-1; inspection of the quick start in `README.md` | Met |
| REQ-DEL-2 | NFR-7 | every module | Inspection: Javadoc on every public class and method (NFR-7) | Met |
| REQ-DEL-3 | — | this repository | Inspection: every component builds from source with `mvn package` | Met |
| REQ-DEL-4 | ADR 0002 | Java 21, Maven | Inspection of `.tool-versions` | Met |
| REQ-DEL-5 | `assumptions.md` | `docs/assumptions.md`, `docs/adr/` | Inspection: each open point has a recorded behavior | Met |
| REQ-DEL-6 | `assumptions.md` | questions `Q1` to `Q15` | Inspection: the questions were sent; four have answers (REQ-CLR-1 to REQ-CLR-4) | Met |

## Beginner

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| REQ-B-K1 | ADR 0002, ADR 0003 | `docker-compose.yml` (Kafka 3.9.0) | E2E-1; integration tests start a real Kafka (ADR 0022) | Met |
| REQ-B-K2 | ADR 0003 | `generator` | IT-G-1 | Met |
| REQ-B-K3 | ADR 0003 | `generator` | IT-G-1 | Met |
| REQ-B-K4 | ADR 0003 | Kafka topic auto-creation | IT-G-3 | Met |
| REQ-B-S1 | ADR 0020 | `batch-aggregator` (embedded Spark 4.0.1) | IT-B-1 | Met |
| REQ-B-S2 | ADR 0011, ADR 0021 | `batch-aggregator` | UT-B-1, IT-B-1 | Met |
| REQ-B-S3 | ADR 0011, ADR 0017, ADR 0021 | `batch-aggregator` | UT-B-1, UT-B-2, UT-B-3, UT-B-4, UT-B-5, IT-B-1, IT-B-2, E2E-3, CT-4 | Met |

## Semi-Pro

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| REQ-SP-1 | ADR 0004, ADR 0025 | `normalizer` rules, `quality-rules.json` | UT-N-1, UT-N-7, UT-N-9 | Met |
| REQ-SP-2 | ADR 0004 | `uppercase` transformation | UT-N-1, IT-N-1 | Met |
| REQ-SP-3 | ADR 0004, ADR 0009 | `map-id` transformation, `countries.csv` | UT-N-2, UT-N-3, UT-N-8, IT-N-1, E2E-9 | Met |
| REQ-SP-4 | ADR 0004, ADR 0025, ADR 0026, ADR 0027 | `TransformationRegistry`, `RulesLoader`, `EventTransformation` | UT-N-5, UT-N-6, UT-N-9, UT-N-10, UT-N-11, IT-N-7 | Met |
| REQ-SP-5 | ADR 0004, ADR 0027 | `normalizer` rules engine | UT-N-5, UT-N-6, UT-N-11 | Met |
| REQ-SP-6 | ADR 0003, ADR 0005, ADR 0006 | `normalizer` Kafka Streams topology | IT-N-1, IT-N-2, IT-N-3, IT-N-4, IT-N-5, CT-2 | Met |

## Pro

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| REQ-P-1 | ADR 0010 | `MinuteAggregations.global` | UT-S-1, IT-S-1, E2E-3, E2E-4 | Met |
| REQ-P-2 | ADR 0024 | `MinuteAggregations.global` | UT-S-2, IT-S-1, E2E-4 | Met |
| REQ-P-3 | ADR 0011, ADR 0017 | `MinuteAggregations.global` | UT-S-3, IT-S-1, E2E-3 | Met |
| REQ-P-4 | ADR 0008, ADR 0018, ADR 0019 | `CountryEnricher`, `MinuteAggregations.byCountry` | UT-S-4, UT-S-6, UT-S-7, UT-S-8, IT-S-2, E2E-9 | Met |
| REQ-P-5 | ADR 0008, ADR 0018 | `MinuteAggregations.byCountry` | UT-S-5, IT-S-2, E2E-9 | Met |

## Recruiter clarifications

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| REQ-CLR-1 | ADR 0001 | all three levels | Inspection: the level tags in `STATUS.md` | Met |
| REQ-CLR-2 | ADR 0005, ADR 0006 | `normalizer`, exactly-once settings | E2E-5, IT-N-2, IT-N-6 | Met |
| REQ-CLR-3 | ADR 0007 | default rate, partitions and caps | NF-5 (60 s in CI); `benchmarks.md` | Partly met: 60 s verified; a 10-minute sustained load was not run |
| REQ-CLR-4 | ADR 0016 | `docs/ai-usage.md` | Inspection | Met |

## Functional requirements of the solution

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| FR-1 | ADR 0007 | `generator` | UT-G-1, UT-G-2, UT-G-3, IT-G-1, IT-G-2, CT-1 | Met |
| FR-2 | ADR 0009 | `generator` | UT-G-6, UT-G-7 | Met |
| FR-3 | ADR 0004, ADR 0025 | `normalizer` | UT-N-1, UT-N-2, UT-N-5, UT-N-6 | Met |
| FR-4 | ADR 0005 | `normalizer` | IT-N-2, IT-N-5, E2E-5 | Met |
| FR-5 | ADR 0021 | `batch-aggregator` | UT-B-1, IT-B-1, IT-B-2, IT-B-3 | Met |
| FR-6 | ADR 0010, ADR 0017, ADR 0024 | `streaming-aggregator` | UT-S-1, UT-S-2, UT-S-3, UT-S-4, UT-S-5, IT-S-1, IT-S-2 | Met |
| FR-7 | ADR 0010 | `STREAMING_WATERMARK_SECONDS` | UT-S-9, UT-S-10, IT-S-3, E2E-8 | Met |

## Non-functional requirements of the solution

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| NFR-1 | ADR 0002 | `.tool-versions`, `setup.sh`, `docker-compose.yml` | E2E-1, NF-4 | Partly met: `setup.sh` was never run end to end (`STATUS.md`) |
| NFR-2 | ADR 0007 | default rate, partitions and caps | NF-5; `benchmarks.md` | Partly met: 60 s verified in CI; no 10-minute run |
| NFR-3 | ADR 0006 | idempotent producer, `exactly_once_v2`, Spark checkpoints | IT-N-6, IT-S-4, E2E-7 | Met |
| NFR-4 | ADR 0014 | unit and integration tests | the test suite in CI; coverage reports (`coverage-reports` artifact) | Partly met: module coverage is 88 to 90 % because the `Main` classes run only in Compose |
| NFR-5 | ADR 0015 | `.gitignore`, `setup.sh`, `mvn -Psecurity verify` | NF-1 | Partly met: the dependency scan is not in CI (ADR 0015) |
| NFR-6 | `PRD.md` | `common` `JsonLog`, `progress` log lines | NF-2 | Met |
| NFR-7 | `PRD.md` | Javadoc, module READMEs, `docs/adr/` | Inspection; this matrix | Met |
| NFR-8 | ADR 0002, ADR 0015 | `.github/workflows/ci.yml` | NF-3; CI runs lint, test, build and E2E on every pull request | Met |

## Decisions of the project owner

| Id | Decided in | Implemented in | Verified by | Status |
|----|------------|----------------|-------------|--------|
| D-1 | ADR 0009 | `countries.csv`, `map-id` rule | UT-N-2, UT-N-8, E2E-9 | Met |
| D-2 | ADR 0025 | `RuleValidator`, `quality-rules.json` | UT-N-9 | Met |
| D-3 | ADR 0025 | `Normalizer` (`target-exists`) | UT-N-9, UT-N-11 | Met |
| D-4 | ADR 0025 | `events` list on a rule | UT-N-9, UT-N-11 | Met |
| D-5 | ADR 0026, ADR 0027 | `Normalizer.of`, `EventTransformation`, `RulesLoader` | UT-N-11, IT-N-7 | Met |
| D-6 | ADR 0010 | `STREAMING_WATERMARK_SECONDS` | UT-S-10, E2E-8 | Met |
| D-7 | ADR 0024 | `DECIMAL(28,18)` input, `DECIMAL(38,18)` sums | UT-S-2 | Met |
| D-8 | ADR 0028 | `.pt-BR.md` and `.es.md` copies of every document | `scripts/CheckDocs.java` in CI (every document has both translations); inspection | Met |
