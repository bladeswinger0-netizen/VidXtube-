#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

command -v gradle >/dev/null 2>&1 || { echo "Gradle is not on PATH." >&2; exit 127; }
bash scripts/check_source_only.sh
gradle test :app:assembleDebug :app:lintDebug --no-daemon
APK="app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK" || { echo "Gradle reported success but debug APK is missing: $APK" >&2; exit 1; }
sha256sum "$APK"
echo "PASS: Gradle tests, debug assembly and lint completed."
