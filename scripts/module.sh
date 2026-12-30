#!/usr/bin/env bash
# The GPL service has its own Linux UID and contains no Raccord manager code or signing keys.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
export ANDROID_HOME=${ANDROID_HOME:-"$HOME/Android"}
bt="$ANDROID_HOME/build-tools/${BUILD_TOOLS:-36.0.0}"
lib="$ANDROID_HOME/platforms/android-35/android.jar"
case ${1:-} in
    "") ./gradlew --no-daemon -p morphe moduleInputs ;;
    --lab) ./gradlew --no-daemon -p morphe moduleInputs labPatch ;;
    *) echo "Use scripts/module.sh [--lab]" >&2; exit 2 ;;
esac
out="$PWD/morphe/build"
work=$(mktemp -d "$out/prepare.XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
# The SDK 36 D8 predates Kotlin 2.4 metadata. Pin a compiler that understands the patcher.
d8="$out/r8-9.6.3.jar"
check=1b6a1ae2e088c7821256c71e1e5df7b0d0b1e4ed397bede779bfe116754895ac
if [[ ! -s "$d8" ]]; then
    curl -qfsSL --proto '=https' --proto-redir '=https' --retry 2 -o "$work/d8.jar" \
        https://dl.google.com/dl/android/maven2/com/android/tools/r8/9.6.3/r8-9.6.3.jar
    echo "$check  $work/d8.jar" | sha256sum --check --status
    mv "$work/d8.jar" "$d8"
fi
echo "$check  $d8" | sha256sum --check --status
compiler=(java -Xmx2048m -cp "$d8" com.android.tools.r8.D8 --min-api 26 --release --lib "$lib")
mkdir -p "$work"/{dex,res/drawable,resources}
cp companion/src/main/res/drawable/icon.xml "$work/res/drawable/"
python3 scripts/module-libs.py "$work"
cp morphe/{LICENSE,NOTICE,dependencies.txt} companion/src/main/notices/ARSCLib.txt "$work/assets/notices/"
cp morphe/notices/*.txt "$work/assets/notices/"
id=$(sha256sum "$work/runtime.jar" "$d8" "$lib" | cut -d' ' -f1 | sha256sum | cut -d' ' -f1)
cached="$out/runtime-$id"
if [[ ! -s "$cached/classes.dex" || ! -s "$cached/checks" ]] || ! (cd "$cached" && sha256sum --status -c checks); then
    mkdir "$work/runtime"
    "${compiler[@]}" --output "$work/runtime" "$work/runtime.jar"
    mkdir -p "$cached"
    cp "$work/runtime"/classes*.dex "$cached/"
    (cd "$cached" && sha256sum classes*.dex > checks)
fi
"${compiler[@]}" --classpath "$work/runtime.jar" \
    --output "$work/dex" "$out/inputs/raccord-patch-service.jar"
index=2
for dex in "$cached"/classes*.dex; do
    cp "$dex" "$work/dex/classes$index.dex"
    index=$((index+1))
done
"$bt/aapt2" compile --dir "$work/res" -o "$work/res.zip"
"$bt/aapt2" link -I "$lib" --manifest morphe/AndroidManifest.xml -A "$work/assets" "$work/res.zip" -o "$work/unsigned.apk"
(cd "$work/dex" && zip -q "$work/unsigned.apk" classes*.dex)
(cd "$work/resources" && zip -qr "$work/unsigned.apk" app)
if [[ -n ${UNSIGNED_MODULE:-} ]]; then cp "$work/unsigned.apk" "$UNSIGNED_MODULE"; fi
scripts/sign.sh "$work/unsigned.apk" "$out/raccord-morphe.apk" cadence
if [[ ${1:-} == --lab ]]; then
    # The disposable patch never enters the service or either published application.
    mkdir "$work/trial"
    "${compiler[@]}" --classpath "$work/runtime.jar" --output "$work/trial" "$out/lab/fixture.jar"
    cp "$out/lab/fixture.jar" "$out/lab/fixture.mpp"
    (cd "$work/trial" && zip -q "$out/lab/fixture.mpp" classes.dex)
    javac -cp .work/morphe.jar -d "$work/trial" tools/SignBundle.java
    java -cp "$work/trial:.work/morphe.jar" SignBundle trial "$out/lab/fixture.mpp" "$work/trial/key.pub"
fi
