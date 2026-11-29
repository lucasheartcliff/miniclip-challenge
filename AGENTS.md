# AGENTS.md

> **For:** coding agents and new contributors · **Answers:** how to build, test and change this repository safely, and the rules a change must keep

Read this file before changing anything. It is the single source of the working rules; [`CLAUDE.md`](CLAUDE.md) only adds what is specific to Claude Code. For *what* the project is and *why* it is built this way, follow the reading path for developers in [`docs/README.md`](docs/README.md).

## The project in five lines

- A real-time pipeline for the events of a pool game: `generator` → Kafka `game-events` → `normalizer` (Kafka Streams) → `game-events-clean` / `game-events-unknown` → `batch-aggregator` (Spark, daily) and `streaming-aggregator` (Spark Structured Streaming, per minute) → Parquet.
- Java 21 and Maven 3.9.9, pinned in `.tool-versions` and installed with asdf. Nothing else is a project runtime.
- Maven multi-module: `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`, `e2e`.
- Docker Compose runs the whole stack (`docker-compose.yml`); Testcontainers runs a real Kafka in the integration tests.
- Requirements are in `Requirements.md`; behavior on open points in `docs/assumptions.md`; decisions in `docs/adr/`.

## Repository map

| Path | What it holds |
|------|---------------|
| `common/` | Event model, schema validation, JSON, `CleanEventContract`, Kafka wait helper, structured log |
| `generator/` | Game server simulation and Kafka producer |
| `normalizer/` | Quality rules engine (`rules/`), Kafka Streams topology, `quality-rules.json`, mappings |
| `batch-aggregator/` | Daily distinct users by country and platform |
| `streaming-aggregator/` | Per-minute aggregations and the user-to-country state |
| `e2e/` | End-to-end suite on the real Compose stack (Maven profile `e2e`) |
| `challenge/` | The challenge statement (PDF) and the event JSON schemas; never edit the schemas |
| `docs/` | Requirements, decisions, tests, status; start at `docs/README.md` |
| `scripts/` | Shell checks and `TestReport.java` (test report generator) |
| `demo/` | Scripts that record the demo videos; the published videos are in `demo/videos/` |
| `setup.sh` | First step on a new machine: tools, runtimes, `.env`, dependencies, vulnerability scan |

## Commands

Run them from the repository root. Maven must use the Java of `.tool-versions` (the runner's newer JDK breaks google-java-format): `export JAVA_HOME=$(asdf where java)`.

| Purpose | Command | Needs |
|---------|---------|-------|
| First setup | `./setup.sh` | asdf, Docker |
| Unit tests | `mvn test` | nothing |
| One module, with what it depends on | `mvn test -pl normalizer -am` | nothing |
| One test class | `mvn test -pl normalizer -am -Dtest=NormalizerTest -Dsurefire.failIfNoSpecifiedTests=false` | nothing |
| Unit and integration tests | `mvn verify` | Docker |
| One integration test | `mvn verify -pl normalizer -am -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=NormalizerServiceIT` | Docker |
| Formatting | `mvn spotless:check`; fix with `mvn spotless:apply` | nothing |
| Shell scripts | `shellcheck -x setup.sh scripts/*.sh demo/*.sh demo/lib/*.sh demo/scenarios/*.sh` and `scripts/test-java-version.sh` | shellcheck |
| Jars for the images | `mvn -B package -DskipTests` | nothing |
| End-to-end suite | `mvn -B package -DskipTests && mvn -B -pl e2e -am verify -Pe2e` | Docker; heavy, see below |
| Test report | `java scripts/TestReport.java docs/test-report.html` after `mvn verify` | nothing |
| Documentation checks (links, ids, traceability) | `java scripts/CheckDocs.java` | nothing |
| Run the stack | see "Quick start" in `README.md` | Docker |

CI (`.github/workflows/ci.yml`) runs lint (shellcheck, spotless), test (`mvn verify`), build and the E2E suite, in that order, on pull requests to `main` and pushes to `main` only.

## Resource limits

The development machine is a laptop that overloads easily.

- Do **not** run the E2E suite or the demo recordings locally unless the owner asks. They run in CI.
- Prefer the smallest test run that proves the change: one class, then one module. Run Maven with `nice -n 10` and `MAVEN_OPTS=-Xmx512m`.
- One Docker Compose stack at a time, on the light profile (`KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100`); always `docker compose down -v` when done.
- Containers of other projects may be paused on purpose: do not unpause or remove them.
- Stop processes by exact PID, never with a pattern (`pkill -f` can kill the agent's own shell).

## Rules a change must keep

These are behaviors the tests and the documents rely on. Changing one is a decision: write an ADR and update the documents in the same pull request.

- An event goes to exactly one of `game-events-clean` and `game-events-unknown`; an unknown event keeps its original bytes and gets a `reason` header from the documented list (ADR 0005).
- A quality rule declares `new-field`; a new field never overwrites an existing one (`target-exists`) (ADR 0025). Rules are validated at startup, never at run time.
- The normalizer refuses to start if its rules break `CleanEventContract`, the fields the Spark jobs read. Adding a field the Spark jobs read means adding it to the contract.
- Revenue is exact and unrounded (`DECIMAL(38,18)`); rounding belongs to the presentation layer (ADR 0024). Never sum money as `double`.
- Exactly-once end to end; there is no deduplication by event id (ADR 0006).
- Both Spark jobs read only the clean topic (ADR 0013). The Kafka key is the user id (ADR 0003).
- Windows use event time in UTC; the watermark is configurable (ADR 0010).

## Code conventions

- Format with google-java-format through spotless; the build fails on unformatted code.
- Every public class and method has Javadoc: what it does, parameters, return value, exceptions.
- Comments explain *why*, never restate the code.
- Constructor injection and small functions; no speculative features.
- Configuration comes from environment variables, read and validated at startup by the module's config records (`AppConfig`, `BatchConfig`, `StreamingConfig`); an invalid value stops the service with a message that names the variable.
- Logs are JSON lines (`common/log/JsonLog`); never log secrets or personal data.

## Tests

- Every new class or behavior gets tests in the same change. Unit tests sit next to the code (`*Test`), integration tests against a real Kafka end in `*IT` (failsafe), E2E tests end in `*E2E` and run only with `-Pe2e` (ADR 0014, ADR 0023).
- Integration tests use the hand-built Kafka container in `common`'s test jar (`KafkaTestEnv`, ADR 0022), not Testcontainers' `KafkaContainer`.
- A test that covers an entry of `docs/test-plan.md` carries its id in a comment (`// UT-N-3`); new entries get the next free id of their prefix.
- Fix the code, not the test, when a test finds a defect; say so in the commit.

## Documentation

- Update the documents, in their three languages, in the same commit as the change: the module README, `docs/assumptions.md` for behavior on an open point, `docs/test-plan.md` for new tests, an ADR for a decision with alternatives.
- Each fact has one home ([`docs/README.md`](docs/README.md), "Which document owns which fact"); link to it, do not copy it.
- A new requirement, decision or test id gets its row in `docs/traceability.md`; `java scripts/CheckDocs.java` (also run by CI) fails on a broken link, an undefined id or a requirement without a row.
- Every performance number names the machine that produced it (`docs/benchmarks.md`).
- Repository documents are written in English, the source of truth, and each one has a Brazilian Portuguese (`.pt-BR.md`) and a Spanish (`.es.md`) copy next to it. A change updates the three versions in the same commit; ids, code, commands and literal messages are never translated. `AGENTS.md`, `CLAUDE.md` and the issue template stay English only (ADR 0028).

## Git and GitHub workflow

1. Open a GitHub issue first (labels: `beginner`, `semi-pro`, `pro`, `docs`, `infra`, `testing`, `enhancement`, `bug`).
2. Branch from `main` as `<issue>-<short-slug>`, in its own worktree: `git worktree add ../<issue>-<slug> -b <issue>-<slug> main`.
3. Commits: imperative subject of at most 72 characters ending with the issue (`feat: add event-level rules #35`), one logical change each.
4. Open a pull request to `main` with `Closes #<issue>`. CI must be green before a merge.
5. Push, merge and delete branches only when the owner asks. After a merge, remove the worktree and the branch.

## Never

- Edit `.env` by hand or commit it (`setup.sh` manages `JAVA_VERSION` in it), or commit any secret.
- Push, merge, tag or force-push without the owner asking.
- Edit the schemas in `challenge/schemas/` or the challenge PDF.
- Change a version outside `.tool-versions` and the POMs, or pin a runtime anywhere else.
- Commit generated outputs: `target/`, Parquet, `demo/node_modules`, `demo/out/`, or any video outside `demo/videos/`.
