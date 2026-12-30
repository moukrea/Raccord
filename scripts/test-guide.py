#!/usr/bin/env python3
"""Exercise the unpacked local HTML instructions. No real ADB or system clipboard access."""

from pathlib import Path
import sys
from playwright.sync_api import sync_playwright


def main():
    root = Path(__file__).resolve().parents[1]
    folder = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else root
    pagefile = folder / "Demarrer.html"
    output = root / ".work" / "guide"
    output.mkdir(parents=True, exist_ok=True)
    windows = r".\setup-tv.ps1"
    unix = "bash setup-tv.sh --guide"
    with sync_playwright() as pw:
        browser = pw.chromium.launch()
        try:
            ctx = browser.new_context(offline=True, viewport={"width": 1366, "height": 820})
            ctx.set_default_timeout(30000)
            # Replace clipboard only within this isolated test page.
            ctx.add_init_script("""Object.defineProperty(navigator, "clipboard",
                {value:{writeText: async t => {if (window.refuse) throw new Error(); window.copied = t}}});""")
            page = ctx.new_page()
            errors, remote = [], []
            page.on("pageerror", lambda e: errors.append(str(e)))
            page.on("request", lambda r: remote.append(r.url) if not r.url.startswith("file:") else None)
            page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
            page.goto(pagefile.as_uri())
            assert page.locator("section:visible").count() == 1
            assert page.locator("#suivi-1").is_visible()
            assert page.locator("img").count() == 6
            assert page.evaluate("Array.from(document.images).every(i => i.complete && i.naturalWidth > 0)")
            for a in page.locator("a").all():
                target = a.get_attribute("href")
                if target.startswith("#"):
                    assert page.locator(target).count() == 1
                elif not target.startswith(("https://developer.android.com/", "https://www.primevideo.com/")):
                    assert (folder / target).is_file()
            page.screenshot(path=output / "home.png", full_page=True)
            page.locator("#suivi-1 .next").click()
            page.locator("#suivi-2 .next").click()
            page.wait_for_selector("#suivi-3:visible")
            page.locator("#suivi-3 summary").click()
            for os, cmd in (("mac", unix), ("win", windows), ("linux", unix)):
                page.select_option("#os", os)
                assert page.locator(".command:visible").count() == 1
                assert page.locator(".command:visible code").inner_text() == cmd
                adb = r".\platform-tools\adb.exe" if os == "win" else "./platform-tools/adb"
                lines = "\n".join(page.locator("pre:visible").all_text_contents()).splitlines()
                assert len(lines) == 6 and all(line.startswith(adb + " ") for line in lines)
                assert lines[3:] == [adb + " -s ID " + command for command in (
                    "install -r raccord.apk", "shell pm grant dev.cadence.companion android.permission.DUMP",
                    "shell appops set dev.cadence.companion SYSTEM_ALERT_WINDOW allow")]
                page.locator(".command:visible button").click()
                page.wait_for_function("cmd => window.copied === cmd", arg=cmd)
            page.locator("#suivi-3 summary").click()
            page.evaluate("window.refuse = true")
            page.locator(".command:visible button").click()
            page.wait_for_function("cmd => window.getSelection().toString() === cmd", arg=unix)
            page.locator("#suivi-3 .next").click()
            page.wait_for_selector("#suivi-4:visible")
            page.go_back()
            page.wait_for_selector("#suivi-3:visible")
            assert page.locator("#os").input_value() == "linux"
            page.locator("#copies").click()
            page.locator("#copies-1 .next").click()
            page.wait_for_selector("#copies-2:visible")
            assert page.locator("#copies").get_attribute("aria-current") == "page"
            page.locator("#copies-2 .step").click()
            page.wait_for_selector("#copies-1:visible")
            page.locator("#prime").click()
            page.wait_for_selector("#prime-1:visible")
            page.locator("#prime-1 .next").click()
            page.wait_for_selector("#prime-2:visible")
            assert page.locator("#prime").get_attribute("aria-current") == "page"
            assert page.locator("#prime-2 a[href*='settings/parental-controls']").count() == 1
            page.locator("#prime-2 .step").click()
            page.wait_for_selector("#prime-1:visible")
            sections = page.locator("section").evaluate_all("ss => ss.map(s => s.id)")
            assert len(sections) == 8
            for width in (320, 390, 870, 1280):
                page.set_viewport_size({"width": width, "height": 800})
                for step in sections:
                    page.evaluate("s => location.hash=s", step)
                    page.wait_for_selector("#" + step + ":visible")
                    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), (step, width)
                    if step == "suivi-3" and width in (390, 1280):
                        page.screenshot(path=output / f"guide-{width}.png", full_page=True)
                    if step == "suivi-3":
                        page.locator("#suivi-3 summary").click()
                        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), ("adb", width)
                        page.locator("#suivi-3 summary").click()
            assert not errors, errors
            assert not remote, remote
            print("PASS — guide local, 8 écrans, 4 largeurs, 3 systèmes, copie et sélection, 0 requête réseau")
        finally:
            browser.close()


if __name__ == "__main__":
    main()
