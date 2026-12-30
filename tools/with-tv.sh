#!/usr/bin/env bash
# Run a command on a new Android TV AVD only. Never pick an attached device.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Android SDK required}"
(( $# > 0 )) || exit 2
sdk=${TV_SDK:-$ANDROID_HOME}
api=${TV_API:-30}
case "$api" in
    30|34) ;;
    *) echo "Use a supported Android TV API (30 or 34)" >&2; exit 2 ;;
esac
image="system-images;android-$api;android-tv;x86"
export PATH="$ANDROID_HOME/platform-tools:$sdk/cmdline-tools/latest/bin:$PATH"
export ADB_MDNS_AUTO_CONNECT=0
export TEST_ADB_PORT=5049 ANDROID_ADB_SERVER_PORT=5049 TEST_AVD_SERIAL=emulator-5576
mkdir -p .work
work=$(mktemp -d "$PWD/.work/avd.XXXXXXXX")
export ANDROID_AVD_HOME="$work/avds"
mkdir "$ANDROID_AVD_HOME"
device() { adb -P "$TEST_ADB_PORT" -s "$TEST_AVD_SERIAL" "$@"; }
finish() {
    local rc=$?
    if [[ -n ${emulator_pid:-} ]]; then
        if (( rc != 0 )); then
            tail -60 "$work/emu.log" | sed '/androidboot[.]\(qemu[.]adb[.]pubkey\|serialno\)=/d' >&2 || true
        fi
        kill "$emulator_pid" 2>/dev/null || true
        wait "$emulator_pid" || true
    fi
    rm -rf -- "$work"
}
trap finish EXIT
if [[ ! -s "$sdk/system-images/android-$api/android-tv/x86/system.img" ]]; then
    if [[ ${RUNNER_ENVIRONMENT:-} == github-hosted ]]; then
        # The hosted SDK does not pre-install this TV system image or its matching license.
        # Only the single SDK component used in the test lab is requested.
        sdkmanager --sdk_root="$sdk" --install "$image" <<<y
    else
        sdkmanager --sdk_root="$sdk" --install "$image"
    fi
    [[ -s "$sdk/system-images/android-$api/android-tv/x86/system.img" ]] ||
        { echo "Android TV system image missing" >&2; exit 1; }
fi
adb -P "$TEST_ADB_PORT" start-server
if device get-state >/dev/null 2>&1; then echo "Reserved emulator already in use" >&2; exit 2; fi
printf 'no\n' | ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk" avdmanager create avd -n cadencetv -k "$image" -d tv_720p
# The emulator is the only process which uses this temporary AVD directory.
ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk" "$sdk/emulator/emulator" -avd cadencetv -port 5576 \
    -no-window -no-audio -no-snapshot -no-boot-anim -no-metrics -gpu swiftshader -cores 2 -memory 2048 \
    -camera-back none -camera-front none > "$work/emu.log" 2>&1 &
emulator_pid=$!
for _ in {1..300}; do
    kill -0 "$emulator_pid" || exit 1
    if [[ $(device shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]; then break; fi
    sleep 2
done
[[ $(device shell getprop sys.boot_completed | tr -d '\r') == 1 ]]
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
[[ $(device shell getprop ro.build.version.sdk | tr -d '\r') == "$api" ]]
echo "Android TV · API $api"
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]]
device shell pm list features | grep -F 'android.software.leanback' >/dev/null
# WindowManager can still be starting just after sys.boot_completed.
screen=
for _ in {1..15}; do
    if screen=$(device shell 'wm size && wm density' 2>/dev/null) &&
            [[ $screen == *"Physical size:"* && $screen == *"Physical density:"* ]]; then break; fi
    screen=
    sleep 2
done
[[ -n $screen ]] || { echo "WindowManager unavailable" >&2; exit 1; }
echo "$screen"
device shell settings put global window_animation_scale 0
device shell settings put global transition_animation_scale 0
device shell settings put global animator_duration_scale 0
device shell input keyevent KEYCODE_WAKEUP
device shell input keyevent KEYCODE_HOME
"$@"
