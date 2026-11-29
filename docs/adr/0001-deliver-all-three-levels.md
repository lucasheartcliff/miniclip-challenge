# ADR 0001: Deliver all three levels

**English** · [Português](0001-deliver-all-three-levels.pt-BR.md) · [Español](0001-deliver-all-three-levels.es.md)

- Status: accepted
- Issue: #1, #13

## Context

The recruiter said that completing Beginner, Semi-Pro and Pro depends on the candidate's comfort (REQ-CLR-1).

## Decision

Deliver all three levels in one repository, organized by component rather than by level, so no code is duplicated. Each level maps to modules and is marked with a tag (`level-1-beginner`, `level-2-semi-pro`, `level-3-pro`). Delivery order follows the data flow: `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`.

## Consequences

More scope to review and test. Smaller, one-component PRs keep each review small. A level tag marks the first commit where that level works end to end in the Compose stack. The Beginner batch job reads the cleaned topic that the normalizer produces (ADR 0013), so it cannot run on real data before the normalizer exists. The tags therefore follow the delivery order: `level-2-semi-pro` on the normalizer merge (generator and normalizer work), `level-1-beginner` on the batch merge (generator, normalizer and batch work) and `level-3-pro` on the final merge (streaming job and E2E suite). `level-2-semi-pro` is thus an ancestor of `level-1-beginner`: levels describe scope, not chronology.

## Alternatives considered

Stop at Beginner or Semi-Pro (less to review, but the Pro requirements would be missing). One folder per level (duplicates the generator and the normalizer).
