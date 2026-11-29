# ADR 0015: Dependency scanning with OWASP dependency-check, outside CI

**English** · [Português](0015-owasp-dependency-scanning.pt-BR.md) · [Español](0015-owasp-dependency-scanning.es.md)

- Status: accepted (amended: the scan was removed from CI, issue #20)
- Issue: #2, #20

## Context

Project rules require a dependency vulnerability scanner that fails on high and critical findings, and normally in every CI run. The scanner downloads the NVD database (about 430,000 records). Without an NVD API key this takes over an hour and is unreliable (HTTP 524, a closed database mid-download), so the CI job turned every pull request red and blocked the Build job for reasons unrelated to the code.

## Decision

Use OWASP dependency-check in the Maven `security` profile (`mvn -Psecurity verify`), failing at CVSS >= 7. It runs in `setup.sh`, and it is **not** part of CI: the CI pipeline is lint, test and build. Version 12.2.2 is used: 10.0.4 cannot store 2026 CVEs and 13.0.0 fails without an API key. The NVD key is optional and read from `NVD_API_KEY`; the variable is unset when empty because the scanner rejects an empty key.

The project owner requested the removal from CI. It departs from the standard that scanning runs on every pipeline execution.

## Consequences

- Pull requests are no longer blocked by NVD availability.
- A vulnerable dependency is not caught automatically on a pull request; it is caught only when someone runs `setup.sh` or the profile. This is the accepted risk.
- To restore the check, add back a CI job that runs `mvn -B -ntp -Psecurity verify -DskipTests` with the `NVD_API_KEY` repository secret set.

## Alternatives considered

- Keep the job and add the `NVD_API_KEY` secret (dependable, but needs a key from the owner).
- A scheduled workflow separate from pull requests (keeps scanning without blocking, not chosen).
- OSV-Scanner or a similar tool that does not depend on the NVD (faster, departs from the project standard).
