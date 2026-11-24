# ADR 0015: Dependency scanning with OWASP dependency-check on every pipeline run

- Status: accepted
- Issue: #2

## Context

Project rules require a vulnerability scanner in every CI run, failing on high and critical findings.

## Decision

OWASP dependency-check runs in the Maven `security` profile and fails at CVSS >= 7, in `setup.sh` and in the CI `security` job, which gates `build`. Version 12.2.2 is used: 10.0.4 cannot store 2026 CVEs, 13.0.0 fails without an API key. The NVD API key is optional locally and a repository secret in CI. The variable is unset when empty, because the scanner rejects an empty key.

## Consequences

Without an API key the first NVD download is very slow and unreliable (HTTP 524), so the security job can fail for infrastructure reasons; the secret `NVD_API_KEY` is needed for a dependable CI.

## Alternatives considered

OSV-Scanner or a similar tool (faster, but it departs from the project standard). Scan only on release (violates the rule).
