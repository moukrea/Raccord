#!/usr/bin/env python3
"""Assemble the portable release from an allow-list. Exclude all vendor APKs and signing secrets."""

import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "dist"
SDK = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android"))
TOOLS = SDK / "build-tools" / os.environ.get("BUILD_TOOLS", "36.0.0")
MANIFEST = ET.parse(ROOT / "companion/src/main/AndroidManifest.xml").getroot()
ANDROID = "{http://schemas.android.com/apk/res/android}"
VERSION = MANIFEST.attrib[ANDROID + "versionName"]
CODE = int(MANIFEST.attrib[ANDROID + "versionCode"])
BUNDLE_VERSION = re.search(r"^version = ([0-9.]+)$", (ROOT / "gradle.properties").read_text(), re.M)[1]
if not all(re.fullmatch(r"[0-9]+[.][0-9]+[.][0-9]+", v) for v in (VERSION, BUNDLE_VERSION)):
    raise ValueError("Invalid version")
BUNDLE = ROOT / f"patches/build/libs/patches-{BUNDLE_VERSION}.mpp"
APK = ROOT / "companion/build/raccord.apk"
PUBLIC = ROOT / "morphe-signing.pub"
SCREENSHOTS = tuple(f"docs/screenshots/{screen}-{theme}-{language}.png"
                    for screen in ("home", "settings", "prime", "copies", "setup")
                    for theme in ("light", "dark") for language in ("en", "fr"))
GUIDES = ("Start.html", "GUIDE.md", "README.md", "README.fr.md", "VERIFICATION.md",
          "CONTRIBUTING.md", "SECURITY.md", "LICENSE", "NOTICE", "patches/LICENSE", "patches/NOTICE",
          "docs/index.html", "docs/en/index.html", "docs/fr/index.html", "docs/guide.css", "docs/guide.js",
          "docs/icon.svg", "docs/.nojekyll", "docs/fonts/OFL-IBM-Plex.txt",
          "docs/fonts/ibm-plex-mono-latin-400-normal.woff2",
          *(f"docs/fonts/ibm-plex-sans-latin-{weight}-normal.woff2" for weight in (400, 500, 600, 700)),
          *(f"assets/{name}-{theme}.png" for name in ("header", "screenshot")
            for theme in ("light", "dark")),
          "assets/screenshot-dark-fr.png", "assets/screenshot-light-fr.png", *SCREENSHOTS)


def run(*args):
    subprocess.run(args, cwd=ROOT, check=True)


def digest(path):
    with path.open("rb") as src:
        return hashlib.file_digest(src, "sha256").hexdigest()


def sources():
    files = set()
    for name in (".gitignore", ".gitattributes", *GUIDES, "assets/icon.svg", "assets/icon-256.png",
                 "assets/logo.svg", "assets/squircle.svg", "assets/tile-mask.svg", "assets/tile-mask.png",
                 "companion/src/main/assets/fr.json", "companion/src/main/res/drawable-xhdpi/banner.png",
                 "companion/src/main/assets/fonts/plex-400.ttf", "companion/src/main/assets/fonts/plex-600.ttf",
                 "build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat",
                 "gradle/libs.versions.toml", "gradle/wrapper/gradle-wrapper.jar",
                 "gradle/wrapper/gradle-wrapper.properties", "extensions/extension/build.gradle.kts",
                 "extensions/proguard-rules.pro", "patches/build.gradle.kts", "patches-list.json",
                 "morphe-signing.pub"):
        files.add(ROOT / name)
    for folder in ("companion/src", "extensions/extension/src", "patches/src", "shared/src", "tests", "scripts", "tools", ".github"):
        for p in (ROOT / folder).rglob("*"):
            if p.suffix in (".kt", ".java", ".xml", ".sh", ".py", ".ps1", ".txt", ".yml", ".md") and p.is_file():
                files.add(p)
    for p in sorted(files):
        if not p.is_file() or p.is_symlink() or not p.resolve().is_relative_to(ROOT):
            raise ValueError(f"Unexpected source path {p}")
        yield p


def guide_for(fingerprint):
    """Keep the bundled directions in sync when a fresh checkout uses a different signing key."""
    guide = (ROOT / "GUIDE.md").read_text(encoding="utf-8")
    if not re.fullmatch(r"[a-fA-F0-9]{4}(?: [a-fA-F0-9]{4}){3}", fingerprint):
        raise ValueError("Unexpected Morphe fingerprint")
    updated, count = re.subn(r"(?<=The Morphe signing fingerprint for this build is `)[^`]+(?=`)",
                             fingerprint, guide)
    if count != 1:
        raise ValueError("Missing or duplicate bundle fingerprint in guide")
    return updated


def archive(path, files, parent, prefix="", overrides=None):
    with ZipFile(path, "w", compression=ZIP_DEFLATED, compresslevel=9) as z:
        for p in sorted(files):
            z.write((overrides or {}).get(p, p), prefix + p.relative_to(parent).as_posix())
    with ZipFile(path) as z:
        if z.testzip() is not None:
            raise ValueError(f"Invalid output {path}")


def verify_apk(apk):
    verification = subprocess.check_output(
        [TOOLS / "apksigner", "verify", "--print-certs", apk], text=True)
    signers = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})$",
                         verification, flags=re.MULTILINE)
    if len(signers) != 1:
        raise ValueError(f"Unexpected APK signer count for {apk.name}")
    run(TOOLS / "zipalign", "-c", "-P", "16", "4", apk)

    def dump(*args):
        return subprocess.check_output([TOOLS / "aapt2", "dump", *args], text=True)

    badging = dump("badging", apk)
    if not badging.startswith(f"package: name='dev.cadence.companion' versionCode='{CODE}' versionName='{VERSION}'"):
        raise ValueError(f"Unexpected identity or test version in {apk.name}")
    manifest = dump("xmltree", apk, "--file", "AndroidManifest.xml")
    if 'application-label:\'Raccord\'' not in badging or "dev.cadence.alt.netflix" in manifest:
        raise ValueError("Unexpected brand or legacy Netflix identity")
    expected = {"INTERNET", "DUMP", "SYSTEM_ALERT_WINDOW", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE",
                "RECEIVE_BOOT_COMPLETED", "POST_NOTIFICATIONS", "REQUEST_INSTALL_PACKAGES"}
    permissions = set(re.findall(r"uses-permission: name='([^']+)'", dump("permissions", apk)))
    if permissions != {"android.permission." + p for p in expected} or "ACCESSIBILITY_SERVICE" in manifest:
        raise ValueError("Unexpected permissions")
    for marker in ("Dashboard", "GuideActivity", "CopiesActivity", "PrimeActivity", "PinActivity", "CopySettings",
                   "dev.cadence.companion.control", "SyncService", "Updates",
                   "AppUpdate", "SettingsActivity", "RaccordApp", "InstallResult", "android.permission.BIND_JOB_SERVICE", "LEANBACK_LAUNCHER"):
        if marker not in manifest:
            raise ValueError("Missing TV component " + marker)
    queries = re.findall(r'E: package [^\n]*\n\s+A: .*?:name\(.*?\)="([^"]+)"', manifest)
    if set(queries) != {"com.amazon.amazonvideo.livingroom", "com.netflix.ninja", "com.disney.disneyplus",
                        "dev.cadence.alt.prime", "dev.cadence.alt.disney",
                        "com.android.vending"}:
        raise ValueError(f"Unexpected application visibility {queries}")
    with ZipFile(apk) as z:
        if z.testzip() is not None:
            raise ValueError("Broken APK entries")
        for path in z.namelist():
            if path.lower().endswith((".apk", ".xapk", ".p12", ".password", ".key", ".jks", ".pem")):
                raise ValueError("Unexpected private or vendor asset")
        main = z.read("classes.dex")
        libraries = z.read("classes2.dex")
        payload = z.read("assets/cadence.mpe")
        tiles = {name for name in z.namelist() if name.startswith("assets/tiles/")}
        if tiles != {"assets/tiles/PRIME.png", "assets/tiles/DISNEY.png",
                     "assets/tiles/tile-mask.png"} or b"dev.cadence.alt.netflix" in main:
            raise ValueError(f"Unexpected copy support: {tiles}")
        if any(name.startswith("assets/fixture/") for name in z.namelist()):
            raise ValueError("Update fixture leaked into the public APK")
        for marker in (b"Ljavax/net/ssl/HttpsURLConnection;", b"https://api.github.com/repos/moukrea/Raccord/releases/latest",
                       b"Ldev/cadence/copy/TileComposer;", b"Ldev/cadence/companion/AppUpdate;"):
            if marker not in main:
                raise ValueError("Missing TV code " + repr(marker))
        for name in ("assets/fr.json", "assets/fonts/plex-400.ttf", "assets/fonts/plex-600.ttf"):
            if z.read(name) != (ROOT / "companion/src/main" / name).read_bytes():
                raise ValueError(f"Stale APK asset {name}")
        if z.read("assets/tiles/tile-mask.png") != (ROOT / "assets/tile-mask.png").read_bytes():
            raise ValueError("Stale launcher mark")
        if b"com.netflix.ninja" not in main:
            raise ValueError("Official Netflix observer missing")
        for marker in (b"PrimeCatalogue;", b"PrimeGrid;", b"LocalOptions;", b"ignite_surface",
                       b"playback_surfaces_container", b"dev.cadence.tv.catalogue", b"dev.cadence.tv.managed"):
            if marker not in payload:
                raise ValueError("Missing opt-in Prime menu code: " + repr(marker))
        for name in ("PRIME", "DISNEY"):
            if not z.read(f"assets/tiles/{name}.png").startswith(b"\x89PNG"):
                raise ValueError("Missing copy tile")
        if not payload.startswith(b"dex\n") or b"Ldev/cadence/tv/Playback;" not in payload or \
                b"Ldev/cadence/tv/InitProvider;" not in payload or b"Lorg/intellij/" in payload:
            raise ValueError("Invalid movie observer")
        if b"Lcom/android/apksig/ApkVerifier$Builder;" not in libraries or \
                b"Lcom/android/tools/smali/dexlib2/writer/pool/DexPool;" not in libraries or \
                b"Lcom/reandroid/arsc/chunk/xml/AndroidManifestBlock;" not in libraries:
            raise ValueError("Incomplete offline APK builder")
        certs = set(re.findall(rb'"([0-9a-f]{64})"', (ROOT / "scripts/CheckSigners.java").read_bytes()))
        if len(certs) != 2 or set(re.findall(rb"(?<![0-9a-f])[0-9a-f]{64}(?![0-9a-f])", main)) != certs:
            raise ValueError("Test certificate, missing or unexpected publisher pin")
        if any(s in main for s in (b"Ldev/cadence/companion/ProfileService;", b"Ljava/net/HttpURLConnection;",
                                   b"Ldalvik/system/DexClassLoader;", b"Landroid/accessibilityservice/")):
            raise ValueError("Unexpected companion API")
    return signers[0]


def verify_patch_index():
    index = json.loads((ROOT / "patches-list.json").read_text(encoding="utf-8"))
    prime, disney = "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus"
    if index["version"] != BUNDLE_VERSION:
        raise ValueError("Stale patch index")
    with ZipFile(BUNDLE) as z:
        about = z.read("META-INF/MANIFEST.MF").decode().splitlines()
        if f"Version: {BUNDLE_VERSION}" not in about or "Name: Raccord" not in about:
            raise ValueError("Unexpected patch version or project")
    entries = {item["name"]: (item["default"], {p["packageName"] for p in item["compatiblePackages"]})
               for item in index["patches"]}
    if len(index["patches"]) != 2 or entries != {
            "Match video frame rate": (True, {prime, disney}),
            "Hide paid Prime Video offers": (False, {prime})}:
        raise ValueError(f"Unexpected patch targets or defaults: {entries}")


def main():
    verify_patch_index()
    OUT.mkdir(exist_ok=True)
    check = ROOT / ".work/check"
    check.mkdir(exist_ok=True, parents=True)
    run("scripts/morphe.sh", "--prepare")
    jar = ROOT / ".work/morphe.jar"
    run("javac", "-cp", jar, "-d", check, "scripts/CheckBundle.java")
    fingerprint = subprocess.check_output(
        ["java", "-cp", os.pathsep.join(map(str, (check, jar))), "CheckBundle", BUNDLE,
         PUBLIC, "--fingerprint"], cwd=ROOT, text=True).strip()
    print("Verified bundle signature ·", fingerprint)
    actual = verify_apk(APK)
    print("Raccord certificate ·", actual)
    expected = os.environ.get("RELEASE_CERT_SHA256")
    if expected is not None and actual != expected:
        raise ValueError("Release blocked by an unexpected APK signature")
    files = {"raccord.apk": APK,
             "raccord.mpp": BUNDLE, "morphe-signing.pub": PUBLIC,
             **{name: ROOT / "scripts" / name for name in ("setup-tv.sh", "setup-tv.ps1", "install.sh", "install.ps1")}}
    for name in (*GUIDES, "patches-list.json"):
        files[name] = ROOT / name
    for name, origin in files.items():
        (OUT / name).parent.mkdir(exist_ok=True, parents=True)
        if name == "GUIDE.md":
            (OUT / name).write_text(guide_for(fingerprint), encoding="utf-8")
        else:
            shutil.copyfile(origin, OUT / name)
        (OUT / name).chmod(0o755 if name.endswith(".sh") else 0o644)
    src = OUT / "raccord-sources.zip"
    archive(src, sources(), ROOT, "raccord/", {ROOT / "GUIDE.md": OUT / "GUIDE.md"})
    entries = [OUT / name for name in files] + [src]
    sums = OUT / "SHA256SUMS"
    sums.write_text("".join(f"{digest(p)}  {p.relative_to(OUT).as_posix()}\n" for p in sorted(entries, key=lambda x: x.as_posix())))
    package = OUT / "raccord.zip"
    archive(package, entries + [sums], OUT)
    (OUT / "raccord.zip.sha256").write_text(f"{digest(package)}  {package.name}\n")
    print(package, digest(package))


if __name__ == "__main__":
    main()
