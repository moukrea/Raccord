#!/usr/bin/env bash
# Guided setup. Never choose a device on behalf of the user.
set -euo pipefail

usage() {
    cat <<'HELP'
Usage
  bash setup-tv.sh --guide             Guided setup for automatic matching.
  bash setup-tv.sh SERIAL --install    Install Raccord only.
  bash setup-tv.sh SERIAL --observe    Install Raccord and grant DUMP.
  bash setup-tv.sh SERIAL --auto       Install Raccord and allow DUMP and display over apps.
  bash setup-tv.sh SERIAL --revoke     Stop tracking and revoke both ADB grants.
Use the exact ADB serial of a TV you have already authorized.
Only dev.cadence.companion is changed. Prepare copies in the TV app.
HELP
}
if [[ ${1:-} == --help || ${1:-} == -h ]]; then usage; exit 0; fi
here=$(cd "$(dirname "$0")" && pwd)
if [[ -x $here/platform-tools/adb ]]; then export PATH="$here/platform-tools:$PATH"; fi
if [[ ${1:-} == --guide && $# == 1 ]]; then
    command -v adb >/dev/null || {
        echo "Get Android SDK Platform-Tools from https://developer.android.com/tools/releases/platform-tools"
        echo "Place the platform-tools folder next to this script and run the guide again."
        exit 1
    }
    echo "1/4  On the TV, open Settings > System > About. Press Build seven times."
    echo "     Under Developer options, enable USB or wireless debugging on a trusted network."
    echo "2/4  Connect a USB data cable or use the exact addresses displayed by your TV."
    read -r -p "Pairing IP:port, or press Enter if no code is shown > " pair
    if [[ -n $pair ]]; then
        [[ $pair =~ ^[a-zA-Z0-9._-]+:[0-9]{1,5}$ && $pair != -* ]] || { echo "Invalid address."; exit 2; }
        adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" pair "$pair"
    fi
    read -r -p "Connection IP:port, or press Enter for USB or an existing connection > " address
    if [[ -n $address ]]; then
        [[ $address =~ ^[a-zA-Z0-9._-]+:[0-9]{1,5}$ && $address != -* ]] || { echo "Invalid address."; exit 2; }
        adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" connect "$address"
    fi
    echo "3/4  On your TV, approve only the prompt from this computer."
    adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" devices
    echo "     Automatic matching installs Raccord and grants DUMP (broad diagnostic access)"
    echo "     and SYSTEM_ALERT_WINDOW (a one-pixel overlay). No other apps are installed."
    read -r -p "Type the full serial of the TV marked device, or press Enter to cancel > " chosen
    [[ -n $chosen ]] || { echo "Setup cancelled."; exit 0; }
    echo "4/4  Checking the TV and installing Raccord"
    set -- "$chosen" --auto
fi
if [[ $# != 2 || -z $1 || $1 == -* || $1 == SERIAL ]]; then usage >&2; exit 2; fi
serial=$1
action=$2
case "$action" in
    --install|--test|--observe|--auto|--revoke) ;;
    *) usage >&2; exit 2 ;;
esac
pkg=dev.cadence.companion
file=raccord.apk
apk="$here/$file"
if [[ ! -f $apk && -f $here/../companion/build/$file ]]; then
    apk="$here/../companion/build/$file"
fi
if [[ $action != --revoke ]]; then
    [[ -s "$apk" ]] || { echo "$file is missing." >&2; exit 1; }
    if [[ -f $here/SHA256SUMS ]]; then
        expected=$(awk -v file="$file" '$2==file{print $1}' "$here/SHA256SUMS")
        [[ ${#expected} == 64 ]] || { echo "Missing APK checksum." >&2; exit 1; }
        if command -v sha256sum >/dev/null; then actual=$(sha256sum "$apk")
        else actual=$(shasum -a 256 "$apk"); fi
        [[ ${actual%% *} == "$expected" ]] || { echo "APK checksum mismatch." >&2; exit 1; }
    fi
fi
command -v adb >/dev/null || { echo "Install Android SDK Platform-Tools and put adb on your PATH." >&2; exit 1; }
tv_device() { adb -P "${ANDROID_ADB_SERVER_PORT:-5037}" -s "$serial" "$@"; }
[[ $(tv_device get-state | tr -d '\r') == device ]] || { echo "TV missing or unauthorized." >&2; exit 1; }
[[ $(tv_device get-serialno | tr -d '\r') == "$serial" ]] || { echo "Unexpected ADB serial." >&2; exit 1; }
user=$(tv_device shell am get-current-user | tr -d '\r')
[[ $user =~ ^[0-9]+$ ]] || { echo "Unknown Android user." >&2; exit 1; }
if [[ $action == --revoke ]]; then
    # The profiles edition has no DUMP declaration. Android can reject a pm revoke in
    # that case, even if an old app-op remains from an earlier measurement install.
    report=$(tv_device shell dumpsys package "$pkg" | tr -d '\r')
    if ! grep -Fq "Package [$pkg]" <<< "$report"; then
        echo "Raccord was not found. No permissions changed." >&2
        exit 1
    fi
    if ! grep -Eq '^[[:space:]]*android\.permission\.DUMP(:|[[:space:]]|$)' <<< "$report"; then
        tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW deny
        echo "Removed the overlay grant. The installed edition does not request DUMP."
        echo "To stop fixed profiles, turn them off in the legacy app."
        exit 0
    fi
    tv_device shell am force-stop --user "$user" "$pkg"
    tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW deny
    tv_device shell pm revoke --user "$user" "$pkg" android.permission.DUMP
    echo "Stopped Raccord and revoked both ADB grants."
    exit 0
fi
sdk=$(tv_device shell getprop ro.build.version.sdk | tr -d '\r')
[[ $sdk =~ ^[0-9]+$ && $sdk -ge 26 ]] || { echo "Android 8 or later is required." >&2; exit 1; }
features=$(tv_device shell pm list features | tr -d '\r')
grep -Eq '^feature:android\.(software\.leanback|hardware\.type\.television)$' <<< "$features" ||
    { echo "This device does not advertise Android TV support." >&2; exit 1; }
result=$(tv_device install --user "$user" -r "$apk")
printf '%s\n' "$result"
grep -q 'Success' <<< "$result" || exit 1
if [[ $action == --observe || $action == --auto ]]; then
    tv_device shell pm grant --user "$user" "$pkg" android.permission.DUMP
fi
if [[ $action == --auto ]]; then
    tv_device shell appops set --user "$user" "$pkg" SYSTEM_ALERT_WINDOW allow
fi
if [[ $action == --auto ]]; then
    echo "Open Raccord on the TV and choose Match frame rate."
    echo "To keep matching after a restart, turn on Start at boot."
else
    echo "Open Raccord on the TV."
fi
echo "You can turn off USB or wireless debugging. The permissions stay in place."
echo "To revoke access, reconnect your TV and run bash setup-tv.sh $serial --revoke"
