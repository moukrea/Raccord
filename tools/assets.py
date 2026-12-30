#!/usr/bin/env python3
"""Stage a release from an explicit allow-list. The internal ZIP manifest remains separate."""
from datetime import datetime, timezone
from hashlib import sha256
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

import release

source = Path("dist")
output = Path("out/release")
output.mkdir(parents=True, exist_ok=False)
app, bundle = sys.argv[1:]
release.version(app)
release.version(bundle)
assert json.loads((source / "patches-list.json").read_text())["version"] == bundle
repo = os.environ.get("GITHUB_REPOSITORY", "moukrea/Raccord")
for name in ("raccord.apk", "raccord-morphe.apk", "raccord.zip", "raccord-sources.zip", "raccord.mpp",
             "morphe-signing.pub", "patches-list.json", "setup-tv.sh", "setup-tv.ps1",
             "install.sh", "install.ps1"):
    shutil.copyfile(source / name, output / name)
created = int(subprocess.check_output(["git", "log", "-1", "--format=%ct"]))
metadata = {
    "created_at": datetime.fromtimestamp(created, timezone.utc).strftime("%Y-%m-%dT%H:%M:%S"),
    "description": "Match frame rates on Prime Video and Disney+ for Android TV. Optionally hide marked offers on Prime Video.",
    "download_url": f"https://github.com/{repo}/releases/download/v{app}/raccord.mpp",
    "signature_download_url": "",
    "version": bundle,
    "public_key": (source / "morphe-signing.pub").read_text().strip(),
}
(output / "patches-bundle.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n")
lines = [sha256(p.read_bytes()).hexdigest() + "  " + p.name + "\n" for p in sorted(output.iterdir())]
(output / "SHA256SUMS").write_text("".join(lines))
