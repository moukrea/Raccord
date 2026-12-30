#!/usr/bin/env python3
"""Package one Windows installer from the same source as the offline wizard."""
from pathlib import Path
import sys
import textwrap


def installer(out):
    root = Path(__file__).parent
    template = (root / "install.template.ps1").read_text(encoding="utf-8")
    setup = (root / "setup-tv.ps1").read_text(encoding="utf-8-sig")
    marker = "            # <SETUP>"
    start = "$SetupFolder = $PSScriptRoot\n"
    if template.count(marker) != 1 or setup.count(start) != 1:
        raise ValueError("Unexpected Windows setup template")
    # Keep the interactive invocation scoped. Do not rely on the current working
    # directory or PSScriptRoot when PowerShell reads the online installer.
    body = "$SetupFolder = $Folder\n" + setup.split(start, 1)[1]
    result = template.replace(marker, textwrap.indent(body.rstrip(), " " * 12))
    out.write_bytes(result.encode("utf-8-sig"))


if __name__ == "__main__":
    installer(Path(sys.argv[1]))
