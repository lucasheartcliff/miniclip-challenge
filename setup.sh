#!/bin/sh
set -e

# ── Colours ───────────────────────────────────────────────
RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[1;33m'; NC='\033[0m'

info()  { printf "${GREEN}[setup]${NC} %s\n" "$1"; }
warn()  { printf "${YELLOW}[warn]${NC}  %s\n" "$1"; }
abort() { printf "${RED}[error]${NC} %s\n" "$1"; exit 1; }

# ── Dependency checks ─────────────────────────────────────
require() { command -v "$1" >/dev/null 2>&1 || abort "$1 is required but not installed."; }
require asdf
require docker

# ── Runtime versions (asdf) ───────────────────────────────
info "Installing runtime versions from .tool-versions..."
asdf plugin list 2>/dev/null | grep -qx java  || asdf plugin add java
asdf plugin list 2>/dev/null | grep -qx maven || asdf plugin add maven
asdf install

# ── Environment ───────────────────────────────────────────
[ -f .env ] || { cp .env.example .env; warn ".env created from .env.example — review it before continuing."; }

# Sets KEY=VALUE in .env, replacing an existing line (idempotent).
set_env() {
  if grep -q "^$1=" .env; then
    sed "s|^$1=.*|$1=$2|" .env > .env.tmp && mv .env.tmp .env
  else
    printf '%s=%s\n' "$1" "$2" >> .env
  fi
}

# Docker builds derive their versions from .tool-versions (never pinned independently).
java_major=$(awk '$1=="java"{print $2}' .tool-versions | sed 's/^[^0-9]*//; s/[.+].*//')
maven_version=$(awk '$1=="maven"{print $2}' .tool-versions)
[ -n "$java_major" ] && [ -n "$maven_version" ] || abort "java and maven must be declared in .tool-versions."
set_env JAVA_VERSION "$java_major"
set_env MAVEN_VERSION "$maven_version"

# ── Install dependencies ──────────────────────────────────
info "Installing Maven dependencies (compiling all modules)..."
mvn -B -q -DskipTests package

# ── Vulnerability scan ────────────────────────────────────
nvd_key=$(grep '^NVD_API_KEY=' .env | cut -d= -f2-)
if [ -n "$nvd_key" ]; then
  info "Scanning dependencies for vulnerabilities..."
  NVD_API_KEY="$nvd_key" mvn -B -q -Psecurity -DskipTests verify \
    || abort "High/critical vulnerabilities found. Resolve them before proceeding."
else
  warn "NVD_API_KEY is empty in .env — skipping the local vulnerability scan."
fi

# ── Done ──────────────────────────────────────────────────
info "Setup complete. Run 'docker compose up -d' to start Kafka, then 'mvn verify' to build and test."
