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
if [[ $* == '-P 5049 devices' ]]; then echo "emulator-5566 device"; exit; fi
if [[ $* == '-P 5049 pair 192.0.2.1:38000' || $* == '-P 5049 connect 192.0.2.1:39000' ]]; then exit; fi
[[ $1 == -P && $2 == 5049 && $3 == -s && $4 == emulator-5566 ]] || exit 99
shift 4
case "$*" in
    get-state) echo device ;;
    get-serialno) echo emulator-5566 ;;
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
try_install --guide <<< $'192.0.2.1:38000\n192.0.2.1:39000\nemulator-5566\n'
grep -q 'pair 192.0.2.1:38000' "$RECORD"
grep -q 'connect 192.0.2.1:39000' "$RECORD"
grep -q 'pm grant .*DUMP' "$RECORD"
grep -q 'SYSTEM_ALERT_WINDOW allow' "$RECORD"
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
fi
