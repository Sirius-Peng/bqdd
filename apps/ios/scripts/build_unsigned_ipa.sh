#!/bin/bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
PROJECT_PATH="$ROOT_DIR/BQDD.xcodeproj"
SCHEME="BQDD"

BUILD_DIR="$ROOT_DIR/build"
DERIVED_DATA="$BUILD_DIR/DerivedData"
OUT_DIR="$BUILD_DIR/artifacts"

rm -rf "$BUILD_DIR"
mkdir -p "$OUT_DIR"

xcodebuild \
  -project "$PROJECT_PATH" \
  -scheme "$SCHEME" \
  -configuration Release \
  -sdk iphoneos \
  -derivedDataPath "$DERIVED_DATA" \
  CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO \
  CODE_SIGN_IDENTITY="" \
  build 1>&2

APP_PATH="$DERIVED_DATA/Build/Products/Release-iphoneos/BQDD.app"
if [[ ! -d "$APP_PATH" ]]; then
  echo "Expected app not found: $APP_PATH" >&2
  exit 1
fi

WORK_DIR="$BUILD_DIR/ipa_work"
PAYLOAD_DIR="$WORK_DIR/Payload"
rm -rf "$WORK_DIR"
mkdir -p "$PAYLOAD_DIR"
cp -R "$APP_PATH" "$PAYLOAD_DIR/"

IPA_PATH="$OUT_DIR/BQDD-unsigned.ipa"
rm -f "$IPA_PATH"

(cd "$WORK_DIR" && ditto -c -k --sequesterRsrc --keepParent "Payload" "$IPA_PATH")

echo "$IPA_PATH"
