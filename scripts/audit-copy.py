#!/usr/bin/env python3
"""Check coexistence, native code, app labels, intended local permission changes and injected DEX."""
import pathlib
import re
import subprocess
import sys
import zipfile

from audit import BUILD, ROOT, dump, info, native_libs, require

PAIRS = {
    "com.disney.disneyplus": "dev.cadence.alt.disney",
    "com.amazon.amazonvideo.livingroom": "dev.cadence.alt.prime",
}


def inspect(path):
    identity, perms = info(path)
    xml = dump("xmltree", path, "--file", "AndroidManifest.xml")
    # <queries><provider> names other packages and must remain the same.
    application = re.search(r"^([ ]*)E: application .*?\n(.*?)(?=\n\1E: |\Z)", xml, re.M | re.S)
    require(application, "App not found")
    app_xml = "\n" + application.group(2)
    providers = [block for block in re.split(r"\n\s*E: ", app_xml) if block.startswith("provider ")]
    authorities = set()
    for element in providers:
        match = re.search(r'android:authorities\(.*?\)="([^"]+)"', element)
        require(match, "Missing authority")
        for value in match.group(1).split(";"):
            require(value and value not in authorities, "Incomplete or duplicate authority")
            authorities.add(value)
    badging = dump("badging", path)
    labels = set(re.findall(r"^application-label[^\n]*", badging, flags=re.MULTILINE))
    return identity, perms, authorities, labels, providers, app_xml, xml


def native_files(files):
    result = {}
    for path in files:
        with zipfile.ZipFile(path) as apk:
            for name, digest in native_libs(apk).items():
                require(name not in result, "Duplicate native library")
                result[name] = digest
    return result


def compare(originals, rebuilt, tiles, classes):
    require(len(originals) == len(rebuilt), "Wrong number of splits")
    (orig, code, version), perms, auths, labels, _, _, _ = inspect(originals[0])
    (copy, ccode, v), cperms, cauths, clabels, providers, cxml, manifest = inspect(rebuilt[0])
    require(PAIRS.get(orig) == copy and ccode == code and v == version, "Invalid identity or version")
    require(labels == clabels and labels, "App label changed")
    addition = 0 if orig + ".cadence.init" in auths else 1
    managed = '"dev.cadence.tv.managed"' in cxml
    require(managed == bool(addition), "Unexpected managed copy flag")
    revision = '"dev.cadence.tv.patchRevision"'
    require((revision in cxml) == managed, "Unexpected patch revision marker")
    if managed:
        builder = ROOT / "companion/src/engine/java/dev/cadence/copy/CopyBuilder.java"
        expected = re.search(r"public static final int PATCH_REVISION = ([1-9][0-9]*);", builder.read_text())
        actual = re.findall(r'android:name\([^)]+\)="dev\.cadence\.tv\.patchRevision"[^\n]*\n'
                            r'\s*A: .*?android:value\([^)]+\)=([0-9]+)\s*$', cxml, re.MULTILINE)
        require(expected and actual == [expected[1]], "Missing or incorrect integer patch revision")
        require(re.search(r'E: package [^\n]*\n\s+A: .*?android:name\([^)]+\)="dev\.cadence\.companion"', manifest)
                and re.search(
            r'android:name\([^)]+\)="dev\.cadence\.tv\.managed"[^\n]*\n\s*A: .*?android:value\([^)]+\)=true',
            cxml), "Copy settings unavailable")
        require('"dev.cadence.tv.catalogue"' not in cxml, "The managed filter must be opt-in")
    if '"dev.cadence.tv.catalogue"' in cxml:
        require(copy == "dev.cadence.alt.prime", "The filter is limited to Prime")
    require(not auths.intersection(cauths) and len(auths) + addition == len(cauths), "Conflicting providers")
    require(all(a.startswith(copy + ".") or a == copy for a in cauths), "Unscoped authority")
    require("android.intent.category.LEANBACK_LAUNCHER" in cxml and
            "android.intent.category.BROWSABLE" not in cxml, "Unexpected external filters")
    init = [block for block in providers if '"dev.cadence.tv.InitProvider"' in block]
    require(len(init) == 1 and f'"{copy}.cadence.init"' in init[0] and
            re.search(r"android:exported\(.*?\)=false", init[0]), "Non-private initializer")
    declarations = {p.split(" ")[1] for p in perms if p.startswith("permission: ")}
    mapping = {name: copy + name[len(orig):] if name == orig or name.startswith(orig + ".")
               else copy + ".local." + name for name in declarations}
    allowed = set()
    for item in perms:
        if item == f"package: {orig}":
            item = f"package: {copy}"
        else:
            for name in sorted(mapping, key=len, reverse=True):
                item = re.sub(r"(?<![\w.])" + re.escape(name) + r"(?![\w.])", mapping[name], item)
        allowed.add(item)
    require(allowed == cperms, f"Unexpected permission change {allowed ^ cperms}")
    libs = native_files(originals)
    require(libs == native_files(rebuilt), "Native code changed")
    tile = (tiles / (copy.rsplit(".", 1)[-1].upper() + "-rendered.png")).read_bytes()
    found = False
    for part in rebuilt:
        subprocess.run([BUILD / "zipalign", "-c", "-P", "16", "4", part], check=True)
        with zipfile.ZipFile(part) as apk:
            if any(e.file_size == len(tile) and e.filename.startswith("res/") and apk.read(e) == tile
                   for e in apk.infolist()):
                found = True
    require(found, "Missing Raccord banner")
    print(f"{copy} · {version} · {len(rebuilt)} APK · {len(libs)} identical libraries · "
          f"{len(cauths)} isolated authorities · label preserved", flush=True)
    subprocess.run(["java", "-Xmx192m", "-XX:ActiveProcessorCount=2", "-cp",
                    str(classes) + ":" + str(ROOT / ".work/copy-libs/libs.jar"),
                    "AuditDex", rebuilt[0]], check=True)


if __name__ == "__main__":
    require(len(sys.argv) >= 5, "Usage: audit-copy.py tiles classes signed.apk|folder source.apk [splits...]")
    folder, classes, output, *originals = map(pathlib.Path, sys.argv[1:])
    rebuilt = sorted(output.glob("*.apk")) if output.is_dir() else [output]
    compare(originals, rebuilt, folder, classes)
