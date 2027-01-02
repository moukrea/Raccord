#!/usr/bin/env bash
# No network or physical device. Requires the disposable AVD with the labelled test fixtures.
set -euo pipefail
cd "$(dirname "$0")/.."
port="${TEST_ADB_PORT:-5049}"
serial="${TEST_AVD_SERIAL:-emulator-5576}"
[[ "$serial" =~ ^emulator-[0-9]+$ && "$port" =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
for app in com.netflix.ninja com.amazon.amazonvideo.livingroom com.disney.disneyplus; do
    device shell dumpsys package "$app" | grep -E 'versionName=0[.]7(1)?-lab' >/dev/null || exit 2
done
export ANDROID_ADB_SERVER_PORT="$port" ADB_MDNS_AUTO_CONNECT=0
out=.work/runs
mkdir -p "$out"
setup=${TEST_SETUP:-scripts/setup-tv.sh}
"$setup" "$serial" --auto
trap '"$setup" "$serial" --revoke' EXIT
device shell am start -W -S -n dev.cadence.companion/.Dashboard
sleep 1
device exec-out screencap -p > "$out/dashboard.png"
device shell 'input keyevent KEYCODE_DPAD_RIGHT; input keyevent KEYCODE_DPAD_DOWN; input keyevent KEYCODE_DPAD_CENTER'
pid=$(device shell pidof dev.cadence.companion | tr -d '\r')
[[ "$pid" =~ ^[0-9]+$ ]] || exit 1
log="$out/companion.log"
observe() {
    local app=$1 engine=$2 clip=$3 expected=$4 count=$5
    device shell am start -W -S -n "$app/lab.cadence.Player" --es engine "$engine" --es clip "$clip" --ei seconds 14
    for _ in {1..38}; do
        sleep 1
        device logcat -d --pid="$pid" -v brief CadenceWatch:I AndroidRuntime:E '*:S' > "$log"
        if [[ $(grep -cF 'Released mode' "$log" || true) -ge "$count" ]] || grep -Eq 'FATAL|failed' "$log"; then break; fi
    done
    if ! grep -Eq "$expected fps desired" "$log" ||
            [[ $(grep -cF 'Released mode' "$log" || true) -ne "$count" ]] ||
            grep -Eq 'FATAL|failed|Requested [0-9]|Mode demandé' "$log"; then
        cat "$log"
        return 1
    fi
}
observe com.netflix.ninja sync 23976 'Netflix 23[.]976[0-9]*' 1
observe com.amazon.amazonvideo.livingroom sync 24 'Prime Video 24[.]0+' 2
observe com.disney.disneyplus async 25 'Disney[+] 25[.]0+' 3
cat "$log"
device shell am start -W -n dev.cadence.companion/.Dashboard
sleep 1
device exec-out screencap -p > "$out/dashboard-result.png"
python3 - "$port" "$serial" <<'PY'
import re
import subprocess
import sys
import time

pattern = r"Last reading\s+·\s+Disney\+\s+·\s+25 fps\s+·\s+Requested timestamps"
for _ in range(5):
    screen = subprocess.run(["adb", "-P", sys.argv[1], "-s", sys.argv[2], "shell",
                             "uiautomator dump /sdcard/raccord-reading.xml >/dev/null && cat /sdcard/raccord-reading.xml"],
                            stdout=subprocess.PIPE, timeout=30)
    if not screen.returncode and re.search(pattern, screen.stdout.decode(errors="replace")):
        break
    time.sleep(1)
else:
    raise SystemExit("Missing final Disney+ reading on the dashboard")
print("PASS — dashboard retains the final playback reading")
PY
"$setup" "$serial" --revoke
trap - EXIT
echo 'PASS — measured all three synthetic players in sequence and revoked access'
