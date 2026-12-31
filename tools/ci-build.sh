#!/usr/bin/env bash
# Only a clean CI checkout can produce test-signed candidates. Never replace local keys.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ ! -e morphe-signing.key && ! -d .work/signing && ! -e out/unsigned && ! -e dist ]] ||
    { echo "Use a fresh checkout with no local signatures or previous build." >&2; exit 2; }
mkdir -p out/unsigned out/lab .work/check
version=$(awk '$1 == "version" {print $3}' gradle.properties)
bundle="patches/build/libs/patches-$version.mpp"
echo "621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8  gradle/wrapper/gradle-wrapper.jar" | sha256sum --check
scripts/morphe.sh --prepare
./gradlew --no-daemon buildAndroid :patches:generatePatchesList
cp "$bundle" out/unsigned/raccord.mpp
cp patches-list.json out/unsigned
UNSIGNED_APK="$PWD/out/unsigned/raccord.apk" scripts/companion.sh
UNSIGNED_MODULE="$PWD/out/unsigned/raccord-morphe.apk" scripts/module.sh --lab
scripts/companion.sh update-lab
cp .work/update-test/before.apk out/lab/update-test.apk
javac -cp .work/morphe.jar -d .work/check tools/SignBundle.java
java -cp .work/check:.work/morphe.jar SignBundle trial "$bundle" .work/check/trial.pub
# Use the trial public key only in this throwaway checkout and its trial package.
cp morphe-signing.pub .work/check/original.pub
trap 'cp .work/check/original.pub morphe-signing.pub' EXIT
cp .work/check/trial.pub morphe-signing.pub
scripts/fixture.sh
scripts/copy-fixtures.sh
scripts/companion.sh copy-lab
scripts/test-copy-builder.sh
scripts/test-morphe.sh
scripts/test-startup-dex.sh
scripts/test-guards.sh
python3 scripts/package.py
python3 tools/check-package.py dist
python3 scripts/test-guide.py dist
# The lab artifact is for the isolated TV job only. It never enters the release job.
for id in com.amazon.amazonvideo.livingroom com.disney.disneyplus com.netflix.ninja; do
    cp ".work/copy-test/$id-700.apk" out/lab/
    if [[ $id != com.netflix.ninja ]]; then cp ".work/patched/$id.apk" out/lab/; fi
done
cp .work/copy-test/lab.apk out/lab/manager-lab.apk
cp .work/copy-test/com.amazon.amazonvideo.livingroom-701.apk out/lab/
cp dist/raccord.zip out/lab/
