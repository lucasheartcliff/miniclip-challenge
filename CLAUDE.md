# CLAUDE.md

@AGENTS.md

## Claude Code specifics

- `AGENTS.md`, imported above, holds every project rule; this file only adds what is specific to Claude Code. Do not copy rules here.
- Talk to the owner in Brazilian Portuguese; write code, commits and repository documents in English (each document also has `.pt-BR.md` and `.es.md` copies; see AGENTS.md).
- Work in the issue's worktree (`../<issue>-<slug>`); the shell returns to the main checkout after each command, so use absolute paths or `cd` inside the same command.
- Keep temporary files out of the repository and out of shared `/tmp`.
- Long waits (CI, a running stack) go to a background command, not to repeated polling.
