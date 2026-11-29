# ADR 0011: Distinct-user definitions for the daily and per-minute metrics

**English** · [Português](0011-distinct-user-definitions.pt-BR.md) · [Español](0011-distinct-user-definitions.es.md)

- Status: accepted
- Issue: #10, #12

## Context

"Number of distinct users" is used by both jobs but the sources differ: only `init` has country and platform.

## Decision

Daily batch: users from `init` events only, counted once per `(day, country_name, platform)`, using `init.platform`. Per minute: any `user-id` in `init` or `in-app-purchase`, plus `user-a` and `user-b` of every `match` (`user-b` counts even without post-match info).

## Consequences

Daily rows can overlap (a user with `init` in two platforms counts in both), so their sum can exceed the distinct users of the day. The two jobs answer different questions and may legitimately differ.

## Alternatives considered

Use every event type in the daily job (platform and country would be missing for most events). Use only `init` per minute (misses active users who did not open the app that minute).
