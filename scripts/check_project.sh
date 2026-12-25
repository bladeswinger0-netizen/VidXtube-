#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
bash scripts/check_source_only.sh
for module in app core/model core/network core/extractor core/player core/database core/community core/sabr feature/home feature/watch; do
  test -s "$module/build.gradle.kts" || { echo "FAIL: missing module build file: $module"; exit 1; }
done
if ! command -v gradle >/dev/null 2>&1; then
  echo "SOURCE CHECKS PASS; Gradle is unavailable, Android build not run." >&2
  exit 127
fi
gradle test :app:assembleDebug :app:lintDebug --no-daemon --console=plain
echo "PASS: Gradle tests, debug assembly and lint completed"
