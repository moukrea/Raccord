#!/usr/bin/env python3
"""Regenerate the optional Prime Video account settings QR. Build uses the committed vector."""
from pathlib import Path
import qrcode

url = "https://www.primevideo.com/settings/parental-controls"
qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, border=4)
qr.add_data(url)
qr.make(fit=True)
pixels = qr.get_matrix()
n = len(pixels)
paths = []
for y, row in enumerate(pixels):
    x = 0
    while x < n:
        if not row[x]:
            x += 1
            continue
        start = x
        while x < n and row[x]:
            x += 1
        paths.append(f"M{start},{y}H{x}v1H{start}Z")
dest = Path(__file__).resolve().parents[1] / "companion/src/main/res/drawable/prime_pin.xml"
dest.write_text(f"""<!-- {url} -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="232dp" android:height="232dp"
    android:viewportWidth="{n}" android:viewportHeight="{n}">
    <path android:fillColor="#FFFFFF" android:pathData="M0,0H{n}V{n}H0Z"/>
    <path android:fillColor="#071422" android:pathData="{''.join(paths)}"/>
</vector>
""", encoding="utf-8")
