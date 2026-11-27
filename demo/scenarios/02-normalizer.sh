#!/bin/sh
# Video 2: the Kafka Streams data-quality step on its own, fed with hand-written events.
set -e
# shellcheck source=demo/lib/cast.sh
. "$(dirname "$0")/../lib/cast.sh"
cast_start 02-normalizer; trap_cleanup
title "2/5 · Normalizer (Kafka Streams)" "Cleans every event or sends it to an inspection topic: it never drops one" "raw,normalizer,clean,unknown"
bullet "Rules by configuration: upper-case, and id to name (BR becomes BRAZIL)"
bullet "A valid event goes to game-events-clean; any other goes to game-events-unknown with a reason header"
bullet "Input here: 4 valid inits and 3 dirty events written by hand"
stack_up kafka normalizer
create_topic game-events
cat > "$OUT_DIR/extra.txt" <<'X'
u5|{"event-type":"init","time":1768039250000,"user-id":12345,"country":"JP","platform":"ios"}
X

caption "We publish known events to game-events: valid inits, plus a purchase without product-id, an unknown country (ZZ) and text that is not JSON."
produce game-events "$DEMO_DIR/data/known-input.txt"
caption "Also an init whose user-id is a number (12345) and country JP."
produce game-events "$OUT_DIR/extra.txt"
caption "Clean topic: country_name BRAZIL was added, platform is upper-case, the number became the string \"12345\"."
consume game-events-clean 5 --property print.key=true
caption "Unknown topic: each rejected event keeps its original bytes and has a reason header."
consume game-events-unknown 3 --property print.key=true --property print.headers=true
caption "Counts: 8 in, 5 clean, 3 unknown. Each event is in exactly one of the two topics."
for t in game-events game-events-clean game-events-unknown; do cast cmd "messages in $t"; cast out "$t: $(count_of $t)"; done
outro "Valid events are cleaned; invalid ones are kept with a reason, none are lost."
