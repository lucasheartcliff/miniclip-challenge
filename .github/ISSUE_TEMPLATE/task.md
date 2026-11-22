---
name: Task
about: A small, reviewable unit of work (about 400 changed lines or less)
title: "<module>: <imperative summary>"
labels: ""
---

## Context

<!-- Why this issue exists, in 2-4 sentences. Link the PRD section and the requirement ids (REQ-*). -->

- PRD: `docs/PRD.md` section <n>
- Requirements: REQ-<area>-<n>
- Depends on: #<issue> (or "none")

## Scope

In scope:

- <concrete deliverable>

Out of scope (belongs to another issue):

- <thing that is tempting to add here but is not>

## Acceptance criteria

<!-- Each item must be verifiable: a command, a test or an observable output. -->

- [ ] <criterion>
- [ ] <criterion>

## Tests

- [ ] Unit tests for every new class or function (service/domain layer)
- [ ] Integration test against a real or containerized dependency, if the issue touches Kafka, Spark or I/O
- [ ] Coverage of the new code at 100 %, or each gap justified in the PR

## Documentation

- [ ] Javadoc on every public class and method
- [ ] Module `README.md` updated (purpose, run, test, environment variables)
- [ ] `docs/assumptions.md` updated if a behavior decision changed
- [ ] ADR in `docs/adr/` if the issue makes an architectural decision

## Size

Estimated change: ~<n> lines (target: 400 or less, excluding generated files and lockfiles). If the estimate is larger, split the issue before starting.

## Definition of done

- [ ] Developed in worktree `<issue-number>-<short-slug>`
- [ ] CI green: lint, test, security scan, build
- [ ] Commit messages reference this issue (`#<n>`)
- [ ] PR reviewed and merged; worktree and remote branch removed
