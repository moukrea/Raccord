#!/usr/bin/env bash
# Compile the observer from the same Java sources as the Morphe extension, without Gradle tooling classes.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
mkdir -p .work "$(dirname "$1")"
build=$(mktemp -d .work/extension.XXXXXXXX)
trap 'rm -r -- "$build"' EXIT
mkdir "$build"/{classes,dex}
javac --release 11 -cp "$LIB" -d "$build/classes" shared/src/main/java/dev/cadence/{android,core}/*.java \
    extensions/extension/src/main/java/dev/cadence/tv/*.java
jar cf "$build/code.jar" -C "$build/classes" .
"$BT/d8" --min-api 26 --release --lib "$LIB" --output "$build/dex" "$build/code.jar"
"$BT/dexdump" "$build/dex/classes.dex" > "$build/classes.txt"
grep -q "Class descriptor  : 'Ldev/cadence/tv/Playback;'" "$build/classes.txt"
if grep 'Class descriptor' "$build/classes.txt" | grep -v " 'Ldev/cadence/"; then exit 1; fi
cp "$build/dex/classes.dex" "$1"
