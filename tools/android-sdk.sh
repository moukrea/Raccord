#!/usr/bin/env bash
# GitHub-hosted Ubuntu. Avoid unnecessary downloads when the image already includes the SDK.
set -euo pipefail
: "${ANDROID_HOME:?}"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
mkdir -p .work
if [[ ! -x $ANDROID_HOME/build-tools/36.0.0/apksigner ]]; then sdkmanager 'build-tools;36.0.0'; fi
if [[ ! -f $ANDROID_HOME/platforms/android-35/android.jar ]]; then sdkmanager 'platforms;android-35'; fi
case "$1" in
    build)
        if [[ ! -f $ANDROID_HOME/platforms/android-37.0/android.jar ]]; then sdkmanager 'platforms;android-37.0'; fi
        ;;
    tv)
        if [[ ! -x $ANDROID_HOME/emulator/emulator ]]; then sdkmanager emulator; fi
        [[ -c /dev/kvm ]]
        if [[ ! -w /dev/kvm ]]; then
            [[ ${RUNNER_ENVIRONMENT:-} == github-hosted ]] || exit 2
            sudo setfacl -m "u:$(id -un):rw" /dev/kvm
        fi
        ;;
    sign) ;;
    *) exit 2 ;;
esac
