#!/usr/bin/env bash
# Run as one script from android-emulator-runner. The action splits its
# inline "script" input into independent shell commands, so keep all state here.
set -Eeuo pipefail

ROOT_DIR="$(pwd)"
APK="plugin-runtime-spike/app/build/outputs/apk/debug/app-debug.apk"
LOG_DIR="plugin-runtime-spike"

test -s "$APK"
mkdir -p "$LOG_DIR"

adb wait-for-device
adb logcat -c

{
  printf 'device_abis=%s\n' "$(adb shell getprop ro.product.cpu.abilist | tr -d '\r')"
  printf 'native_bridge=%s\n' "$(adb shell getprop ro.dalvik.vm.native.bridge | tr -d '\r')"
  printf 'android_api=%s\n' "$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
  printf 'apk_bytes=%s\n' "$(stat -c '%s' "$APK")"
} | tee "$LOG_DIR/emulator-device-info.txt"

if ! adb install -r "$APK" 2>&1 | tee "$LOG_DIR/install.log"; then
  adb logcat -d -b all > "$LOG_DIR/install-failure-logcat.txt" || true
  exit 1
fi

adb shell am force-stop com.opexless.pluginprobe

if ! adb shell monkey -p com.opexless.pluginprobe 1 2>&1 | tee "$LOG_DIR/launch.log"; then
  adb logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  exit 1
fi

FOUND_RESULT=""
for attempt in $(seq 1 30); do
  adb logcat -d -s OPEXLESS_PLUGIN_PROBE:I '*:S' > "$LOG_DIR/emulator-smoke.log"
  if grep -Eq "RESULT=(PASS|FAIL)" "$LOG_DIR/emulator-smoke.log"; then
    FOUND_RESULT=1
    break
  fi
  sleep 2
done
cat "$LOG_DIR/emulator-smoke.log"

if [[ -z "$FOUND_RESULT" ]]; then
  adb logcat -d -b all > "$LOG_DIR/runtime-timeout-logcat.txt" || true
  echo "Android probe did not emit a result marker within 60 seconds." >&2
  exit 1
fi

if grep -Fq "RESULT=FAIL" "$LOG_DIR/emulator-smoke.log"; then
  adb logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  echo "Android probe emitted RESULT=FAIL." >&2
  exit 1
fi

if ! grep -Fq "RESULT=PASS" "$LOG_DIR/emulator-smoke.log"; then
  adb logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  echo "Android probe did not emit RESULT=PASS." >&2
  exit 1
fi

if ! grep -Eq "NATIVE_HOOK_STARTUP=(PASS|SKIP_UNSUPPORTED_ABI)" "$LOG_DIR/emulator-smoke.log"; then
  adb logcat -d -b all > "$LOG_DIR/runtime-failure-logcat.txt" || true
  echo "Probe did not report the native-hook test status." >&2
  exit 1
fi

if grep -Fq "NATIVE_HOOK_STARTUP=SKIP_UNSUPPORTED_ABI" "$LOG_DIR/emulator-smoke.log"; then
  echo "::notice::Native hook startup was skipped because this x86 emulator uses ARM translation; test it only on a native ARM64 runtime."
fi

echo "Android Python / ExteraGram SDK probe passed."
