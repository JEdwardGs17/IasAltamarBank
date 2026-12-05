#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

echo "== API (IasAltamarBack) =="
(cd IasAltamarBack && ./gradlew test)

echo "== Web (IasAltamarFront) =="
(cd IasAltamarFront && { [ -d node_modules ] || npm ci; } && npm test)
