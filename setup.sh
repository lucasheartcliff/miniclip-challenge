#!/bin/sh
# Bootstrap a development machine. Safe to run more than once.
set -e

# ── Colours ───────────────────────────────────────────────
RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[1;33m'; NC='\033[0m'

info()  { printf "${GREEN}[setup]${NC} %s\n" "$1"; }
warn()  { printf "${YELLOW}[warn]${NC}  %s\n" "$1"; }
abort() { printf "${RED}[error]${NC} %s\n" "$1"; exit 1; }

# Always run from the repository root, wherever the script is called from.
cd "$(dirname "$0")"

# ── Dependency checks ─────────────────────────────────────
require() { command -v "$1" >/dev/null 2>&1 || abort "$1 is required but not installed."; }
require asdf
require docker
[ -f .tool-versions ] || abort ".tool-versions not found in $(pwd)."

# ── Runtime versions (asdf) ───────────────────────────────
info "Installing runtime versions from .tool-versions..."
# asdf install needs every plugin to exist first.
while read -r tool _; do
  [ -n "$tool" ] || continue
  asdf plugin list | grep -qx "$tool" || asdf plugin add "$tool"
done < .tool-versions
asdf install

# ── Environment ───────────────────────────────────────────
if [ ! -f .env ]; then
  cp .env.example .env
  warn ".env created from .env.example — review it before continuing."
fi

# Docker builds take the Java version from .tool-versions (never hardcoded in the Dockerfile).
java_version=$(scripts/java-version.sh)
if grep -q '^JAVA_VERSION=' .env; then
  sed "s/^JAVA_VERSION=.*/JAVA_VERSION=$java_version/" .env > .env.tmp && mv .env.tmp .env
else
  printf 'JAVA_VERSION=%s\n' "$java_version" >> .env
fi

# The NVD key (if any) is read from .env so the scan below can use it.
if [ -z "${NVD_API_KEY:-}" ] && [ -f .env ]; then
  NVD_API_KEY=$(sed -n 's/^NVD_API_KEY=//p' .env | head -n 1)
fi
if [ -n "${NVD_API_KEY:-}" ]; then
  export NVD_API_KEY
else
  # The scanner rejects an empty key, so the variable must not exist at all.
  unset NVD_API_KEY
  warn "NVD_API_KEY is empty: the first vulnerability scan can take a long time."
fi

# ── Install dependencies ──────────────────────────────────
info "Installing dependencies..."
mvn -B -ntp dependency:resolve

# ── Vulnerability scan ────────────────────────────────────
info "Scanning dependencies for vulnerabilities..."
mvn -B -ntp -Psecurity verify -DskipTests \
  || abort "Dependency scan failed: high/critical vulnerabilities (CVSS >= 7) or a scan error. Read the Maven output above."

# ── Done ──────────────────────────────────────────────────
info "Setup complete. Run 'mvn verify' to build and test all modules."
