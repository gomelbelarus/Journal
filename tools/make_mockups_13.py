"""
Обновление макетов README (media/galaxy-*.png) под версию 1.3.

Скрипт правит готовые рендеры устройств:
  1. в нижней паре контурных кнопок подпись правой меняется с «ПОДЕЛИТЬСЯ» на «АНАЛИТИКА»
     (тем же шрифтом и кеглем, по центру кнопки);
  2. в правом верхнем углу рисуется круглая контурная кнопка «поделиться» с бликом —
     как в приложении после 1.3.

Геометрия панелей измерена по самим макетам и зафиксирована ниже.

Требования: pillow, numpy, cairosvg, шрифт Roboto Regular.
Запуск:  python3 tools/make_mockups_13.py
"""

import io
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

try:
    import cairosvg
except ImportError:
    cairosvg = None

MEDIA_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "media")
ROBOTO_CANDIDATES = [
    os.environ.get("ROBOTO_TTF", ""),
    "/tmp/r.ttf",
    "/usr/share/fonts/truetype/roboto/Roboto-Regular.ttf",
    "/home/user/.fonts/Roboto-Regular.ttf",
]

SHARE_SVG = """<svg xmlns="http://www.w3.org/2000/svg" width="{s}" height="{s}" viewBox="0 0 24 24" fill="none"
 stroke="{ink}" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">
<circle cx="18" cy="7.6" r="2.4"/><circle cx="6" cy="12" r="2.4"/><circle cx="18" cy="16.4" r="2.4"/>
<path d="M8.3,10.8 L15.7,8.4 M8.3,13.2 L15.7,15.6"/></svg>"""

# Панели макетов: файл, подпись, рамка подписи «ПОДЕЛИТЬСЯ», центр заголовка «ЖУРНАЛ»,
# правый край контента, радиус круглой кнопки.
PANELS = [
    dict(file="galaxy-s26-ultra-light.png", name="s26 light",
         label=(1271, 1429, 1406, 1425), title_cy=201, content_right=1494, radius=38),
    dict(file="galaxy-s26-ultra-dark.png", name="s26 dark",
         label=(1271, 1429, 1406, 1424), title_cy=199, content_right=1494, radius=38),
    dict(file="galaxy-fold-8-light.png", name="fold light cover",
         label=(583, 732, 1092, 1110), title_cy=255, content_right=804, radius=28),
    dict(file="galaxy-fold-8-light.png", name="fold light open",
         label=(2073, 2237, 1057, 1076), title_cy=228, content_right=1570, radius=37),
    dict(file="galaxy-fold-8-dark.png", name="fold dark cover",
         label=(583, 732, 1092, 1110), title_cy=253, content_right=803, radius=28),
    dict(file="galaxy-fold-8-dark.png", name="fold dark open",
         label=(2074, 2237, 1057, 1076), title_cy=227, content_right=1569, radius=37),
]

LABEL_TEXT = "АНАЛИТИКА"


def find_roboto():
    for path in ROBOTO_CANDIDATES:
        if path and os.path.isfile(path):
            return path
    raise SystemExit("Не найден Roboto-Regular.ttf — положите его в /tmp/r.ttf или задайте ROBOTO_TTF")


def pick_ink(region, dark_theme):
    """Цвет текста: самый частый оттенок среди самых тёмных (светлая тема) или светлых (тёмная)."""
    flat = region.reshape(-1, 3)
    ss = flat.sum(axis=1)
    # тёмная тема — светлый текст, светлая тема — тёмный
    cut = np.percentile(ss, 96) if dark_theme else np.percentile(ss, 4)
    sel = flat[ss > cut] if dark_theme else flat[ss < cut]
    if len(sel) == 0:
        return (240, 243, 252) if dark_theme else (10, 11, 14)
    colors, counts = np.unique(sel, axis=0, return_counts=True)
    return tuple(int(v) for v in colors[counts.argmax()])


def ring_background(a, box, pad=8, thickness=6):
    """Фон вокруг подписи — так узнаём цвет «внутри» контурной кнопки."""
    x0, x1, y0, y1 = box
    outer = a[max(0, y0 - pad - thickness):y1 + pad + thickness, max(0, x0 - pad - thickness):x1 + pad + thickness]
    mask = np.ones(outer.shape[:2], dtype=bool)
    h, w = outer.shape[:2]
    inner_y0, inner_x0 = pad, pad
    mask[inner_y0:inner_y0 + (y1 - y0) + 2 * pad, inner_x0:inner_x0 + (x1 - x0) + 2 * pad] = False
    flat = outer[mask]
    if len(flat) == 0:
        return (246, 247, 252)
    colors, counts = np.unique(flat.reshape(-1, 3), axis=0, return_counts=True)
    return tuple(int(v) for v in colors[counts.argmax()])


PRIMARY = {False: (77, 91, 143), True: (93, 105, 153)}  # акцент как у плашки «Смена «А»»


def blend(c1, c2, t):
    return tuple(int(round(a * (1 - t) + b * t)) for a, b in zip(c1, c2))


def share_icon(size, ink, sw):
    if cairosvg is None:
        return None
    svg = SHARE_SVG.format(s=size, ink="#%02X%02X%02X" % ink, sw=sw).encode()
    png = cairosvg.svg2png(bytestring=svg)
    return Image.open(io.BytesIO(png)).convert("RGBA")


def process(name, spec, roboto):
    path = os.path.join(MEDIA_DIR, name)
    im = Image.open(path).convert("RGB")
    a = np.asarray(im).astype(int)

    x0, x1, y0, y1 = spec["label"]
    dark_theme = "dark" in name
    bg = ring_background(a, spec["label"])
    ink = pick_ink(a[y0 - 3:y1 + 3, x0 - 3:x1 + 3], dark_theme)
    primary = PRIMARY[dark_theme]

    cap = y1 - y0 + 1
    font = ImageFont.truetype(roboto, int(round(cap / 0.71)))

    d = ImageDraw.Draw(im)
    pad = max(3, cap // 3)
    d.rectangle([x0 - pad, y0 - pad - 1, x1 + pad, y1 + pad + 1], fill=bg)
    d.text(((x0 + x1) / 2, (y0 + y1) / 2), LABEL_TEXT, font=font, fill=ink, anchor="mm")

    # круглая кнопка «поделиться» в правом верхнем углу
    r = spec["radius"]
    cx = spec["content_right"] - r
    cy = spec["title_cy"]
    border = blend(primary, bg, 0.45)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=border, width=max(2, r // 11))

    icon_size = int(round(r * 1.3))
    icon = share_icon(icon_size, primary, 1.9)
    if icon is not None:
        im.paste(icon, (cx - icon_size // 2, cy - icon_size // 2), icon)

    # блик: узкая светлая полоса по диагонали, обрезанная кругом
    streak = Image.new("RGBA", (2 * r, 2 * r), (0, 0, 0, 0))
    sd = ImageDraw.Draw(streak)
    sd.line([(int(r * 0.15), 2 * r), (2 * r, -int(r * 0.1))], fill=(255, 255, 255, 70), width=max(3, r // 5))
    mask = Image.new("L", (2 * r, 2 * r), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, 2 * r - 1, 2 * r - 1], fill=255)
    im.paste(streak, (cx - r, cy - r), Image.composite(streak.split()[3], Image.new("L", mask.size, 0), mask))

    im.save(path)
    print(f"  {spec['name']}: подпись -> {LABEL_TEXT}, шрифт {font.size}px, ink {ink}, "
          f"bg {bg}, primary {primary}, круг ({cx},{cy}) r{r}")


if __name__ == "__main__":
    roboto = find_roboto()
    for name in sorted({s["file"] for s in PANELS}):
        print(name)
        for spec in [s for s in PANELS if s["file"] == name]:
            process(name, spec, roboto)
