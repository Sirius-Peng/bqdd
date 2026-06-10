#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
IOS_DIR="$ROOT_DIR/apps/ios"
PROJECT_PATH="$IOS_DIR/BQDD.xcodeproj"
SCHEME="BQDD"
SIM_NAME="${SIM_NAME:-iPhone 17}"

cd "$ROOT_DIR"

xcrun --sdk iphonesimulator swiftc \
  -typecheck \
  -target arm64-apple-ios16.0-simulator \
  "$IOS_DIR"/BQDD/*.swift

DESTINATIONS="$(xcodebuild -showdestinations -project "$PROJECT_PATH" -scheme "$SCHEME" 2>&1 || true)"
if ! grep -Eq "^[[:space:]]*\\{ platform:iOS Simulator," <<<"$DESTINATIONS"; then
  echo "$DESTINATIONS" >&2
  echo "No eligible iOS Simulator destination for $SCHEME." >&2
  echo "Current machine is expected to need an iOS 26.5 simulator runtime, while only iOS 26.4 was detected during planning." >&2
  echo "Install the matching runtime in Xcode Settings > Components, then rerun this script." >&2
  exit 1
fi

xcodebuild \
  -project "$PROJECT_PATH" \
  -scheme "$SCHEME" \
  -destination "platform=iOS Simulator,name=$SIM_NAME,OS=latest" \
  test
