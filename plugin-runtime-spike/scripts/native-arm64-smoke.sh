#!/usr/bin/env bash
# Execute the real ExteraGram SDK __start__/__stop__ sequence on an ARM64 Android guest.
set -Eeuo pipefail

APK="${1:?Usage: native-arm64-smoke.sh path/to/app-debug.apk}"
LOG_DIR="native-arm64-logs"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
EMULATOR="$SDK_ROOT/emulator/emulator"
ADB="$SDK_ROOT/platform-tools/adb"
AVD="OpexlessNativeArm64"
DEVICE="emulator-5554"

mkdir -p "$LOG_DIR"
test "$(uname -m)" = "arm64"
test -x "$EMULATOR"
test -x "$ADB"
test -s "$APK"

export ANDROID_HOME="$SDK_ROOT"
export ANDROID_SDK_ROOT="$SDK_ROOT"

{
  echo "host_arch=$(uname -m)"
  echo "emulator_binary=$EMULATOR"
  echo "apk_sha256=$(shasum -a 256 "$APK" | awk '{print $1}')"
} | tee "$LOG_DIR/host-info.txt"

"$EMULATOR" -avd "$AVD" -no-window -no-audio -no-snapshot -no-boot-anim \
  -gpu swiftshader_indirect -camera-back none -camera-front none \
  > "$LOG_DIR/emulator.log" 2>&1 &
EMULATOR_PID=$!
cleanup() {
  "$ADB" -s "$DEVICE" emu kill >/dev/null 2>&1 || kill "$EMULATOR_PID" >/dev/null 2>&1 || true
}
trap cleanup EXIT

for i in $(seq 1 180); do
  if "$ADB" devices | grep -q "^$DEVICE[[:space:]]"; then
    break
  fi
  sleep 2
done
"$ADB" devices | tee "$LOG_DIR/adb-devices.txt"
"$ADB" -s "$DEVICE" wait-for-device

BOOTED=""
for i in $(seq 1 180); do
  BOOTED="$("$ADB" -s "$DEVICE" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
  if [[ "$BOOTED" == "1" ]]; then break; fi
  sleep 2
done
if [[ "$BOOTED" != "1" ]]; then
  cp "$LOG_DIR/emulator.log" "$LOG_DIR/emulator-boot-timeout.log"
  echo "ARM64 emulator failed to complete boot." >&2
  exit 1
fi

DEVICE_ABIS="$("$ADB" -s "$DEVICE" shell getprop ro.product.cpu.abilist | tr -d '\r')"
NATIVE_BRIDGE="$("$ADB" -s "$DEVICE" shell getprop ro.dalvik.vm.native.bridge | tr -d '\r')"
{
  echo "device_abis=$DEVICE_ABIS"
  echo "native_bridge=$NATIVE_BRIDGE"
  echo "android_api=$("$ADB" -s "$DEVICE" shell getprop ro.build.version.sdk | tr -d '\r')"
} | tee "$LOG_DIR/device-info.txt"

case "$DEVICE_ABIS" in
  arm64-v8a*) ;;
  *) echo "Expected native ARM64 guest, got ABI list: $DEVICE_ABIS" >&2; exit 1 ;;
esac
if [[ -n "$NATIVE_BRIDGE" && "$NATIVE_BRIDGE" != "0" ]]; then
  echo "Unexpected translated native bridge inside ARM64 guest: $NATIVE_BRIDGE" >&2
  exit 1
fi

"$ADB" -s "$DEVICE" logcat -c
"$ADB" -s "$DEVICE" install -r "$APK" 2>&1 | tee "$LOG_DIR/install.log"
"$ADB" -s "$DEVICE" shell am force-stop com.opexless.pluginprobe
"$ADB" -s "$DEVICE" shell monkey -p com.opexless.pluginprobe 1 2>&1 | tee "$LOG_DIR/launch.log"

FOUND=""
for i in $(seq 1 90); do
  "$ADB" -s "$DEVICE" logcat -d -s OPEXLESS_PLUGIN_PROBE:I '*:S' > "$LOG_DIR/emulator-smoke.log"
  if grep -Eq "RESULT=(PASS|FAIL)" "$LOG_DIR/emulator-smoke.log"; then
    FOUND=1
    break
  fi
  sleep 2
done

if [[ -z "$FOUND" ]]; then
  "$ADB" -s "$DEVICE" logcat -d -b all > "$LOG_DIR/runtime-timeout-logcat.txt" || true
  echo "Native ARM64 probe did not emit a result marker." >&2
  exit 1
fi

if ! grep -Fq "RESULT=PASS" "$LOG_DIR/emulator-smoke.log"; then
  "$ADB" -s "$DEVICE" logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  cat "$LOG_DIR/emulator-smoke.log"
  exit 1
fi

if ! grep -Fq "NATIVE_HOOK_STARTUP=PASS" "$LOG_DIR/emulator-smoke.log"; then
  "$ADB" -s "$DEVICE" logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  echo "SDK startup passed without the expected native hook success marker." >&2
  exit 1
fi

cat "$LOG_DIR/emulator-smoke.log"
echo "Native ARM64 ExteraGram SDK startup and shutdown passed."
