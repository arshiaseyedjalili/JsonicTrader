#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:-JsonicTrader-v3.10.0-release.apk}"
APKSIGNER="${ANDROID_HOME:-$HOME/Android/Sdk}/build-tools/34.0.0/apksigner"

if [[ ! -f "$APK_PATH" ]]; then
  echo "ERROR: APK not found at $APK_PATH" >&2
  exit 1
fi

echo "Verifying APK Signature Scheme v2/v3 for $APK_PATH..."
"$APKSIGNER" verify --verbose --print-certs "$APK_PATH"
echo "APK signature verification passed."
