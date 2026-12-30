#!/usr/bin/env python3
"""Build a pinned compiler classpath and an Android library jar without bundled framework resources."""
import hashlib
import pathlib
import subprocess
import tempfile
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / ".work/copy-libs"
DEPS = [
    ("ARSCLib-07bc67108b.jar", "db14df4fecb70fc260de7c266fd9761f12b97a308366ffa6b681628648158cc0",
     "https://jitpack.io/com/github/MorpheApp/ARSCLib/07bc67108b/"),
    ("smali-dexlib2-3.0.10.jar", "688dee6a46962a4dd1774b64be926534b0b6504bfd5d5c9f89c0f5af284f50c1",
     "https://dl.google.com/dl/android/maven2/com/android/tools/smali/smali-dexlib2/3.0.10/"),
    ("apksig-9.3.2.jar", "562cd0a88890960d2ece48e116c61f12872222f1dcc306890799382bc019b201",
     "https://dl.google.com/dl/android/maven2/com/android/tools/build/apksig/9.3.2/"),
]


def resolve(name, sha, url):
    target = OUT / name
    if not target.is_file() or hashlib.sha256(target.read_bytes()).hexdigest() != sha:
        with tempfile.TemporaryDirectory(dir=OUT) as work:
            download = pathlib.Path(work) / name
            subprocess.run(["curl", "-qfsSL", "--proto", "=https", "--proto-redir", "=https", "--retry", "2",
                            "--max-time", "120", "-o", str(download), url + name], check=True)
            if hashlib.sha256(download.read_bytes()).hexdigest() != sha:
                raise SystemExit("Empreinte invalide pour " + name)
            download.replace(target)
    return target


def main():
    OUT.mkdir(exist_ok=True, parents=True)
    deps = [resolve(*d) for d in DEPS]
    with tempfile.TemporaryDirectory(dir=OUT) as work:
        bundle = pathlib.Path(work) / "libs.jar"
        with zipfile.ZipFile(bundle, "w") as out:
            for dep in deps:
                with zipfile.ZipFile(dep) as z:
                    for part in z.namelist():
                        if part.endswith(".class") and part.startswith(("com/reandroid/", "com/android/")):
                            out.writestr(zipfile.ZipInfo(part), z.read(part), compress_type=zipfile.ZIP_DEFLATED)
        bundle.replace(OUT / "libs.jar")


if __name__ == "__main__":
    main()
