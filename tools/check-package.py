#!/usr/bin/env python3
"""Check both archives and the exact list of files a user will download."""
import hashlib
import io
from pathlib import Path, PurePosixPath
import re
import sys
import zipfile


def members(z):
    names = set(z.namelist())
    if len(names) != len(z.namelist()) or z.testzip():
        raise ValueError("Duplicate or corrupt member")
    for name in names:
        path = PurePosixPath(name)
        if path.is_absolute() or ".." in path.parts or "\\" in name:
            raise ValueError(f"Unsafe archive path {name}")
        if set(path.parts) & {".work", ".env", ".gradle", ".git", "build", "dist", "local", "out"}:
            raise ValueError(f"Local file in archive {name}")
        if path.suffix.lower() in {".key", ".p12", ".pfx", ".pem", ".keystore", ".log", ".jks",
                                    ".apks", ".xapk", ".password", ".apkm", ".idsig", ".der"}:
            raise ValueError(f"Forbidden file {name}")
    return names


def check(directory):
    pack = directory / "raccord.zip"
    with zipfile.ZipFile(pack) as z:
        names = members(z)
        assert {n for n in names if n.endswith(".apk")} == {"raccord.apk", "raccord-morphe.apk"}
        assert {f"docs/screenshots/{screen}-{theme}-{lang}.png"
                for screen in ("home", "prime", "prime-resume", "netflix", "disney", "tabs", "copies", "patches")
                for theme in ("light", "dark") for lang in ("fr", "en")} <= names
        assert {"raccord.mpp", "morphe-signing.pub", "raccord-sources.zip", "Start.html",
                "README.fr.md", "docs/index.html", "docs/en/index.html", "docs/fr/index.html",
                "docs/guide.css", "docs/guide.js", "docs/motion.js", "install.sh", "install.ps1",
                "morphe/LICENSE", "morphe/NOTICE", "morphe/README.md", "morphe/dependencies.txt",
                "README.md", "GUIDE.md", "VERIFICATION.md", "LICENSE", "NOTICE", "patches/LICENSE",
                "patches/NOTICE", "setup-tv.sh", "setup-tv.ps1", "patches-list.json"} <= names
        expected = "".join(hashlib.sha256(z.read(n)).hexdigest() + "  " + n + "\n"
                           for n in sorted(names - {"SHA256SUMS"}))
        assert z.read("SHA256SUMS").decode() == expected
        for n in names:
            assert z.read(n) == (directory / n).read_bytes(), n
        for doc in ("README.md", "README.fr.md", "GUIDE.md", "VERIFICATION.md", "CONTRIBUTING.md", "SECURITY.md",
                    "morphe/README.md"):
            for ref in re.findall(r'\]\(([^)]+)\)', z.read(doc).decode()):
                if not ref.startswith(("https://", "http://", "#")):
                    assert str(PurePosixPath(doc).parent / ref.split("#")[0]) in names, (doc, ref)
        assert z.getinfo("install.sh").external_attr >> 16 & 0o111
        assert z.getinfo("setup-tv.sh").external_attr >> 16 & 0o111
        assert z.read("setup-tv.ps1").startswith(b"\xef\xbb\xbf")
        installer = z.read("install.ps1").decode("ascii")
        assert "function Get-RaccordTools" in installer and "setup-tv.ps1" not in installer
        with zipfile.ZipFile(io.BytesIO(z.read("raccord-sources.zip"))) as src:
            paths = members(src)
            upstream = "raccord/upstream/morphe-patcher-2.9.2/"
            for name in ("NOTICE", "LICENSE", "build.gradle.kts", "gradlew", "src/main/kotlin/app/morphe/patcher/Patcher.kt"):
                assert upstream + name in paths, name
            assert all(p.startswith("raccord/") and not p.endswith((".apk", ".mpp")) for p in paths)
            for name in (".github/workflows/release.yml", ".github/workflows/ci.yml", "companion/src/main/AndroidManifest.xml",
                         "gradle/wrapper/gradle-wrapper.jar", "assets/tile-mask.png", "scripts/module.sh",
                         "morphe/src/dev/cadence/addon/Engine.kt", "morphe/build.gradle.kts", "morphe/AndroidManifest.xml",
                         "companion/src/main/assets/fr.json", "companion/src/main/assets/fonts/plex-600.ttf", "scripts/copy-deps.py", "tools/release.py",
                         "patches/src/main/kotlin/dev/cadence/patches/CadencePatch.kt", "patches/LICENSE", "LICENSE"):
                assert "raccord/" + name in paths, name
            for name in ("gradlew", "scripts/companion.sh", "scripts/setup-tv.sh", "tools/with-tv.sh"):
                assert src.getinfo("raccord/" + name).external_attr >> 16 & 0o111
            for name in names - {"raccord.apk", "raccord-morphe.apk", "raccord.mpp", "raccord-sources.zip", "SHA256SUMS"}:
                path = "scripts/" + name if name.startswith(("setup-tv.", "install.")) else name
                assert z.read(name) == src.read("raccord/" + path), name
            print(f"PASS · {len(paths)} sources · {len(names)} files · {hashlib.sha256(pack.read_bytes()).hexdigest()}")


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Run checks without Python optimization")
    check(Path(sys.argv[1]))
