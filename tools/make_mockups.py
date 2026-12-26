"""
Генератор демонстрационных макетов для README (media/galaxy-*.png).

Макеты — это готовые рендеры устройств; скрипт не перерисовывает экран целиком,
а обновляет на них строку разделов «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ» + «ТАРА»: стирает
прежнюю широкую кнопку и рисует две компактные кнопки той же высоты и радиуса
(по одной на каждое наименование), с иконками и подписями в стиле приложения.

Требования: pillow, numpy, cairosvg, шрифт Roboto Regular.

Запуск:  python3 tools/make_mockups.py
"""

import io
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import cairosvg

MEDIA_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "media")

ROBOTO = os.environ.get("ROBOTO_TTF", "/usr/share/fonts/truetype/roboto/Roboto-Regular.ttf")
W_PER_PT = 11.767  # ширина «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ» в Roboto на 1 pt

TRANSFER_SVG = """<svg xmlns="http://www.w3.org/2000/svg" width="{s}" height="{s}" viewBox="0 0 24 24" fill="none"
 stroke="{ink}" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">
<path d="M4,8.5 H19 M15.5,5 L19.5,8.5 L15.5,12"/><path d="M20,15.5 H5 M8.5,12 L4.5,15.5 L8.5,19"/></svg>"""

TARE_SVG = """<svg xmlns="http://www.w3.org/2000/svg" width="{s}" height="{s}" viewBox="0 0 24 24" fill="none"
 stroke="{ink}" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">
<path d="M9.6,4.6 H14.4 M9.9,4.6 V7.4 M14.1,4.6 V7.4"/>
<path d="M6.9,7.4 H17.1 L18.3,17.1 C18.5,19.1 17.1,20.6 15.1,20.6 H8.9 C6.9,20.6 5.5,19.1 5.7,17.1 Z"/>
<path d="M7.4,13.2 H16.6"/></svg>"""


def render_icon(svg_tpl, box, ink, sw):
    svg = svg_tpl.format(s=box, ink="#%02X%02X%02X" % ink, sw=sw).encode()
    png = cairosvg.svg2png(bytestring=svg)
    return Image.open(io.BytesIO(png)).convert("RGBA")


SCREENS = [
    dict(file="galaxy-s26-ultra-light.png", box=(906, 1190, 1494, 1268), fill=(218, 224, 245), bg=(246, 247, 252),
         label=(1078, 1378, 1218, 1237), glyph=22, gap=14, theme="light"),
    dict(file="galaxy-s26-ultra-dark.png", box=(905, 1190, 1494, 1268), fill=(58, 62, 83), bg=(15, 16, 22),
         label=(1077, 1378, 1219, 1236), glyph=22, gap=13, theme="dark"),
    dict(file="galaxy-fold-8-light.png", box=(1662, 757, 2317, 868), fill=(218, 224, 245), bg=(246, 247, 252),
         label=(1865, 2181, 801, 821), glyph=22, gap=12, theme="light"),
    dict(file="galaxy-fold-8-light.png", box=(212, 931, 802, 989), fill=(218, 224, 245), bg=(246, 247, 252),
         label=(402, 681, 949, 965), glyph=17, gap=18, theme="light"),
    dict(file="galaxy-fold-8-dark.png", box=(1661, 757, 2317, 868), fill=(58, 62, 83), bg=(15, 16, 22),
         label=(1865, 2181, 801, 821), glyph=22, gap=11, theme="dark"),
    dict(file="galaxy-fold-8-dark.png", box=(211, 931, 803, 989), fill=(58, 62, 83), bg=(15, 16, 22),
         label=(403, 681, 949, 965), glyph=17, gap=18, theme="dark"),
]


def patch(im, spec):
    a = np.asarray(im).astype(int)
    x0, y0, x1, y1 = spec["box"]
    fill, bg = spec["fill"], spec["bg"]

    lx0, lx1, ly0, ly1 = spec["label"]
    reg = a[ly0:ly1 + 1, lx0:lx1 + 1].reshape(-1, 3)
    ss = reg.sum(axis=1)
    pick = reg[ss < np.percentile(ss, 4)] if spec["theme"] == "light" else reg[ss > np.percentile(ss, 96)]
    vals, counts = np.unique(pick, axis=0, return_counts=True)
    ink = tuple(int(v) for v in vals[counts.argmax()])

    sec_size = (lx1 - lx0 + 1) / W_PER_PT
    compact = sec_size * 0.9

    new_glyph = max(15, int(round(spec["glyph"] * 0.9)))
    icon_box = int(round(new_glyph * 1.5))
    sw = 1.9

    d = ImageDraw.Draw(im)
    d.rectangle([x0 - 2, y0 - 1, x1 + 2, y1 + 1], fill=bg)

    r = max(8, int(round((y1 - y0 + 1) * 0.354)))
    gap = spec["gap"]
    mid = x0 + (x1 - x0 - gap) // 2
    left = (x0, y0, mid, y1)
    right = (mid + gap, y0, x1, y1)
    for rect in (left, right):
        d.rounded_rectangle(rect, radius=r, fill=fill)

    cy = (y0 + y1) // 2
    icon_pad = int(round(icon_box * 0.45))
    for svg, rect in ((TRANSFER_SVG, left), (TARE_SVG, right)):
        icon = render_icon(svg, icon_box, ink, sw)
        im.paste(icon, (rect[0] + icon_pad, cy - icon_box // 2), icon)

    font_c = ImageFont.truetype(ROBOTO, int(round(compact)))
    d.text(((right[0] + right[2] + 1) / 2, cy), "ТАРА", font=font_c, fill=ink, anchor="mm")

    tx0 = left[0] + icon_pad + icon_box + int(round(icon_box * 0.3))
    tx1 = left[2] - int(round(icon_box * 0.45))
    avail = tx1 - tx0
    size = compact
    while size > 8 and ImageFont.truetype(ROBOTO, int(round(size))).getlength("ПРОЧИЕ ПЕРЕМЕЩЕНИЯ") > avail:
        size -= 0.5
    font_l = ImageFont.truetype(ROBOTO, int(round(size)))
    d.text(((tx0 + tx1) / 2, cy), "ПРОЧИЕ ПЕРЕМЕЩЕНИЯ", font=font_l, fill=ink, anchor="mm")

    return im, dict(file=spec["file"], ink=ink, sec=round(sec_size, 2), compact=round(compact, 2),
                    long=round(size, 2), icon_box=icon_box, r=r, gap=gap)


if __name__ == "__main__":
    by_file = {}
    for spec in SCREENS:
        by_file.setdefault(spec["file"], []).append(spec)
    for name, specs in by_file.items():
        im = Image.open("/home/user/journal/media/" + name).convert("RGB")
        for spec in specs:
            im, info = patch(im, spec)
            print(info)
        im.save(os.path.join(MEDIA_DIR, name))
