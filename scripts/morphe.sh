#!/usr/bin/env bash
# Morphe Desktop CLI. No installation, signing keys or Android device required to list a bundle.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
stamp=3da858a137836cf0c98499183320d8689a4df90c7fc62e560156ff6c9d4b54bd
jar="$ROOT/.work/morphe.jar"
umask 077
mkdir -p "$ROOT/.work"
if [[ ! -s "$jar" ]]; then
    curl -fsSL --retry 2 -o "$jar.tmp" \
      https://github.com/MorpheApp/morphe-desktop/releases/download/v2.9.0/morphe-desktop-2.9.0-all.jar
    echo "$stamp  $jar.tmp" | sha256sum --check --status
    mv "$jar.tmp" "$jar"
fi
echo "$stamp  $jar" | sha256sum --check --status || { echo "Morphe Desktop 2.9.0 hash mismatch" >&2; exit 1; }
if [[ ${1:-} == --prepare ]]; then exit 0; fi
exec java -Xmx"${MORPHE_HEAP:-1g}" -XX:ActiveProcessorCount=2 -jar "$jar" "$@"
