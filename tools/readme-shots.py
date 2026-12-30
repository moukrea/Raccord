#!/usr/bin/env python3
"""Build the Android mark and README artwork. Frame real TV screenshots without changing their content."""
import argparse
import base64
from pathlib import Path
import re
import shutil
import xml.etree.ElementTree as ET

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "assets"
APP = ROOT / "companion/src/main"
FONTS = ROOT / "docs/fonts"
MINT = "#63e4cb"
NAVY = "#101a2d"


def data(path, mime="image/png"):
    return "data:" + mime + ";base64," + base64.b64encode(path.read_bytes()).decode()


def draw(browser):
    def part(name, colour):
        text = (ASSETS / (name + ".svg")).read_text()
        return re.sub(r"^<svg[^>]*>\s*|\s*</svg>\s*$", "", text).replace("currentColor", colour)

    icon = ASSETS / "icon.svg"
    icon.write_text('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">\n'
                    '  <g transform="translate(3 3) scale(.94)">\n    ' + part("squircle", MINT) + '\n    ' +
                    part("logo", NAVY) + '\n  </g>\n</svg>\n')
    shutil.copyfile(icon, ROOT / "docs/icon.svg")
    vector = ['<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="44dp"',
              '    android:height="44dp" android:viewportWidth="100" android:viewportHeight="100">']
    for path in ET.parse(icon).getroot().iter('{http://www.w3.org/2000/svg}path'):
        stroke = 'android:strokeColor="#101a2d" android:strokeWidth="6.6" android:strokeLineCap="round" android:strokeLineJoin="round" ' if path.get("stroke") else ""
        colour = {"#fff": "#ffffff", "none": "#00000000"}.get(path.get("fill"), path.get("fill"))
        vector.append(f'    <path android:fillColor="{colour}" {stroke}android:pathData="{path.get("d")}"/>')
    (APP / "res/drawable/icon.xml").write_text("\n".join(vector + ["</vector>", ""]))
    page = browser.new_page(viewport={"width": 256, "height": 256})
    page.set_content(f'<style>body{{margin:0}}</style><img width="256" src="{data(icon,"image/svg+xml")}">')
    page.screenshot(path=ASSETS / "icon-256.png", omit_background=True)
    page.close()
    font = data(FONTS / "ibm-plex-sans-latin-600-normal.woff2", "font/woff2")
    page = browser.new_page(viewport={"width": 480, "height": 130}, device_scale_factor=2)
    # Knock the symbol out of solid white. Its holes show the actual player's gradient.
    mask = ASSETS / "tile-mask.svg"
    mask.write_text('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">\n'
                    '  <mask id="cut"><rect width="100" height="100" fill="#fff"/>' +
                    part("logo", "#000") + '</mask>\n  <g transform="translate(3 3) scale(.94)" mask="url(#cut)">\n    ' +
                    part("squircle", "#fff") + '\n  </g>\n</svg>\n')
    for name, ink in [("light", "#141414"), ("dark", "#f2f2f0"), ("mask", "#fff")]:
        artwork = mask if name == "mask" else icon
        filename = "tile-mask.png" if name == "mask" else f"header-{name}.png"
        page.set_content(f"""<!doctype html><meta charset="utf-8"><style>
            @font-face{{font-family:Plex;src:url({font});font-weight:600}}
            body{{margin:0}}header{{display:inline-flex;align-items:center;gap:26px;height:98px;
            font:600 60px Plex;letter-spacing:-.03em;color:{ink}}}img{{margin-left:-3px}}
            </style><header><img width="104" height="104" src="{data(artwork,'image/svg+xml')}">Raccord</header>""")
        page.evaluate("document.fonts.ready")
        page.locator("header").screenshot(path=ASSETS / filename, omit_background=True)
    page.close()
    banner = APP / "res/drawable-xhdpi/banner.png"
    banner.parent.mkdir(exist_ok=True)
    page = browser.new_page(viewport={"width": 640, "height": 360})
    page.set_content(f'<style>body{{margin:0;background:#101a2d;display:grid;place-items:center;height:100vh}}</style>'
                     f'<img width="460" src="{data(ASSETS / "header-dark.png")}">')
    page.screenshot(path=banner)
    page.close()


def fonts():
    from fontTools.ttLib import TTFont
    for weight in (400, 600):
        face = TTFont(FONTS / f"ibm-plex-sans-latin-{weight}-normal.woff2", recalcTimestamp=False)
        face.flavor = None
        face.save(APP / f"assets/fonts/plex-{weight}.ttf")


def shots(browser):
    page = browser.new_page(viewport={"width": 1424, "height": 864})
    for language in ("en", "fr"):
        for theme in ("light", "dark"):
            source = ROOT / f"docs/screenshots/home-{theme}-{language}.png"
            target = ASSETS / f"screenshot-{theme}{'-fr' if language == 'fr' else ''}.png"
            alpha = .55 if theme == "dark" else .28
            page.set_content(f"""<!doctype html><style>
                body{{margin:72px}}img{{display:block;border-radius:20px;
                box-shadow:0 20px 56px rgb(0 0 0 / {alpha})}}
                </style><img src="{data(source)}">""")
            assert page.locator("img").evaluate("img=>img.naturalWidth===1280 && img.naturalHeight===720")
            page.screenshot(path=target, omit_background=True)
    page.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--brand-only", action="store_true")
    parser.add_argument("--fonts", action="store_true")
    args = parser.parse_args()
    if args.fonts:
        fonts()
    with sync_playwright() as pw:
        browser = pw.chromium.launch()
        draw(browser)
        if not args.brand_only:
            shots(browser)
        browser.close()
