#!/usr/bin/env bash
# The normal edition includes the automatic observer and an offline, opt-in copy builder.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
LIB="$SDK/platforms/android-35/android.jar"
main=companion/src/main
profiles=companion/src/profiles
engine=companion/src/engine/java/dev/cadence/copy
out="$PWD/companion/build"
mkdir -p "$out" .work/signing
build=$(mktemp -d "$out/build.XXXXXX")
trap 'rm -r -- "$build"' EXIT
"$BT/aapt2" compile --dir "$main/res" -o "$build/common.zip"

# Cache third-party code separately. The app code and assets are built from source on every run.
libraries() {
    local id dest
    python3 scripts/copy-deps.py
    id=$(sha256sum .work/copy-libs/libs.jar "$BT/lib/d8.jar" "$LIB" | sha256sum | cut -d' ' -f1)
    dest="$out/libs-$id"
    if [[ ! -s "$dest/classes.dex" || ! -s "$dest/digest" ]] || ! (cd "$dest" && sha256sum --status -c digest); then
        mkdir -p "$build/libs" "$dest"
        "$BT/d8" --min-api 26 --release --lib "$LIB" --output "$build/libs" .work/copy-libs/libs.jar
        [[ ! -f "$build/libs/classes2.dex" ]] || { echo "A library needs another DEX file." >&2; exit 1; }
        cp "$build/libs/classes.dex" "$dest/classes.dex"
        (cd "$dest" && sha256sum classes.dex > digest)
    fi
    cp "$dest/classes.dex" "$build/libraries.dex"
}

case "${1:-main}" in
    main|all|copy-lab|update-lab) kind=${1:-main} ;;
    profiles|lab) kind=$1 ;;
    *) echo "Use main, copy-lab, update-lab, profiles or lab." >&2; exit 2 ;;
esac
display=shared/src/main/java/dev/cadence/android/DisplayModes.java
mkdir -p "$build"/{classes,dex}
archives=("$build/common.zip")
classpath="$LIB"
dexopts=()
if [[ $kind == profiles || $kind == lab ]]; then
    # Archived source edition, never included in the automatic release.
    manifest="$profiles/AndroidManifest.xml"
    mkdir -p .work/profiles
    dest="$PWD/.work/profiles/legacy.apk"
    sources=("$engine/Words.java" "$main"/java/dev/cadence/companion/{ModeOverlay,RateText,Targets}.java
             "$profiles"/java/dev/cadence/companion/*.java)
    "$BT/aapt2" compile --dir "$profiles/res" -o "$build/profiles.zip"
    archives+=("$build/profiles.zip")
    if [[ $kind == lab ]]; then
        display=tests/profiles/DisplayModes.java
        dest="$PWD/.work/profiles/lab.apk"
        sed -e 's/versionName="0.2.0"/versionName="0.2.0-lab"/' \
            -e 's/label="Cadence TV"/label="Cadence TV (test)"/g' "$manifest" > "$build/AndroidManifest.xml"
        manifest="$build/AndroidManifest.xml"
    fi
else
    libraries
    manifest="$main/AndroidManifest.xml"
    dest="$out/raccord.apk"
    classpath="$LIB:.work/copy-libs/libs.jar"
    dexopts=(--classpath .work/copy-libs/libs.jar)
    sources=("$main"/java/dev/cadence/companion/*.java "$engine"/{CopyArchive,CopyBuilder,ManifestEditor,PatchOutput,VideoDex,Words,TileComposer}.java)
    player="$engine/PlayerApp.java"
    if [[ $kind == copy-lab ]]; then
        # A separate, non-distributable build trusts only the disposable local fixture certificate.
        mkdir -p .work/copy-test
        dest="$PWD/.work/copy-test/lab.apk"
        stamp=$(keytool -exportcert -alias cadence -keystore .work/signing/windowlab.p12 \
            -storepass:file .work/signing/windowlab.password | sha256sum | cut -d' ' -f1)
        [[ $stamp =~ ^[0-9a-f]{64}$ ]]
        sed -E "s/[0-9a-f]{64}/$stamp/g" "$player" > "$build/PlayerApp.java"
        player="$build/PlayerApp.java"
        # Match the real module version exactly so the lab exercises signature and version checks.
        sed -e 's/label="Raccord"/label="Raccord (test)"/g' "$manifest" > "$build/AndroidManifest.xml"
        manifest="$build/AndroidManifest.xml"
    fi
    sources+=("$player")
    mkdir -p "$build"/{tools,assets}
    if [[ $kind == update-lab || $kind == copy-lab ]]; then
        # The production APK contains neither the fixture transport nor the embedded candidate.
        filtered=()
        for src in "${sources[@]}"; do
            if [[ $src != */ReleaseTransport.java ]]; then filtered+=("$src"); fi
        done
        sources=("${filtered[@]}")
    fi
    if [[ $kind == copy-lab ]]; then
        if [[ ! -s morphe/build/lab/fixture.mpp || ! -s morphe/build/raccord-morphe.apk ]]; then
            scripts/morphe.sh --prepare
            scripts/module.sh --lab
        fi
        mkdir -p "$build/assets/fixture"
        cp morphe/build/lab/fixture.mpp "$build/assets/fixture/bundle.bin"
        cp morphe/build/raccord-morphe.apk "$build/assets/fixture/module.bin"
        sources+=(tests/morphe/ReleaseTransport.java)
    elif [[ $kind == update-lab ]]; then
        sources+=(tests/update/ReleaseTransport.java)
        python3 tools/update-fixture.py "$build/assets/fixture" "$manifest" "$out/raccord.apk"
        dest="$PWD/.work/update-test/before.apk"
        sed -E -e 's/versionCode="[0-9]+"/versionCode="1"/' -e 's/versionName="[0-9.]+"/versionName="0.0.1"/' \
            -e 's/label="Raccord"/label="Raccord (update test)"/g' "$manifest" > "$build/AndroidManifest.xml"
        manifest="$build/AndroidManifest.xml"
    fi
    javac --release 11 -d "$build/tools" "$player" "$engine/Words.java" scripts/MakeBanners.java
    java -Djava.awt.headless=true -cp "$build/tools" MakeBanners "$build/assets/tiles"
    cp assets/tile-mask.png "$build/assets/tiles/"
    cp -R "$main/assets/." "$build/assets/"
    cp -R "$main/notices" "$build/assets/"
    cp LICENSE NOTICE "$build/assets/notices/"
    scripts/extension-dex.sh "$build/assets/cadence.mpe"
    archives+=(-A "$build/assets")
fi
"$BT/aapt2" link -I "$LIB" --manifest "$manifest" "${archives[@]}" -o "$build/unsigned.apk"
javac --release 11 -cp "$classpath" -d "$build/classes" shared/src/main/java/dev/cadence/core/*.java \
    "$display" "${sources[@]}"
jar cf "$build/code.jar" -C "$build/classes" .
"$BT/d8" --min-api 26 --release --lib "$LIB" "${dexopts[@]}" --output "$build/dex" "$build/code.jar"
if [[ -f "$build/libraries.dex" ]]; then
    [[ ! -e "$build/dex/classes2.dex" ]] || exit 1
    mv "$build/libraries.dex" "$build/dex/classes2.dex"
fi
(cd "$build/dex" && zip -q -0 "$build/unsigned.apk" classes*.dex)
if [[ $kind == main && -n ${UNSIGNED_APK:-} ]]; then
    cp "$build/unsigned.apk" "$UNSIGNED_APK"
fi
scripts/sign.sh "$build/unsigned.apk" "$dest" cadence
