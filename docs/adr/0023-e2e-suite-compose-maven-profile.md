# ADR 0023: End-to-end suite on the real Compose stack, outside the default build

**English** · [Português](0023-e2e-suite-compose-maven-profile.pt-BR.md) · [Español](0023-e2e-suite-compose-maven-profile.es.md)

- Status: accepted
- Issue: #13

## Context

ADR 0014 defines the E2E layer. The tests need Docker, the module jars already built and several minutes per scenario, so they cannot run with every `mvn verify`.

## Decision

A separate Maven module `e2e` holds the tests, named `*E2E`. Surefire and Failsafe do not pick that name by default; the Maven profile `e2e` configures Failsafe to run `**/*E2E.java`. The module does not depend on the other modules: it talks to the stack through Kafka and the Parquet volume only, like a user would. Each test class starts the real `docker-compose.yml` with Testcontainers `ComposeContainer` in local-compose mode (the Docker CLI on the host builds the images from the jars) and removes the volumes at the end. Tests publish known events to `game-events` and assert on `game-events-clean`, `game-events-unknown` and the Parquet files copied out of the volume with `docker compose cp`. Time-dependent checks use event time: a later event closes the minutes under test.

CI runs the profile in its own job after `build` (`needs: build`).

## Consequences

- Plain `mvn verify` stays fast and needs no Docker for the E2E module.
- The suite is slow (each class pays the Compose start) and needs about the memory of the stack (Compose caps are in the file).
- Some waits use polling with a timeout; one scenario (E2E-8) also waits a few trigger intervals, because no signal says a micro-batch has finished.
- Reading Parquet in the test JVM needs Spark as a test dependency of the module.

## Alternatives considered

- Docker-in-Docker `ComposeContainer` (the default mode): needs the build context and jars mounted into the helper container; local mode is simpler and uses the same CLI a user would.
- Shell scripts around `docker compose`: less structured assertions and no JUnit report.
- Run E2E inside the module integration tests: would require every module to know the others.
