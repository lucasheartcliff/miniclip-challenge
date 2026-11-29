# ADR 0016: Disclose the use of AI tools

**English** · [Português](0016-ai-tools-usage-disclosure.pt-BR.md) · [Español](0016-ai-tools-usage-disclosure.es.md)

- Status: accepted
- Issue: #17

## Context

AI tools are allowed in the assessment provided the candidate says how, where and in what context they were used (REQ-CLR-4).

## Decision

AI assistance is allowed and disclosed in `docs/ai-usage.md`, which lists the tool, the activities, the parts of the repository involved and how the output was checked. Every AI-assisted commit carries a `Co-Authored-By` trailer. The candidate reviews and owns every change.

## Consequences

Transparent for the reviewers. The document must be kept up to date as the work continues.

## Alternatives considered

Not disclosing (breaks the condition set by the recruiter).
