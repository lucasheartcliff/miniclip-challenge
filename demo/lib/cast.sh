#!/bin/sh
# Recording helpers, sourced by the scenarios. They run REAL commands and write a "cast": a TSV file
# with one record per line: <epoch seconds><TAB><kind><TAB><text>. demo/render.js turns a cast into a
# video, so what the video shows is what the commands printed, not a typed-in imitation.
#
# kinds: title subtitle focus bullet spec | caption cmd out wait | outro
# Needs: docker with the compose plugin, the module jars (mvn -B package -DskipTests).

DEMO_DIR=$(CDPATH='' cd -- "$(dirname -- "$0")/.." && pwd)
REPO_DIR=$(CDPATH='' cd -- "$DEMO_DIR/.." && pwd)
PROJECT=${DEMO_PROJECT:-miniclip-demo}
OUT_DIR=${DEMO_OUT:-"$DEMO_DIR/out"}
mkdir -p "$OUT_DIR"

# Light profile, the same one the E2E suite uses: the laptop this runs on is easily overloaded.
export KAFKA_PARTITIONS="${KAFKA_PARTITIONS:-3}"
export KAFKA_EXTERNAL_PORT="${KAFKA_EXTERNAL_PORT:-29092}"
export GENERATOR_EVENTS_PER_SECOND="${GENERATOR_EVENTS_PER_SECOND:-20}"
export STREAMING_TRIGGER_SECONDS="${STREAMING_TRIGGER_SECONDS:-2}"
export KAFKA_CPUS=1 KAFKA_MEMORY=768m KAFKA_HEAP=384m
export GENERATOR_CPUS=0.25 GENERATOR_MEMORY=256m GENERATOR_HEAP=128m
export NORMALIZER_CPUS=0.5 NORMALIZER_MEMORY=512m NORMALIZER_HEAP=320m
export STREAMING_CPUS=1 STREAMING_MEMORY=1280m SPARK_MASTER='local[1]' SPARK_HEAP=640m
export STREAMING_SHUFFLE_PARTITIONS=4 BATCH_CPUS=1 BATCH_MEMORY=1280m
if [ -z "${JAVA_VERSION:-}" ]; then JAVA_VERSION=$("$REPO_DIR/scripts/java-version.sh"); export JAVA_VERSION; fi

now() { date +%s.%N; }

# cast <kind> <text>: one record. Tabs and carriage returns are flattened, colour codes removed.
cast() {
  _text=$(printf '%s' "$2" | tr '\t\r' '  ' | sed 's/\x1b\[[0-9;]*[A-Za-z]//g' | cut -c1-400)
  printf '%s\t%s\t%s\n' "$(now)" "$1" "$_text" >> "$CAST"
}

# cast_start <name>: begins a new cast file and records the machine specs for the first screen.
cast_start() {
  CAST="$OUT_DIR/$1.cast.tsv"; export CAST; : > "$CAST"
  cast spec "CPU|$(grep -m1 'model name' /proc/cpuinfo | cut -d: -f2- | sed 's/^ //'), $(nproc) threads"
  cast spec "Memory|$(awk '/MemTotal/ {printf "%.1f GiB visible to this machine", $2/1048576}' /proc/meminfo)"
  cast spec "OS|$(uname -sr)"
  cast spec "Docker|engine $(docker version --format '{{.Server.Version}}' 2>/dev/null)"
  cast spec "Scale|$GENERATOR_EVENTS_PER_SECOND events/s, $KAFKA_PARTITIONS partitions, caps from docker-compose.yml (light profile)"
}

# title <title> <subtitle> <focus components, comma separated>
title() { cast title "$1"; cast subtitle "$2"; cast focus "$3"; }
bullet() { cast bullet "$1"; }
caption() { cast caption "$1"; }
outro() { cast outro "$1"; }

# show <text shown as the command> <command...>: records the command, runs it, records each output
# line as it arrives. The exit code of the command is returned.
show() {
  _shown=$1; shift
  cast cmd "$_shown"
  "$@" 2>&1 | while IFS= read -r _line; do cast out "$_line"; done
}

# quiet <what> <command...>: long, noisy work (image builds). The video shows one waiting line.
quiet() {
  _what=$1; shift
  cast wait "$_what"
  "$@" >> "$OUT_DIR/quiet.log" 2>&1
}

dc() { docker compose -p "$PROJECT" -f "$REPO_DIR/docker-compose.yml" "$@"; }

# stack_up <service...>: builds and starts the services (the image build is hidden, see quiet).
stack_up() {
  quiet "building the images and starting: $*" dc up -d --build "$@"
  _tries=0
  until dc exec -T kafka /opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:9092 >/dev/null 2>&1; do
    _tries=$((_tries + 1)); [ "$_tries" -gt 60 ] && { echo "kafka did not become ready" >&2; return 1; }
    sleep 2
  done
}

# stack_down: removes the containers and the volumes, so the next scenario starts from nothing.
stack_down() { dc --profile batch down -v --remove-orphans >> "$OUT_DIR/quiet.log" 2>&1; }

create_topic() {
  dc exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 \
    --create --if-not-exists --topic "$1" --partitions "$KAFKA_PARTITIONS" >/dev/null 2>&1
}

# produce <topic> <file>: lines are "key|json" (the key is the user id, like the generator's).
send_file() {
  dc exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 \
    --topic "$1" --property parse.key=true --property "key.separator=|" < "$2" && echo "sent"
}
produce() {
  show "kafka-console-producer --topic $1 < $(basename "$2")   # $(wc -l < "$2") events" send_file "$1" "$2"
}

# consume <topic> <max messages> [extra console-consumer properties...]
consume() {
  _topic=$1; _max=$2; shift 2
  show "kafka-console-consumer --topic $_topic --from-beginning --max-messages $_max $*" consume_run "$_topic" "$_max" "$@"
}
consume_run() {
  _topic=$1; _max=$2; shift 2
  dc exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
    --topic "$_topic" --from-beginning --max-messages "$_max" --timeout-ms 15000 "$@" 2>&1 | grep -v " WARN "
}

# topic_count <topic>: number of messages in the topic (sum of the end offsets).
topic_count() {
  dc exec -T kafka /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic "$1" 2>/dev/null \
    | awk -F: '{s += $3} END {print s + 0}'
}

# Parquet is read with the DuckDB image against the stack's output volume (no tooling to install).
sql() {
  docker run --rm -v "${PROJECT}_parquet-output:/data:ro" duckdb/duckdb:latest duckdb -c "$1" 2>&1
}
show_sql() { cast cmd "duckdb -c \"$1\""; sql "$1" | while IFS= read -r _l; do cast out "$_l"; done; }

# wait_rows <glob> <min rows> <timeout seconds>: polls the Parquet output until it has enough rows.
wait_rows() {
  cast wait "waiting for at least $2 rows in $1"
  _end=$(( $(date +%s) + $3 ))
  while [ "$(date +%s)" -lt "$_end" ]; do
    _n=$(sql "select count(*) from read_parquet('/data/$1')" | grep -Eo '^│ +[0-9]+' | grep -Eo '[0-9]+' | tail -1)
    [ "${_n:-0}" -ge "$2" ] && return 0
    sleep 4
  done
  return 1
}

# Always remove what the scenario started, even when it fails halfway.
trap_cleanup() { trap 'stack_down; cast end "done"' EXIT; }

# topic_count_read <topic>: number of messages a consumer reads. Only call it while nothing is writing
# to the topic: the consumer stops after 6 s without messages, so on a live topic it never stops. Use it for the topics the normalizer
# writes: it uses exactly-once transactions, whose commit markers take offsets, so end offsets over-count.
topic_count_read() {
  timeout 120 docker compose -p "$PROJECT" -f "$REPO_DIR/docker-compose.yml" exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic "$1" \
    --from-beginning --timeout-ms 6000 --property print.offset=true --property print.value=false 2>/dev/null | grep -c . || true
}

# count_of <topic>: the right counter for the topic (raw topic: offsets; normalizer outputs: read).
count_of() { case "$1" in game-events) topic_count "$1" ;; *) topic_count_read "$1" ;; esac; }

# batch_run <yyyy-MM-dd>: runs the batch job for a day; only the job's own JSON log lines are shown
# (Spark's own log is hundreds of lines).
batch_run() {
  dc --profile batch run --rm -e "BATCH_DAY=$1" batch-aggregator 2>&1 | grep '^{'
}

# ensure_kafka: stops the scenario instead of recording garbage when the broker is gone (it has no
# restart policy, and on an overloaded machine it can die or stall).
ensure_kafka() {
  dc exec -T kafka /opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:9092 >/dev/null 2>&1 \
    || { { dc ps -a; dc logs --tail 40 kafka; } >> "$OUT_DIR/quiet.log" 2>&1; echo "kafka is not responding: the machine is overloaded or Kafka died; stop other containers and run again" >&2; exit 1; }
}

# project_stats: docker stats of this demo's containers only.
project_stats() {
  # shellcheck disable=SC2046
  docker stats --no-stream --format 'table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}' \
    $(docker ps -q --filter "label=com.docker.compose.project=$PROJECT")
}
