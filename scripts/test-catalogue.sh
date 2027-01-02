#!/usr/bin/env bash
# Uses an empty, disposable TV emulator. Never replaces or removes a pre-existing package.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
out="$PWD/.work/catalogue"
src=tests/catalogue
pkg=dev.cadence.alt.prime
mkdir -p "$out"/{main,dex,src}
"$BT/aapt2" compile --dir "$src/res" -o "$out/resources.zip"
"$BT/aapt2" link -I "$LIB" --manifest "$src/AndroidManifest.xml" "$out/resources.zip" -o "$out/menu.apk"
# The private fixture provider exercises the real manager path without contacting Raccord.
cp extensions/extension/src/main/java/dev/cadence/tv/*.java "$out/src/"
sed -i 's|content://dev.cadence.companion.control|content://dev.cadence.test.catalogue|' "$out/src/LocalOptions.java"
javac --release 11 -cp "$LIB" -d "$out/main" "$src/MainActivity.java" tests/startup/prime/Settings.java \
    shared/src/main/java/dev/cadence/{android,core}/*.java "$out"/src/*.java
javac --release 11 -d "$out" "$src/VerifyMenu.java"
jar cf "$out/code.jar" -C "$out/main" .
"$BT/d8" --min-api 26 --release --lib "$LIB" --output "$out/dex" "$out/code.jar"
(cd "$out/dex" && zip -q -0 "$out/menu.apk" classes.dex)
scripts/sign.sh "$out/menu.apk" "$out/test.apk" windowlab
if [[ ${1:-} == --build ]]; then exit 0; fi
port=${TEST_ADB_PORT:-5049}
serial=${TEST_AVD_SERIAL:-emulator-5576}
export ADB_MDNS_AUTO_CONNECT=0
[[ $serial =~ ^emulator-[0-9]+$ && $port =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
[[ $(device shell getprop sys.boot_completed | tr -d '\r') == 1 ]] || exit 2
[[ -z $(device shell pm path "$pkg" || true) ]] || exit 2
device install "$out/test.apk"
remove_fixture() {
    if device shell dumpsys package "$pkg" | grep -F 'versionName=0.711-menu-lab' >/dev/null; then
        device uninstall "$pkg"
    fi
}
trap remove_fixture EXIT
device shell am start -W -n "$pkg/com.amazon.ignition.IgnitionActivity"
pid=$(device shell pidof "$pkg" | tr -d '\r')
[[ $pid =~ ^[0-9]+$ ]]
logs() {
    device logcat -d --pid="$pid" -v brief CadenceTV:V RaccordMenuTest:I AndroidRuntime:E '*:S' > "$out/test.log"
}
press() {
    # ActivityManager can report the launcher alias or its target activity.
    device shell dumpsys activity activities | grep -E '(mResumedActivity:|topResumedActivity=)' |
        grep -F -e "$pkg/com.amazon.ignition.IgnitionActivity" -e "$pkg/com.amazon.ignitionshared.MainActivity" >/dev/null
    device shell input keyevent "$1"
    sleep 3
}
for _ in {1..30}; do
    logs
    if grep -Fq 'Prime menu filter active' "$out/test.log"; then break; fi
    sleep 1
done
grep -Fq 'Prime menu filter active' "$out/test.log"
sleep 2
device exec-out screencap -p > "$out/covered.png"
press 23
logs
if grep -Fq 'Confirmed:' "$out/test.log"; then cat "$out/test.log"; exit 1; fi
press 22
device exec-out screencap -p > "$out/included.png"
press 23
logs
grep -Fq 'Confirmed: 1 included' "$out/test.log"
press 21
press 66
logs
if grep -Fq 'Confirmed: 2' "$out/test.log"; then cat "$out/test.log"; exit 1; fi
press 19
device exec-out screencap -p > "$out/with-player.png"
press 23
logs
grep -Fq 'Player: 1' "$out/test.log"
grep -Fq 'Confirmed: 2 extra' "$out/test.log"
press 19
press 23
logs
if grep -Eq 'FATAL|Confirmed: 3' "$out/test.log"; then cat "$out/test.log"; exit 1; fi
press 19
press 23
logs
grep -Fq 'Player: 0' "$out/test.log"
if grep -Eq 'FATAL|Confirmed: 3' "$out/test.log"; then cat "$out/test.log"; exit 1; fi
press 20
press 23
logs
grep -Fq 'Secure: true' "$out/test.log"
grep -Fq 'Confirmed: 3 extra' "$out/test.log"
press 20
press 23
logs
grep -Fq 'Secure: false' "$out/test.log"
if grep -Eq 'FATAL|Confirmed: 4' "$out/test.log"; then cat "$out/test.log"; exit 1; fi
# Retained idle player (1–6), then a preview on a visible rail (7–8) and the rail disappearing (9).
for step in {1..9}; do
    press "KEYCODE_$step"
    device exec-out screencap -p > "$out/retained-$step.png"
    logs
    grep -Fq "Retained surface step $step" "$out/test.log"
done
# Wait for the requested native focus before verifying its rendering. A loaded
# emulator can take longer than the initial three seconds to deliver three moves.
# A reversal through hidden tabs is a failure even if the final frame looks right.
settled() {
    local expected=$1
    for _ in {1..10}; do
        logs
        if grep -Fq 'Unexpected selection' "$out/test.log"; then return 1; fi
        if [[ $(awk '/Focus [0-9]+$/ {last=$NF} END{ print last }' "$out/test.log") == "$expected" ]]; then
            sleep 1
            return 0
        fi
        sleep 1
    done
    cat "$out/test.log"
    return 1
}

# A burst is delivered in one main-thread turn, even if the CI runner is slow.
press KEYCODE_0
press KEYCODE_1
settled 5
[[ $(awk '/Focus [0-9]+$/ {s=s $NF} END{print s}' "$out/test.log") == 345 ]]
device exec-out screencap -p > "$out/tabs.png"
press 23
logs
grep -Fq 'Tab accepted 5' "$out/test.log"
press KEYCODE_2
settled 2
press 23
logs
grep -Fq 'Tab accepted 2' "$out/test.log"
press KEYCODE_3
press KEYCODE_4
settled 4
device exec-out screencap -p > "$out/rail.png"
press 23
logs
grep -Fq 'Side accepted 4' "$out/test.log"
press KEYCODE_5
settled 2
press 23
logs
grep -Fq 'Side accepted 2' "$out/test.log"
press KEYCODE_6
device exec-out screencap -p > "$out/preview.png"
press KEYCODE_7
logs
grep -Fq 'Menu restored' "$out/test.log"
if grep -Eq 'FATAL|Catalogue unavailable|Unexpected selection' "$out/test.log"; then cat "$out/test.log"; exit 1; fi
[[ $(grep -c 'accepted ' "$out/test.log") == 4 ]]
java -Djava.awt.headless=true -cp "$out" VerifyMenu "$out/covered.png" "$out/included.png" \
    "$out/with-player.png" "$out"/retained-{1..9}.png \
    "$out"/{tabs,rail,preview}.png
cat "$out/test.log"
echo "PASS — menu, navigation, confirmation, suspension during playback and secure windows, then resume"
