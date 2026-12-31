#!/usr/bin/env bash
# Build an installable APK set for local device testing.
#
# Since the app moved its ~608 MB of model weights into an install-time Play
# Asset Delivery pack (app-src/models/), a plain debug APK no longer contains
# the models — sideloading app-debug.apk would give you an app that installs
# fine but cannot translate or transcribe (the weight files are missing).
# Local device installs must therefore go through bundletool, the same
# AAB-based path Google Play uses to deliver the app:
#
#   1. build the app bundle        (:app:bundleDebug)
#   2. bundletool build-apks       -> base + per-ABI + 'models' asset pack splits
#   3. bundletool install-apks     -> installs the set to attached device(s)
#
# Usage:
#   tools/make_device_apks.sh               # build + install if a device is attached
#   tools/make_device_apks.sh --no-install # just produce dist/yiayia-says-device-debug.apks
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export JAVA_HOME="${JAVA_HOME:-$ROOT/tools/java-25-openjdk}"
export ANDROID_HOME="${ANDROID_HOME:-$ROOT/android-sdk}"
export PATH="$PATH:$ANDROID_HOME/platform-tools"

BUNDLETOOL="$ROOT/tools/bundletool.jar"
if [[ ! -f "$BUNDLETOOL" ]]; then
  echo "bundletool not found — downloading 1.18.3 into tools/ ..."
  curl -fsSL -o "$BUNDLETOOL" \
    https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar
fi

AAB="$ROOT/app-src/app/build/outputs/bundle/debug/app-debug.aab"
APKS="$ROOT/dist/yiayia-says-device-debug.apks"
mkdir -p "$ROOT/dist"

echo "==> :app:bundleDebug"
(cd "$ROOT/app-src" && ./gradlew :app:bundleDebug --console=plain -q)

echo "==> build-apks (signing with the debug keystore)"
rm -f "$APKS"
if ! "$JAVA_HOME/bin/java" -jar "$BUNDLETOOL" build-apks \
    --bundle="$AAB" \
    --ks="$HOME/.android/debug.keystore" --ks-pass=pass:android \
    --ks-key-alias=androiddebugkey --key-pass=pass:android \
    --output="$APKS" 2>"$ROOT/dist/.bundletool.log"; then
  echo "build-apks FAILED — see dist/.bundletool.log"; exit 1
fi
ls -la "$APKS"

if [[ "${1:-}" == "--no-install" ]]; then
  echo "APK set ready: $APKS"
  exit 0
fi

DEVICES=$(adb devices | awk 'NR>1 && $2=="device"' | wc -l)
if [[ "$DEVICES" -ge 1 ]]; then
  echo "==> install-apks ($DEVICES device(s) attached)"
  if ! "$JAVA_HOME/bin/java" -jar "$BUNDLETOOL" install-apks --apks="$APKS"; then
    echo "install-apks FAILED"; exit 1
  fi
  echo "Installed. Launch with: adb shell monkey -p com.joe.yiayiasays 1"
else
  echo "No device attached. To install later (device via USB debugging):"
  echo "  $JAVA_HOME/bin/java -jar tools/bundletool.jar install-apks --apks=$APKS"
fi