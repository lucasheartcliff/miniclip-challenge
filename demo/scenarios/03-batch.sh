#!/bin/sh
# Video 3: the daily Spark batch job: distinct users by country and platform.
set -e
# shellcheck source=demo/lib/cast.sh
. "$(dirname "$0")/../lib/cast.sh"
cast_start 03-batch; trap_cleanup
title "3/5 · Batch job (Spark, daily)" "Distinct users per day, country and platform, read from the clean topic" "clean,batch,parquet"
bullet "Only init events count; the day is UTC"
bullet "A user who sends init twice in the same country and platform counts once"
bullet "Input: the 2026-01-10 events written by hand, run through the normalizer first"
stack_up kafka normalizer
create_topic game-events
caption "Known input of 2026-01-10 goes through the normalizer (init, activity and the dirty events)."
produce game-events "$DEMO_DIR/data/known-input.txt"
produce game-events "$DEMO_DIR/data/known-activity.txt"
cast wait "the normalizer routes the events"; sleep 12
cast cmd "messages in game-events-clean"; cast out "$(topic_count_read game-events-clean)"
caption "Expected by hand: BRAZIL android 2 (u1 twice counts once), UNITED STATES android 1, UNITED STATES ios 1."
show "docker compose run --rm -e BATCH_DAY=2026-01-10 batch-aggregator   # JSON log lines only" batch_run 2026-01-10
show_sql "select * from read_parquet('/data/daily/*/*.parquet', hive_partitioning=true) order by 1,2,3"
caption "A day with no events gives an empty result, not an error."
show "docker compose run --rm -e BATCH_DAY=2026-01-11 batch-aggregator   # JSON log lines only" batch_run 2026-01-11
show_sql "select day, count(*) as rows from read_parquet('/data/daily/*/*.parquet', hive_partitioning=true) group by 1 order by 1"
outro "Daily distinct users match the hand computation."
