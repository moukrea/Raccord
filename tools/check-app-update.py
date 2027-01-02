#!/usr/bin/env python3
"""Exercise Raccord's updater with an offline release fixture on a disposable Android TV."""
import os
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PKG = "dev.cadence.companion"
FIXTURE = Path("out/lab/update-test.apk")
OUT = Path(".work/update-test")
INSTALLERS = {"com.google.android.packageinstaller", "com.android.packageinstaller",
              "com.android.permissioncontroller", "com.google.android.permissioncontroller"}


def adb(*args, check=True):
    return subprocess.run(["adb", "-P", "5049", "-s", "emulator-5576", *args],
                          check=check, stdout=subprocess.PIPE, timeout=120).stdout


def shell(*args, **kwargs):
    return adb("shell", *args, **kwargs).decode(errors="replace").strip()


def require_tv():
    if (os.getenv("TEST_ADB_PORT") != "5049" or os.getenv("TEST_AVD_SERIAL") != "emulator-5576"
            or shell("getprop", "ro.kernel.qemu") != "1"
            or adb("emu", "avd", "name").splitlines()[0] != b"cadencetv"
            or shell("getprop", "ro.build.version.sdk") not in {"30", "34"}):
        raise SystemExit("A disposable Android TV 11 or 14 AVD is required")


def wait_for(predicate, description, timeout=90):
    until = time.monotonic() + timeout
    while time.monotonic() < until:
        result = predicate()
        if result:
            return result
        time.sleep(1)
    raise RuntimeError(f"Timeout waiting for {description}")


def nodes():
    raw = shell("uiautomator dump /sdcard/raccord-update.xml >/dev/null && cat /sdcard/raccord-update.xml",
                check=False)
    if "<hierarchy" not in raw or "</hierarchy>" not in raw:
        return []
    raw = raw[raw.index("<hierarchy"):raw.rindex("</hierarchy>") + len("</hierarchy>")]
    return [node.attrib for node in ET.fromstring(raw).iter("node")]


def control(pattern, *, click=True, installer=False):
    def match():
        items = nodes()
        if installer and not any("Raccord" in n.get("text", "") for n in items):
            return None
        for node in items:
            if node.get("enabled") != "true" or not re.fullmatch(pattern, node.get("text", ""), re.I | re.S):
                continue
            if click and node.get("clickable") != "true":
                continue
            if node["package"] not in (INSTALLERS if installer else {PKG}):
                raise RuntimeError("Unexpected foreground application")
            return node
        return None

    node = wait_for(match, pattern)
    print("TV ·", node["text"], flush=True)
    if click:
        left, top, right, bottom = map(int, re.findall(r"[0-9]+", node["bounds"]))
        shell("input", "tap", str((left + right) // 2), str((top + bottom) // 2))
        time.sleep(1)


def metadata(version):
    info = shell("dumpsys", "package", PKG)
    if f"versionName={version}\n" not in info:
        return None
    return re.search(r"firstInstallTime=(.+)", info)[1]


def main():
    require_tv()
    if shell("pm", "path", PKG, check=False):
        raise SystemExit("Refusing to replace an installed app")
    target = ET.parse("companion/src/main/AndroidManifest.xml").getroot()
    version = target.get("{http://schemas.android.com/apk/res/android}versionName")
    OUT.mkdir(parents=True, exist_ok=True)
    if b"Success" not in adb("install", FIXTURE):
        raise RuntimeError("Could not install the updater test fixture")
    first = metadata("0.0.1")
    if not first:
        raise RuntimeError("Only the disposable updater fixture can run this test")
    try:
        shell("appops", "set", PKG, "REQUEST_INSTALL_PACKAGES", "allow")
        shell("am", "start", "-W", "-S", "-n", PKG + "/.Dashboard")
        control("Update +" + re.escape(version))
        control("Update +" + re.escape(version))
        control(r"[\s\S]*Test update using the local APK[\s\S]*", click=False)
        control("Update")
        control("Install|Update", installer=True)
        if wait_for(lambda: metadata(version), version, timeout=150) != first:
            raise RuntimeError("Android replaced the app instead of updating it")
        # Android can report the new version while PackageManager still holds the app frozen.
        # Wait for the old process to exit and retry only if the launch has not reached Dashboard.
        time.sleep(3)
        def reopen():
            shell("am", "start", "-W", "-n", PKG + "/.Dashboard", check=False)
            time.sleep(1)
            return any(PKG + "/.Dashboard" in row and ("mResumedActivity:" in row or "topResumedActivity=" in row)
                       for row in shell("dumpsys", "activity", "activities").splitlines())
        wait_for(reopen, "new Dashboard")
        control("Settings and updates", click=False)
        print(f"PASS · self-update 0.0.1 → {version}, signed fixture, preserved installation and restart")
    except Exception:
        (OUT / "error.png").write_bytes(adb("exec-out", "screencap", "-p"))
        print([x["text"][:150] for x in nodes() if x.get("text")])
        raise
    finally:
        shell("appops", "set", PKG, "REQUEST_INSTALL_PACKAGES", "deny")


if __name__ == "__main__":
    main()
