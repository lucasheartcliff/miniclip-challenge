# Use of AI tools

The recruiter allows AI tools in this assessment if their use is described. This document says what was used, where and how. It is updated as the work goes on.

## Tool

Claude Code (Anthropic's CLI agent), driven interactively by the candidate in the terminal, with the project's instructions in the candidate's global `CLAUDE.md` (issue before work, worktree per issue, tests, documentation, no push unless asked).

## How it was used

| Area | Activity | Where |
|------|----------|-------|
| Planning | Reading the challenge PDF, listing requirements, drafting the PRD, the test plan and the breakdown into issues of about 400 lines | `Requirements.md`, `docs/PRD.md`, `docs/test-plan.md`, GitHub issues |
| Decisions | Proposing options and trade-offs for open points of the statement; the candidate chose | `docs/assumptions.md`, `docs/adr/` |
| Scaffold | Writing the Maven POMs, `setup.sh` and the CI workflow; debugging CI failures (asdf action version, dependency-check version) | `pom.xml`, `setup.sh`, `.github/workflows/ci.yml` |
| Implementation | Writing code and tests for the components, one issue and one pull request at a time | `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator` |
| Final integration | Writing the `e2e` module (Compose-based tests), the final README, ADRs 0017-0023 and the test-plan mapping. The E2E suite was written and compiled without Docker available, so it has not been run | `e2e`, `README.md`, `docs/adr/`, `docs/test-plan.md` |
| Repository work | Creating labels, issues, branches, worktrees and pull requests with the `gh` and `git` CLIs | GitHub |

## Control

- The candidate decides scope and architecture, answers the open questions and approves each step; merges are done on the candidate's instruction.
- Every change goes through a pull request and CI before merging.
- AI-assisted commits carry a `Co-Authored-By: Claude` trailer, so they can be found with `git log --grep "Co-Authored-By: Claude"`.
- Claims about behavior are backed by tests or by command output, not by the assistant's statement alone. Where something could not be verified, the pull request says so (for example, the dependency scan without an NVD API key).
