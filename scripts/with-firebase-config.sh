#!/usr/bin/env bash
set -euo pipefail

if (($# == 0)); then
  echo "Usage: $0 <gradle-command> [arguments...]" >&2
  exit 2
fi

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CONFIG_FILE="$ROOT_DIR/app/google-services.json"
TEMP_CONFIG=""
CONFIG_CREATED=false

cleanup() {
  if [[ "$CONFIG_CREATED" == true ]]; then
    rm -f "$CONFIG_FILE"
  fi
  if [[ -n "$TEMP_CONFIG" ]]; then
    rm -f "$TEMP_CONFIG"
  fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

if [[ -e "$CONFIG_FILE" ]]; then
  echo "ERROR: app/google-services.json must not be stored in the working tree. Remove it and provide GOOGLE_SERVICES_JSON_BASE64 instead." >&2
  exit 1
fi

if [[ -n "${GOOGLE_SERVICES_JSON_BASE64:-}" ]]; then
  mkdir -p "$ROOT_DIR/app/build"
  TEMP_CONFIG="$(mktemp "$ROOT_DIR/app/build/google-services.XXXXXX")"
  if ! python3 - "$TEMP_CONFIG" <<'PY'
import base64
import json
import os
import sys

try:
    encoded = os.environ["GOOGLE_SERVICES_JSON_BASE64"].encode("ascii")
    decoded = base64.b64decode(b"".join(encoded.split()), validate=True)
    document = json.loads(decoded)
    if not isinstance(document, dict) or not isinstance(document.get("client"), list) or not document["client"]:
        raise ValueError
    with open(sys.argv[1], "wb") as output:
        output.write(decoded)
    os.chmod(sys.argv[1], 0o600)
except Exception:
    raise SystemExit("Invalid GOOGLE_SERVICES_JSON_BASE64 value; expected a base64-encoded Google Services JSON file.")
PY
  then
    exit 1
  fi

  CONFIG_CREATED=true
  install -m 600 "$TEMP_CONFIG" "$CONFIG_FILE"
else
  if [[ "${REQUIRE_GOOGLE_SERVICES_CONFIG:-false}" == "true" ]]; then
    echo "ERROR: Set GOOGLE_SERVICES_JSON_BASE64 for this build." >&2
    exit 1
  fi
  echo "GOOGLE_SERVICES_JSON_BASE64 is not set; building without Firebase configuration." >&2
fi

cd "$ROOT_DIR"
"$@"
