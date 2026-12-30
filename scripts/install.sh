#!/bin/sh
# The final call runs only after the whole function has arrived over the pipe.
install_raccord() (
    set -eu
    umask 077
    base=https://github.com/moukrea/Raccord/releases/latest/download
    if ! command -v adb >/dev/null 2>&1; then
        printf '%s\n' 'Install Android SDK Platform-Tools first and put adb on your PATH.' \
            'https://developer.android.com/tools/releases/platform-tools' \
            'Or download raccord.zip and put platform-tools next to setup-tv.sh.' >&2
        exit 1
    fi
    if [ "$#" -eq 0 ]; then
        set -- --guide
        if ! (true </dev/tty) 2>/dev/null; then
            echo "Open an interactive terminal or run the downloaded script with SERIAL and a setup mode." >&2
            exit 2
        fi
    fi
    folder=$(mktemp -d "${TMPDIR:-/tmp}/raccord.XXXXXXXX")
    trap 'rm -r -- "$folder"' EXIT
    trap 'exit 1' HUP INT TERM
    printf '%s\n' 'Downloading Raccord from GitHub…'
    for name in SHA256SUMS setup-tv.sh raccord.apk; do
        curl --fail --silent --show-error --location --retry 3 --proto '=https' --proto-redir '=https' \
            --output "$folder/$name" "$base/$name"
    done
    for name in setup-tv.sh raccord.apk; do
        expected=$(awk -v file="$name" '$2==file{print $1}' "$folder/SHA256SUMS")
        if command -v sha256sum >/dev/null 2>&1; then actual=$(sha256sum "$folder/$name")
        else actual=$(shasum -a 256 "$folder/$name"); fi
        if [ "${#expected}" != 64 ] || [ "${actual%% *}" != "$expected" ]; then
            echo "Checksum mismatch for $name. No installation attempted." >&2
            exit 1
        fi
    done
    if [ "$1" = --guide ]; then
        bash "$folder/setup-tv.sh" "$@" </dev/tty
    else
        bash "$folder/setup-tv.sh" "$@"
    fi
)
install_raccord "$@"
