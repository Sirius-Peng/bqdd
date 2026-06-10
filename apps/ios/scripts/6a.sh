#!/bin/bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"

bash "$ROOT_DIR/scripts/test_e2e.sh"
IPA_PATH="$(bash "$ROOT_DIR/scripts/build_unsigned_ipa.sh")"

echo "OK: $IPA_PATH"
