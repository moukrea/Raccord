#!/usr/bin/env bash
# Local synthetic TV only. The handler never enumerates or auto-selects an ADB device.
set -euo pipefail
cd "$(dirname "$0")/.."
export ADB_MDNS_AUTO_CONNECT=0
port=${TEST_ADB_PORT:-5049}
serial=${TEST_AVD_SERIAL:-emulator-5576}
[[ $serial =~ ^emulator-[0-9]+$ && $port =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
[[ $(device shell getprop sys.boot_completed | tr -d '\r') == 1 ]] || exit 2
device shell dumpsys package com.disney.disneyplus | grep -E 'versionName=0[.]7(1)?-lab' >/dev/null || exit 2
current=$(sed -nE 's/.*android:versionName="([0-9.]+)".*/\1/p' companion/src/main/AndroidManifest.xml)
[[ $current =~ ^[0-9]+[.][0-9]+[.][0-9]+$ ]] || exit 2
device shell dumpsys package dev.cadence.companion | tr -d '\r' | grep -F "versionName=$current" | grep -v -- '-lab' >/dev/null || exit 2
out=.work/copy-test/automatic
mkdir -p "$out"
export ANDROID_ADB_SERVER_PORT=$port
scripts/setup-tv.sh "$serial" --revoke
trap 'scripts/setup-tv.sh "$serial" --revoke' EXIT
device shell am start -W -S -n dev.cadence.companion/.Dashboard
sleep 2
device exec-out screencap -p > "$out/home.png"
device shell input keyevent KEYCODE_DPAD_RIGHT
for page in 1 2 3; do
    device shell input keyevent KEYCODE_DPAD_CENTER
    sleep 2
    device exec-out screencap -p > "$out/guide-$page.png"
done
device shell dumpsys activity activities | grep -E '(mResumedActivity:|topResumedActivity=)' | grep -F 'dev.cadence.companion/.GuideActivity' >/dev/null
device shell pm grant dev.cadence.companion android.permission.DUMP
device shell appops set dev.cadence.companion SYSTEM_ALERT_WINDOW allow
sleep 2
device exec-out screencap -p > "$out/ready.png"
device shell input keyevent KEYCODE_DPAD_CENTER
sleep 2
device shell dumpsys activity services dev.cadence.companion | grep -E 'ServiceRecord.*SyncService' >/dev/null
device exec-out screencap -p > "$out/on.png"
pid=$(device shell pidof dev.cadence.companion | tr -d '\r')
[[ $pid =~ ^[0-9]+$ ]]
device shell am start -W -S -n com.disney.disneyplus/lab.cadence.Player --es engine async --es clip 25 --ei seconds 14
for _ in {1..35}; do
    sleep 1
    device logcat -d --pid="$pid" -v brief CadenceWatch:I AndroidRuntime:E '*:S' > "$out/watch.log"
    if grep -Eq 'Released mode|FATAL|failed' "$out/watch.log"; then break; fi
done
cat "$out/watch.log"
grep -Eq 'Disney[+] 25[.]0+ fps desired' "$out/watch.log"
grep -q 'Released mode' "$out/watch.log"
if grep -Eq 'FATAL|failed' "$out/watch.log"; then exit 1; fi
device shell am start -W -n dev.cadence.companion/.Dashboard
sleep 2
device exec-out screencap -p > "$out/result.png"
echo 'PASS — guide, live grants, automatic matching and end of playback'
