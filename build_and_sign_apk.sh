#!/usr/bin/env bash
# Builds an androidApp APK and signs it with zipalign + apksigner.
# Usage: ./build_and_sign_apk.sh --release|--debug --full|--foss
set -euo pipefail

BUILD_TYPE="release"
VARIANT="full"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --release) BUILD_TYPE="release"; shift ;;
    --debug) BUILD_TYPE="debug"; shift ;;
    --full) VARIANT="full"; shift ;;
    --foss) VARIANT="foss"; shift ;;
    *) echo "Unknown argument: $1" >&2; exit 1 ;;
  esac
done

: "${KEYSTORE_PASSWORD:?KEYSTORE_PASSWORD must be set}"
: "${KEY_ALIAS:?KEY_ALIAS must be set}"
: "${KEY_PASSWORD:?KEY_PASSWORD must be set}"

GRADLE_TASK="androidApp:assemble$(echo "${BUILD_TYPE:0:1}" | tr '[:lower:]' '[:upper:]')${BUILD_TYPE:1}"
GRADLE_ARGS=("--no-configuration-cache")
if [[ "$VARIANT" == "full" ]]; then
  GRADLE_ARGS+=("-PisFullBuild=true")
fi

./gradlew clean --no-configuration-cache
./gradlew "$GRADLE_TASK" "${GRADLE_ARGS[@]}"

BUILD_TOOLS_DIR=$(find "${ANDROID_HOME:?ANDROID_HOME must be set}/build-tools" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -1)
ZIPALIGN="$BUILD_TOOLS_DIR/zipalign"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"

APK_DIR="androidApp/build/outputs/apk/$BUILD_TYPE"

for apk in "$APK_DIR"/*.apk; do
  [[ -f "$apk" ]] || continue
  name=$(basename "$apk" .apk)
  aligned="$APK_DIR/$name-aligned.apk"
  signed="$APK_DIR/SimpMusic-$VARIANT-$name-signed.apk"

  "$ZIPALIGN" -v 4 "$apk" "$aligned"
  "$APKSIGNER" sign \
    --ks "${KEYSTORE_FILE:-simpmusic.jks}" \
    --ks-pass "pass:$KEYSTORE_PASSWORD" \
    --ks-key-alias "$KEY_ALIAS" \
    --key-pass "pass:$KEY_PASSWORD" \
    --alignment-preserved \
    --out "$signed" \
    "$aligned"
  "$APKSIGNER" verify --verbose "$signed"

  rm -f "$aligned" "${signed%.apk}.apk.idsig" 2>/dev/null || true
  echo "Signed: $signed"
done
