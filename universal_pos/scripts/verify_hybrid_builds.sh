#!/usr/bin/env bash
set -euo pipefail

echo "=== UNIVERSAL POS Hybrid Build & Verification Matrix ==="

if command -v gradle >/dev/null 2>&1; then
  echo "[1/4] Verifying Kotlin/Android Native Engine (:app)..."
  gradle :app:compileDebugKotlin :app:testDebugUnitTest \
    --tests "space.altavox.ExampleUnitTest" \
    --tests "space.altavox.ExampleRobolectricTest" \
    --tests "space.altavox.nativebridge.*"
else
  echo "[SKIP] Gradle not found on PATH."
fi

if command -v flutter >/dev/null 2>&1; then
  echo "[2/4] Generating Pigeon bindings & running Flutter analyzer + tests..."
  (
    cd universal_pos
    flutter pub get
    dart run pigeon --input pigeons/universal_pos_pigeons.dart
    flutter analyze
    flutter test tests/transaction_engine_test.dart
  )
else
  echo "[NOTE] Flutter SDK not installed in this container. Run flutter pub get, analyze, and test in a Flutter-enabled CI runner."
fi

if command -v npm >/dev/null 2>&1 && [ -f universal_pos/backend/package.json ]; then
  echo "[3/4] Checking backend TypeScript package manifest..."
  node -e "JSON.parse(require('fs').readFileSync('universal_pos/backend/package.json','utf8')); console.log('backend package.json valid');"
fi

echo "[4/4] Verification script completed."
