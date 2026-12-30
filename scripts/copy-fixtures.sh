#!/usr/bin/env bash
# Synthetic players for isolated AVDs. These packages must never be shipped.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
out="$PWD/.work/copy-test"
if [[ ! -s .work/fixture/dex/classes.dex ]]; then scripts/fixture.sh; fi
mkdir -p "$out"/{tools,res/drawable-xhdpi}
javac --release 11 -d "$out/tools" companion/src/engine/java/dev/cadence/copy/{PlayerApp,Words}.java scripts/MakeBanners.java
java -Djava.awt.headless=true -cp "$out/tools" MakeBanners "$out/res/drawable-xhdpi" --fixture
"$BT/aapt2" compile --dir "$out/res" -o "$out/banner.zip"
for pkg in com.amazon.amazonvideo.livingroom com.netflix.ninja com.disney.disneyplus; do
    for code in 700 701; do
        sed -e "s/test.package.id/$pkg/g" -e 's@<application @<application android:banner="\@drawable/test_tile" @' \
            -e "s/versionCode=\"700\"/versionCode=\"$code\"/" -e "s/0.7-lab/0.7${code#70}-lab/" \
            -e 's/0.70-lab/0.7-lab/' tests/fixture/AndroidManifest.xml > "$out/AndroidManifest.xml"
        "$BT/aapt2" link -I "$LIB" --manifest "$out/AndroidManifest.xml" -A .work/fixture/assets \
            -0 mp4 -o "$out/unsigned.apk" .work/fixture/resources.zip "$out/banner.zip"
        (cd .work/fixture/dex && zip -q -0 "$out/unsigned.apk" classes.dex)
        scripts/sign.sh "$out/unsigned.apk" "$out/$pkg-$code.apk" windowlab
    done
done
