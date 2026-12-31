#!/usr/bin/env python3
"""Exercise the unpacked guide without the network, a device or the real clipboard."""
from pathlib import Path
import sys
from playwright.sync_api import sync_playwright

CHAPTERS = ["start", "install", "demo", "match", "copies", "patches", "prime", "updates", "troubleshooting", "privacy"]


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
    assert page.evaluate("Array.from(document.querySelectorAll('a[href^=\"#\"]')).every(a=>document.getElementById(a.hash.slice(1).replace(/^demo-(judder|micro|pacing|control)$/, 'demo')))")
    assert page.locator(".navGroup a").count() == len(CHAPTERS)
    assert page.locator('#copies img[data-shot="prime-resume"]').count() == 1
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
    for os_name, command in (("windows", r".\setup-tv.ps1"), ("mac", "bash setup-tv.sh --guide"),
                             ("linux", "bash setup-tv.sh --guide")):
        page.locator(f'[data-os] [value="{os_name}"]').click()
        panel = page.locator("[data-platform]:visible")
        assert panel.locator(".command code").last.text_content() == command
        page.evaluate("window.deny = false")
        panel.locator("[data-copy]").first.click()
        expected = panel.locator(".command code").first.inner_text()
        assert "https://github.com/moukrea/Raccord/releases/latest/download/install." in expected
        assert page.evaluate("window.copied") == expected
        page.evaluate("window.deny = true")
        panel.locator("summary").click()
        panel.locator("[data-copy]").last.click()
        assert page.evaluate("getSelection().toString()") == command
    for i in range(1, 6):
        page.locator("#advance").click()
        assert page.locator(".stage-links [aria-current]").get_attribute("value") == str(i)
        assert page.locator("[data-stage]:visible").count() == 1
        if i == 3:
            for channel, count in (("network", 1), ("wireless", 2), ("usb", 0), ("ready", 0)):
                page.locator(f'[data-channel] [value="{channel}"]').click()
                assert page.locator("[data-route]:visible").count() == 1
                assert page.locator(".sample:visible").count() == count
                assert page.locator("[data-route]:visible").get_attribute("data-route") == channel
    assert page.locator("#advance").is_hidden()
    page.locator("#previous").click()
    page.locator("#expand").click()
    assert page.locator("[data-stage]:visible").count() == 6
    page.locator("#expand").click()
    page.locator(".tour summary").click()
    assert page.locator(".tour img:visible").count() == 4
    page.locator("#modes a[href='#demo']").click()
    assert page.locator("#run").get_attribute("aria-pressed") == "false"
    for key, hz, first, second, count in [("judder", "24", 50, 41.7, 8), ("pacing", "50", 50, 40, 10),
                                          ("micro", "23.976", 83.3, 41.7, 8), ("control", "60", 33.3, 33.3, 8)]:
        page.locator(f'[data-scene] [value="{key}"]').click()
        assert page.locator("#locale").get_attribute("href").endswith("#demo-" + key)
        assert page.locator(".matched [data-hz]").inner_text().replace(",", ".") == hz + " Hz"
        assert page.locator(".fixed .tape span").count() == count, (key, count, page.locator(".fixed .tape span").count())
        held = [float(v.replace(",", ".")) for v in page.locator(".tape .active").all_text_contents()]
        assert held == [first, second], (key, held)
        images = page.locator("canvas").evaluate_all("items => items.map(c => c.toDataURL())")
        assert (images[0] == images[1]) == (key == "control")
        page.locator("#scrub").focus()
        page.keyboard.press("Home")
        assert page.locator("#scrub").input_value() == "0"
        for _ in range(3):
            previous = int(page.locator("#scrub").input_value())
            page.locator("#step").click()
            assert int(page.locator("#scrub").input_value()) > previous
        if key == "micro":
            assert page.locator(".hold").count() == 1
            page.locator("#event").click()
            assert page.locator(".active.hold").count() == 1
            page.locator("[data-speed] [value=real]").click()
            page.locator("#run").click()
            page.wait_for_selector("#run[aria-pressed=false]")
            assert int(page.locator("#scrub").input_value()) >= 9999
        if key == "pacing":
            assert page.locator(".fixed .tape span").evaluate_all(
                "items => items.map(b => Number(b.style.flexGrow))") == [6000,4000,6000,4000,4000] * 2
        if key == "judder":
            page.locator("#run").click()
            page.wait_for_function("document.querySelector('#scrub').valueAsNumber !== " + page.locator("#scrub").input_value())
            page.locator("#run").click()
            assert page.locator("#run").get_attribute("aria-pressed") == "false"
    page.locator("#run").click()
    page.locator("a.brand").click()
    page.wait_for_selector("#start:visible")
    assert page.locator("#run").get_attribute("aria-pressed") == "false"
    page.locator("a[href='#demo-micro']").first.click()
    page.wait_for_selector('#timing[data-example=micro]:visible')
    assert page.locator(".active.hold").count() == 1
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
    print(f"PASS · {language}, offline navigation, {len(CHAPTERS)} chapters at 4 widths, guided setup, clipboard fallback, four synchronized scenes")


if __name__ == "__main__":
    root = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parents[1]
    with sync_playwright() as pw:
        chromium = pw.chromium.launch()
        for language, scheme in (("en", "light"), ("fr", "dark")):
            check(chromium, root, language, scheme)
        chromium.close()
