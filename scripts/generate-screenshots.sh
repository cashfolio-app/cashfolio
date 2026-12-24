#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR/android"

if [[ -z "${CASHFOLIO_JAVA_HOME:-}" && -d "/usr/lib/jvm/java-21-openjdk-amd64" ]]; then
  JAVA_HOME="/usr/lib/jvm/java-21-openjdk-amd64"
else
  JAVA_HOME="${CASHFOLIO_JAVA_HOME:-${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}}"
fi

JAVA_HOME="$JAVA_HOME" \
  ./gradlew :app:testDebugUnitTest \
  -Dcashfolio.screenshots=true \
  --tests "de.girocrab.wallet.screenshots.StoreScreenshotsTest" \
  --no-daemon
