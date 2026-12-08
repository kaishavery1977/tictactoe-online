#!/usr/bin/env bash
# Builds the signed debug APK (and AAB when bundletool is available) without Gradle.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd -W)"
SDK="$ROOT/.build/sdk"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
BUILD="$ROOT/.build/out"
JAVA_HOME_DEFAULT="/c/Program Files/Java/jdk-27"
export PATH="$JAVA_HOME_DEFAULT/bin:$PATH"

APP_ID="com.neonfuture.tictactoe3d"
VERSION_NAME="1.0.0"
VERSION_CODE="1"

echo "== clean =="
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$BUILD/apk"

echo "== resources =="
"$BT/aapt2.exe" compile --dir "$ROOT/res" -o "$BUILD/res.zip"
"$BT/aapt2.exe" link \
  -o "$BUILD/apk/base-unsigned.apk" \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -R "$BUILD/res.zip" \
  --java "$BUILD/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 35 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  --auto-add-overlay

echo "== compile java =="
find "$ROOT/src" "$BUILD/gen" -name '*.java' -print0 \
  | xargs -0 javac --release 11 -encoding UTF-8 -nowarn -cp "$PLATFORM" -d "$BUILD/classes"

echo "== dex =="
jar cf "$BUILD/classes.jar" -C "$BUILD/classes" .
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$PLATFORM" \
  --output "$BUILD/dex" "$BUILD/classes.jar"

echo "== package =="
python "$ROOT/tools/package_apk.py" \
  --unsigned "$BUILD/apk/base-unsigned.apk" \
  --dex "$BUILD/dex/classes.dex" \
  --out "$BUILD/apk/unaligned.apk"

echo "== align + sign =="
"$BT/zipalign.exe" -p -f 4 "$BUILD/apk/unaligned.apk" "$BUILD/apk/aligned.apk"
KEYSTORE="$ROOT/.build/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
java -jar "$BT/lib/apksigner.jar" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out "$ROOT/TicTacToe3D-NeonFuture.apk" "$BUILD/apk/aligned.apk"
java -jar "$BT/lib/apksigner.jar" verify --print-certs "$ROOT/TicTacToe3D-NeonFuture.apk" | head -4

echo "== APK ready: $ROOT/TicTacToe3D-NeonFuture.apk =="
ls -la "$ROOT/TicTacToe3D-NeonFuture.apk"
