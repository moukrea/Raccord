#!/usr/bin/env python3
"""Package one Windows installer from the same source as the offline wizard."""
from pathlib import Path
import re
import sys
import textwrap


def portable_literal(match):
    """Keep French prompts intact on Windows PowerShell, regardless of the ANSI code page."""
    literal = match[0]
    if literal.isascii():
        return literal
    body = literal[1:-1]
    if literal.startswith("'"):
        body = body.replace("''", "'").replace("`", "``").replace("$", "`$").replace('"', '`"')
    return '"' + "".join(char if char.isascii() else f"$([char]0x{ord(char):04x})" for char in body) + '"'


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
    # Invoke-RestMethod may return a UTF-8 BOM as the first character of a command.
    # A pasted command and an installer opened from disk must both parse on 5.1 and 7.
    result = re.sub(r"""'(?:''|[^'\n])*'|"(?:`.|[^"\n])*" """.strip(), portable_literal, result)
    out.write_bytes(result.encode("ascii"))


if __name__ == "__main__":
    installer(Path(sys.argv[1]))
