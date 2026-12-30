#!/usr/bin/env bash
# Negative integration tests, using only our own player and a dummy class.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
version=$(awk '$1 == "version" {print $3}' gradle.properties)
bundle="${1:-patches/build/libs/patches-$version.mpp}"
out="$PWD/.work/guards"
mkdir -p "$out/dex"
[[ -s .work/patched/com.disney.disneyplus.apk ]] || scripts/test-morphe.sh "$bundle"

reject_case() {
    local label=$1 expected=$2 apk=$3
    if scripts/morphe.sh patch --unsigned --validate --save-original OFF -p "$bundle" \
        -r "$out/$label.json" -o "$out/$label-out.apk" "$apk" > "$out/$label.log" 2>&1; then
        echo "Unexpected acceptance of $label" >&2
        exit 1
    fi
    grep -iFq "$expected" "$out/$label.log" || { tail -16 "$out/$label.log"; exit 1; }
    echo "PASS — $label"
}
reject_case duplicate "Already patched" .work/patched/com.disney.disneyplus.apk
for label in mobile missing; do
    sed 's/test.package.id/com.disney.disneyplus/g' tests/fixture/AndroidManifest.xml > "$out/AndroidManifest.xml"
    if [[ $label == mobile ]]; then
        sed -i -e '/android.software.leanback/d' -e 's/LEANBACK_LAUNCHER/LAUNCHER/' "$out/AndroidManifest.xml"
        cp .work/fixture/dex/classes.dex "$out/dex/classes.dex"
    else
        printf '%s\n' 'package lab.cadence; public final class Player extends android.app.Activity {}' > "$out/Player.java"
        javac --release 11 -cp "$LIB" -d "$out" "$out/Player.java"
        "$BT/d8" --min-api 26 --lib "$LIB" --output "$out/dex" "$out/lab/cadence/Player.class"
    fi
    "$BT/aapt2" link -I "$LIB" --manifest "$out/AndroidManifest.xml" -o "$out/$label.apk" .work/fixture/resources.zip
    (cd "$out/dex" && zip -q -0 "$out/$label.apk" classes.dex)
done
reject_case mobile "A TV build with a Leanback launcher" "$out/mobile.apk"
reject_case missing "No usable Java video path" "$out/missing.apk"
# Netflix is an observation target only, including when a patch is expressly selected.
if grep -Fq 'com.netflix.ninja' patches-list.json; then echo "Unexpected Netflix patch metadata" >&2; exit 1; fi
if [[ ! -s .work/fixture/com.netflix.ninja.apk ]]; then scripts/fixture.sh; fi
rm -f -- "$out/netflix.json"
if scripts/morphe.sh patch --unsigned --validate --save-original OFF -p "$bundle" \
        -e "Match video frame rate" -r "$out/netflix.json" -o "$out/netflix-out.apk" \
        .work/fixture/com.netflix.ninja.apk > "$out/netflix.log" 2>&1; then
    python3 - "$out/netflix.json" <<'PY'
import json,sys
report=json.load(open(sys.argv[1]))
assert report['appliedPatches']==[],report
PY
else
    grep -Ei 'unsupported package|no .*patch|incompatible|compatible|not applicable|not supported' "$out/netflix.log" >/dev/null || { tail -14 "$out/netflix.log"; exit 1; }
fi
echo "PASS — Netflix ne reçoit aucun patch"
