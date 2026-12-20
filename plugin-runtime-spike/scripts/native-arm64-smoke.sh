#!/usr/bin/env bash
# Execute the real ExteraGram SDK __start__/__stop__ sequence on an accelerated
# ARM64 Android guest. Requires a trusted Linux ARM64 host with usable KVM.
set -Eeuo pipefail

APK="${1:?Usage: native-arm64-smoke.sh path/to/app-debug.apk}"
LOG_DIR="native-arm64-logs"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
EMULATOR="$SDK_ROOT/emulator/emulator"
ADB="$SDK_ROOT/platform-tools/adb"
AVD="${ANDROID_AVD_NAME:-OpexlessNativeArm64}"
DEVICE="${ANDROID_SERIAL:-emulator-5554}"

mkdir -p "$LOG_DIR"
test "$(uname -s)" = "Linux"
test "$(uname -m)" = "aarch64"
test -c /dev/kvm
test -r /dev/kvm
test -w /dev/kvm
test -x "$EMULATOR"
test -x "$ADB"
test -s "$APK"

export ANDROID_HOME="$SDK_ROOT"
export ANDROID_SDK_ROOT="$SDK_ROOT"
export ANDROID_EMULATOR_WAIT_TIME_BEFORE_KILL=180

{
  echo "host_os=$(uname -s)"
  echo "host_arch=$(uname -m)"
  echo "kvm_device=$(stat -c '%A %U:%G' /dev/kvm)"
  echo "emulator_binary=$EMULATOR"
  echo "cpu_mode=KVM (native ARM64 guest execution)"
  echo "apk_sha256=$(sha256sum "$APK" | awk '{print $1}')"
  "$EMULATOR" -accel-check 2>&1
} | tee "$LOG_DIR/host-info.txt"

"$ADB" start-server >/dev/null
"$EMULATOR" -avd "$AVD" -no-window -no-audio -no-snapshot -no-boot-anim \
  -accel on -gpu swiftshader_indirect -cores 4 -memory 4096 \
  -camera-back none -camera-front none \
  > "$LOG_DIR/emulator.log" 2>&1 &
EMULATOR_PID=$!

cleanup() {
  "$ADB" -s "$DEVICE" emu kill >/dev/null 2>&1 || kill "$EMULATOR_PID" >/dev/null 2>&1 || true
}
trap cleanup EXIT

DEVICE_READY=""
for i in $(seq 1 180); do
  STATE="$("$ADB" -s "$DEVICE" get-state 2>/dev/null || true)"
  if [[ "$STATE" == "device" ]]; then
    DEVICE_READY=1
    break
  fi
  if ! kill -0 "$EMULATOR_PID" 2>/dev/null; then
    cp "$LOG_DIR/emulator.log" "$LOG_DIR/emulator-start-failure.log"
    echo "ARM64 emulator exited before registering with ADB." >&2
    exit 1
  fi
  sleep 2
done
"$ADB" devices | tee "$LOG_DIR/adb-devices.txt"
if [[ -z "$DEVICE_READY" ]]; then
  cp "$LOG_DIR/emulator.log" "$LOG_DIR/emulator-adb-timeout.log"
  echo "ARM64 emulator did not register with ADB within 6 minutes." >&2
  exit 1
fi

BOOTED=""
for i in $(seq 1 300); do
  BOOTED="$("$ADB" -s "$DEVICE" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  if [[ "$BOOTED" == "1" ]]; then break; fi
  if ! kill -0 "$EMULATOR_PID" 2>/dev/null; then
    cp "$LOG_DIR/emulator.log" "$LOG_DIR/emulator-boot-failure.log"
    echo "ARM64 emulator exited during Android boot." >&2
    exit 1
  fi
  sleep 2
done
if [[ "$BOOTED" != "1" ]]; then
  "$ADB" -s "$DEVICE" logcat -d -b all > "$LOG_DIR/boot-timeout-logcat.txt" 2>&1 || true
  cp "$LOG_DIR/emulator.log" "$LOG_DIR/emulator-boot-timeout.log"
  echo "ARM64 emulator failed to complete boot within 10 minutes." >&2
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
  *) echo "Expected ARM64 guest, got ABI list: $DEVICE_ABIS" >&2; exit 1 ;;
esac
if [[ -n "$NATIVE_BRIDGE" && "$NATIVE_BRIDGE" != "0" ]]; then
  echo "Unexpected Android native bridge in ARM64 guest: $NATIVE_BRIDGE" >&2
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
  echo "ARM64 probe did not emit a result marker within 3 minutes." >&2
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
if ! grep -Fq "PLUGIN_LIFECYCLE=PASS" "$LOG_DIR/emulator-smoke.log"; then
  "$ADB" -s "$DEVICE" logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  echo "Python plugin lifecycle acceptance marker was not found." >&2
  exit 1
fi
if ! grep -Fq "SDK_RESTART_START_STOP=PASS" "$LOG_DIR/emulator-smoke.log"; then
  "$ADB" -s "$DEVICE" logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  echo "Repeated SDK start/stop acceptance marker was not found." >&2
  exit 1
fi

cat "$LOG_DIR/emulator-smoke.log"
echo "ARM64 ExteraGram SDK, hooks, plugin lifecycle and restart probes passed."
