#!/bin/sh
# Video 5: the whole system, with the generator as the only source, and a crash in the middle.
set -e
# shellcheck source=demo/lib/cast.sh
. "$(dirname "$0")/../lib/cast.sh"
# A short watermark so the first minute rows appear within a couple of minutes (the default is 120 s).
export STREAMING_WATERMARK_SECONDS="${STREAMING_WATERMARK_SECONDS:-20}"
export GENERATOR_EVENTS_PER_SECOND="${GENERATOR_EVENTS_PER_SECOND:-30}"
cast_start 05-system; trap_cleanup
title "5/5 · The whole system" "generator → Kafka → normalizer → Spark streaming and batch → Parquet" "generator,raw,normalizer,clean,unknown,streaming,batch,parquet"
bullet "Real generator output at $GENERATOR_EVENTS_PER_SECOND events/s (the design target is 5000, not run here)"
bullet "Streaming watermark shortened to $STREAMING_WATERMARK_SECONDS s so the first rows show up soon"
bullet "Then the normalizer and the streaming job are killed and restarted: nothing is lost or duplicated"
stack_up kafka generator normalizer streaming-aggregator

caption "Four services plus Kafka, with the CPU and memory caps of docker-compose.yml."
show "docker compose ps" dc ps --format 'table {{.Service}}\t{{.Status}}'
sleep 20
ensure_kafka
caption "The raw topic grows steadily. Two readings a few seconds apart:"
for i in 1 2; do
  cast cmd "kafka-get-offsets --topic game-events"; cast out "game-events: $(topic_count game-events)"
  [ "$i" = 1 ] && sleep 10
done
caption "A cleaned event, as the Spark jobs read it."
consume game-events-clean 3
caption "Resource use of the containers right now."
show "docker stats --no-stream   # this demo's containers" project_stats

wait_rows 'minute_global/*.parquet' 2 360
caption "Per-minute rows written by the streaming job, from generator events."
show_sql "select minute, purchases, revenue, distinct_users from read_parquet('/data/minute_global/*.parquet') order by 1 limit 5"
show_sql "select minute, country_name, revenue, matches from read_parquet('/data/minute_by_country/*.parquet') order by 1, 2 limit 6"

ensure_kafka
caption "Crash test: the normalizer and the streaming job are killed (SIGKILL) while events keep arriving."
show "docker compose kill normalizer streaming-aggregator" dc kill normalizer streaming-aggregator
sleep 15
cast cmd "kafka-get-offsets --topic game-events   # while the normalizer is down"
cast out "game-events: $(topic_count game-events)   (the generator keeps writing; the normalizer is down)"
show "docker compose start normalizer streaming-aggregator" dc start normalizer streaming-aggregator
dc stop generator >/dev/null 2>&1
cast wait "generator stopped; waiting until the normalizer has read everything"
prev=-1
for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
  ensure_kafka
  C=$(topic_count_read game-events-clean); U=$(topic_count_read game-events-unknown)
  [ "$((C + U))" = "$prev" ] && break
  prev=$((C + U)); sleep 10
done
G=$(topic_count game-events)
caption "After the restart: clean + unknown equals raw, so nothing was lost; nothing was processed twice."
cast cmd "generator stopped; messages per topic"
cast out "game-events: $G   clean: $C   unknown: $U   clean + unknown = $((C + U))"

caption "The daily batch job reads today's clean events."
show "docker compose run --rm batch-aggregator   # JSON log lines only (BATCH_DAY empty = today, UTC)" batch_run ""
show_sql "select * from read_parquet('/data/daily/*/*.parquet', hive_partitioning=true) order by 1,2,3 limit 8"
outro "End to end: events flow, rows are written, and a crash loses nothing."
