#!/usr/bin/env python3
"""Photograph the real UI of a clean, offline TV AVD in both languages and both themes."""
import argparse
import json
from pathlib import Path
import re
import runpy
import time

lab = runpy.run_path("tools/check-app-update.py")
pkg = lab["PKG"]
adb, shell, control = lab["adb"], lab["shell"], lab["control"]
out = Path("docs/screenshots")
translations = json.loads(Path("companion/src/main/assets/fr.json").read_text())


def dashboard():
    # Returning from a touch-driven settings dialog should restore D-pad focus.
    shell("input", "keyevent", "KEYCODE_DPAD_LEFT")
    shell("am", "start", "-S", "-W", "-n", pkg + "/.Dashboard")
    time.sleep(1)


def capture(name, screen):
    time.sleep(1)
    if not any(pkg + "/." + screen in line and "mResumedActivity:" in line
               for line in shell("dumpsys", "activity", "activities").splitlines()):
        raise RuntimeError(f"Expected {screen}")
    image = adb("exec-out", "screencap", "-p")
    if image[:8] != b"\x89PNG\r\n\x1a\n" or image[16:24] != b"\0\0\5\0\0\0\2\xd0":
        raise RuntimeError("Unexpected screenshot size")
    file = out / f"{name}-{theme}-{language}.png"
    file.write_bytes(image)
    print(file, flush=True)


def button(text):
    return translations[text] if language == "fr" else text


def select(*labels, suffix=False):
    pattern = "|".join(re.escape(button(label)) + (".*" if suffix else "") for label in labels)
    control(pattern)


def keys(*buttons):
    for name in buttons:
        code = name if name == "BACK" else "DPAD_" + name
        shell("input", "keyevent", "KEYCODE_" + code)
        time.sleep(0.45)


def photograph():
    dashboard()
    control("Settings and updates|Réglages et mises à jour")
    control("(Language|Langue).*")
    control("Français" if language == "fr" else "English")
    select("Theme", suffix=True)
    select(theme.title())
    # Keep the update state independent of release dates or network access.
    if any(n.get("text") == button("Automatic checks") and n.get("checked") == "true"
           for n in lab["nodes"]()):
        select("Automatic checks")
    keys("LEFT")
    capture("settings", "SettingsActivity")

    dashboard()
    capture("home", "Dashboard")
    keys("RIGHT", "CENTER")
    capture("setup", "GuideActivity")
    for step in (2, 3, 4):
        keys("CENTER")
        capture(f"setup-{step}", "GuideActivity")

    dashboard()
    keys("CENTER")
    capture("prime", "PlayerActivity")
    select("Auto-resume after switch")
    control(re.escape(button("Cancel")), click=False)
    capture("prime-resume", "PlayerActivity")
    select("Cancel")
    select("Hide extra offers")
    select("Enable")
    select("Tabs and start page")
    select("Home")
    control("Prime")
    select("Sports")
    keys("LEFT")
    capture("tabs", "PrimeTabsActivity")
    select("Restore all tabs")
    keys("BACK")
    select("Hide extra offers")
    select("Create copy", "Manage copy", "Manage copy and updates")
    control(re.escape(button("Update alerts for this copy")), click=False)
    keys("LEFT")
    capture("copies", "CopiesActivity")

    dashboard()
    keys("DOWN", "CENTER")
    capture("netflix", "PlayerActivity")
    dashboard()
    keys("DOWN", "DOWN", "CENTER")
    capture("disney", "PlayerActivity")
    select("Morphe sources and patches")
    keys("LEFT")
    capture("patches", "PatchesActivity")


if __name__ == "__main__":
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("--output", type=Path, default=out)
    args.add_argument("--language", choices=["en", "fr"])
    args.add_argument("--theme", choices=["light", "dark"])
    options = args.parse_args()
    out = options.output
    lab["require_tv"]()
    if shell("getprop", "ro.build.version.sdk") != "30" or not shell("pm", "path", pkg, check=False):
        raise SystemExit("Install a current build on a fresh English Android TV 11 AVD first.")
    out.mkdir(exist_ok=True, parents=True)
    for language in ([options.language] if options.language else ["en", "fr"]):
        for theme in ([options.theme] if options.theme else ["light", "dark"]):
            photograph()
