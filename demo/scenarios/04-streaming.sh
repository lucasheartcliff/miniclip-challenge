#!/bin/sh
# Video 4: the Spark Structured Streaming per-minute job.
set -e
# shellcheck source=demo/lib/cast.sh
. "$(dirname "$0")/../lib/cast.sh"
cast_start 04-streaming; trap_cleanup
title "4/5 · Streaming job (Spark, per minute)" "Purchases, revenue, distinct users, and revenue and matches by country" "clean,streaming,parquet"
bullet "Results by event time; a minute is written once the watermark (120 s) passes it"
bullet "A user's country comes from state built from init events; no init means no country row"
bullet "Events later than the watermark are dropped"
stack_up kafka normalizer streaming-aggregator
create_topic game-events
caption "Minute 10:00 and 10:01 of 2026-01-10. Hand-computed: m0 has 2 purchases (0.30), m1 has 2 (5.20)."
produce game-events "$DEMO_DIR/data/known-input.txt"
produce game-events "$DEMO_DIR/data/known-activity.txt"
caption "A purchase at 10:10 moves the watermark past both minutes, so they are written."
produce game-events "$DEMO_DIR/data/closer.txt"
wait_rows 'minute_global/*.parquet' 2 240
wait_rows 'minute_by_country/*.parquet' 3 240 || true
caption "minute_global: purchases, revenue and distinct users of all valid events (u4 has no init and still counts here)."
show_sql "select minute, purchases, revenue, distinct_users from read_parquet('/data/minute_global/*.parquet') order by 1"
caption "minute_by_country: u4 has no init, so its 5.00 is in no country row. Dirty events are in no report."
show_sql "select minute, country_name, revenue, matches from read_parquet('/data/minute_by_country/*.parquet') order by 1,2"
caption "Now a purchase of 10:00:30, long after the watermark. It is dropped: the closed minute does not change."
cat > "$OUT_DIR/late.txt" <<'X'
u2|{"event-type":"in-app-purchase","time":1768039230000,"user-id":"u2","purchase_value":100.00,"product-id":"p1"}
X
produce game-events "$OUT_DIR/late.txt"
cast wait "letting the job read it"; sleep 15
show_sql "select minute, purchases, revenue from read_parquet('/data/minute_global/*.parquet') order by 1"
outro "Per-minute results match the hand computation; late events are dropped."
