#!/usr/bin/env python3
"""Package only runtime classes for the optional, separately installed patch service."""
from pathlib import Path
import sys
import zipfile

root = Path("morphe/build/inputs")
build = Path(sys.argv[1])
notices = build / "assets/notices"
notices.mkdir(parents=True, exist_ok=True)
seen = set()
with zipfile.ZipFile(build / "runtime.jar", "w", compression=zipfile.ZIP_DEFLATED) as out:
    for jar in sorted(root.glob("*.jar")):
        if jar.name.startswith("raccord-patch-service"):
            continue
        with zipfile.ZipFile(jar) as source:
            for name in source.namelist():
                if name in ("NOTICE", "LICENSE", "META-INF/LICENSE", "META-INF/NOTICE"):
                    (notices / (jar.stem + "-" + name.split("/")[-1] + ".txt")).write_bytes(source.read(name))
                if name == "app/morphe/patcher/version.properties":
                    source.extract(name, build / "resources")
                if not name.endswith(".class") or name.startswith("META-INF/") or name == "module-info.class":
                    continue
                if name in seen:
                    raise ValueError(f"Duplicated runtime class {name}")
                seen.add(name)
                out.writestr(zipfile.ZipInfo(name), source.read(name))
if "app/morphe/patcher/Patcher.class" not in seen:
    raise ValueError("Missing Morphe Patcher")
