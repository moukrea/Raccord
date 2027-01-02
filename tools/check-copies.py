#!/usr/bin/env python3
"""Exercise the TV copy builder, update alert and package installer using test fixtures only."""
import os
import io
import zipfile
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

MANAGER = "dev.cadence.companion"
MODULE = "dev.cadence.addon"
ORIGINAL = "com.amazon.amazonvideo.livingroom"
COPY = "dev.cadence.alt.prime"
SECOND = "com.disney.disneyplus"
OUT = Path(".work/copies")
FIXTURES = Path("out/lab")
INSTALLERS = {"com.google.android.packageinstaller", "com.android.packageinstaller",
              "com.android.permissioncontroller", "com.google.android.permissioncontroller"}


def adb(*args, check=True):
    return subprocess.run(["adb", "-P", "5049", "-s", "emulator-5576", *args],
                          check=check, stdout=subprocess.PIPE, timeout=120).stdout


def shell(*args, **kwargs):
    return adb("shell", *args, **kwargs).decode(errors="replace").strip()


def screen(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def wait_for(predicate, description, timeout=80):
    until = time.monotonic() + timeout
    while time.monotonic() < until:
        result = predicate()
        if result:
            return result
        time.sleep(1)
    raise RuntimeError(f"Timeout waiting for {description}")


def control(pattern, *, click=True, installer=False, button=False, checked=None):
    # This file exists only in the temporary QEMU image. No dump from a real Android session.
    def match():
        raw = shell("uiautomator dump /sdcard/raccord-test.xml >/dev/null && cat /sdcard/raccord-test.xml",
                    check=False)
        if "<hierarchy" not in raw or "</hierarchy>" not in raw:
            return None
        raw = raw[raw.index("<hierarchy"):raw.rindex("</hierarchy>") + len("</hierarchy>")]
        nodes = [node.attrib for node in ET.fromstring(raw).iter("node")]
        if installer and not any(node["text"] == installer for node in nodes):
            return None
        for node in nodes:
            if node["enabled"] != "true" or not re.fullmatch(pattern, node["text"], re.I | re.S):
                continue
            if checked is not None and (node["checkable"] != "true" or node["checked"] != str(checked).lower()):
                continue
            if button and not node["class"].endswith("Button"):
                continue
            if node["package"] not in (INSTALLERS if installer else {MANAGER}):
                raise RuntimeError("Unexpected foreground application")
            return node
        return None

    node = wait_for(match, pattern)
    print("TV ·", node["text"], flush=True)
    if click:
        left, top, right, bottom = map(int, re.findall(r"[0-9]+", node["bounds"]))
        shell("input", "tap", str((left + right) // 2), str((top + bottom) // 2))
        time.sleep(1)


def open_prime():
    shell("am", "start", "-W", "-S", "-n", MANAGER + "/.Dashboard")
    control("Prime Video.*")
    control("Tabs and start page", click=False)


def open_copies():
    control("Create copy|Manage copy and updates|Update copy")
    control("Update alerts for this copy", click=False)


def separate_settings():
    shell("am", "start", "-W", "-S", "-n", MANAGER + "/.Dashboard")
    control(r"Disney\+.*")
    control("Frame rate matching", checked=True, click=False)
    control("Morphe sources and patches")
    control("TV Stream Patches.*", click=False)
    control("Selected patches.*0", click=False)
    control("Back")
    open_copies()
    control("Update alerts for this copy", checked=False, click=False)
    control("Back")
    shell("input", "keyevent", "KEYCODE_BACK")
    control("Netflix.*")
    control("Netflix uses the official app", click=False)
    if "Morphe sources" in shell("cat", "/sdcard/raccord-test.xml"):
        raise RuntimeError("Netflix must only offer official app controls")
    print("PASS · separate sources, alert preferences and Netflix official app controls")


def install_copy(code):
    control("Create copy" if code == 700 else "Update copy")
    control("Prepare")
    control("Install copy")
    control("Install|Installer|Update|Mettre à jour", installer="Cadence · Test local")

    def metadata():
        info = shell("dumpsys", "package", COPY)
        if f"versionCode={code} " not in info:
            return None
        return re.search(r"firstInstallTime=(.+)", info)[1]

    return wait_for(metadata, f"installation {code}")


def prime_tabs():
    control("Auto-resume after switch", checked=False)
    control("Cancel")
    control("Auto-resume after switch", checked=False)
    control("Enable")
    control("Auto-resume after switch", checked=True)
    control("Auto-resume after switch", checked=False, click=False)
    control("Hide extra offers", checked=False)
    control("Enable")
    control("Tabs and start page")
    control("Subscriptions.*Hidden by filter", click=False)
    control("Home", checked=True)
    control("Cancel")
    control("Home", checked=True)
    control("Prime")
    control("Start page.*Prime")
    control("Movies")
    control("Start page.*Movies", click=False)
    control("Back")
    control("Hide extra offers", checked=True)
    control("Tabs and start page")
    control("Subscriptions", checked=True, click=False)
    control("Start page.*Movies", click=False)
    control("Restore all tabs")
    control("Start page.*Home", click=False)
    control("Back")
    control("Tabs and start page", click=False)


def extra_patch():
    # No third-party code or network traffic. A signed lab bundle only changes a log message.
    control("Morphe sources.*")
    control("Install patch module")
    control("Download")
    control("Install|Installer", installer="Raccord · Patch module")
    control("Patch module installed.", click=False)
    control("TV Stream Patches.*")
    control("Download")
    control("The download did not match its checksum.", click=False)
    control("Add from GitHub")
    control("owner/repository", click=False)
    shell("input", "text", "lab/raccord")
    control("lab/raccord", click=False)
    control("Download")
    control("Trust and list")
    control("Save selection", click=False)
    xml = shell("cat", "/sdcard/raccord-test.xml")
    if "Phone only" in xml or "Other version" in xml:
        raise RuntimeError("Incorrect form factor or version filtering")
    control("Lab caption")
    control("Select patch")
    control("Save selection")
    control("Selection saved.*", click=False)
    control("Back")
    print("PASS · module install, checksum refusal, explicit trust, TV and version filters")


def restore_module():
    # This disposable module was installed above. The manager owns both
    # the source and the selection. Removing the helper must not lose either.
    if b"Success" not in adb("uninstall", MODULE):
        raise RuntimeError("Unable to remove the lab module")
    open_prime()
    control("Install patch module", click=False)
    open_copies()
    control("Install patch module")
    control("Download", click=False)
    control("Cancel")
    control("Saved sources.*1", click=False)
    control("Install patch module")
    control("Download")
    control("Install|Installer", installer="Raccord · Patch module")
    # PackageManager can report a compatible module before the installer
    # delivers its result. Wait for the buttons to return to their final slots.
    control("Patch module installed.", click=False)
    control("Selected patches.*1", click=False)
    shell("input", "keyevent", "KEYCODE_BACK")
    control("Create copy", click=False)
    print("PASS · saved patches survive module removal, cancellation and reinstallation")


def verify_caption(app, expected):
    line = shell("pm", "path", app).splitlines()[0]
    if not line.startswith("package:/data/app/") or not line.endswith("/base.apk"):
        raise RuntimeError("Unexpected fixture path")
    data = adb("exec-out", "cat", line[len("package:"):])
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        found = any(b"Raccord fixture marker" in archive.read(n) for n in archive.namelist() if n.endswith(".dex"))
        if expected != found:
            raise RuntimeError("Unexpected test patch state")


def alert():
    active = shell("dumpsys", "notification").split("Ranking Config:", 1)[0]
    return re.search(r"NotificationRecord\(.*pkg=dev[.]cadence[.]companion .*id=7300\b", active)


def main():
    if (os.getenv("TEST_ADB_PORT") != "5049" or os.getenv("TEST_AVD_SERIAL") != "emulator-5576"
            or shell("getprop", "ro.kernel.qemu") != "1"
            or adb("emu", "avd", "name").splitlines()[0] != b"cadencetv"
            or shell("getprop", "ro.build.version.sdk") not in {"30", "34"}):
        raise SystemExit("A disposable Android TV 11 or 14 AVD is required")
    if any(shell("pm", "path", app, check=False) for app in (MANAGER, MODULE, ORIGINAL, COPY, SECOND)):
        raise SystemExit("Refusing to replace an installed package")
    with zipfile.ZipFile(FIXTURES / "manager-lab.apk") as manager:
        if not {"assets/fixture/module.bin", "assets/fixture/bundle.bin"} <= set(manager.namelist()):
            raise SystemExit("Test edition required")
    OUT.mkdir(parents=True, exist_ok=True)
    for name in ("manager-lab.apk", ORIGINAL + "-700.apk", SECOND + "-700.apk"):
        if b"Success" not in adb("install", FIXTURES / name):
            raise RuntimeError(f"Unable to install {name}")
    for package in (ORIGINAL, SECOND):
        if "versionName=0.7-lab" not in shell("dumpsys", "package", package):
            raise SystemExit("Synthetic TV fixtures required")
    shell("appops", "set", MANAGER, "REQUEST_INSTALL_PACKAGES", "allow")
    try:
        if shell("getprop", "ro.build.version.sdk") == "34":
            # Keep notification delivery separate from Android's runtime permission UI.
            shell("pm", "grant", MANAGER, "android.permission.POST_NOTIFICATIONS")
        open_prime()
        prime_tabs()
        extra_patch()
        restore_module()
        control("Update alerts for this copy", checked=False)
        first = install_copy(700)
        verify_caption(ORIGINAL, False)
        verify_caption(COPY, True)
        separate_settings()
        open_prime()
        open_copies()
        control("Update alerts for this copy", checked=True, click=False)
        control("Rebuild copy", click=False)
        screen("copies")
        if alert():
            raise RuntimeError("Unexpected update alert for an up-to-date copy")
        adb("install", "-r", FIXTURES / (ORIGINAL + "-701.apk"))
        wait_for(alert, "update notification")
        control("Update copy", click=False)
        screen("mise-a-jour")
        control("Back")
        control("Morphe sources.*")
        control("Clear selection")
        # The modal heading and its action have the same text.
        control("Keep the sources and deselect every extra patch for this player[?]", click=False)
        control("Clear selection", button=True)
        control("Selection saved.", click=False)
        control("Back")
        open_copies()
        if first != install_copy(701):
            raise RuntimeError("The Android install date changed")
        verify_caption(COPY, False)
        wait_for(lambda: not alert(), "notification dismissal")
        print("PASS · TV-built copy, notification, 700 → 701 update and automatic dismissal")
    except Exception:
        screen("error")
        raise
    finally:
        shell("appops", "set", MANAGER, "REQUEST_INSTALL_PACKAGES", "deny")
    # Exercise the installed update with the settings provider and the original still present.
    subprocess.run(["scripts/test-emulator.sh", "--copy", COPY], check=True, timeout=600)


if __name__ == "__main__":
    main()
