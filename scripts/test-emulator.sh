#!/usr/bin/env bash
# Confined to an isolated local AVD. Fails before any package operation anywhere else.
set -euo pipefail
cd "$(dirname "$0")/.."
port="${TEST_ADB_PORT:-5049}"
serial="${TEST_AVD_SERIAL:-emulator-5576}"
[[ "$serial" =~ ^emulator-[0-9]+$ && "$port" =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
[[ $(device shell getprop sys.boot_completed | tr -d '\r') == 1 ]] || exit 2
out=.work/runs
mkdir -p "$out"
copy=
if [[ ${1:-} == --copy ]]; then
    copy=${2:-dev.cadence.alt.prime}
    [[ $copy =~ ^dev\.cadence\.alt\.(prime|disney)$ ]] || exit 2
    device shell dumpsys package "$copy" | grep -E 'versionName=0[.]7(1)?-lab' >/dev/null || exit 2
    device shell dumpsys package "$copy" | grep -F "$copy/dev.cadence.tv.InitProvider" >/dev/null || exit 2
    out=.work/copy-test/runs
    mkdir -p "$out"
else
    for app in com.amazon.amazonvideo.livingroom com.disney.disneyplus; do
        existing=$(device shell pm path "$app" || true)
        if [[ -n "$existing" ]]; then
            device shell dumpsys package "$app" | grep 'versionName=0.7-lab' >/dev/null || exit 2
        fi
        device install -r ".work/patched/$app.apk"
    done
fi

test_playback() {
    local app=$1 engine=$2 clip=$3 fps=$4 source=$5
    if [[ -n $copy ]]; then app=$copy; fi
    local log="$out/$engine-$clip.log"
    echo "Testing $app $engine $clip"
    device shell am start -W -S -n "$app/lab.cadence.Player" --es engine "$engine" \
        --es clip "$clip" --ei seconds 11 > "$out/$engine-$clip.launch"
    local pid
    pid=$(device shell pidof "$app" | tr -d '\r')
    [[ "$pid" =~ ^[0-9]+$ ]] || { cat "$out/$engine-$clip.launch"; exit 1; }
    for _ in {1..38}; do
        sleep 1
        device logcat -d --pid="$pid" -v brief CadenceFixture:I CadenceTV:I AndroidRuntime:E '*:S' > "$log"
        if grep -Fq 'Playback idle' "$log" || grep -Eq 'FATAL|Failure' "$log"; then break; fi
    done
    cat "$log"
    grep -Eq "Source $fps.* fps \\($source\\)" "$log"
    grep -Fq "End $engine" "$log"
    grep -Fq "Playback idle" "$log"
    ! grep -Eq 'Failure|FATAL|Skipping window|Observer skipped' "$log" || exit 1
    device shell am force-stop "$app"
}
test_playback com.amazon.amazonvideo.livingroom sync 23976 '23[.]976' output-pts
test_playback com.amazon.amazonvideo.livingroom async 25 '25[.]0' output-pts
test_playback com.disney.disneyplus boolean 29970 '29[.]97' output-pts
test_playback com.amazon.amazonvideo.livingroom sync 24 '24[.]0' output-pts
test_playback com.amazon.amazonvideo.livingroom hint 23976 '23[.]976' surface
test_playback com.disney.disneyplus sync 50 '50[.]0' output-pts
test_playback com.amazon.amazonvideo.livingroom async 59940 '59[.]94' output-pts
echo 'PASS — 7 décodages sur le lecteur de test'
