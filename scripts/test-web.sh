#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
WEB_DIR="$ROOT_DIR/apps/web"

cd "$WEB_DIR"

if [[ -f package-lock.json ]]; then
  npm ci
else
  npm install
fi

npm audit --omit=dev
npm test
npm run build
npm run test:e2e
