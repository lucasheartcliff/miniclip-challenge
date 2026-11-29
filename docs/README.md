# Documentation map

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** anyone opening the project for the first time · **Answers:** where to start, which document answers which question, and the conventions every document follows

The project is a real-time data pipeline for the events of a pool game (8ballpool): a generator, a Kafka Streams data-quality step, a daily Spark batch job and a per-minute Spark Streaming job, all in Java 21 and run with Docker Compose. It answers a three-level Data Engineering challenge. The [root README](../README.md) has the overview and the quick start.

## Start here

Pick the path that matches why you are here. Each path is in reading order.

### Evaluating the challenge (about 10 minutes)

1. [`../README.md`](../README.md): what was built and how to run it.
2. [`architecture.md`](architecture.md): the parts and how an event travels through them.
3. [`../Requirements.md`](../Requirements.md): what the challenge statement asks, requirement by requirement (`REQ-*`).
4. [`STATUS.md`](STATUS.md): what is delivered, how each part was checked, what is left.
5. [`traceability.md`](traceability.md): each requirement with what verifies it and whether it is met.
6. [`assumptions.md`](assumptions.md): how the pipeline behaves where the statement is open.
7. [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) and [`test-report.html`](test-report.html): requirements against the implementation, and every test with its result (open them in a browser).
8. [`../demo/README.md`](../demo/README.md): the demo videos, one per component and one of the whole system (the `.mp4` files are in [`../demo/videos/`](../demo/videos/)).

### Developing (first day)

1. [`../README.md`](../README.md): quick start, repository layout, how to run the tests.
2. [`architecture.md`](architecture.md): the parts, the path of one event, the guarantees.
3. [`data-contracts.md`](data-contracts.md): every field and column at each step.
4. [`PRD.md`](PRD.md): goals, non-goals and the functional requirements (`FR-*`).
5. [`adr/README.md`](adr/README.md): every design decision with its reasons; read the ones of the module you will change.
6. The README of the module you will change: [`common`](../common/README.md), [`generator`](../generator/README.md), [`normalizer`](../normalizer/README.md), [`batch-aggregator`](../batch-aggregator/README.md), [`streaming-aggregator`](../streaming-aggregator/README.md), [`e2e`](../e2e/README.md).
7. [`test-plan.md`](test-plan.md): which tests exist for what, and where each kind runs.

### Running and operating it

1. [`../README.md`](../README.md): quick start and outputs.
2. [`operations.md`](operations.md): lifecycle, every setting and where it is explained, looking inside topics and outputs, troubleshooting, recomputing results.
3. [`benchmarks.md`](benchmarks.md): measured performance, with the machine it was measured on.

## Which document owns which fact

Each fact has one home. Other documents link to it instead of repeating it, so a change is made in one place and nothing goes stale.

| Fact | Owned by |
|------|----------|
| What the challenge asks (`REQ-*`), recruiter answers | [`../Requirements.md`](../Requirements.md) |
| Goals, scope, functional (`FR-*`) and non-functional (`NFR-*`) requirements | [`PRD.md`](PRD.md) |
| Behavior where the statement is open (`Q*`) | [`assumptions.md`](assumptions.md) |
| The parts of the system, how they connect, what they guarantee | [`architecture.md`](architecture.md) |
| Fields of each topic, columns of each output | [`data-contracts.md`](data-contracts.md) |
| Why a design was chosen, and what was rejected (`ADR`) | [`adr/`](adr/README.md) |
| The project owner's decisions (`D-*`) | [`../Requirements.md`](../Requirements.md), section 10 |
| For each requirement: its decisions, code, tests and status | [`traceability.md`](traceability.md) |
| The normalizer gaps (`G*`) | [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) |
| Which tests exist and what each covers (`UT`, `IT`, `CT`, `E2E`, `NF`) | [`test-plan.md`](test-plan.md) |
| Test results | [`test-report.html`](test-report.html) (generated) and [`STATUS.md`](STATUS.md) |
| Performance numbers and the machine behind them | [`benchmarks.md`](benchmarks.md) |
| What is done, how it was checked, what is left | [`STATUS.md`](STATUS.md) |
| How to run, inspect and troubleshoot the whole stack; Compose-level settings | [`operations.md`](operations.md) |
| How to configure and run one component | its module README |
| How AI tools were used | [`ai-usage.md`](ai-usage.md) |
| Terms and id prefixes | [`glossary.md`](glossary.md) |

## Conventions

### Document header

Every document except the ADRs (which have their own header) starts with one line under its title:

```markdown
> **For:** <who reads it> · **Answers:** <the questions it answers>
```

### Ids

Ids are stable: once used in a document, an issue or a commit, an id is never reused for something else. The prefixes are defined in [`glossary.md`](glossary.md#ids).

### Language and style

Written in English, plain and short sentences, no marketing words. Every document also exists in Brazilian Portuguese (`.pt-BR.md`) and Spanish (`.es.md`), linked from a line under its title; English is the source of truth, and ids, code, commands and literal messages are never translated ([ADR 0028](adr/0028-documentation-in-three-languages.md)). Numbers always come with their unit; performance numbers always come with the machine that produced them ([`benchmarks.md`](benchmarks.md)).

### Keeping documents current

- A change to behavior updates its documents, **in their three languages**, **in the same commit**: the module README, [`assumptions.md`](assumptions.md) if behavior on an open point changed, [`test-plan.md`](test-plan.md) if tests were added.
- A decision with alternatives gets an ADR ([`adr/README.md`](adr/README.md) has the template and the index).
- [`STATUS.md`](STATUS.md) is updated when something is delivered, verified or decided, and [`traceability.md`](traceability.md) when a requirement, a test or a status changes. `java scripts/CheckDocs.java` checks links, ids and that every document has its two translations; CI runs it.
- The HTML reports are generated or rewritten as a whole: [`test-report.html`](test-report.html) with `scripts/TestReport.java` ([`test-plan.md`](test-plan.md), section 10).
