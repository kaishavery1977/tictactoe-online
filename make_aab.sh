#!/usr/bin/env bash
# Builds the Play Store ready Android App Bundle from the same sources.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd -W)"
SDK="$ROOT/.build/sdk"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
BUILD="$ROOT/.build/out"
JAVA_HOME_DEFAULT="/c/Program Files/Java/jdk-27"
export PATH="$JAVA_HOME_DEFAULT/bin:$PATH"
BUNDLETOOL="$ROOT/.build/bundletool-all.jar"

if [ ! -f "$BUILD/dex/classes.dex" ]; then
  echo "Run ./build.sh first"
  exit 1
fi

echo "== proto resources =="
"$BT/aapt2.exe" link --proto-format \
  -o "$BUILD/apk/base-proto.apk" \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -R "$BUILD/res.zip" \
  --java "$BUILD/gen-proto" \
  --min-sdk-version 26 \
  --target-sdk-version 35 \
  --version-code 1 --version-name 1.0.0 \
  --auto-add-overlay

echo "== module zip =="
python "$ROOT/tools/make_aab.py" \
  --proto-apk "$BUILD/apk/base-proto.apk" \
  --dex "$BUILD/dex/classes.dex" \
  --out "$BUILD/base.zip" \
  --work "$BUILD/aabwork"

rm -f "$ROOT/TicTacToe3D-NeonFuture.aab"

CP_FILE="$ROOT/.build/bundletool_cp.txt"
if [ ! -f "$CP_FILE" ]; then
  python "$ROOT/tools/fetch_bundletool_deps.py"
fi
CP="$(cat "$CP_FILE")"

if [ -f "$BUNDLETOOL" ] && unzip -p "$BUNDLETOOL" META-INF/MANIFEST.MF 2>/dev/null | grep -q Main-Class; then
  echo "== bundle (standalone) =="
  java -jar "$BUNDLETOOL" build-bundle \
    --modules="$BUILD/base.zip" \
    --output="$ROOT/TicTacToe3D-NeonFuture.aab"
else
  echo "== bundle (resolved classpath) =="
  java -cp "$CP" com.android.tools.build.bundletool.BundleToolMain build-bundle \
    --modules="$BUILD/base.zip" \
    --output="$ROOT/TicTacToe3D-NeonFuture.aab"
fi

java -cp "$CP" com.android.tools.build.bundletool.BundleToolMain validate \
  --bundle="$ROOT/TicTacToe3D-NeonFuture.aab" && echo "bundle validation: OK"
ls -la "$ROOT/TicTacToe3D-NeonFuture.aab"
