#!/usr/bin/env bash
# Unmodified lab players, then the patched players. No third-party apps or service accounts.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ ${TEST_AVD_SERIAL:-} == emulator-5576 && ${TEST_ADB_PORT:-} == 5049 ]] || exit 2
device() { adb -P "$TEST_ADB_PORT" -s "$TEST_AVD_SERIAL" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencetv ]] || exit 2
mkdir -p .work/patched
pack=$(mktemp -d "$PWD/.work/test-pack.XXXXXXXX")
trap 'rm -rf -- "$pack"' EXIT
unzip -q out/lab/raccord.zip -d "$pack"
(cd "$pack" && sha256sum --quiet -c SHA256SUMS)
chmod +x "$pack/setup-tv.sh"
cp out/lab/com.amazon.amazonvideo.livingroom.apk out/lab/com.disney.disneyplus.apk .work/patched/
python3 -u tools/check-app-update.py
# Leave touch mode after the installer so the next tests start with a TV remote.
device shell input keyevent KEYCODE_DPAD_LEFT
scripts/test-window.sh
scripts/test-startup.sh
scripts/test-catalogue.sh
for id in com.amazon.amazonvideo.livingroom com.disney.disneyplus com.netflix.ninja; do
    [[ -z $(device shell pm path "$id" || true) ]] || exit 2
    device install "out/lab/$id-700.apk"
done
export TEST_SETUP="$pack/setup-tv.sh"
scripts/test-companion.sh
scripts/test-automatic.sh
for id in com.amazon.amazonvideo.livingroom com.disney.disneyplus; do
    device shell dumpsys package "$id" | grep -F 'versionName=0.7-lab' >/dev/null
    device uninstall "$id"
done
scripts/test-emulator.sh
