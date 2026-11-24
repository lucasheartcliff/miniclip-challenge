# ADR 0001: Deliver all three levels

- Status: accepted
- Issue: #1, #13

## Context

The recruiter said that completing Beginner, Semi-Pro and Pro depends on the candidate's comfort (REQ-CLR-1).

## Decision

Deliver all three levels in one repository, organized by component rather than by level, so no code is duplicated. Each level maps to modules and is marked with a tag (`level-1-beginner`, `level-2-semi-pro`, `level-3-pro`). Delivery order follows the data flow: `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`.

## Consequences

More scope to review and test. Smaller, one-component PRs keep each review small. `level-1-beginner` is tagged only after the normalizer merges, because the batch job reads the cleaned topic.

## Alternatives considered

Stop at Beginner or Semi-Pro (less to review, but the Pro requirements would be missing). One folder per level (duplicates the generator and the normalizer).
