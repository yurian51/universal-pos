#!/usr/bin/env bash
set -euo pipefail

# Universal POS (Altavox Tech) — Android Release Build & Packaging Automation
# Usage:
#   GOOGLE_SERVICES_JSON_BASE64=... KEYSTORE_PATH=/path/to/my-upload-key.jks STORE_PASSWORD=... KEY_PASSWORD=... ./scripts/build-release.sh
#   GOOGLE_SERVICES_JSON_BASE64=... ./scripts/build-release.sh --debug-only   # Debug APK/AAB for testing only

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

DEBUG_ONLY=false
SKIP_TESTS=false

for arg in "$@"; do
  case "$arg" in
    --debug-only)
      DEBUG_ONLY=true
      ;;
    --skip-tests)
      SKIP_TESTS=true
      ;;
    -h|--help)
      echo "Usage: $0 [--debug-only] [--skip-tests]"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

if [[ -x "./gradlew" ]]; then
  GRADLE_CMD="./gradlew"
elif command -v gradle >/dev/null 2>&1; then
  GRADLE_CMD="gradle"
else
  echo "ERROR: Neither ./gradlew nor gradle was found on PATH." >&2
  exit 1
fi

echo "==> Using Gradle runner: $GRADLE_CMD"

mkdir -p src/releases

if [[ "$DEBUG_ONLY" == true ]]; then
  echo "==> Building DEBUG APK and AAB (testing only — NOT a production release)..."
  $GRADLE_CMD clean
  if [[ "$SKIP_TESTS" == false ]]; then
    ./scripts/with-firebase-config.sh "$GRADLE_CMD" :app:testDebugUnitTest --stacktrace
  fi
  ./scripts/with-firebase-config.sh "$GRADLE_CMD" :app:assembleDebug :app:bundleDebug --stacktrace

  APK_SRC="app/build/outputs/apk/debug/app-debug.apk"
  AAB_SRC="app/build/outputs/bundle/debug/app-debug.aab"
  test -s "$APK_SRC" || { echo "ERROR: Missing or empty $APK_SRC" >&2; exit 1; }
  test -s "$AAB_SRC" || { echo "ERROR: Missing or empty $AAB_SRC" >&2; exit 1; }

  cp "$APK_SRC" "src/releases/app-debug.apk"
  cp "$AAB_SRC" "src/releases/app-debug.aab"

  (
    cd src/releases
    sha256sum app-debug.apk > app-debug.apk.sha256
    sha256sum app-debug.aab > app-debug.aab.sha256
    sha256sum app-debug.apk app-debug.aab > SHA256SUMS.txt
  )

  echo "==> Debug artifacts copied to src/releases/:"
  ls -lh src/releases/app-debug.apk src/releases/app-debug.aab
  cat src/releases/SHA256SUMS.txt
  exit 0
fi

# Production Release Signing Validation (fail fast; never fake or reuse debug keys)
KEYSTORE_FILE="${KEYSTORE_PATH:-${ROOT_DIR}/my-upload-key.jks}"
if [[ ! -f "$KEYSTORE_FILE" ]]; then
  echo "ERROR: Production upload keystore not found at: $KEYSTORE_FILE" >&2
  echo "Set KEYSTORE_PATH=/secure/path/my-upload-key.jks, STORE_PASSWORD, and KEY_PASSWORD." >&2
  echo "See docs/SIGNING_AND_RELEASE.md for keystore generation instructions." >&2
  exit 1
fi

if [[ -z "${STORE_PASSWORD:-}" || -z "${KEY_PASSWORD:-}" ]]; then
  echo "ERROR: STORE_PASSWORD and KEY_PASSWORD environment variables must be set for release signing." >&2
  exit 1
fi

if [[ -z "${GOOGLE_SERVICES_JSON_BASE64:-}" ]]; then
  echo "ERROR: GOOGLE_SERVICES_JSON_BASE64 must be set for production release builds." >&2
  exit 1
fi

echo "==> Running clean build, unit tests, assembleRelease, and bundleRelease..."
$GRADLE_CMD clean
if [[ "$SKIP_TESTS" == false ]]; then
  ./scripts/with-firebase-config.sh "$GRADLE_CMD" :app:testDebugUnitTest --stacktrace
fi
REQUIRE_GOOGLE_SERVICES_CONFIG=true ./scripts/with-firebase-config.sh "$GRADLE_CMD" :app:assembleRelease :app:bundleRelease --stacktrace

APK_SRC="app/build/outputs/apk/release/app-release.apk"
AAB_SRC="app/build/outputs/bundle/release/app-release.aab"

test -s "$APK_SRC" || { echo "ERROR: Release APK is missing or empty: $APK_SRC" >&2; exit 1; }
test -s "$AAB_SRC" || { echo "ERROR: Release AAB is missing or empty: $AAB_SRC" >&2; exit 1; }

# Verify APK signature with apksigner if Android SDK build-tools are installed
if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
  APKSIGNER="$(find "${ANDROID_SDK_ROOT}/build-tools" -maxdepth 2 -name apksigner 2>/dev/null | sort -V | tail -n 1 || true)"
  if [[ -n "$APKSIGNER" && -x "$APKSIGNER" ]]; then
    echo "==> Verifying APK signature via $APKSIGNER"
    "$APKSIGNER" verify --verbose --print-certs "$APK_SRC"
  fi
fi

# Preserve original Gradle outputs and copy final signed artifacts into src/releases/
cp "$APK_SRC" "src/releases/app-release.apk"
cp "$AAB_SRC" "src/releases/app-release.aab"

(
  cd src/releases
  sha256sum app-release.apk > app-release.apk.sha256
  sha256sum app-release.aab > app-release.aab.sha256
  sha256sum app-release.apk app-release.aab > SHA256SUMS.txt
)

APK_BYTES="$(wc -c < src/releases/app-release.apk | tr -d ' ')"
AAB_BYTES="$(wc -c < src/releases/app-release.aab | tr -d ' ')"

cat > src/releases/BUILD_REPORT.md <<EOF
# Universal POS Android Release Build Report

- **Developer**: Altavox Tech
- **Application ID**: \`space.altavox.universalpos\`
- **Version Name**: \`1.0.0\`
- **Version Code**: \`1\`
- **Min SDK / Target SDK**: \`26\` / \`36\`
- **Build Date (UTC)**: \`$(date -u +"%Y-%m-%dT%H:%M:%SZ")\`
- **Gradle Runner**: \`$GRADLE_CMD\`

## Verified Artifacts

| Artifact | Path | Size (Bytes) | Status |
| :--- | :--- | ---: | :--- |
| Production APK | \`src/releases/app-release.apk\` | ${APK_BYTES} | Signed Release |
| Production AAB | \`src/releases/app-release.aab\` | ${AAB_BYTES} | Signed Release |

## SHA-256 Checksums

\`\`\`
$(cat src/releases/SHA256SUMS.txt)
\`\`\`
EOF

echo "==> Production release pipeline succeeded!"
ls -lh src/releases/app-release.apk src/releases/app-release.aab
cat src/releases/SHA256SUMS.txt
