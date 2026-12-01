#!/usr/bin/env bash
set -euo pipefail

# Build the LifeClock Android APK from this repository.
#
# Requirements:
#   - JDK 17
#   - Android SDK with platforms;android-34 and build-tools;34.0.0
#
# Environment:
#   ANDROID_HOME  required, path to the Android SDK
#   JAVA_HOME     optional, path to JDK
#   KEYSTORE      optional, path to a signing keystore
#   KS_PASS       required when KEYSTORE is set
#   KEY_ALIAS     optional, defaults to "lifeclock"
#   VERSION_NAME  optional, defaults to "1.1.0"
#
# Examples:
#   ANDROID_HOME=/opt/android-sdk ./android/build.sh
#   ANDROID_HOME=/opt/android-sdk KEYSTORE=/path/lifeclock.keystore KS_PASS=secret ./android/build.sh

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_DIR="$ROOT/android"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" ]]; then
  echo "ANDROID_HOME is required" >&2
  exit 1
fi
if [[ -n "${JAVA_HOME:-}" ]]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi

BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"
for tool in "$BT/aapt" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$PLATFORM"; do
  if [[ ! -e "$tool" ]]; then
    echo "missing build tool: $tool" >&2
    exit 1
  fi
done

STAMP="$(date +%Y%m%d%H%M%S)"
BUILD="$ANDROID_DIR/build/$STAMP"
ASSETS="$BUILD/assets"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$ASSETS"

cp "$ROOT"/*.html "$ROOT"/*.css "$ROOT"/*.js "$ASSETS"/
python3 - "$ASSETS" <<'PY'
import pathlib
import re
import sys
root = pathlib.Path(sys.argv[1])
for path in root.glob("*.html"):
    text = path.read_text(encoding="utf-8")
    text = re.sub(r"(styles|ledger|work)\.css\?v=\d+", r"\1.css", text)
    text = re.sub(r"(app|ledger|work|reminders)\.js\?v=\d+", r"\1.js", text)
    path.write_text(text, encoding="utf-8")
PY

"$BT/aapt" package -f -m -J "$BUILD/gen" -M "$ANDROID_DIR/AndroidManifest.xml" -S "$ANDROID_DIR/res" -I "$PLATFORM"
javac -source 8 -target 8 -bootclasspath "$PLATFORM" -d "$BUILD/classes" \
  "$BUILD/gen/com/sking37/lifeclock/R.java" $(find "$ANDROID_DIR/src" -name '*.java')
find "$BUILD/classes" -name '*.class' -print0 | xargs -0 "$BT/d8" --lib "$PLATFORM" --min-api 23 --output "$BUILD/dex"
cp "$BUILD/dex/classes.dex" "$BUILD/classes.dex"
"$BT/aapt" package -f -M "$ANDROID_DIR/AndroidManifest.xml" -S "$ANDROID_DIR/res" -A "$ASSETS" -I "$PLATFORM" -F "$BUILD/unsigned.apk"
( cd "$BUILD" && "$BT/aapt" add unsigned.apk classes.dex )
"$BT/zipalign" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

VERSION_NAME="${VERSION_NAME:-1.1.0}"
OUT="$BUILD/LifeClock-${VERSION_NAME}-reminders.apk"
if [[ -n "${KEYSTORE:-}" && -n "${KS_PASS:-}" ]]; then
  KEY_ALIAS="${KEY_ALIAS:-lifeclock}"
  "$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
    --out "$OUT" "$BUILD/aligned.apk"
else
  cp "$BUILD/aligned.apk" "$OUT"
  echo "Built unsigned APK; set KEYSTORE and KS_PASS to sign it." >&2
fi
echo "$OUT"
