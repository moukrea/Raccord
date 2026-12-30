#!/usr/bin/env python3
"""Build a GitHub release response containing only the current test-signed candidate."""
import hashlib
import json
from pathlib import Path
import shutil
import sys
import xml.etree.ElementTree as ET

target, manifest, apk = map(Path, sys.argv[1:])
version = ET.parse(manifest).getroot().get("{http://schemas.android.com/apk/res/android}versionName")
target.mkdir()
shutil.copyfile(apk, target / "candidate.bin")
(target / "release.json").write_text(json.dumps({
    "tag_name": "v" + version, "prerelease": False, "draft": False,
    "body": "## New\n- Test update using the local APK",
    "assets": [{
        "name": "raccord.apk", "state": "uploaded", "size": apk.stat().st_size,
        "digest": "sha256:" + hashlib.sha256(apk.read_bytes()).hexdigest(),
        "browser_download_url": f"https://github.com/moukrea/Raccord/releases/download/v{version}/raccord.apk"
    }],
}))
