#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
ANDROID_DIR="$ROOT_DIR/apps/android"
PACKAGE_NAME="com.nhy.uncertainty"
ACTIVITY_NAME=".MainActivity"

cd "$ANDROID_DIR"

./gradlew test --console=plain

SDK_DIR=""
if [[ -f local.properties ]]; then
  SDK_DIR="$(sed -n 's/^sdk.dir=//p' local.properties | sed 's#\\:#:#g')"
fi

ADB_BIN="${ADB:-adb}"
if ! command -v "$ADB_BIN" >/dev/null 2>&1; then
  if [[ -n "$SDK_DIR" && -x "$SDK_DIR/platform-tools/adb" ]]; then
    ADB_BIN="$SDK_DIR/platform-tools/adb"
  else
    echo "adb not found; skipped Android device smoke test." >&2
    exit 0
  fi
fi

SERIAL="$("$ADB_BIN" devices | awk 'NR > 1 && $2 == "device" {print $1; exit}')"
if [[ -z "$SERIAL" ]]; then
  echo "No connected Android device or running emulator; skipped Android device smoke test." >&2
  exit 0
fi

./gradlew :app:installDebug --console=plain
"$ADB_BIN" -s "$SERIAL" shell am start -n "$PACKAGE_NAME/$ACTIVITY_NAME" >/dev/null
"$ADB_BIN" -s "$SERIAL" exec-out screencap -p > "$ROOT_DIR/android-smoke.png"
echo "Android smoke screenshot: $ROOT_DIR/android-smoke.png"
