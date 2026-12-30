#!/usr/bin/env bash
# Cold starts only, on a fresh and offline ARM-capable AVD. No accounts or playback.
set -euo pipefail
cd "$(dirname "$0")/.."
port="${TEST_ADB_PORT:-5049}"
serial="${TEST_AVD_SERIAL:-emulator-5578}"
[[ "$serial" =~ ^emulator-[0-9]+$ && "$port" =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencearm ]] || exit 2
[[ $(device shell getprop sys.boot_completed | tr -d '\r') == 1 ]] || exit 2
[[ $(device shell getprop ro.product.cpu.abilist) == *armeabi-v7a* ]] || exit 2
[[ $(device shell settings get global airplane_mode_on | tr -d '\r') == 1 ]] || exit 2
device shell dumpsys connectivity | grep -F 'Active default network: none' >/dev/null || exit 2
if device shell ip route | grep -q '^default '; then echo "Use an offline AVD." >&2; exit 2; fi
out=.work/launch
mkdir -p "$out"
failed=0
for app in com.amazon.amazonvideo.livingroom com.disney.disneyplus; do
    apks=(local/"$app"-*-raccord.apk)
    [[ ${#apks[@]} -eq 1 && -s "${apks[0]}" ]] || exit 2
    printf '\n%s\n' "$app"
    existing=$(device shell pm path "$app" || true)
    if [[ -n $existing ]]; then
        [[ ${1:-} == --installed ]] || { echo "Fresh AVD required for $app" >&2; exit 2; }
        device shell dumpsys package "$app" | grep -F "$app/dev.cadence.tv.InitProvider" >/dev/null || exit 2
        echo 'A Raccord copy is already installed on the AVD'
    else
        if ! device install "${apks[0]}" >"$out/$app.install" 2>&1 || ! grep -Fq Success "$out/$app.install"; then
            cat "$out/$app.install"
            failed=1
            continue
        fi
        cat "$out/$app.install"
    fi
    installed=$(device shell pm path "$app" | cut -d: -f2 | tr -d '\r')
    [[ "$installed" =~ ^/data/app/[A-Za-z0-9._/~=+-]+/base.apk$ ]] || exit 2
    actual=$(device shell sha256sum "$installed" | cut -d' ' -f1)
    [[ "$actual" == "$(sha256sum "${apks[0]}" | cut -d' ' -f1)" ]] || {
        echo "Installed APK differs from the local copy." >&2
        exit 2
    }
    # Leanback intent filters need not have the DEFAULT category required by implicit starts.
    component=$(device shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
        -c android.intent.category.LEANBACK_LAUNCHER "$app" | tr -d '\r' | tail -n 1)
    if [[ $component != "$app/"* || ! $component =~ ^[a-zA-Z0-9._]+/[a-zA-Z0-9._]+$ ]]; then
        echo "TV activity unavailable for $app" >&2
        failed=1
        continue
    fi
    device shell am force-stop "$app"
    # This log buffer belongs exclusively to this disposable, offline test profile.
    device logcat -c
    device shell am start -W -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER -n "$component" \
        > "$out/$app.launch" 2>&1 || failed=1
    head -12 "$out/$app.launch"
    grep -Fq 'Status: ok' "$out/$app.launch" || failed=1
    sleep 8
    device logcat -d -v brief CadenceTV:I AndroidRuntime:E '*:S' > "$out/$app.events"
    grep -E 'Observer ready|FATAL EXCEPTION|Caused by:|VerifyError|UnsatisfiedLinkError|Exception:' \
        "$out/$app.events" | cut -c -170 | head -12 || true
    if ! grep -q 'Observer ready' "$out/$app.events" || grep -Eq 'FATAL|VerifyError' "$out/$app.events"; then
        failed=1
    fi
    if device shell pidof "$app" > "$out/$app.pid"; then echo "Process still running after 8 s"
    else echo "Process stopped"; failed=1; fi
    device logcat -d -b crash -v brief | head -55 > "$out/$app.crash" || true
    device shell dumpsys activity activities | grep -E '(mResumedActivity:|topResumedActivity=)' | head -1 > "$out/$app.top" || true
    grep -Fq " $app/" "$out/$app.top" || failed=1
    device exec-out screencap -p > "$out/$app.png"
    device shell am force-stop "$app"
done
exit "$failed"
