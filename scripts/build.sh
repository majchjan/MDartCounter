#!/usr/bin/env bash
# Builds the APK without Gradle or Android Studio, using only Android SDK command-line tools:
#   aapt2 (resources + manifest) -> javac -> d8 (dex) -> zip -> zipalign -> apksigner
# Output: build/MDartCounter.apk
#
# By default the APK is signed with a debug key (created on first run in keystore/).
# To sign a release with your own key, set:
#   KEYSTORE=/path/to/release.jks KEY_ALIAS=mdart KS_PASS=... KEY_PASS=... scripts/build.sh
set -euo pipefail
cd "$(dirname "$0")/.."   # run from the project root

: "${ANDROID_HOME:?Set ANDROID_HOME (e.g. export ANDROID_HOME=\$HOME/Android/Sdk)}"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-35.0.0}"
PLATFORM="${PLATFORM:-android-35}"
MIN_SDK=14

BT="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION"
ANDROID_JAR="$ANDROID_HOME/platforms/$PLATFORM/android.jar"
OUT=build
APK="$OUT/MDartCounter.apk"

DEBUG_KEYSTORE="keystore/debug.keystore"
KEYSTORE="${KEYSTORE:-$DEBUG_KEYSTORE}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
KS_PASS="${KS_PASS:-android}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"

[ -x "$BT/aapt2" ] || { echo "Missing $BT/aapt2 - install it: sdkmanager \"build-tools;$BUILD_TOOLS_VERSION\""; exit 1; }
[ -f "$ANDROID_JAR" ] || { echo "Missing $ANDROID_JAR - install it: sdkmanager \"platforms;$PLATFORM\""; exit 1; }

rm -rf "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT"/*.apk
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "[1/6] Resources (aapt2)"
"$BT/aapt2" compile --dir res -o "$OUT/res/resources.zip"
"$BT/aapt2" link -o "$OUT/app-unsigned.apk" \
    -I "$ANDROID_JAR" \
    --manifest AndroidManifest.xml \
    --java "$OUT/gen" \
    "$OUT/res/resources.zip"

echo "[2/6] Compiling Java (javac)"
# Java 8 source, compiled against android.jar instead of the JDK's standard library.
javac -source 8 -target 8 -Xlint:-options -encoding UTF-8 \
    -bootclasspath "$ANDROID_JAR" \
    -d "$OUT/classes" \
    $(find src "$OUT/gen" -name '*.java')

echo "[3/6] Converting to DEX (d8)"
"$BT/d8" --release --min-api "$MIN_SDK" --lib "$ANDROID_JAR" \
    --output "$OUT/dex" \
    $(find "$OUT/classes" -name '*.class')

echo "[4/6] Packaging"
cp "$OUT/app-unsigned.apk" "$OUT/app-unaligned.apk"
(cd "$OUT/dex" && zip -q -j ../app-unaligned.apk classes.dex)

echo "[5/6] Aligning (zipalign)"
"$BT/zipalign" -f -p 4 "$OUT/app-unaligned.apk" "$OUT/app-aligned.apk"

echo "[6/6] Signing (apksigner, v1 scheme required by Android 4.0)"
if [ "$KEYSTORE" = "$DEBUG_KEYSTORE" ] && [ ! -f "$KEYSTORE" ]; then
    echo "      creating debug key: $KEYSTORE"
    mkdir -p keystore
    keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
[ -f "$KEYSTORE" ] || { echo "Keystore not found: $KEYSTORE"; exit 1; }
"$BT/apksigner" sign \
    --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" --ks-key-alias "$KEY_ALIAS" \
    --min-sdk-version "$MIN_SDK" \
    --v1-signing-enabled true --v2-signing-enabled true \
    --out "$APK" "$OUT/app-aligned.apk"
"$BT/apksigner" verify --min-sdk-version "$MIN_SDK" "$APK"

rm -f "$OUT/app-unsigned.apk" "$OUT/app-unaligned.apk" "$OUT/app-aligned.apk" "$APK.idsig"
echo "Done: $APK ($(du -h "$APK" | cut -f1)), signed with $KEYSTORE"
