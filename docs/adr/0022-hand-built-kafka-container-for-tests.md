# ADR 0022: A hand-built Kafka container for integration tests

**English** · [Português](0022-hand-built-kafka-container-for-tests.pt-BR.md) · [Español](0022-hand-built-kafka-container-for-tests.es.md)

- Status: accepted
- Issue: #7, #13

## Context

Integration tests need a real broker (ADR 0014). The `KafkaContainer` class of Testcontainers could not start the `apache/kafka` image used by `docker-compose.yml` with Docker 29 on the development machine, as found while writing the first integration tests: the container exited at startup with `advertised.listeners cannot use the nonroutable meta-address 0.0.0.0`. The cause was not investigated further.

## Decision

`KafkaTestEnv` (in the `common` test jar) starts the same image as Compose (`apache/kafka:3.9.0`) as a plain `GenericContainer`, configured with the same environment variables as the Compose service. It picks a free host port first, publishes it on the same container port (`FixedHostPortGenericContainer`) and advertises that port, because the broker must announce an address the test can reach. It waits for the log line `Kafka Server started` and creates topics with six partitions, like Compose. One broker is started per JVM and shared by the tests of a module.

## Consequences

- Tests run against the image that ships, with the same settings, so there is no difference between test and runtime broker configuration.
- The Kafka settings are duplicated between `docker-compose.yml` and `KafkaTestEnv`; a change in one must be copied to the other.
- A fixed host port is used, so a port picked at random could in theory be taken before the container binds it.

## Alternatives considered

- `KafkaContainer` / `ConfluentKafkaContainer`: failed to start in this environment.
- An embedded Kafka in the test JVM: not the shipped image, and it hides listener and exactly-once configuration issues.
- Reuse the Compose stack for integration tests: ties every unit of work to a running stack, so only the E2E suite does that (ADR 0023).
