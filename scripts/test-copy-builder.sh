#!/usr/bin/env bash
# End-to-end file tests on this computer only. Test credentials never enter the release tree.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
src=companion/src/engine/java/dev/cadence/copy
player=com.amazon.amazonvideo.livingroom
fixtures=.work/copy-test
original="$fixtures/$player-700.apk"
mkdir -p .work
temp=$(mktemp -d .work/test-copy.XXXXXXXX)
trap 'rm -r -- "$temp"' EXIT
[[ -s $original ]] || scripts/copy-fixtures.sh
python3 scripts/copy-deps.py
cp="$temp/classes:.work/copy-libs/ARSCLib-07bc67108b.jar:.work/copy-libs/libs.jar"
javac -cp "$cp" -d "$temp/classes" "$src"/*.java scripts/{CopyTool,MakeBanners,AuditDex}.java tests/java/dev/cadence/copy/PatchOutputTests.java
java -cp "$cp" dev.cadence.copy.PatchOutputTests "$temp"
java -Djava.awt.headless=true -cp "$cp" MakeBanners "$temp/tiles"
scripts/extension-dex.sh "$temp/observer.dex"
scripts/sign.sh "$original" "$temp/other.apk" copytest > /dev/null
assemble() {
    local output=$1
    shift
    java -Xmx192m -cp "$cp" dev.cadence.copy.CopyTool installed "$player" "$temp/tiles" \
        "$temp/observer.dex" "$temp/$output" .work/signing/copytest "$@"
}
reject() {
    local label=$1 expected=$2
    shift 2
    if assemble "$label" "$@" > "$temp/$label.log" 2>&1; then
        echo "Unexpected acceptance of $label" >&2
        exit 1
    fi
    grep -F "$expected" "$temp/$label.log" >/dev/null || { tail -12 "$temp/$label.log"; exit 1; }
    echo "PASS — rejected $label"
}
player=com.netflix.ninja
reject netflix "Unsupported TV app" "$fixtures/com.netflix.ninja-700.apk"
player=com.amazon.amazonvideo.livingroom
reject test-signer-in-production "Missing, invalid or unknown signature" "$original"
stamp=$(keytool -exportcert -alias cadence -keystore .work/signing/windowlab.p12 \
    -storepass:file .work/signing/windowlab.password | sha256sum | cut -d' ' -f1)
[[ $stamp =~ ^[0-9a-f]{64}$ ]]
sed -E "s/[0-9a-f]{64}/$stamp/g" "$src/PlayerApp.java" > "$temp/PlayerApp.java"
javac --release 11 -cp "$cp" -d "$temp/classes" "$temp/PlayerApp.java"
reject wrong-package "Unexpected source package" "$fixtures/com.disney.disneyplus-700.apk"
reject wrong-signer "Missing, invalid or unknown signature" "$temp/other.apk"
reject foreign-split "Missing, invalid or unknown signature" "$original" "$temp/other.apk"
reject duplicate-base "Missing, misplaced or duplicate split" "$original" "$original"
for code in 700 701; do
    source="$fixtures/$player-$code.apk"
    assemble "$code" "$source"
    copy="$temp/$code/base.apk"
    "$BT/apksigner" verify --print-certs "$copy" | grep 'certificate SHA-256' > "$temp/key$code"
    "$BT/aapt2" dump badging "$copy" | grep -F "package: name='dev.cadence.alt.prime' versionCode='$code'" >/dev/null
    python3 scripts/audit-copy.py "$temp/tiles" "$temp/classes" "$copy" "$source"
done
cmp "$temp/key700" "$temp/key701"
echo "PASS — two versions, verified calls and stable signature"
