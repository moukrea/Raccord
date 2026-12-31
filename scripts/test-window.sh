#!/usr/bin/env bash
# Test-only APK. The movie mode inventory is simulated, the Android Activity and Window are real.
set -euo pipefail
cd "$(dirname "$0")/.."
port="${TEST_ADB_PORT:-5049}"
serial="${TEST_AVD_SERIAL:-emulator-5576}"
[[ "$serial" =~ ^emulator-[0-9]+$ && "$port" =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
out="$PWD/.work/window"
mkdir -p "$out"/{classes,dex}
"$BT/aapt2" link -I "$LIB" --manifest tests/window/AndroidManifest.xml -o "$out/lab.apk"
javac --release 11 -cp "$LIB" -d "$out/classes" tests/window/*.java companion/src/engine/java/dev/cadence/copy/Words.java \
    companion/src/main/java/dev/cadence/companion/{ModeOverlay,RateText}.java shared/src/main/java/dev/cadence/core/*.java extensions/extension/src/main/java/dev/cadence/tv/*.java
jar cf "$out/code.jar" -C "$out/classes" .
"$BT/d8" --min-api 26 --release --lib "$LIB" --output "$out/dex" "$out/code.jar"
(cd "$out/dex" && zip -q -0 "$out/lab.apk" classes.dex)
scripts/sign.sh "$out/lab.apk" "$out/lab-signed.apk" windowlab
device install -r "$out/lab-signed.apk"
device shell am start -W -S -n dev.cadence.lab/dev.cadence.tv.WindowLab
pid=$(device shell pidof dev.cadence.lab | tr -d '\r')
[[ "$pid" =~ ^[0-9]+$ ]] || exit 1
for _ in {1..48}; do
    sleep 1
    device logcat -d --pid="$pid" -v brief CadenceWindowLab:I CadenceTV:I AndroidRuntime:E '*:S' > "$out/events.log"
    if grep -Eq 'PASS|FATAL' "$out/events.log"; then break; fi
done
cat "$out/events.log"
grep -q 'PASS' "$out/events.log"
grep -q 'Restored window preference' "$out/events.log"
grep -q 'Player took control' "$out/events.log"
! grep -Eq 'FATAL|Skipping window|Observer skipped' "$out/events.log" || exit 1
overlay_mode() {
    local output
    output=$(device shell appops get dev.cadence.lab SYSTEM_ALERT_WINDOW | tr -d '\r')
    if [[ $output =~ ^SYSTEM_ALERT_WINDOW:[[:space:]](allow|ignore|deny|default|foreground) ]]; then
        echo "${BASH_REMATCH[1]}"
    elif [[ $output == *"No operations"* ]]; then
        echo default
    else
        echo "Cannot determine original overlay permission" >&2
        return 1
    fi
}
initial=$(overlay_mode)
restore_overlay() {
    device shell appops set dev.cadence.lab SYSTEM_ALERT_WINDOW "$initial"
    [[ $(overlay_mode) == "$initial" ]]
}
trap restore_overlay EXIT
device shell appops set dev.cadence.lab SYSTEM_ALERT_WINDOW allow
device shell am start -W -S -n dev.cadence.lab/dev.cadence.companion.OverlayLab
pid=$(device shell pidof dev.cadence.lab | tr -d '\r')
[[ "$pid" =~ ^[0-9]+$ ]] || exit 1
for _ in {1..32}; do
    sleep 1
    device logcat -d --pid="$pid" -v brief CadenceOverlayLab:I AndroidRuntime:E '*:S' > "$out/overlay.log"
    if grep -Eq 'PASS|FATAL' "$out/overlay.log"; then break; fi
done
cat "$out/overlay.log"
grep -q 'PASS' "$out/overlay.log"
grep -q 'Overlay attached in the focused player' "$out/overlay.log"
! grep -q 'FATAL' "$out/overlay.log" || exit 1
restore_overlay
trap - EXIT
echo "Overlay app-op restored to $initial"
