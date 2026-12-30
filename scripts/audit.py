#!/usr/bin/env python3
"""Compare the merged APK to all local publisher splits, then audit final observer call sites."""

import hashlib
import io
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
BUILD = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android")) / "build-tools" / os.environ.get(
    "BUILD_TOOLS", "36.0.0"
)
JAR = ROOT / ".work/morphe.jar"
CHECK = ROOT / ".work/check"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def dump(*args):
    return subprocess.check_output([BUILD / "aapt2", "dump", *args], text=True)


def info(path):
    identity = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'",
                         dump("badging", path))
    require(identity, f"Unknown identity in {path}")
    return identity.groups(), set(dump("permissions", path).splitlines())


def native_libs(apk):
    libs = {}
    for entry in apk.infolist():
        if entry.filename.startswith("lib/") and entry.filename.endswith(".so"):
            require(entry.filename not in libs, "Duplicate library")
            with apk.open(entry) as src:
                libs[entry.filename] = hashlib.file_digest(src, "sha256").hexdigest()
    return libs


def original(path, package):
    with ZipFile(path) as archive:
        if "AndroidManifest.xml" in archive.namelist():
            return info(path), native_libs(archive)
        libs = {}
        base = None
        for entry in archive.infolist():
            if not entry.filename.endswith(".apk"):
                continue
            data = archive.read(entry)
            with ZipFile(io.BytesIO(data)) as split:
                for name, digest in native_libs(split).items():
                    require(libs.setdefault(name, digest) == digest, "Ambiguous native content")
                if Path(entry.filename).name in ("base.apk", package + ".apk") or "classes.dex" in split.namelist():
                    with tempfile.NamedTemporaryFile(dir=CHECK, suffix=".apk") as part:
                        part.write(data)
                        part.flush()
                        if " split='" not in dump("badging", part.name).splitlines()[0]:
                            require(base is None, "Multiple base APKs")
                            base = info(part.name)
        require(base, "Base APK missing")
        return base, libs


def audit(source, result):
    (package, code, version), permissions = info(result)
    (identity, expected), libs = original(source, package)
    require((package, code, version) == identity, "Package or version changed")
    require(permissions == expected, f"Permission mismatch {permissions ^ expected}")
    xml = dump("xmltree", result, "--file", "AndroidManifest.xml")
    providers = [block for block in re.split(r"\n\s*E: ", xml)
                 if block.startswith("provider ") and '"dev.cadence.tv.InitProvider"' in block]
    require(len(providers) == 1 and f'"{package}.cadence.init"' in providers[0]
            and re.search(r"android:exported\(.*?\)=false", providers[0]), "Invalid initialization")
    require("android.intent.category.LEANBACK_LAUNCHER" in xml or "android.software.leanback" in xml,
            "Android TV support required")
    with ZipFile(result) as rebuilt:
        require(libs == native_libs(rebuilt), "Native libraries differ")
    print(f"{package} {version} ({code}) · same permissions, private provider, "
          f"{len(libs)} identical native libraries", flush=True)
    subprocess.run(["java", "-Xmx384m", "-XX:ActiveProcessorCount=2", "-cp",
                    os.pathsep.join(map(str, (CHECK, JAR))), "AuditDex", result], check=True)


if __name__ == "__main__":
    require(len(sys.argv) == 3, "Usage: scripts/audit.py original.apk|xapk modified.apk")
    require(JAR.is_file(), "Run scripts/morphe.sh --help to prepare Morphe")
    CHECK.mkdir(parents=True, exist_ok=True)
    subprocess.run(["javac", "-cp", JAR, "-d", CHECK, ROOT / "scripts/AuditDex.java"], check=True)
    audit(*map(Path, sys.argv[1:]))
