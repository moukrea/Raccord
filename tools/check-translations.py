#!/usr/bin/env python3
"""Check that every localizable app and copy-engine string has one translation."""
from pathlib import Path
import json
import re

root = Path("companion/src")
strings = set()
for part in ("main/java", "engine/java"):
    for path in (root / part).rglob("*.java"):
        for quoted in re.findall(r'\btr\(("(?:[^"\\]|\\.)*")\)', path.read_text()):
            strings.add(json.loads(quoted))
pairs = json.loads((root / "main/assets/fr.json").read_text(), object_pairs_hook=list)
table = dict(pairs)
assert len(table) == len(pairs), "Duplicate translation"
assert not strings - table.keys(), ("Missing", strings - table.keys())
assert not table.keys() - strings, ("Unused", table.keys() - strings)
for source, target in pairs:
    assert isinstance(target, str) and target.strip(), source
print(f"PASS · {len(strings)} translated labels and messages")
