#!/usr/bin/env bash
# Installs the app on a device connected over USB and starts it.
#   scripts/install.sh          - install and start
#   scripts/install.sh log      - also show the app's log (Ctrl+C to stop)
set -euo pipefail
cd "$(dirname "$0")/.."   # run from the project root

APK=build/MDartCounter.apk
[ -f "$APK" ] || { echo "Missing $APK - run scripts/build.sh first"; exit 1; }
command -v adb >/dev/null || { echo "adb not found - add \$ANDROID_HOME/platform-tools to PATH"; exit 1; }

adb wait-for-device
adb install -r "$APK"
adb shell am start -n pl.mdart/.MainActivity

if [ "${1:-}" = "log" ]; then
    adb logcat -c
    adb logcat MDart:V AndroidRuntime:E '*:S'
fi
