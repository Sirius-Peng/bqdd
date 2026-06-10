#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
FAILED=0

run_check() {
  local name="$1"
  shift
  echo "==> $name"
  if ! "$@"; then
    echo "FAILED: $name" >&2
    FAILED=1
  fi
}

run_check "Web" "$ROOT_DIR/scripts/test-web.sh"
run_check "Android" "$ROOT_DIR/scripts/test-android.sh"
run_check "iOS" "$ROOT_DIR/scripts/test-ios.sh"

exit "$FAILED"
