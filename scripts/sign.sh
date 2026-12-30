#!/usr/bin/env bash
# One local identity per app. No passwords in the command line or in the output directory.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-"$HOME/Android"}
BT="$SDK/build-tools/${BUILD_TOOLS:-36.0.0}"
src=$1
dest=$2
id=$3
[[ "$id" =~ ^[a-zA-Z0-9._-]+$ && "$src" != "$dest" ]]
mkdir -p .work/signing "$(dirname "$dest")"
key=".work/signing/$id.p12"
pass=".work/signing/$id.password"
if [[ ! -f "$key" ]]; then
    openssl rand -hex 32 > "$pass"
    keytool -genkeypair -storetype PKCS12 -keystore "$key" -storepass:file "$pass" \
        -alias cadence -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Raccord Local"
fi
scratch=$(mktemp -d .work/signing/build.XXXXXX)
trap 'rm -r -- "$scratch"' EXIT
"$BT/zipalign" -f -P 16 4 "$src" "$scratch/aligned.apk"
"$BT/apksigner" sign --ks "$key" --ks-pass "file:$pass" --v4-signing-enabled false \
    --out "$scratch/signed.apk" "$scratch/aligned.apk"
"$BT/apksigner" verify --verbose "$scratch/signed.apk" > ".work/signing/$id.verify.log" 2>&1 || {
    tail -25 ".work/signing/$id.verify.log" >&2
    exit 1
}
grep -E '^(Verifies|Verified using v[23] scheme|Number of signers)' ".work/signing/$id.verify.log"
"$BT/zipalign" -c -P 16 4 "$scratch/signed.apk"
mv "$scratch/signed.apk" "$dest"
echo "$dest"
