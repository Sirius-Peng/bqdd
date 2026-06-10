#!/bin/bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
PROJECT_PATH="$ROOT_DIR/BQDD.xcodeproj"
SCHEME="BQDD"

SIM_NAME="${SIM_NAME:-iPhone 17}"
UDID="$(
  xcrun simctl list devices available 2>/dev/null \
    | awk -v name="$SIM_NAME" -F '[()]' '$1 ~ name" " {print $2; exit}'
)"

if [[ -n "$UDID" ]]; then
  xcrun simctl shutdown "$UDID" >/dev/null 2>&1 || true
  xcrun simctl boot "$UDID" >/dev/null 2>&1 || true
  xcrun simctl bootstatus "$UDID" -b >/dev/null 2>&1 || true
  DESTINATION="platform=iOS Simulator,id=${UDID}"
else
  DESTINATION="platform=iOS Simulator,name=${SIM_NAME},OS=latest"
fi

xcodebuild \
  -project "$PROJECT_PATH" \
  -scheme "$SCHEME" \
  -destination "$DESTINATION" \
  test
