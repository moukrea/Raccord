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
    require(application, "Application introuvable")
    app_xml = "\n" + application.group(2)
    providers = [block for block in re.split(r"\n\s*E: ", app_xml) if block.startswith("provider ")]
    authorities = set()
    for element in providers:
        match = re.search(r'android:authorities\(.*?\)="([^"]+)"', element)
        require(match, "Autorité manquante")
        for value in match.group(1).split(";"):
            require(value and value not in authorities, "Autorité incomplète ou répétée")
            authorities.add(value)
    badging = dump("badging", path)
    labels = set(re.findall(r"^application-label[^\n]*", badging, flags=re.MULTILINE))
    return identity, perms, authorities, labels, providers, app_xml, xml


def native_files(files):
    result = {}
    for path in files:
        with zipfile.ZipFile(path) as apk:
            for name, digest in native_libs(apk).items():
                require(name not in result, "Bibliothèque native déclarée plusieurs fois")
                result[name] = digest
    return result


def compare(originals, rebuilt, tiles, classes):
    require(len(originals) == len(rebuilt), "Nombre de parties incorrect")
    (orig, code, version), perms, auths, labels, _, _, _ = inspect(originals[0])
    (copy, ccode, v), cperms, cauths, clabels, providers, cxml, manifest = inspect(rebuilt[0])
    require(PAIRS.get(orig) == copy and ccode == code and v == version, "Identité ou version invalide")
    require(labels == clabels and labels, "Nom de l’application modifié")
    addition = 0 if orig + ".cadence.init" in auths else 1
    managed = '"dev.cadence.tv.managed"' in cxml
    require(managed == bool(addition), "Marqueur de copie gérée inattendu")
    if managed:
        require(re.search(r'E: package [^\n]*\n\s+A: .*?android:name\([^)]+\)="dev\.cadence\.companion"', manifest)
                and re.search(
            r'android:name\([^)]+\)="dev\.cadence\.tv\.managed"[^\n]*\n\s*A: .*?android:value\([^)]+\)=true',
            cxml), "Réglages de copie indisponibles")
        require('"dev.cadence.tv.catalogue"' not in cxml, "Le filtre géré doit rester à la demande")
    if '"dev.cadence.tv.catalogue"' in cxml:
        require(copy == "dev.cadence.alt.prime", "Le filtre doit rester limité à Prime")
    require(not auths.intersection(cauths) and len(auths) + addition == len(cauths), "Conflit de fournisseurs")
    require(all(a.startswith(copy + ".") or a == copy for a in cauths), "Autorité non isolée")
    require("android.intent.category.LEANBACK_LAUNCHER" in cxml and
            "android.intent.category.BROWSABLE" not in cxml, "Filtres externes inattendus")
    init = [block for block in providers if '"dev.cadence.tv.InitProvider"' in block]
    require(len(init) == 1 and f'"{copy}.cadence.init"' in init[0] and
            re.search(r"android:exported\(.*?\)=false", init[0]), "Initialiseur non privé")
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
    require(allowed == cperms, f"Changement de permission imprévu {allowed ^ cperms}")
    libs = native_files(originals)
    require(libs == native_files(rebuilt), "Code natif modifié")
    tile = (tiles / (copy.rsplit(".", 1)[-1].upper() + ".png")).read_bytes()
    found = False
    for part in rebuilt:
        subprocess.run([BUILD / "zipalign", "-c", "-P", "16", "4", part], check=True)
        with zipfile.ZipFile(part) as apk:
            if any(e.file_size == len(tile) and e.filename.startswith("res/") and apk.read(e) == tile
                   for e in apk.infolist()):
                found = True
    require(found, "Bannière Raccord absente")
    print(f"{copy} · {version} · {len(rebuilt)} APK · {len(libs)} bibliothèques identiques · "
          f"{len(cauths)} autorités isolées · nom conservé", flush=True)
    subprocess.run(["java", "-Xmx192m", "-XX:ActiveProcessorCount=2", "-cp",
                    str(classes) + ":" + str(ROOT / ".work/copy-libs/libs.jar"),
                    "AuditDex", rebuilt[0]], check=True)


if __name__ == "__main__":
    require(len(sys.argv) >= 5, "Usage: audit-copy.py tiles classes signed.apk|folder source.apk [splits...]")
    folder, classes, output, *originals = map(pathlib.Path, sys.argv[1:])
    rebuilt = sorted(output.glob("*.apk")) if output.is_dir() else [output]
    compare(originals, rebuilt, folder, classes)
