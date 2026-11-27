#!/bin/sh
# Video 1: the event generator on its own (Kafka + generator).
set -e
# shellcheck source=demo/lib/cast.sh
. "$(dirname "$0")/../lib/cast.sh"
cast_start 01-generator; trap_cleanup
title "1/5 · Generator" "Simulates players and publishes 8ballpool events to Kafka" "generator,raw"
bullet "Every user starts with an init event; matches and purchases only use users that already sent init"
bullet "Events are keyed by user-id, so one user's events stay in order inside a partition"
bullet "Fixed seed: the same seed always gives the same sequence"
stack_up kafka generator

caption "The generator is running and writing to the topic game-events."
show "docker compose ps" dc ps --format 'table {{.Service}}\t{{.Status}}'
caption "First events of the topic, with their key (the user id). The first event of each user is an init."
consume game-events 8 --property print.key=true
caption "The topic grows at the configured rate ($GENERATOR_EVENTS_PER_SECOND events/s here). Two readings a few seconds apart:"
cast cmd "kafka-get-offsets --topic game-events"
A=$(topic_count game-events); TA=$(date +%s); cast out "messages: $A"
sleep 10
cast cmd "kafka-get-offsets --topic game-events   # again"
B=$(topic_count game-events); TB=$(date +%s); cast out "messages: $B   (+$((B - A)) in $((TB - TA)) s = about $(( (B - A) / (TB - TA) )) events/s)"
caption "The generator also logs structured JSON with progress counters."
show "docker compose logs --tail 3 generator" dc logs --no-log-prefix --tail 3 generator
outro "Events are produced at the configured rate and every user begins with an init."
