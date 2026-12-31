#!/usr/bin/env bash
# Synthetic players only, with the same test inventory as test-window.sh.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
src=tests/startup
mkdir -p .work
out=$(mktemp -d "$PWD/.work/startup.XXXXXXXX")
trap 'rm -rf -- "$out"' EXIT
mkdir "$out"/{classes,dex,src}
"$BT/aapt2" compile --dir "$src/res" -o "$out/resources.zip"
# Keep the test configuration private to the lab APK, even with Raccord already installed.
cp extensions/extension/src/main/java/dev/cadence/tv/*.java "$out/src/"
sed -i 's|content://dev.cadence.companion.control|content://dev.cadence.test.resume|' "$out/src/LocalOptions.java"
javac --release 11 -cp "$LIB" -d "$out/classes" "$src"/{prime,disney}/*.java tests/window/DisplayModes.java \
    shared/src/main/java/dev/cadence/core/*.java "$out"/src/*.java
jar cf "$out/code.jar" -C "$out/classes" .
"$BT/d8" --min-api 26 --release --lib "$LIB" --output "$out/dex" "$out/code.jar"

port=${TEST_ADB_PORT:-5049}
serial=${TEST_AVD_SERIAL:-emulator-5576}
[[ $serial =~ ^emulator-[0-9]+$ && $port =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
await_event() {
    for _ in {1..35}; do
        device logcat -d --pid="$pid" -v brief CadenceTV:I RaccordStartTest:I AndroidRuntime:E '*:S' > "$out/events.log"
        if grep -Eq 'FATAL|Skipping window|Observer skipped' "$out/events.log"; then break; fi
        if grep -Fq "$1" "$out/events.log"; then return 0; fi
        sleep 1
    done
    cat "$out/events.log"
    exit 1
}
for app in prime disney; do
    pkg="dev.cadence.alt.$app"
    [[ -z $(device shell pm path "$pkg" || true) ]] || exit 2
    sed "s/dev[.]cadence[.]alt[.]prime/$pkg/g" "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
    "$BT/aapt2" link -I "$LIB" --manifest "$out/AndroidManifest.xml" "$out/resources.zip" -o "$out/$app.apk"
    (cd "$out/dex" && zip -q -0 "$out/$app.apk" classes.dex)
    scripts/sign.sh "$out/$app.apk" "$out/$app-signed.apk" windowlab
    device install "$out/$app-signed.apk"
    page=com.amazon.ignitionshared.MainActivity
    if [[ $app == disney ]]; then page=com.bamtechmedia.dominguez.main.MainActivity; fi
    scenarios=(off)
    if [[ $app == prime ]]; then scenarios=(same french changed cancel off); fi
    for scenario in "${scenarios[@]}"; do
        device shell am start -W -S -n "$pkg/$page" --es scenario "$scenario"
        pid=$(device shell pidof "$pkg" | tr -d '\r')
        [[ $pid =~ ^[0-9]+$ ]]
        if [[ $app == prime ]]; then
            await_event "Ready to select"
            device shell input keyevent KEYCODE_DPAD_CENTER
            expected=0
            if [[ $scenario == same || $scenario == french ]]; then
                expected=1
            elif [[ $scenario != cancel ]]; then
                await_event "Display ready"
                device shell input keyevent KEYCODE_DPAD_CENTER
            fi
            await_event "PASS Prime $scenario"
            [[ $(grep -c 'Matched included Prime button' "$out/events.log" || :) == "$expected" ]]
        else
            await_event "PASS Disney"
        fi
        cat "$out/events.log"
        [[ $(grep -c 'Preparing mode #' "$out/events.log") == 1 ]]
        grep -Fq 'Restored window preference' "$out/events.log"
    done
    device shell dumpsys package "$pkg" | grep -F 'versionName=0.714-start-lab' >/dev/null
    device uninstall "$pkg"
done
