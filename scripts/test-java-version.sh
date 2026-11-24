#!/bin/sh
# Tests scripts/java-version.sh against sample .tool-versions files.
set -e
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

check() { # name expected content
  printf '%s\n' "$3" > "$tmp/tv"
  got=$(./java-version.sh "$tmp/tv")
  [ "$got" = "$2" ] || { echo "FAIL $1: expected '$2', got '$got'" >&2; exit 1; }
  echo "ok   $1"
}

check "openjdk"  21 "java openjdk-21.0.2
maven 3.9.9"
check "temurin"  21 "java temurin-21.0.3+9"
check "no vendor" 17 "java 17.0.1"
check "among others" 21 "nodejs 24.15.0
java openjdk-21.0.2"

printf 'maven 3.9.9\n' > "$tmp/tv"
if ./java-version.sh "$tmp/tv" 2>/dev/null; then echo "FAIL missing java entry accepted" >&2; exit 1; fi
echo "ok   missing java entry is an error"
if ./java-version.sh "$tmp/none" 2>/dev/null; then echo "FAIL missing file accepted" >&2; exit 1; fi
echo "ok   missing file is an error"
