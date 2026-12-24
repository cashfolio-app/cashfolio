#!/usr/bin/env bash
# Builds the Rust core with the JSON bridge for this computer, plus Kotlin bindings, so
# `./gradlew :shared:jvmTest` can compare the Android and iOS core adapters.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
OUT=target/bridge
cargo build -p girocrab-core --lib --features wallet-bridge --target-dir "$OUT"
cargo build -p uniffi-bindgen --bin uniffi-bindgen --target-dir "$OUT"
LIB="$OUT/debug/libgirocrab_core.so"
[[ -f "$LIB" ]] || LIB="$OUT/debug/libgirocrab_core.dylib"
rm -rf "$OUT/kotlin"
"$OUT/debug/uniffi-bindgen" generate --library "$LIB" --language kotlin --no-format --out-dir "$OUT/kotlin"
echo "==> Done: $OUT/kotlin"
