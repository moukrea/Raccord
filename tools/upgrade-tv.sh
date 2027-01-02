#!/usr/bin/env bash
# Test installation and upgrade of the signed deliverable on the isolated TV.
set -euo pipefail
cd "$(dirname "$0")/.."
port=${TEST_ADB_PORT:-5049}
serial=${TEST_AVD_SERIAL:-emulator-5576}
[[ $serial =~ ^emulator-[0-9]+$ && $port =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
pkg=dev.cadence.companion
[[ -z $(device shell pm path "$pkg" || true) ]] || exit 2
apk=$1
before=${2:-$apk}
bt="$ANDROID_HOME/build-tools/${BUILD_TOOLS:-36.0.0}"
inspect() { "$bt/aapt2" dump badging "$1" | sed -n "1s/^package: name='dev.cadence.companion' versionCode='\([0-9]*\)' versionName='\([0-9.]*\)'.*/\1 \2/p"; }
certificate() { "$bt/apksigner" verify --print-certs "$1" | sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p'; }
read -r code version <<<"$(inspect "$apk")"
read -r old_code old_version <<<"$(inspect "$before")"
[[ -n $code && -n $old_code && $code -ge $old_code && -n $version && -n $old_version ]]
if [[ $apk != "$before" ]]; then (( code > old_code )); fi
signer=$(certificate "$apk")
[[ $signer =~ ^[0-9a-f]{64}$ && $signer == "$(certificate "$before")" ]]
[[ -z ${RELEASE_CERT_SHA256:-} || $signer == "$RELEASE_CERT_SHA256" ]]
first_install() {
    device shell dumpsys package "$pkg" | sed -n 's/^[ ]*firstInstallTime=//p' | tr -d '\r'
}
launch() {
    device shell am start -W -S -n "$pkg/.Dashboard"
    sleep 3
    device shell dumpsys activity activities | grep -E '(mResumedActivity:|topResumedActivity=)' | grep -F "$pkg/.Dashboard" >/dev/null
}
device install "$before"
launch
first=$(first_install)
[[ -n $first ]]
device install -r "$apk"
launch
[[ $first == "$(first_install)" ]]
device shell dumpsys package "$pkg" | tr -d '\r' | grep -F "versionName=$version" >/dev/null
mkdir -p .work/runs
device exec-out screencap -p > .work/runs/home.png
device shell input keyevent KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER
sleep 3
device shell dumpsys activity activities | grep -E '(mResumedActivity:|topResumedActivity=)' | grep -F "$pkg/.GuideActivity" >/dev/null
device shell am force-stop "$pkg"
module="$(dirname "$apk")/raccord-morphe.apk"
[[ "$(certificate "$module")" == "$signer" ]]
[[ -z $(device shell pm path dev.cadence.addon || true) ]]
device install "$module"
device shell dumpsys package dev.cadence.addon | tr -d '\r' | grep -F "versionName=$version" >/dev/null
echo "PASS · installed optional module with matching version and certificate"
echo "PASS $old_version ($old_code) → $version ($code), same signing certificate and first install time"
