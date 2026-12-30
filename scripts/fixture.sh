#!/usr/bin/env bash
# Builds only local test packages. Never install these APKs on a real TV.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
OUT="$PWD/.work/fixture"
mkdir -p "$OUT"/{classes,dex,assets}
for pair in 23976:24000/1001 24:24 25:25 29970:30000/1001 50:50 59940:60000/1001; do
    dest="$OUT/assets/${pair%:*}.mp4"
    if [[ ! -s "$dest" ]]; then
        ffmpeg -y -v error -f lavfi -i "testsrc2=size=480x270:rate=${pair#*:}:duration=14" \
            -c:v "${H264_ENCODER:-libopenh264}" -threads 1 -bf 0 -b:v 500k -g 24 -pix_fmt yuv420p -an "$dest"
    fi
done
javac --release 11 -cp "$LIB" -d "$OUT/classes" tests/fixture/src/lab/cadence/Player.java
"$BT/d8" --min-api 26 --lib "$LIB" --output "$OUT/dex" "$OUT"/classes/lab/cadence/*.class
"$BT/aapt2" compile --dir tests/fixture/res -o "$OUT/resources.zip"
for pkg in com.netflix.ninja com.amazon.amazonvideo.livingroom com.disney.disneyplus; do
    sed "s/test.package.id/$pkg/g" tests/fixture/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
    "$BT/aapt2" link -I "$LIB" --manifest "$OUT/AndroidManifest.xml" -A "$OUT/assets" \
        -0 mp4 -o "$OUT/$pkg.apk" "$OUT/resources.zip"
    (cd "$OUT/dex" && zip -q -0 "$OUT/$pkg.apk" classes.dex)
done
