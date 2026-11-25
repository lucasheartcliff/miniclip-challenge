#!/bin/sh
# Smoke test for the Compose Kafka service: the broker is healthy, a topic that does not
# exist is created on first use with the configured partitions, and a message makes a round trip.
# Usage: scripts/smoke-kafka.sh   (expects "docker compose up -d kafka" to have been run)
set -e

cd "$(dirname "$0")/.."

TOPIC="smoke-$(date +%s)"
PARTITIONS="${KAFKA_PARTITIONS:-6}"
BOOTSTRAP="localhost:9092"

fail() { printf '[smoke] FAIL: %s\n' "$1" >&2; exit 1; }
kafka() {
  tool=$1
  shift
  docker compose exec -T kafka "/opt/kafka/bin/$tool" "$@"
}

printf '[smoke] waiting for a healthy broker...\n'
i=0
until [ "$(docker compose ps --format '{{.Health}}' kafka)" = "healthy" ]; do
  i=$((i + 1))
  [ "$i" -le 40 ] || fail "kafka did not become healthy"
  sleep 3
done

printf '[smoke] producing to a topic that does not exist yet (%s)...\n' "$TOPIC"
printf 'hello\n' | kafka kafka-console-producer.sh --bootstrap-server "$BOOTSTRAP" --topic "$TOPIC" >/dev/null

printf '[smoke] checking the partitions...\n'
actual=$(kafka kafka-topics.sh --bootstrap-server "$BOOTSTRAP" --describe --topic "$TOPIC" \
  | sed -n 's/.*PartitionCount: *\([0-9][0-9]*\).*/\1/p')
[ "$actual" = "$PARTITIONS" ] || fail "expected $PARTITIONS partitions, found '$actual'"

printf '[smoke] consuming the message back...\n'
got=$(kafka kafka-console-consumer.sh --bootstrap-server "$BOOTSTRAP" --topic "$TOPIC" \
  --from-beginning --max-messages 1 --timeout-ms 20000 2>/dev/null)
[ "$got" = "hello" ] || fail "expected 'hello', got '$got'"

kafka kafka-topics.sh --bootstrap-server "$BOOTSTRAP" --delete --topic "$TOPIC" >/dev/null
printf '[smoke] OK: healthy, topic auto-created with %s partitions, round trip works.\n' "$PARTITIONS"
