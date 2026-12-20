#!/usr/bin/env bash
# Run only on a disposable emulator. This replaces the game's local preferences.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_SERIAL:?Choose an emulator serial with ANDROID_SERIAL}"
[[ "$ANDROID_SERIAL" == emulator-* ]] || { echo "Use a disposable emulator"; exit 1; }
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]] || { echo "Emulator required"; exit 1; }
./build.sh integration
adb install -r build/FOSSBlast.apk
adb install -r build/Tests.apk
adb shell am instrument -w io.github.rebehzat.fossblast.check/io.github.rebehzat.fossblast.DeviceTest | tee build/device-result.txt
grep -q 'FOSSBlast DEVICE PASS' build/device-result.txt
adb shell am instrument -w io.github.rebehzat.fossblast.check/io.github.rebehzat.fossblast.HomeTest | tee build/home-result.txt
grep -q 'FOSSBlast HOME PASS' build/home-result.txt
adb shell am force-stop io.github.rebehzat.fossblast
adb shell am instrument -w -e phase restore io.github.rebehzat.fossblast.check/io.github.rebehzat.fossblast.HomeTest | tee build/process-result.txt
grep -q 'FOSSBlast PROCESS PASS' build/process-result.txt
