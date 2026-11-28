#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
PYTHON="${PYTHON_BIN:-python3}"
"$PYTHON" tools/check_original_signing.py
if [[ -z "${JAVA_HOME:-}" ]]; then
  printf '%s\n' 'Please set JAVA_HOME to JDK 17.' >&2
  exit 1
fi
if [[ $# -eq 0 ]]; then set -- :app:assembleDebug; fi
if [[ -n "${GRADLE_BIN:-}" ]]; then
  "$GRADLE_BIN" --no-daemon --console=plain -I "$ROOT/build-support/arm64.init.gradle" "$@"
else
  bash "$ROOT/gradlew" --no-daemon --console=plain -I "$ROOT/build-support/arm64.init.gradle" "$@"
fi
