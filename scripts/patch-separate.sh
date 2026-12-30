#!/usr/bin/env bash
# Build a signed standalone copy with the official app still installed. No Android device is contacted.
set -euo pipefail
umask 077
root=$(cd "$(dirname "$0")/.." && pwd)
reuse=false
if [[ ${1:-} == --from-local ]]; then reuse=true; shift; fi
if [[ $# -lt 1 ]]; then
    echo "Usage: $0 original.apk|xapk [...]  ou  $0 --from-local local/com.*-raccord.apk" >&2
    exit 2
fi
inputs=()
for f in "$@"; do inputs+=("$(realpath "$f")"); done
cd "$root"
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
python3 scripts/copy-deps.py
out="$root/local/separees"
mkdir -p "$out" .work/check
temp=$(mktemp -d .work/copy.XXXXXXXX)
trap 'rm -r -- "$temp"' EXIT
cp="$temp:.work/copy-libs/ARSCLib-07bc67108b.jar:.work/copy-libs/libs.jar"
javac -cp "$cp" -d "$temp" companion/src/engine/java/dev/cadence/copy/*.java \
    scripts/{CheckSigners,MakeBanners,CopyTool,AuditDex}.java
java -Djava.awt.headless=true -cp "$cp" MakeBanners "$temp/tiles"
for source in "${inputs[@]}"; do
    if "$reuse"; then
        [[ "$source" == "$root"/local/com.*-raccord.apk ]] || exit 2
        file=$source
    else
        read -r pkg _ <<< "$(java -cp "$cp" CheckSigners "$source" "$temp")"
        scripts/patch-local.sh "$source"
        version=$(python3 -c 'import json,re,sys; print(re.sub(r"[^A-Za-z0-9.+_-]+","-",json.load(open(sys.argv[1]))["packageVersion"]))' ".work/check/$pkg.json")
        file="$root/local/$pkg-$version-raccord.apk"
    fi
    pkg=$("$BT/aapt2" dump packagename "$file")
    case "$pkg" in
        com.amazon.amazonvideo.livingroom) suffix=prime ;;
        com.disney.disneyplus) suffix=disney ;;
        *) echo "Lecteur non pris en charge." >&2; exit 1 ;;
    esac
    # Accept only the verified original-package build signed by this workstation.
    key=".work/signing/$pkg"
    sha=$(keytool -exportcert -alias cadence -keystore "$key.p12" -storepass:file "$key.password" | sha256sum | cut -d' ' -f1)
    "$BT/apksigner" verify --print-certs "$file" > "$temp/verify.log" 2>&1
    grep -Fxq "Signer #1 certificate SHA-256 digest: $sha" "$temp/verify.log" || {
        echo "Signature locale inattendue." >&2; exit 1;
    }
    java -cp "$cp" dev.cadence.copy.CopyTool morphe "$pkg" "$temp/tiles" "$file" "$temp/new.apk"
    dest="$out/$(basename "$file" -raccord.apk)-copie.apk"
    scripts/sign.sh "$temp/new.apk" "$temp/signed.apk" "dev.cadence.alt.$suffix"
    python3 scripts/audit-copy.py "$temp/tiles" "$temp" "$temp/signed.apk" "$file"
    mv "$temp/signed.apk" "$dest"
    (
        cd "$out"
        sha256sum ./com.*-copie.apk > .sums
        mv .sums SHA256SUMS
    )
    echo "$dest"
done
