#!/usr/bin/env bash
# The signing job receives only the two unsigned APKs, MPP and patch index, after CI.
set +x
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?}" "${RUNNER_TEMP:?}" "${RELEASE_CERT_SHA256:?}"
: "${ANDROID_KEYSTORE_BASE64:?}" "${ANDROID_KEYSTORE_PASSWORD:?}" "${MORPHE_SIGNING_KEY:?}"
# Keep each secret out of the environment of unrelated commands.
export -n ANDROID_KEYSTORE_BASE64 ANDROID_KEYSTORE_PASSWORD MORPHE_SIGNING_KEY
temp=$(mktemp -d "$RUNNER_TEMP/sign.XXXXXXXX")
trap 'rm -rf -- "$temp"' EXIT
tools="$ANDROID_HOME/build-tools/${BUILD_TOOLS:-36.0.0}"
version=$(awk '$1 == "version" {print $3}' gradle.properties)
[[ $version =~ ^[0-9]+[.][0-9]+[.][0-9]+$ ]]
bundle="patches/build/libs/patches-$version.mpp"
mkdir -p companion/build morphe/build patches/build/libs
printf '%s' "$ANDROID_KEYSTORE_BASE64" | base64 --decode > "$temp/android.p12"
printf '%s' "$ANDROID_KEYSTORE_PASSWORD" > "$temp/password"
unset ANDROID_KEYSTORE_BASE64 ANDROID_KEYSTORE_PASSWORD
for name in raccord.apk raccord-morphe.apk; do
    "$tools/zipalign" -f -P 16 4 "out/unsigned/$name" "$temp/aligned.apk"
    "$tools/apksigner" sign --ks "$temp/android.p12" --ks-pass "file:$temp/password" \
        --v4-signing-enabled false --out "$temp/$name" "$temp/aligned.apk"
    actual=$("$tools/apksigner" verify --print-certs "$temp/$name" | sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p')
    [[ $actual == "$RELEASE_CERT_SHA256" ]]
done
cp out/unsigned/raccord.mpp "$temp/release.mpp"
MORPHE_SIGNING_KEY="$MORPHE_SIGNING_KEY" java -cp .work/check:.work/morphe.jar \
    SignBundle release "$temp/release.mpp" morphe-signing.pub
unset MORPHE_SIGNING_KEY
cp "$temp/raccord.apk" companion/build/
cp "$temp/raccord-morphe.apk" morphe/build/
cp "$temp/release.mpp" "$bundle"
cp out/unsigned/patches-list.json patches-list.json
