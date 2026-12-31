#!/usr/bin/env python3
"""Photograph the real UI of a clean, offline TV AVD in both languages and both themes."""
import argparse
import json
from pathlib import Path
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


if __name__ == "__main__":
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("--output", type=Path, default=out)
    out = args.parse_args().output
    lab["require_tv"]()
    if shell("getprop", "ro.build.version.sdk") != "30" or not shell("pm", "path", pkg, check=False):
        raise SystemExit("Install a current build on a fresh English Android TV 11 AVD first.")
    out.mkdir(exist_ok=True, parents=True)
    for language in ["en", "fr"]:
        for theme in ["light", "dark"]:
            dashboard()
            control("Settings and updates|Réglages et mises à jour")
            control("(Language|Langue).*")
            control("Français" if language == "fr" else "English")
            control(button("Theme") + ".*")
            control(button(theme.title()))
            # Use a reproducible offline state independent of release dates or network access.
            if any(n.get("text", "").startswith(button("Automatic checks")) and
                   n.get("text", "").endswith(button("On")) for n in lab["nodes"]()):
                control(button("Automatic checks") + ".*")
            shell("input", "keyevent", "KEYCODE_DPAD_LEFT")
            capture("settings", "SettingsActivity")
            dashboard()
            capture("home", "Dashboard")
            for name, title, screen in [
                ("setup", "ADB setup and permissions", "GuideActivity"),
                ("copies", "Patched copies   ·   No ADB", "CopiesActivity"),
                ("prime", "Prime Video   ·   Offers and purchases", "PrimeActivity")
            ]:
                control(button(title))
                shell("input", "keyevent", "KEYCODE_DPAD_LEFT")
                capture(name, screen)
                if name == "prime":
                    control(button("Auto-resume after switch   ·   ") + ".*")
                    control(button("Cancel"), click=False)
                    capture("prime-resume", screen)
                    control(button("Cancel"))
                    control(button("Tabs and start page"), click=False)
                    control(button("Tabs and start page"))
                    control(button("Home") + ".*")
                    control("Prime")
                    control(button("Sports") + ".*")
                    shell("input", "keyevent", "KEYCODE_DPAD_LEFT")
                    capture("tabs", "PrimeTabsActivity")
                    control(button("Restore all tabs"))
                    shell("input", "keyevent", "KEYCODE_BACK")
                if name == "setup":
                    for step in (2, 3, 4):
                        control(button("Continue"))
                        shell("input", "keyevent", "KEYCODE_DPAD_LEFT")
                        capture(f"setup-{step}", screen)
                shell("input", "keyevent", "KEYCODE_BACK")
