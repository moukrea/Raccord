#!/usr/bin/env bash
# Cold starts on our disposable ARM-compatible offline emulator. Never mutates an official player.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
port=${TEST_ADB_PORT:-5049}
serial=${TEST_AVD_SERIAL:-emulator-5578}
export ADB_MDNS_AUTO_CONNECT=0
[[ $serial =~ ^emulator-[0-9]+$ && $port =~ ^[0-9]+$ ]] || exit 2
device() { adb -P "$port" -s "$serial" "$@"; }
[[ $(device shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]] || exit 2
[[ $(device emu avd name | head -n1 | tr -d '\r') == cadencearm ]] || exit 2
[[ $(device shell getprop sys.boot_completed | tr -d '\r') == 1 ]] || exit 2
[[ $(device shell getprop ro.product.cpu.abilist) == *armeabi-v7a* ]] || exit 2
[[ $(device shell settings get global airplane_mode_on | tr -d '\r') == 1 ]] || exit 2
device shell dumpsys connectivity | grep -F 'Active default network: none' >/dev/null || exit 2
if device shell ip route | grep -q '^default '; then exit 2; fi
mode=${1:-installed}
[[ $mode == installed || $mode == desktop ]] || exit 2
out=".work/coexist/$mode"
mkdir -p "$out"
failed=0
for short in prime disney; do
    if [[ -n ${2:-} && $2 != "$short" ]]; then continue; fi
    case "$short" in
        prime) app=com.amazon.amazonvideo.livingroom ;;
        disney) app=com.disney.disneyplus ;;
    esac
    copy="dev.cadence.alt.$short"
    printf '\n%s\n' "$app"
    device shell pm path "$app" | tr -d '\r' > "$out/$short.official"
    grep -Eq '^package:/data/app/.*/base.apk$' "$out/$short.official" || exit 2
    if [[ $mode == desktop ]]; then
        files=(local/separees/"$app"-*-copie.apk)
        [[ ${#files[@]} == 1 && -s ${files[0]} ]] || exit 2
        if [[ -z $(device shell pm path "$copy" || true) ]]; then
            if ! device install "${files[0]}" > "$out/$short.install" 2>&1 || ! grep -Fq Success "$out/$short.install"; then
                cat "$out/$short.install"
                failed=1
                continue
            fi
        fi
        installed=$(device shell pm path "$copy" | cut -d: -f2 | tr -d '\r')
        [[ $installed =~ ^/data/app/[A-Za-z0-9._/~=+-]+/base.apk$ ]] || exit 2
        [[ $(device shell sha256sum "$installed" | cut -d' ' -f1) == "$(sha256sum "${files[0]}" | cut -d' ' -f1)" ]] || exit 2
    fi
    device shell dumpsys package "$copy" > "$out/$short.package"
    grep -Fq "$copy/dev.cadence.tv.InitProvider" "$out/$short.package" || { echo "Missing copy initializer"; failed=1; continue; }
    grep -E 'version(Name|Code)|signatures=' "$out/$short.package" | head -5
    component=$(device shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
        -c android.intent.category.LEANBACK_LAUNCHER "$copy" | tr -d '\r' | tail -n 1)
    [[ $component == "$copy/"* && $component =~ ^[a-zA-Z0-9._]+/[a-zA-Z0-9._]+$ ]] || exit 2
    device shell am force-stop "$copy"
    device logcat -c
    device shell am start -W -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER \
        -n "$component" > "$out/$short.launch" 2>&1 || true
    sleep 12
    device logcat -d -v brief CadenceTV:I AndroidRuntime:E ActivityManager:I ActivityTaskManager:I libc:E '*:S' \
        > "$out/$short.events"
    device shell dumpsys activity activities | grep -E '(mResumedActivity:|topResumedActivity=)' > "$out/$short.resumed" || true
    device exec-out screencap -p > "$out/$short.png"
    cat "$out/$short.launch" "$out/$short.resumed"
    grep -E 'Observer ready|FATAL EXCEPTION|Caused by:|AndroidRuntime.*(Error|Exception):|exited due' \
        "$out/$short.events" | head -12 || true
    if ! grep -Fq "$copy/" "$out/$short.resumed" || ! grep -q 'Observer ready' "$out/$short.events" ||
            grep -q 'FATAL EXCEPTION' "$out/$short.events"; then
        echo "INCOMPLETE — $copy"
        failed=1
    else
        echo "PASS — $copy au premier plan hors ligne"
    fi
    device shell am force-stop "$copy"
    device shell pm path "$app" | tr -d '\r' > "$out/$short.after"
    cmp "$out/$short.official" "$out/$short.after"
done
exit "$failed"
