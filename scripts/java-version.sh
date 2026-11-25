#!/bin/sh
# Prints the Java major version declared in .tool-versions (for example "21").
# .tool-versions is the single source of truth for runtime versions; Docker builds use this value.
# Usage: scripts/java-version.sh [path-to-tool-versions]
set -e

file="${1:-$(dirname "$0")/../.tool-versions}"
[ -f "$file" ] || { echo "java-version: $file not found" >&2; exit 1; }

# The entry looks like "java openjdk-21.0.2" or "java temurin-21.0.3+9": drop the vendor prefix
# (everything before the first digit), then keep the digits up to the first dot.
version=$(awk '$1 == "java" { v = $2; sub(/^[^0-9]*/, "", v); sub(/[^0-9].*/, "", v); print v; exit }' "$file")
[ -n "$version" ] || { echo "java-version: no java entry in $file" >&2; exit 1; }
printf '%s\n' "$version"
