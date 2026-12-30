#!/usr/bin/env bash
# Accept local vendor packages. No ADB calls. Never replace the original input file.
set -euo pipefail
umask 077
filter=${PRIME_FILTER:-0}
[[ "$filter" == 0 || "$filter" == 1 ]] || { echo "PRIME_FILTER doit valoir 0 ou 1." >&2; exit 2; }
if [[ $# -lt 1 ]]; then echo "Usage: [PRIME_FILTER=1] $0 original.apk [autre.xapk …]" >&2; exit 2; fi
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
version=$(awk '$1 == "version" {print $3}' "$ROOT/gradle.properties")
bundle=${BUNDLE:-$ROOT/patches/build/libs/patches-$version.mpp}
if [[ ! -f "$bundle" && -f "$ROOT/dist/raccord.mpp" ]]; then bundle="$ROOT/dist/raccord.mpp"; fi
[[ -s "$bundle" ]] || { echo "Compiler le bundle ou préciser BUNDLE=... avant de lancer ce script." >&2; exit 1; }
scratch="$ROOT/.work/check"
mkdir -p "$scratch" "$ROOT/local"
"$ROOT/scripts/morphe.sh" --prepare
jar="$ROOT/.work/morphe.jar"
javac -cp "$BT/lib/apksigner.jar:$jar" -d "$scratch" "$ROOT/scripts/CheckSigners.java" "$ROOT/scripts/CheckBundle.java"
java -cp "$scratch:$jar" CheckBundle "$bundle" "$ROOT/morphe-signing.pub"
for input in "$@"; do
    src=$(realpath "$input")
    identity=$(java -Xmx384m -cp "$scratch:$BT/lib/apksigner.jar" CheckSigners "$src" "$scratch")
    read -r pkg parts <<< "$identity"
    echo "$pkg · signature vérifiée sur $parts APK"
    report="$scratch/$pkg.json"
    apk="$scratch/$pkg-unsigned.apk"
    log="$scratch/$pkg.log"
    options=()
    if [[ $filter == 1 && $pkg == com.amazon.amazonvideo.livingroom ]]; then
        options=(--enable "Hide paid Prime Video offers")
    fi
    "$ROOT/scripts/morphe.sh" patch --save-original OFF --unsigned --validate --verify-with-sdk="$SDK" \
        -p "$bundle" "${options[@]}" -r "$report" -o "$apk" "$src" > "$log" 2>&1 || { tail -60 "$log"; exit 1; }
    grep 'Raccord —' "$log"
    # SDK checks run before local signing. Reject unexpected verification warnings.
    if grep 'SDK DEX Verification warning:' "$log" | grep -v 'apksigner failed on rebuilt.apk'; then
        echo "Échec de la validation des DEX." >&2
        exit 1
    fi
    version=$(python3 - "$report" "$pkg" "$filter" <<'PY'
import json,re,sys
report=json.load(open(sys.argv[1]))
expected=['Match video frame rate']
if sys.argv[2]=='com.amazon.amazonvideo.livingroom' and sys.argv[3]=='1':
    expected.append('Hide paid Prime Video offers')
if not report['success'] or report['packageName']!=sys.argv[2] or sorted(report['appliedPatches'])!=sorted(expected):
    raise SystemExit("Rapport Morphe inattendu")
print(re.sub(r'[^A-Za-z0-9.+_-]+', '-',report['packageVersion']))
PY
)
    dest="$ROOT/local/$pkg-$version-raccord.apk"
    [[ "$src" != "$dest" ]]
    candidate="$scratch/$pkg-signed.apk"
    "$ROOT/scripts/sign.sh" "$apk" "$candidate" "$pkg"
    python3 "$ROOT/scripts/audit.py" "$src" "$candidate"
    mv "$candidate" "$dest"
    rm -- "$apk"
    sha256sum "$dest"
    (
        cd "$ROOT/local"
        checks=$(mktemp .sums.XXXXXX)
        trap 'rm -- "$checks"' EXIT
        sha256sum ./com.*-raccord.apk > "$checks"
        mv "$checks" SHA256SUMS
        trap - EXIT
    )
done
