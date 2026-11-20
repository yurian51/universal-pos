#!/usr/bin/env bash
set -euo pipefail

# Universal POS (Altavox Tech) — Root Release Build & Distribution Automation
# Required signing environment variables (never hardcode passwords):
#   KEYSTORE_PATH   (defaults to ./my-upload-key.jks)
#   STORE_PASSWORD  (upload keystore password)
#   KEY_PASSWORD    (key alias 'upload' password)

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

RELEASES_DIR="src/releases"
APK_OUT="app/build/outputs/apk/release/app-release.apk"
AAB_OUT="app/build/outputs/bundle/release/app-release.aab"

if [[ -x "./gradlew" ]]; then
  GRADLE_RUNNER="./gradlew"
elif command -v gradle >/dev/null 2>&1; then
  GRADLE_RUNNER="gradle"
else
  echo "ERROR: Neither ./gradlew nor gradle was found on PATH." >&2
  exit 1
fi

KEYSTORE_FILE="${KEYSTORE_PATH:-${ROOT_DIR}/my-upload-key.jks}"
if [[ ! -f "$KEYSTORE_FILE" ]]; then
  echo "ERROR: Release upload keystore not found at: $KEYSTORE_FILE" >&2
  echo "Configure KEYSTORE_PATH, STORE_PASSWORD, and KEY_PASSWORD before running release builds." >&2
  echo "See docs/SIGNING_AND_RELEASE.md for keystore setup instructions." >&2
  exit 1
fi

if [[ -z "${STORE_PASSWORD:-}" || -z "${KEY_PASSWORD:-}" ]]; then
  echo "ERROR: STORE_PASSWORD and KEY_PASSWORD environment variables are required for release signing." >&2
  exit 1
fi

echo "==> Starting clean release build using: $GRADLE_RUNNER"
if [[ "$GRADLE_RUNNER" == "./gradlew" ]]; then
  ./gradlew clean assembleRelease bundleRelease --stacktrace
else
  gradle clean assembleRelease bundleRelease --stacktrace
fi

if [[ ! -s "$APK_OUT" ]]; then
  echo "ERROR: Generated APK missing or empty at $APK_OUT" >&2
  exit 1
fi
if [[ ! -s "$AAB_OUT" ]]; then
  echo "ERROR: Generated AAB missing or empty at $AAB_OUT" >&2
  exit 1
fi

mkdir -p "$RELEASES_DIR"

echo "==> Moving release artifacts to $RELEASES_DIR/"
mv -f "$APK_OUT" "$RELEASES_DIR/app-release.apk"
mv -f "$AAB_OUT" "$RELEASES_DIR/app-release.aab"

sha256_file() {
  local target="$1"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$target"
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$target"
  else
    openssl dgst -sha256 "$target"
  fi
}

echo "==> Calculating SHA-256 checksums..."
(
  cd "$RELEASES_DIR"
  sha256_file "app-release.apk" > "app-release.apk.sha256"
  sha256_file "app-release.aab" > "app-release.aab.sha256"
  cat "app-release.apk.sha256" "app-release.aab.sha256" > "SHA256SUMS.txt"
)

APKSIGNER_STATUS="Skipped (Android SDK apksigner not found)"
if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
  APKSIGNER_BIN="$(find "${ANDROID_SDK_ROOT}/build-tools" -maxdepth 2 -name apksigner 2>/dev/null | sort -V | tail -n 1 || true)"
  if [[ -n "$APKSIGNER_BIN" && -x "$APKSIGNER_BIN" ]]; then
    "$APKSIGNER_BIN" verify --verbose --print-certs "$RELEASES_DIR/app-release.apk"
    APKSIGNER_STATUS="Verified via apksigner"
  fi
fi

APK_BYTES="$(wc -c < "$RELEASES_DIR/app-release.apk" | tr -d ' ')"
AAB_BYTES="$(wc -c < "$RELEASES_DIR/app-release.aab" | tr -d ' ')"
APK_SHA256="$(awk '{print $1}' "$RELEASES_DIR/app-release.apk.sha256")"
AAB_SHA256="$(awk '{print $1}' "$RELEASES_DIR/app-release.aab.sha256")"
BUILD_TIMESTAMP="$(date -u +"%Y-%m-%dT%H:%M:%SZ")"

cat > "$RELEASES_DIR/BUILD_REPORT.md" <<EOF
# Universal POS — Release Build Report

- **Developer:** Altavox Tech
- **Application ID:** \`space.altavox.universalpos\`
- **Version:** \`1.0.0\` (\`versionCode = 1\`)
- **Build Date (UTC):** \`${BUILD_TIMESTAMP}\`
- **Gradle Runner:** \`${GRADLE_RUNNER}\`
- **Signature Verification:** ${APKSIGNER_STATUS}

| Artifact | Path | Size (Bytes) | SHA-256 |
| :--- | :--- | ---: | :--- |
| Release APK | \`src/releases/app-release.apk\` | ${APK_BYTES} | \`${APK_SHA256}\` |
| Release AAB | \`src/releases/app-release.aab\` | ${AAB_BYTES} | \`${AAB_SHA256}\` |
EOF

echo ""
echo "===================================================================="
echo " UNIVERSAL POS — RELEASE BUILD REPORT SUMMARY"
echo "===================================================================="
echo " Application ID : space.altavox.universalpos"
echo " Version        : 1.0.0 (versionCode 1)"
echo " Build Time UTC : $BUILD_TIMESTAMP"
echo " Signing Check  : $APKSIGNER_STATUS"
echo "--------------------------------------------------------------------"
echo " Release APK    : $RELEASES_DIR/app-release.apk (${APK_BYTES} bytes)"
echo " APK SHA-256    : $APK_SHA256"
echo " Release AAB    : $RELEASES_DIR/app-release.aab (${AAB_BYTES} bytes)"
echo " AAB SHA-256    : $AAB_SHA256"
echo " Checksums File : $RELEASES_DIR/SHA256SUMS.txt"
echo " Report File    : $RELEASES_DIR/BUILD_REPORT.md"
echo "===================================================================="
