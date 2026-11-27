# Requirements

> **For:** evaluators, developers · **Answers:** what the challenge statement asks, requirement by requirement (`REQ-*`), and what the recruiter clarified

Requirements extracted from the challenge statement (`challenge/DE Task.pdf`, 3 pages). Nothing here is an interpretation: where the statement is open, see [`docs/assumptions.md`](docs/assumptions.md).

Each requirement has an id (`REQ-<area>-<n>`) so code, tests and PRs can reference it. The "Source" column gives the PDF page.

## 1. Overview (page 1)

| Id | Requirement | Source |
|----|-------------|--------|
| REQ-GEN-1 | Build a system that processes real-time events sent by the 8ballpool game server. | p.1 |
| REQ-GEN-2 | On top of the events, the system creates real-time data quality transformations and aggregations. | p.1 |
| REQ-GEN-3 | The data that reaches the reports must already be cleaned and aggregated. | p.1 |
| REQ-GEN-4 | The goal is a system that implements the whole pipeline (events -> data quality -> aggregations). | p.1 |

## 2. Events (page 1)

| Id | Event | Requirement | Source |
|----|-------|-------------|--------|
| REQ-EVT-1 | Init | Triggered when the player opens the 8ballpool app. | p.1 |
| REQ-EVT-2 | Init | It is the first event of all: every other event may only be sent after it. | p.1 |
| REQ-EVT-3 | Match | Triggered when two players play a match against each other. | p.1 |
| REQ-EVT-4 | Match | Sent only at the end of the match. | p.1 |
| REQ-EVT-5 | InAppPurchase | Triggered when a player does a purchase. | p.1 |
| REQ-EVT-6 | All | The schema of the events must follow the schemas in the attached folder (`challenge/schemas/`). | p.1 |

## 3. Delivery and constraints (page 1)

| Id | Requirement | Source |
|----|-------------|--------|
| REQ-DEL-1 | The task must be self-contained. Suggested options: run on the local machine; Docker Compose with pre-built images; a virtual machine; or another self-contained option of the developer's choice. | p.1 |
| REQ-DEL-2 | All the code must be commented. | p.1 |
| REQ-DEL-3 | All the code must be available (delivered with the solution). | p.1 |
| REQ-DEL-4 | The language is free. Java, Scala or Python are suggested. | p.1 |
| REQ-DEL-5 | What is not specified is left to the developer's judgment. | p.1 |
| REQ-DEL-6 | In case of doubt, contact the challenge authors, who are available to help. | p.1 |

## 4. Beginner level (page 2)

### 4.1 Kafka

| Id | Requirement | Source |
|----|-------------|--------|
| REQ-B-K1 | Install Kafka (according to the self-contained options in REQ-DEL-1). | p.2 |
| REQ-B-K2 | Create real-time `match`, `init` and in-app purchase events. | p.2 |
| REQ-B-K3 | Send the events to a topic. | p.2 |
| REQ-B-K4 | The topic may be created automatically by Kafka; the defaults are enough. | p.2 |

### 4.2 Spark batch aggregator

| Id | Requirement | Source |
|----|-------------|--------|
| REQ-B-S1 | Install Spark. When using Java or Scala, the embedded runtime is enough. | p.2 |
| REQ-B-S2 | Create Spark aggregation scripts. | p.2 |
| REQ-B-S3 | Daily aggregated data: the number of distinct users during each day, by country and platform. | p.2 |

## 5. Semi-Pro level (page 2)

Kafka Streams - real-time data quality.

| Id | Requirement | Source |
|----|-------------|--------|
| REQ-SP-1 | The component has a set of rules to change each column that needs data quality transformations. | p.2 |
| REQ-SP-2 | Required transformation: uppercase a field (e.g. `platform`). | p.2 |
| REQ-SP-3 | Required transformation: map a field id to a name (e.g. `country_id` to `country_name`). | p.2 |
| REQ-SP-4 | The component must be extensible: other fields and other transformations can be added. | p.2 |
| REQ-SP-5 | The code of the component must be generic (consequence of REQ-SP-4). | p.2 |
| REQ-SP-6 | Suggested: read the data from a Kafka queue and send it to another Kafka queue after the transformations. | p.2 |

## 6. Pro level (page 3)

Spark Streaming - real-time aggregator. Minute aggregated data: for each minute of the day, compute:

| Id | Requirement | Source |
|----|-------------|--------|
| REQ-P-1 | Count of all the purchases. | p.3 |
| REQ-P-2 | Sum of all the revenue. | p.3 |
| REQ-P-3 | The number of distinct users. | p.3 |
| REQ-P-4 | Country revenue. The country field must already have the transformation applied before the aggregation. | p.3 |
| REQ-P-5 | The number of matches by country. The country field must already be transformed. | p.3 |

## 7. Traceability to the delivery plan

| Level | Requirements | Planned modules |
|-------|--------------|-----------------|
| Cross-cutting | REQ-GEN-*, REQ-EVT-*, REQ-DEL-*, REQ-CLR-* | all |
| Beginner | REQ-B-K*, REQ-B-S* | `common`, `generator`, `batch-aggregator` |
| Semi-Pro | REQ-SP-* | `normalizer` |
| Pro | REQ-P-* | `streaming-aggregator` |

## 8. Clarifications from the recruiter

These came after the statement and are part of the requirements.

| Id | Clarification |
|----|---------------|
| REQ-CLR-1 | Completing all three levels depends on the candidate's comfort. This project delivers all three. |
| REQ-CLR-2 | Handling of events that violate the schemas or arrive more than once (drop, log, dead-letter, reprocess) is the candidate's decision. |
| REQ-CLR-3 | The system is designed for 5000+ events per second. |
| REQ-CLR-4 | AI tools are allowed; the candidate must say how, where and in what context they were used (see `docs/ai-usage.md`). |

## 9. Points the statement leaves open

These are not requirements, but they affect how requirements are met. Each one is resolved in [`docs/assumptions.md`](docs/assumptions.md).

- Where the country of a purchase or a match comes from (only `init` carries it in the schemas): relevant to REQ-P-4 and REQ-P-5.
- Which format the "country" takes before and after the id -> name transformation: relevant to REQ-SP-3, REQ-B-S3, REQ-P-4 and REQ-P-5.
- Handling of late and duplicated events, time zone of a "day", and the output format and location of the aggregations (the statement does not say where results are stored).
- Whether the batch job reads the raw or the cleaned topic.
