# generator

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** developers, operators · **Answers:** what the generator simulates, how to run and configure it

Simulates the 8ballpool game server and publishes the events to Kafka. It runs as its own service in Docker Compose.

## How it works

`GameSimulator.next()` returns a `ScheduledEvent`: the event and how long to wait before sending it. The event `time` is when it happened (from the injected `Clock`), so a delayed event arrives late and shows the effect of the streaming watermark.

| Rule | How it is guaranteed |
|------|----------------------|
| A user's first event is `init` | Purchases and matches only draw users from a pool filled by `init` events |
| `init` is sent before any other event of the user | `init` is never delayed; only purchases and matches can be late |
| A match is between two different users | The second player is drawn until it differs from the first |
| Events validate against `challenge/schemas/` | Checked by a test over 20,000 events |
| Same seed, same events | One `Random` seeded from `GeneratorConfig.seed` |

## Settings (`GeneratorConfig`)

| Setting | Default | Meaning |
|---------|---------|---------|
| `seed` | 42 | Seed of the random generator |
| `initShare` / `purchaseShare` | 0.10 / 0.15 | Share of `init` and purchases; the rest (0.75) are matches |
| `reinitShare` | 0.20 | Share of `init` events from users that already opened the app |
| `missingSecondPlayerInfoShare` | 0.10 | Share of matches without `user-b-postmatch-info` |
| `maxUsers` | 100,000 | Size of the user pool |
| `countries` | 20 codes | ISO 3166-1 alpha-2 codes (validated) |
| `platforms` | `android`, `ios` | Lower case on purpose: the normalizer upper-cases them |
| `late.*` | 3 % late (5 to 90 s), 0.5 % very late (121 to 300 s) | Late events arrive inside the default 2-minute watermark and get corrected; very late ones arrive beyond it and are dropped |

If the watermark is changed, adjust the late delay ranges to match. Invalid settings fail at construction with a clear message.

## Run the tests

```sh
mvn verify -pl common,generator
```

## Service

```sh
./setup.sh                      # sets JAVA_VERSION in .env
mvn -B package -DskipTests      # builds generator/target/generator-*.jar
docker compose up -d --build kafka generator
docker compose logs -f generator
```

The logs are JSON, one line per event of interest; every 10 s a `progress` line has the counters `sent` and `failed`.

| Environment variable | Default | Meaning |
|----------------------|---------|---------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` in Compose) | Kafka address |
| `GENERATOR_TOPIC` | `game-events` | Destination topic, created on first use |
| `GENERATOR_EVENTS_PER_SECOND` | 5000 | Target rate (ADR 0007) |
| `GENERATOR_SEED` | 42 | Seed of the simulation |
| `GENERATOR_MAX_USERS` | 100000 | Size of the user pool |
| `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | 0.03, 0.005 | Share of late and very late events |

How it sends: the producer is idempotent (`acks=all`), batched (`linger.ms=5`, 64 KB) and compressed (`lz4`); the key is the user id (`user-a` for a match), so a user's events stay in one partition, in order. A delayed event is scheduled and sent later from the same producer; on shutdown the delayed events still waiting are sent at once, not dropped. At start the service waits for Kafka with exponential backoff (0.5 s doubling up to 10 s, 60 attempts), so it can start before the broker. The rate loop sends in ticks of 10 ms, so 5000 events/s is 50 events per tick.

## Tests

```sh
mvn verify -pl common,generator      # unit tests, then integration tests against a real Kafka (needs Docker)
```
