# ADR 0026: Rules and mappings can be mounted at deploy time

**English** · [Português](0026-rules-and-mappings-mounted-at-deploy-time.pt-BR.md) · [Español](0026-rules-and-mappings-mounted-at-deploy-time.es.md)

- Status: accepted
- Issue: #34
- Builds on: [ADR 0004](0004-declarative-quality-rules.md), [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.md)

## Context

REQ-SP-4 asks that other fields and transformations can be added. The rules (`quality-rules.json`) and the mappings (`countries.csv`) were read only from the classpath. A new rule or a corrected country name therefore needed a code change and an image rebuild. Gap G1 of `docs/gap-analysis-normalizer.html`.

## Decision

- `NORMALIZER_RULES_FILE` names a rules JSON file. When it is set, the file replaces the shipped rules entirely; nothing is merged.
- `NORMALIZER_MAPPINGS_DIR` names a directory. Each `<name>.csv` in it adds the mapping `<name>`, or replaces the shipped mapping with that name. Shipped mappings that the directory does not replace stay available.
- Without the variables, the service behaves as before.
- Everything is checked before the service starts:
  - a path that is not a readable file or directory;
  - an invalid rule (ADR 0025);
  - an invalid mapping file (malformed line, duplicate id), named in the message;
  - a mapping a rule names but nobody provides;
  - the clean-event contract the Spark jobs rely on (startup self-test, #33).
- No hot reload: the files are read once at startup, so a change needs a restart. A change applies only to events processed after the restart; events already on `game-events-clean` are not rewritten.
- Compose: the optional `compose.custom-rules.yml` mounts `./config/normalizer` read-only at `/config` and sets both variables. The default `docker compose up` does not change.

## Consequences

- A rule or mapping change becomes a deploy-time change: edit the file, restart the normalizer.
- A rules file that replaces the shipped one must still satisfy the clean-event contract, or the service does not start. A deploy-time mistake stops the service instead of corrupting the reports.
- The image no longer fully defines the behavior. The startup log records where the rules and mappings came from (`rules`, `mappings` fields of the `starting` line).
- A new transformation still needs code (gap G2, accepted).

## Alternatives considered

- **Merge an external rules file with the shipped one.** Rejected: rule order matters, and there would be no way to remove a shipped rule.
- **Hot reload on file change.** Rejected: rules would change in the middle of an exactly-once transaction, and the extra moving part is not needed for this scope.
- **Rules in a Kafka topic or a database.** Rejected: a new dependency and a second source of truth for configuration.
