#!/usr/bin/env python3
"""Compute and stamp a release from the Git history. No network and no credentials."""
import argparse
from dataclasses import dataclass
import os
from pathlib import Path
import re
import subprocess

BASE = (0, 5, 0)
BASE_CODE = 5
BASE_BUNDLE = (1, 2, 0)
NUMBER = r"(?:0|[1-9][0-9]*)"
VERSION = re.compile(rf"{NUMBER}\.{NUMBER}\.{NUMBER}")
TITLE = re.compile(r"(feat|fix|perf|refactor|docs|test|build|ci|chore|style|revert)"
                   r"(?:\([a-z0-9._/-]+\))?(!)?: (\S[^\r\n]*)")
SECTIONS = ("Ruptures de compatibilité", "Nouveautés", "Corrections", "Performances", "Autres changements")
# The HTML installer, downloads and user guides ship inside the ZIP.
SHIPPED = ("companion/src", "extensions", "patches", "shared", "gradle", "gradle.properties",
           "gradlew", "build.gradle.kts", "settings.gradle.kts", "scripts", "morphe-signing.pub",
           "LICENSE", "NOTICE", "Demarrer.html", "GUIDE.md", "docs/*.png",
           ":(exclude)companion/src/profiles", ":(exclude)scripts/test-*",
           ":(exclude)scripts/test.sh", ":(exclude)scripts/fixture.sh", ":(exclude)scripts/copy-fixtures.sh")


def git(*args):
    return subprocess.check_output(["git", *args], text=True)


def version(value):
    if not VERSION.fullmatch(value):
        raise ValueError(f"Version invalide {value!r}")
    return tuple(map(int, value.split(".")))


def fmt(v):
    return ".".join(map(str, v))


def bump(previous, level):
    return (*previous[:level], previous[level] + 1, *([0] * (2 - level)))


@dataclass(frozen=True)
class Plan:
    version: str
    code: int
    bundle: str
    previous: str
    publish: bool
    notes: str


def plan(force=False, trial=False):
    if git("rev-parse", "--is-shallow-repository").strip() != "false":
        raise RuntimeError("Historique complet requis pour calculer la version")
    tags = sorted(version(t[1:]) for t in git("tag", "--merged", "HEAD", "--list", "v*").splitlines()
                  if VERSION.fullmatch(t[1:]))
    if tags and tags[0] != BASE:
        raise RuntimeError("La première version publiée manque à l’historique")
    last = "v" + fmt(tags[-1]) if tags else ""
    rev = f"{last}..HEAD" if last else "HEAD"
    log = git("log", "--no-merges", "-z", "--format=%s%x00%b", rev).split("\0")
    sections = [[] for _ in SECTIONS]
    level = 2
    for subject, body in zip(log[::2], log[1::2]):
        match = TITLE.fullmatch(subject)
        kind, breaking, title = match.groups() if match else ("other", "", subject)
        if breaking or re.search(r"^BREAKING[ -]CHANGE:", body, re.MULTILINE):
            section = 0
            level = 0
        elif kind == "feat":
            section = 1
            level = min(level, 1)
        else:
            section = {"fix": 2, "perf": 3}.get(kind, 4)
        # Treat commit subjects as text, never shell commands or arbitrary Markdown.
        title = re.sub(r"([\\`*{}\[\]<>_~|])", r"\\\1", title).replace("@", "@\u200b")
        sections[section].append(f"- {title}")
    changed = not last or bool(git("diff", "--name-only", last, "HEAD", "--", *SHIPPED))
    publish = bool(any(sections) and (changed or force) and not trial)
    # A trial on a tagged revision exercises the next build without reusing a published code.
    app = bump(tags[-1], level) if tags else BASE
    bundle = BASE_BUNDLE
    # The bundle predates the first GitHub release. Replay the same SemVer levels from its own base.
    for a, b in zip(tags, [*tags[1:], app]):
        i = next(i for i in range(3) if a[i] != b[i])
        if bump(a, i) != b:
            raise RuntimeError(f"Série de tags incomplète entre {fmt(a)} et {fmt(b)}")
        bundle = bump(bundle, i)
    code = BASE_CODE + len(tags)
    repo = os.environ.get("GITHUB_REPOSITORY", "moukrea/Raccord")
    base_url = f"https://github.com/{repo}/releases/download/v{fmt(app)}"
    notes = [
        f"**Android TV 8+** · code de version {code} · patchs Morphe {fmt(bundle)}",
        f"**[Pack complet]({base_url}/raccord.zip)** · [APK]({base_url}/raccord.apk) · "
        f"[Bundle Morphe]({base_url}/raccord.mpp) · [SHA-256]({base_url}/SHA256SUMS)",
        "Pour la première installation, décompresse le pack et ouvre `Demarrer.html`. "
        "Pour une mise à jour, installe `raccord.apk` par-dessus la version existante.",
    ]
    for header, entries in zip(SECTIONS, sections):
        if entries:
            notes.append(f"## {header}\n" + "\n".join(entries))
    notes.append("Le filtre Prime Video est expérimental. Active aussi les restrictions d’achat Amazon. "
                 "Les applications des services de vidéo restent à installer séparément.")
    return Plan(fmt(app), code, fmt(bundle), last, publish, "\n\n".join(notes) + "\n")


def stamp(app, code, bundle):
    version(app)
    version(bundle)
    if not BASE_CODE <= code <= 2_100_000_000:
        raise ValueError("versionCode Android invalide")
    def replace(name, *edits):
        path = Path(name)
        data = path.read_text()
        for pattern, value in edits:
            data, n = re.subn(pattern, value, data, flags=re.MULTILINE)
            if n != 1:
                raise ValueError(f"Champ de version absent ou dupliqué dans {name}")
        path.write_text(data)
    replace("companion/src/main/AndroidManifest.xml",
            (r'android:versionCode="[0-9]+"', f'android:versionCode="{code}"'),
            (r'android:versionName="[0-9.]+"', f'android:versionName="{app}"'))
    replace("gradle.properties", (r"^version\s*=\s*[0-9.]+$", f"version = {bundle}"))
    replace("GUIDE.md", (r"^# Bien démarrer avec Raccord(?: [0-9.]+)?$", f"# Bien démarrer avec Raccord {app}"))
    replace("Demarrer.html", (r"Raccord(?: [0-9.]+)? · Guide local", f"Raccord {app} · Guide local"))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    cmd = parser.add_subparsers(dest="action", required=True)
    cmd.add_parser("title").add_argument("subject")
    p = cmd.add_parser("plan")
    p.add_argument("--force", action="store_true")
    p.add_argument("--trial", action="store_true")
    p.add_argument("--notes", type=Path)
    p.add_argument("--output", type=Path)
    p = cmd.add_parser("stamp")
    p.add_argument("version")
    p.add_argument("code", type=int)
    p.add_argument("bundle")
    args = parser.parse_args()
    if args.action == "title":
        if not TITLE.fullmatch(args.subject):
            parser.error("Titre attendu, par exemple « feat(tv): adapter la fréquence »")
    elif args.action == "stamp":
        stamp(args.version, args.code, args.bundle)
    else:
        result = plan(args.force, args.trial)
        if args.notes:
            args.notes.write_text(result.notes)
        if args.output:
            with args.output.open("a") as out:
                for key in ("version", "code", "bundle", "previous", "publish"):
                    print(f"{key}={str(getattr(result, key)).lower()}", file=out)
        print(f"v{result.version} · Android {result.code} · Morphe {result.bundle} · "
              + ("publication" if result.publish else "essai sans publication"))


if __name__ == "__main__":
    main()
