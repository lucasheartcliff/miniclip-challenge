# ADR 0028: Documentation in English, Portuguese and Spanish

**English** · [Português](0028-documentation-in-three-languages.pt-BR.md) · [Español](0028-documentation-in-three-languages.es.md)

- Status: accepted
- Issue: #54, #55, #56, #57

## Context

Every document of the repository was written in English only. The project owner asked for the whole documentation to exist in English, Brazilian Portuguese and Spanish, so that evaluators can read it in the language they prefer. The demo videos are excluded: their captions stay in English.

## Decision

- Each project document has two translations next to it, with a language suffix: `README.md`, `README.pt-BR.md`, `README.es.md`. This covers the root and module READMEs, `Requirements.md`, everything in `docs/` and the ADRs.
- English stays the source of truth. A change to a document updates its three versions in the same commit.
- Each version starts, under its title, with a line that links the three languages. Links inside a translation point to the same language; anchors follow the translated headings.
- Ids (`REQ-*`, `UT-*`, ADR numbers), code, commands, field and topic names, and literal messages (log lines, errors) are never translated, so they can be searched in any version.
- Not translated: `AGENTS.md` and `CLAUDE.md` (instructions for agents and tools), the issue template, the generated HTML reports, the challenge statement and schemas, and the captions of the demo videos.
- `scripts/CheckDocs.java` fails when an English document lacks a translation or a translation has no English original. The id and traceability checks keep reading the English files.

## Consequences

- Readers can use the documentation in three languages.
- Every documentation change costs three edits. A translation can drift from the English text in content even when CheckDocs passes, because only the presence of the files and their links are checked; review is what catches a stale sentence.
- The number of Markdown files triples (49 to 147, plus this ADR).

## Alternatives considered

- **One folder per language** (`docs/pt-BR/...`): keeps each language together, but relative links between the code and the documents would differ per language, and the module READMEs would leave their modules.
- **Translate only the evaluator's reading path**: less to maintain, but the owner asked for all the documentation.
- **Machine translation at read time** (a browser or service): nothing to maintain, but no control over terms, ids and code, which must stay unchanged.
