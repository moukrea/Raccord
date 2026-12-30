#!/usr/bin/env bash
# Exercise the installer against an isolated command recorder. Never call a physical ADB client.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .work
out=$(mktemp -d "$PWD/.work/mock.XXXXXX")
trap 'rm -r -- "$out"' EXIT
cp scripts/setup-tv.sh scripts/setup-tv.ps1 "$out"
printf 'test-only\n' > "$out/raccord.apk"
if command -v sha256sum >/dev/null; then (cd "$out" && sha256sum raccord.apk > SHA256SUMS)
else (cd "$out" && shasum -a 256 raccord.apk > SHA256SUMS); fi
export RECORD="$out/commands"
cat > "$out/adb" <<'STUB'
#!/usr/bin/env bash
set -eu
printf '%s\n' "$*" >> "$RECORD"
id=${TARGET:-emulator-5566}
if [[ $* == '-P 5049 devices -l' ]]; then
    echo 'List of devices attached'
    echo 'other-device device model:Not_Mine'
    echo "$id ${STATE:-device} product:lab model:Test_TV transport_id:5"
    exit
fi
if [[ $* == '-P 5049 pair 192.0.2.1:38000' ]]; then echo 'Successfully paired'; exit; fi
if [[ $* == "-P 5049 connect $id" ]]; then echo "connected to $id"; exit; fi
[[ $1 == -P && $2 == 5049 && $3 == -s && $4 == "$id" ]] || exit 99
shift 4
case "$*" in
    get-state) echo device ;;
    get-serialno) echo "$id" ;;
    'shell am get-current-user') echo 10 ;;
    'shell dumpsys package dev.cadence.companion')
        if [[ ${EDITION:-measure} == missing ]]; then echo 'Unable to find package'; exit; fi
        echo '  Package [dev.cadence.companion] (aaa):'
        if [[ ${EDITION:-measure} == measure ]]; then echo '      android.permission.DUMP'; fi ;;
    'shell getprop ro.build.version.sdk') echo 30 ;;
    'shell pm list features') echo feature:android.software.leanback ;;
    'install --user 10 -r '*'/raccord.apk') echo "${OUTCOME:-Success}" ;;
    'shell pm grant --user 10 dev.cadence.companion android.permission.DUMP'|\
    'shell pm revoke --user 10 dev.cadence.companion android.permission.DUMP'|\
    'shell appops set --user 10 dev.cadence.companion SYSTEM_ALERT_WINDOW allow'|\
    'shell appops set --user 10 dev.cadence.companion SYSTEM_ALERT_WINDOW deny'|\
    'shell am force-stop --user 10 dev.cadence.companion') ;;
    *) exit 98 ;;
esac
STUB
chmod +x "$out/adb"
export PATH="$out:$PATH" ANDROID_ADB_SERVER_PORT=5049
[[ $(command -v adb) == "$out/adb" ]]
try_install() {
    : > "$RECORD"
    if [[ ${1:-} == --guide || $# == 2 ]] && [[ ${TEST_PS:-0} == 1 ]]; then
        local -a params=()
        if [[ ${1:-} != --guide ]]; then
            local mode=${2#--}
            if [[ $mode == test ]]; then mode=install; fi
            params=(-Serial "$1" -Mode "$mode")
        fi
        POWERSHELL_TELEMETRY_OPTOUT=1 pwsh -NoLogo -NoProfile -File "$out/setup-tv.ps1" "${params[@]}" > "$out/output" 2>&1
    else
        "$out/setup-tv.sh" "$@" > "$out/output" 2>&1
    fi
}
if try_install || [[ -s $RECORD ]]; then exit 1; fi
if try_install SERIAL --auto || [[ -s $RECORD ]]; then exit 1; fi
if try_install emulator-5566 bad-option || [[ -s $RECORD ]]; then exit 1; fi
try_install --guide <<< $'\n\n\n'
if grep -Eq 'pm grant|appops|install|connect|pair' "$RECORD"; then exit 1; fi
if try_install --guide <<< $'--invalid\n'; then exit 1; fi
[[ ! -s $RECORD ]]
TARGET=192.0.2.1:39000 try_install --guide <<< $'f\n1\n2\n192.0.2.1:38000\n192.0.2.1:38000\n192.0.2.1:39000\n1\n1'
grep -q 'pair 192.0.2.1:38000' "$RECORD"
grep -q 'connect 192.0.2.1:39000' "$RECORD"
grep -q 'Test TV' "$out/output"
grep -q 'Adapter automatiquement' "$out/output"
if grep -E 'connect .*38000|other-device' "$RECORD"; then exit 1; fi
grep -q 'pm grant .*DUMP' "$RECORD"
grep -q 'SYSTEM_ALERT_WINDOW allow' "$RECORD"
TARGET=192.0.2.1:5555 try_install --guide <<< $'e\n1\n1\n-unknown\n192.0.2.256\n192.0.2.1:65536\n192.0.2.1\n1\n1'
grep -q 'connect 192.0.2.1:5555' "$RECORD"
grep -q 'pm grant .*DUMP' "$RECORD"
if grep -E '65536|unknown|256:|pair|other-device' "$RECORD"; then exit 1; fi
try_install --guide <<< $'e\n2\n3\n2\n1'
grep -q 'pm grant .*DUMP' "$RECORD"
if grep -E 'appops|connect|pair|other-device' "$RECORD"; then exit 1; fi
try_install --guide <<< $'e\n4\n4\n2\n1'
grep -q 'pm revoke .*DUMP' "$RECORD"
try_install --guide <<< $'e\n1\n4\n2\n'
if grep -q ' -s ' "$RECORD"; then exit 1; fi
TARGET=192.0.2.1:5555 STATE=unauthorized try_install --guide <<< $'e\n3\n1\n192.0.2.1\nr\n1\n'
grep -q 'Accept the prompt' "$out/output"
[[ $(grep -c ' devices -l' "$RECORD") == 3 ]]
if grep -q ' -s ' "$RECORD"; then exit 1; fi
echo 'PASS — guided network, pairing, USB, explicit confirmation, refresh, cancellation and localization'
try_install emulator-5566 --install
grep -q 'install --user 10 .*raccord.apk$' "$RECORD"
if grep -Eq 'pm grant|appops' "$RECORD"; then exit 1; fi
try_install emulator-5566 --observe
grep -q 'install --user 10 .*raccord.apk$' "$RECORD"
grep -q 'pm grant .*DUMP' "$RECORD"
if grep -q 'appops' "$RECORD"; then exit 1; fi
try_install emulator-5566 --auto
grep -q 'install --user 10 .*raccord.apk$' "$RECORD"
grep -q 'pm grant .*DUMP' "$RECORD"
grep -q 'SYSTEM_ALERT_WINDOW allow' "$RECORD"
try_install emulator-5566 --revoke
grep -q 'pm revoke .*DUMP' "$RECORD"
grep -q 'SYSTEM_ALERT_WINDOW deny' "$RECORD"
if grep -q 'install' "$RECORD"; then exit 1; fi
EDITION=profiles try_install emulator-5566 --revoke
grep -q 'SYSTEM_ALERT_WINDOW deny' "$RECORD"
if grep -Eq 'pm revoke|force-stop|install|pm grant' "$RECORD"; then exit 1; fi
if EDITION=missing try_install emulator-5566 --revoke || grep -Eq 'pm revoke|force-stop|appops' "$RECORD"; then exit 1; fi
export OUTCOME=Failure
if try_install emulator-5566 --auto || grep -Eq 'pm grant|appops' "$RECORD"; then exit 1; fi
printf 'modified\n' >> "$out/raccord.apk"
if try_install emulator-5566 --test || [[ -s $RECORD ]]; then exit 1; fi
if try_install emulator-5566 --auto || [[ -s $RECORD ]]; then exit 1; fi
echo 'PASS — explicit target, installation, optional grants, revocation and failure handling'
if [[ ${TEST_PS:-0} == 1 ]]; then
    unset OUTCOME
    mkdir -p "$out/platform-tools"
    cp "$out/adb" "$out/platform-tools/adb"
    python3 scripts/windows.py "$out/install.ps1"
    pwsh -NoLogo -NoProfile -NonInteractive -File tools/test-bootstrap.ps1 -Work "$out" -Bootstrap "$out/install.ps1"
    pwsh -NoLogo -NoProfile -NonInteractive -File tools/test-google.ps1 -Work "$out" -Bootstrap "$out/install.ps1"
fi
# Verify the same bootstrap used by curl | sh, with no network or connected TV.
if [[ ${TEST_PS:-0} == 0 ]]; then
    printf 'test-only\n' > "$out/raccord.apk"
    unset OUTCOME
    if command -v sha256sum >/dev/null; then (cd "$out" && sha256sum setup-tv.sh raccord.apk > SHA256SUMS)
    else (cd "$out" && shasum -a 256 setup-tv.sh raccord.apk > SHA256SUMS); fi
    cat > "$out/curl" <<'STUB'
#!/usr/bin/env bash
set -eu
while [[ $1 != --output ]]; do shift; done
target=$2
url=$3
name=${target##*/}
[[ $url == "https://github.com/moukrea/Raccord/releases/latest/download/$name" ]]
[[ ${FAIL_ON:-} != "$name" ]] || exit 22
cp "$FIXTURE/$name" "$target"
STUB
    chmod +x "$out/curl"
    [[ $(command -v curl) == "$out/curl" ]]
    export FIXTURE="$out"
    : > "$RECORD"
    sh scripts/install.sh emulator-5566 --install > "$out/output"
    grep -q 'install --user 10 .*raccord.apk$' "$RECORD"
    if grep -Eq 'pm grant|appops' "$RECORD"; then exit 1; fi
    : > "$RECORD"
    if FAIL_ON=raccord.apk sh scripts/install.sh emulator-5566 --auto > "$out/output" 2>&1 ||
            [[ -s $RECORD ]]; then exit 1; fi
    printf 'changed\n' >> "$out/setup-tv.sh"
    if sh scripts/install.sh emulator-5566 --auto > "$out/output" 2>&1 || [[ -s $RECORD ]]; then exit 1; fi
    grep -q 'Checksum mismatch for setup-tv.sh' "$out/output"
    echo 'PASS — installer accepts verified downloads and rejects missing or changed files'
    # Give the guide a small tool directory containing no adb, regardless of the host.
    # Stop at the connection menu, even if a real device happens to be connected.
    bin="$out/commands-only"
    mkdir -p "$bin" "$out/download" "$out/google/platform-tools"
    for tool in bash dirname uname mktemp rm unzip cp awk; do ln -s "$(type -P "$tool")" "$bin/$tool"; done
    if command -v sha256sum >/dev/null; then ln -s "$(type -P sha256sum)" "$bin/sha256sum"
    else ln -s "$(type -P shasum)" "$bin/shasum"; fi
    cp "$out/adb" "$out/google/platform-tools/adb"
    (cd "$out/google" && zip -q "$out/tools.zip" platform-tools/adb)
    if command -v sha256sum >/dev/null; then sum=$(sha256sum < "$out/tools.zip")
    else sum=$(shasum -a 256 < "$out/tools.zip"); fi
    sed -E "s/hash=[0-9a-f]{64}/hash=${sum%% *}/g" scripts/setup-tv.sh > "$out/temporary.sh"
    cat > "$bin/curl" <<'STUB'
#!/usr/bin/env bash
set -eu
while [[ $1 != --output ]]; do shift; done
[[ $3 =~ ^https://dl[.]google[.]com/android/repository/platform-tools_r37[.]0[.]3-(linux|darwin)[.]zip$ ]]
printf 'download\n' >> "$RECORD"
cp "$FIXTURE/tools.zip" "$2"
STUB
    chmod +x "$bin/curl"
    missing_tools() {
        PATH="$bin" TMPDIR="$out/download" "$bin/bash" "$out/temporary.sh" --guide > "$out/output" 2>&1
    }
    : > "$RECORD"
    missing_tools <<< $'f\n4\n\n'
    grep -q 'conditions' "$out/output"
    [[ ! -s $RECORD ]]
    missing_tools <<< $'f\n4\n1\n\n'
    grep -q 'Débogage réseau' "$out/output"
    [[ $(cat "$RECORD") == download ]]
    : > "$RECORD"
    printf 'corrupted' >> "$out/tools.zip"
    if missing_tools <<< $'e\n4\n1\n\n'; then exit 1; fi
    grep -q 'failed verification' "$out/output"
    [[ $(cat "$RECORD") == download && -z $(ls -A "$out/download") ]]
    echo 'PASS — no preinstalled ADB, consent, extraction, integrity check and cleanup'
fi
