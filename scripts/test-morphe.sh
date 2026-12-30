#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
version=$(awk '$1 == "version" {print $3}' gradle.properties)
bundle="${1:-patches/build/libs/patches-$version.mpp}"
mkdir -p .work/patched
scripts/morphe.sh --prepare
javac -cp .work/morphe.jar -d .work/patched scripts/CheckBundle.java
java -cp .work/patched:.work/morphe.jar CheckBundle "$bundle" morphe-signing.pub
if [[ ! -s .work/fixture/com.disney.disneyplus.apk ]]; then scripts/fixture.sh; fi
for app in com.amazon.amazonvideo.livingroom com.disney.disneyplus; do
    out=".work/patched/$app"
    scripts/morphe.sh patch -p "$bundle" --validate --save-original OFF \
        -r "$out.json" -o "$out.apk" ".work/fixture/$app.apk" > "$out.log" 2>&1 || { tail -65 "$out.log"; exit 1; }
    grep -F 'Raccord —' "$out.log"
    "${ANDROID_HOME:-$HOME/Android}/build-tools/${BUILD_TOOLS:-36.0.0}/apksigner" verify "$out.apk"
    if "${ANDROID_HOME:-$HOME/Android}/build-tools/${BUILD_TOOLS:-36.0.0}/aapt2" dump xmltree "$out.apk" --file AndroidManifest.xml | grep -F 'dev.cadence.tv.catalogue' >/dev/null; then
        echo "Catalogue patch must stay opt-in" >&2
        exit 1
    fi
done
app=com.amazon.amazonvideo.livingroom
out=".work/patched/$app-filter"
scripts/morphe.sh patch -p "$bundle" -e "Hide paid Prime Video offers" --validate --save-original OFF \
    -r "$out.json" -o "$out.apk" ".work/fixture/$app.apk" > "$out.log" 2>&1 || { tail -65 "$out.log"; exit 1; }
grep -F 'Raccord — Prime catalogue ON' "$out.log"
"${ANDROID_HOME:-$HOME/Android}/build-tools/${BUILD_TOOLS:-36.0.0}/aapt2" dump xmltree "$out.apk" --file AndroidManifest.xml | grep -F 'dev.cadence.tv.catalogue' >/dev/null
python3 - "$out.json" <<'PY'
import json,sys
report=json.load(open(sys.argv[1]))
assert report['success'] and sorted(report['appliedPatches'])==['Hide paid Prime Video offers','Match video frame rate']
print("PASS — filtre Prime en option")
PY
