#!/usr/bin/env bash
# Only for a locally created Android TV emulator. The tester enables the service in the TV menus.
# It never grants permissions, writes the list of enabled services, or clicks consent controls.
set -euo pipefail
cd "$(dirname "$0")/.."
export ADB_MDNS_AUTO_CONNECT=0
serial="${TEST_AVD_SERIAL:-emulator-5576}"
port="${TEST_ADB_PORT:-5049}"
[[ "$serial" =~ ^emulator-[0-9]+$ && "$port" =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
avd=$(device emu avd name | head -n1 | tr -d '\r')
[[ "$avd" == cadencetv || "$avd" == cadencetv34 ]] || exit 2
[[ $(device shell getprop sys.boot_completed | tr -d '\r') == 1 ]] || exit 2
sdk=$(device shell getprop ro.build.version.sdk | tr -d '\r')
[[ "$avd:$sdk" == cadencetv:30 || "$avd:$sdk" == cadencetv34:34 ]] || exit 2
device shell pm list features | tr -d '\r' | grep -Fx 'feature:android.software.leanback' >/dev/null || exit 2
pkg=dev.cadence.companion
out=.work/profiles
mkdir -p "$out"
apps=(com.amazon.amazonvideo.livingroom com.netflix.ninja com.disney.disneyplus)
if [[ ${1:-} == --prepare ]]; then
    scripts/companion.sh lab
    scripts/fixture.sh
    for app in "${apps[@]}"; do
        if [[ -n $(device shell pm path "$app" || true) ]]; then
            device shell dumpsys package "$app" | grep -F 'versionName=0.7-lab' >/dev/null || exit 2
        fi
        scripts/sign.sh ".work/fixture/$app.apk" "$out/$app.apk" windowlab
        device install -r "$out/$app.apk"
    done
    device install -r "$out/lab.apk"
    device shell am start -W -n "$pkg/.ProfilesActivity"
    echo "Dans cet émulateur, activer les profils depuis Cadence TV et Accessibilité."
    echo "Choisir Demander pour les trois lecteurs et Son actif, puis exécuter scripts/test-profiles.sh."
    exit 0
fi
[[ $# == 0 ]] || exit 2
device shell dumpsys package "$pkg" > "$out/package.txt"
grep -q 'versionName=0.2.0-lab' "$out/package.txt" || exit 2
if grep -Eq 'android.permission.(DUMP|SYSTEM_ALERT_WINDOW)' "$out/package.txt"; then exit 1; fi
device shell dumpsys accessibility | grep -F 'Bound services:' > "$out/bound.txt"
grep -q 'Cadence TV (test).*capabilities=0, eventTypes=TYPE_WINDOW_STATE_CHANGED,' "$out/bound.txt" || exit 2
for app in "${apps[@]}"; do
    device shell dumpsys package "$app" | grep -F 'versionName=0.7-lab' >/dev/null || exit 2
    path=$(device shell pm path "$app" | tr -d '\r' | cut -d: -f2)
    [[ $path =~ ^/data/app/[A-Za-z0-9._/~=+-]+/base.apk$ ]] || exit 2
    installed=$(device shell sha256sum "$path" | cut -d' ' -f1)
    [[ "$(sha256sum "$out/$app.apk" | cut -d' ' -f1)" == "$installed" ]] || exit 2
done

events() {
    device logcat -d -T "$since" -v time CadenceProfiles:I CadenceFixture:I AndroidRuntime:E '*:S' > "$log"
    if grep -Eq 'FATAL|Profile unavailable|Failure' "$log"; then cat "$log"; exit 1; fi
}

play() {
    local label=$1 player=$2 ms=$3
    device shell input keyevent KEYCODE_HOME
    sleep 1.5
    log="$out/$label.log"
    since=$(device shell 'date "+%m-%d %H:%M:%S.000"' | tr -d '\r')
    device shell am start -S -W -n "$player/lab.cadence.Player" --es engine native \
        --es clip 23976 --ei seconds 14 --ei silentTrackMs "$ms" > "$out/$label.start"
    grep -q 'Status: ok' "$out/$label.start"
    if [[ $ms == 0 ]]; then
        sleep 6
        events
        grep -q 'Start native' "$log"
        if grep -Eq 'Picker opened|Profile [0-9]' "$log"; then exit 1; fi
        echo 'PASS — lecture sans piste audio'
        return
    fi
    for _ in {1..20}; do
        sleep 0.6
        events
        if grep -q 'Picker opened' "$log"; then break; fi
    done
    grep -q 'Silent track started' "$log"
    grep -q 'Picker opened' "$log"
    case "$label" in
        back) device shell input keyevent KEYCODE_BACK; sleep 6 ;;
        timeout) sleep 13 ;;
        leave) device shell input keyevent KEYCODE_HOME; sleep 2 ;;
        select)
            # Keep the two remote actions together even on a busy emulator host.
            device shell input keyevent KEYCODE_DPAD_RIGHT KEYCODE_DPAD_CENTER
            sleep 7 ;;
    esac
    events
    [[ $(grep -c 'Picker opened' "$log") == 1 ]]
    if [[ $label == select ]]; then
        grep -q 'Profile 23[.]976.*Mode demandé' "$log"
        grep -q 'Demande ignorée' "$log"
    else
        if grep -q 'Profile [0-9]' "$log"; then exit 1; fi
        if [[ $label != leave ]]; then grep -q 'Picker closed unchanged' "$log"; fi
    fi
    focus=$(device shell dumpsys window | grep 'mCurrentFocus=' | head -1)
    if [[ $label == leave ]]; then [[ $focus != *'Cadence TV'* && $focus != *"$player"* ]]
    else [[ $focus == *"$player"* ]]; fi
    echo "PASS — $label"
}

play silent "${apps[1]}" 0
for attempt in 1 2 3; do
    play back "${apps[2]}" 23000
    cp "$out/back.log" "$out/back-$attempt.log"
done
play timeout "${apps[0]}" 28000
play select "${apps[0]}" 20000
play leave "${apps[2]}" 20000
