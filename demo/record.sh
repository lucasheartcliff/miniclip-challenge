#!/bin/sh
# Records the demo videos for the evaluator: one per component and one of the whole system.
#
#   demo/record.sh [generator|normalizer|batch|streaming|system|all]     (default: all)
#
# Each scenario starts its own small Docker Compose stack, runs REAL commands against it (real Kafka
# messages, real Parquet rows), records them as a cast, tears the stack down, and renders the cast to
# demo/out/<scenario>.mp4. Scenarios run one at a time on purpose: the stack is light, but not free.
# Needs: docker (compose plugin), node 18+, ffmpeg, and the module jars (mvn -B package -DskipTests).
# demo/out/ is ignored by git; copy the .mp4 files to demo/videos/ to publish them (see demo/README.md).
set -e
HERE=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
OUT=${DEMO_OUT:-"$HERE/out"}
export DEMO_OUT="$OUT"
RUN_ONLY=${1:-all}

info() { printf '[demo] %s\n' "$1"; }
abort() { printf '[demo] error: %s\n' "$1" >&2; exit 1; }
for tool in docker node ffmpeg; do command -v "$tool" >/dev/null 2>&1 || abort "$tool is required but not installed."; done
for module in generator normalizer batch-aggregator streaming-aggregator; do
  ls "$HERE/../$module/target/$module"-*.jar >/dev/null 2>&1 || abort "no jar for $module: run 'mvn -B package -DskipTests' first."
done
[ -d "$HERE/node_modules/playwright" ] || (cd "$HERE" && npm install --no-audit --no-fund)
mkdir -p "$OUT"

record() {
  info "recording $1"
  sh "$HERE/scenarios/$2.sh"
  info "rendering $1"
  node "$HERE/render.js" "$OUT/$2.cast.tsv" "$OUT/$2"
}

for s in 01-generator:generator 02-normalizer:normalizer 03-batch:batch 04-streaming:streaming 05-system:system; do
  name=${s#*:}; file=${s%%:*}
  if [ "$RUN_ONLY" = all ] || [ "$RUN_ONLY" = "$name" ]; then record "$name" "$file"; fi
done
info "done: $OUT"
