# generator

Simulates the 8ballpool game server. This module holds the simulation logic only; sending events to Kafka is the next issue (#7).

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
