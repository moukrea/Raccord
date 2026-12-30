#!/usr/bin/env python3
"""Exercise the unpacked guide without the network, a device or the real clipboard."""
from pathlib import Path
import sys
from playwright.sync_api import sync_playwright

CHAPTERS = ["start", "install", "demo", "match", "copies", "prime", "updates", "troubleshooting", "privacy"]


def check(browser, folder, language, scheme):
    page = browser.new_page(locale=language, color_scheme=scheme, reduced_motion="reduce")
    page.set_default_timeout(10000)
    page.context.set_offline(True)
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.on("request", lambda request: errors.append(request.url) if not request.url.startswith("file:") else None)
    page.on("requestfailed", lambda request: errors.append((request.url, request.failure)))
    page.add_init_script("""Object.defineProperty(navigator, "clipboard", {value: {
        writeText: async text => { if (window.deny) throw Error("offline"); window.copied = text }
    }});""")
    page.goto((folder / "Start.html").as_uri())
    page.wait_for_selector("html[data-ready]")
    assert page.locator("html").get_attribute("lang") == language
    assert page.locator("html").get_attribute("data-theme") == scheme
    assert page.locator("article").evaluate_all("items => items.map(el => el.id)") == CHAPTERS
    page.evaluate("document.fonts.ready")
    assert page.evaluate("document.fonts.check('16px Plex')")
    assert page.evaluate("Array.from(document.querySelectorAll('a[href^=\"#\"]')).every(a=>document.getElementById(a.hash.slice(1)))")
    assert page.locator(".navGroup a").count() == len(CHAPTERS)
    for width in (320, 390, 768, 1280):
        page.set_viewport_size({"width": width, "height": 800})
        for key in CHAPTERS:
            page.evaluate("id => {location.hash = id}", key)
            page.wait_for_selector("article#" + key + ":visible")
            assert page.locator("article:visible").count() == 1
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), (key, width)
            assert page.locator("#locale").get_attribute("href").endswith("#" + key)
    page.locator('a.brand').click()
    page.wait_for_selector("#start:visible")
    page.locator("#start .zoom").click()
    assert page.locator("dialog").is_visible()
    page.keyboard.press("Escape")
    assert not page.locator("dialog").is_visible()
    for name in ("dark", "light"):
        page.locator("#theme").select_option(name)
        page.wait_for_function("""mode => Array.from(document.querySelectorAll("[data-shot]")).every(img =>
            img.src.includes("-"+mode+"-") && img.complete && img.naturalWidth===1280 && img.naturalHeight===720)""", arg=name)
    page.locator('a[href="#install"]').first.click()
    for os_name, command in (("windows", r".\setup-tv.ps1"), ("unix", "bash setup-tv.sh --guide")):
        page.locator(f'[data-os] [value="{os_name}"]').click()
        panel = page.locator("[data-platform]:visible")
        assert panel.locator("code").last.inner_text() == command
        page.evaluate("window.deny = false")
        panel.locator("[data-copy]").first.click()
        expected = panel.locator(".command code").first.inner_text()
        assert "https://github.com/moukrea/Raccord/releases/latest/download/install." in expected
        assert page.evaluate("window.copied") == expected
        page.evaluate("window.deny = true")
        panel.locator("[data-copy]").last.click()
        assert page.evaluate("getSelection().toString()") == command
    page.locator('#modes a[href="#demo"]').click()
    for value, label in (("23.976", "119.88"), ("24", "24"), ("25", "50"), ("30", "60")):
        page.locator(f'[data-rates] [value="{value}"]').click()
        assert page.locator("#mode").inner_text().replace(",", ".") == label + " Hz"
        assert page.locator(".tape span").count() == 12
        if value == "24":
            assert page.locator("#cycles").inner_text().startswith("3 · 2 · 3 · 2 · 3 · 2")
    page.locator("#step").click()
    assert page.locator(".tape .active").all_inner_texts() == ["2", "2"]
    page.locator("#run").click()
    page.wait_for_function("document.querySelector('.tape .active').textContent !== '2'")
    page.locator("#run").click()
    assert page.locator("#run").get_attribute("aria-pressed") == "false"
    page.set_viewport_size({"width": 390, "height": 820})
    page.locator("#menu").click()
    assert page.locator("#chapters").is_visible()
    page.locator("#find").fill("zzzzz")
    assert page.locator("#none").is_visible()
    page.locator("#find").fill("prime video")
    page.locator('.navGroup a[href="#prime"]').click()
    page.wait_for_selector("#prime:visible")
    assert not page.locator("#chapters").is_visible()
    page.locator("#locale").click()
    page.wait_for_selector("#prime:visible")
    assert page.locator("html").get_attribute("lang") != language
    assert not errors, errors
    page.close()
    print(f"PASS · {language}, offline navigation, 9 chapters at 4 widths, remote-free setup, clipboard fallback, timing demo")


if __name__ == "__main__":
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parents[1]
    with sync_playwright() as pw:
        chromium = pw.chromium.launch()
        for language, scheme in (("en", "light"), ("fr", "dark")):
            check(chromium, root, language, scheme)
        chromium.close()
