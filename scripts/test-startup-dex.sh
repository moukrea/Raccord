#!/usr/bin/env bash
# Exercise both patch paths with a second, inert DEX on a disposable APK. No device.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
version=$(awk '$1 == "version" {print $3}' gradle.properties)
bundle="${1:-patches/build/libs/patches-$version.mpp}"
scripts/morphe.sh --prepare
python3 scripts/copy-deps.py
input=.work/fixture/com.amazon.amazonvideo.livingroom.apk
[[ -s $input ]] || scripts/fixture.sh
tmp=$(mktemp -d "$PWD/.work/startup-dex.XXXXXXXX")
trap 'rm -rf -- "$tmp"' EXIT
src=companion/src/engine/java/dev/cadence/copy
cp="$tmp:$PWD/.work/copy-libs/libs.jar:$PWD/.work/morphe.jar"
javac -cp "$cp" -d "$tmp" "$src"/{Words,VideoDex}.java tests/java/dev/cadence/copy/StartupDexTests.java
scripts/extension-dex.sh "$tmp/observer.dex"
# Morphe Desktop ships its own dexlib. Use its assembler in a separate JVM.
java -cp "$tmp:$PWD/.work/morphe.jar" dev.cadence.copy.StartupDexTests fixture "$tmp"
java -cp "$cp" dev.cadence.copy.StartupDexTests tv "$tmp"
cp "$input" "$tmp/input.apk"
(cd "$tmp" && zip -q -0 input.apk classes2.dex)
scripts/morphe.sh patch -p "$bundle" --validate --save-original OFF \
    -r "$tmp/output.json" -o "$tmp/patched.apk" "$tmp/input.apk" > "$tmp/patch.log" 2>&1 ||
    { tail -45 "$tmp/patch.log"; exit 1; }
java -cp "$cp" dev.cadence.copy.StartupDexTests morphe "$tmp"
