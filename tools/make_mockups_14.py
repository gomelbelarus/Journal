"""Генератор демонстрационных макетов для README под версию 1.4.

Рисует актуальный главный экран «Пульт смены»: карточка смены, шесть плиток
с крупными иконками по центру, кнопка «+ НОВАЯ ЗАПИСЬ» и нижнее меню
ГЛАВНАЯ · АРХИВ · АНАЛИТИКА · НАСТРОЙКИ. Для раскрытого Fold — двухпанельная
раскладка.

Требования: pillow. Шрифт — Liberation Sans (похож на Roboto).
Запуск:  python3 tools/make_mockups_14.py
"""

import os
from PIL import Image, ImageDraw, ImageFont

MEDIA_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "media")
FONT_DIR = "/usr/share/fonts/truetype/liberation"
FONT_REG = os.path.join(FONT_DIR, "LiberationSans-Regular.ttf")
FONT_BOLD = os.path.join(FONT_DIR, "LiberationSans-Bold.ttf")


def font(size, bold=False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT_REG, size)


class Theme:
    def __init__(self, dark):
        self.dark = dark
        if dark:
            self.bg = (15, 16, 22)
            self.surface = (28, 30, 38)
            self.card = (36, 39, 49)
            self.text = (232, 234, 240)
            self.muted = (160, 168, 184)
            self.outline = (66, 71, 86)
            self.primary = (168, 195, 235)
            self.on_primary = (20, 32, 50)
            self.hero = (40, 52, 74)
            self.on_hero = (226, 234, 246)
            self.body = (10, 11, 16)
        else:
            self.bg = (246, 247, 252)
            self.surface = (252, 252, 255)
            self.card = (243, 244, 250)
            self.text = (27, 30, 38)
            self.muted = (104, 112, 128)
            self.outline = (212, 216, 228)
            self.primary = (27, 79, 138)
            self.on_primary = (255, 255, 255)
            self.hero = (214, 227, 243)
            self.on_hero = (22, 41, 66)
            self.body = (228, 231, 238)


ACCENTS = {
    "export": (27, 79, 138),
    "rb": (27, 79, 138),
    "packing": (27, 79, 138),
    "tare": (93, 107, 122),
    "potash": (193, 154, 139),
    "other": (93, 107, 122),
}


# ————————————————— иконки —————————————————

def icon_export(d, c, cx, cy, r, ink, w):
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=ink, width=w)
    d.ellipse([cx - r * 0.45, cy - r, cx + r * 0.45, cy + r], outline=ink, width=w)
    d.line([cx - r, cy, cx + r, cy], fill=ink, width=w)
    d.line([cx - r * 0.72, cy - r * 0.62, cx + r * 0.72, cy - r * 0.62], fill=ink, width=w)


def icon_truck(d, c, cx, cy, r, ink, w):
    d.rounded_rectangle([cx - r, cy - r * 0.5, cx + r * 0.25, cy + r * 0.35], radius=r * 0.16, outline=ink, width=w)
    d.rounded_rectangle([cx + r * 0.32, cy - r * 0.15, cx + r, cy + r * 0.35], radius=r * 0.14, outline=ink, width=w)
    for x in (cx - r * 0.55, cx + r * 0.62):
        d.ellipse([x - r * 0.17, cy + r * 0.34, x + r * 0.17, cy + r * 0.68], outline=ink, width=w)


def icon_packing(d, c, cx, cy, r, ink, w):
    d.rounded_rectangle([cx - r * 0.85, cy - r * 0.6, cx + r * 0.85, cy + r * 0.8], radius=r * 0.14, outline=ink, width=w)
    d.line([cx - r * 0.85, cy - r * 0.2, cx + r * 0.85, cy - r * 0.2], fill=ink, width=w)
    d.line([cx, cy - r * 0.6, cx, cy - r * 0.2], fill=ink, width=w)


def icon_tare(d, c, cx, cy, r, ink, w):
    d.line([cx - r * 0.35, cy - r * 0.75, cx + r * 0.35, cy - r * 0.75], fill=ink, width=w)
    d.line([cx - r * 0.35, cy - r * 0.75, cx - r * 0.3, cy - r * 0.42], fill=ink, width=w)
    d.line([cx + r * 0.35, cy - r * 0.75, cx + r * 0.3, cy - r * 0.42], fill=ink, width=w)
    d.rounded_rectangle([cx - r * 0.7, cy - r * 0.42, cx + r * 0.7, cy + r * 0.8], radius=r * 0.3, outline=ink, width=w)
    d.line([cx - r * 0.55, cy + r * 0.1, cx + r * 0.55, cy + r * 0.1], fill=ink, width=w)


def icon_potash(d, c, cx, cy, r, ink, w):
    d.polygon([(cx - r * 0.9, cy + r * 0.1), (cx, cy - r * 0.85), (cx + r * 0.9, cy + r * 0.1)],
              outline=ink, width=w)
    d.rectangle([cx - r * 0.9, cy + r * 0.1, cx + r * 0.9, cy + r * 0.8], outline=ink, width=w)
    d.rectangle([cx - r * 0.28, cy + r * 0.32, cx + r * 0.28, cy + r * 0.8], outline=ink, width=w)


def icon_other(d, c, cx, cy, r, ink, w):
    d.line([cx - r * 0.8, cy - r * 0.35, cx + r * 0.8, cy - r * 0.35], fill=ink, width=w)
    d.line([cx + r * 0.45, cy - r * 0.68, cx + r * 0.85, cy - r * 0.35], fill=ink, width=w)
    d.line([cx + r * 0.45, cy - r * 0.02, cx + r * 0.85, cy - r * 0.35], fill=ink, width=w)
    d.line([cx + r * 0.8, cy + r * 0.35, cx - r * 0.8, cy + r * 0.35], fill=ink, width=w)
    d.line([cx - r * 0.45, cy + r * 0.02, cx - r * 0.85, cy + r * 0.35], fill=ink, width=w)
    d.line([cx - r * 0.45, cy + r * 0.68, cx - r * 0.85, cy + r * 0.35], fill=ink, width=w)


ICONS = {
    "export": icon_export,
    "rb": icon_truck,
    "packing": icon_packing,
    "tare": icon_tare,
    "potash": icon_potash,
    "other": icon_other,
}

TILES = [
    ("export", "ОТГРУЗКА ЭКСПОРТ", "3 записи · 412,5 т"),
    ("rb", "ОТГРУЗКА ПО РБ", "2 записи · 96,8 т"),
    ("packing", "ФАСОВКА НА ПЛОЩАДКИ", "1 запись · 41,2 т"),
    ("tare", "ТАРА", "остаток 1 240 шт"),
    ("potash", "СКЛАД КАЛИЯ", "54% · 1 677,37 т"),
    ("other", "ПРОЧИЕ ПЕРЕМЕЩЕНИЯ", "нет записей"),
]


def text(d, xy, s, size, color, bold=False, anchor="la"):
    d.text(xy, s, font=font(size, bold), fill=color, anchor=anchor)


def draw_share(d, x, y, r, color, w):
    d.ellipse([x - r, y - r, x + r, y + r], outline=color, width=w)
    d.line([x - r * 0.4, y, x + r * 0.42, y - r * 0.45], fill=color, width=w)
    d.line([x - r * 0.4, y, x + r * 0.42, y + r * 0.45], fill=color, width=w)
    d.ellipse([x + r * 0.32, y - r * 0.62, x + r * 0.66, y - r * 0.28], outline=color, width=w)
    d.ellipse([x + r * 0.32, y + r * 0.28, x + r * 0.66, y + r * 0.62], outline=color, width=w)


def draw_header(d, th, x, y, w, k):
    text(d, (x, y), "ЖУРНАЛ", int(22 * k), th.text, bold=True)
    text(d, (x, y + int(28 * k)), "учёта сырья и отгрузки готовой продукции", int(10 * k), th.muted)
    draw_share(d, x + w - int(20 * k), y + int(14 * k), int(13 * k), th.primary, max(2, int(1.6 * k)))


def draw_hero(d, th, x, y, w, k, compact=False):
    h = int((118 if not compact else 130) * k)
    d.rounded_rectangle([x, y, x + w, y + h], radius=int(24 * k), fill=th.hero)
    pad = int(16 * k)
    text(d, (x + pad, y + int(12 * k)), "СМЕНА «В» · НОЧЬ", int(11 * k), th.on_hero, bold=True)
    text(d, (x + pad, y + int(30 * k)), "19:30 – 07:30", int(9 * k), th.on_hero)
    text(d, (x + pad, y + int(46 * k)), "1 677,37 т", int(30 * k), th.on_hero, bold=True)
    text(d, (x + pad, y + int(82 * k)), "отгружено · записей: 6", int(9 * k), th.on_hero)
    # полоса чаши
    bar_y = y + h - int(26 * k)
    bar_w = w - pad * 2
    d.rounded_rectangle([x + pad, bar_y, x + pad + bar_w, bar_y + int(7 * k)], radius=int(4 * k),
                        fill=tuple(min(255, c + 22) for c in th.hero))
    fill_w = int(bar_w * 0.54)
    d.rounded_rectangle([x + pad, bar_y, x + pad + fill_w, bar_y + int(7 * k)], radius=int(4 * k),
                        fill=(193, 154, 139))
    text(d, (x + pad, bar_y + int(11 * k)), "чаша 54% · 3D →", int(9 * k), th.on_hero)
    text(d, (x + w - pad, bar_y + int(11 * k)), "на конец смены", int(9 * k), th.on_hero, anchor="ra")


def draw_tile(d, th, x, y, w, h, key, title, value, k):
    d.rounded_rectangle([x, y, x + w, y + h], radius=int(22 * k), fill=th.card, outline=th.outline,
                        width=max(1, int(1.2 * k)))
    accent = ACCENTS[key]
    cx = x + w // 2
    cy = y + int(h * 0.34)
    r = int(28 * k)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=tuple(int(c * 0.14 + 255 * 0.86) for c in accent)
              if not th.dark else tuple(int(c * 0.25 + 40 * 0.75) for c in accent))
    ICONS[key](d, None, cx, cy, int(15 * k), accent, max(2, int(1.7 * k)))
    lines = title.split(" ", 1) if len(title) > 16 and " " in title else [title]
    ty = y + int(h * 0.62)
    for line in lines:
        text(d, (cx, ty), line, int(11 * k), th.text, bold=True, anchor="ma")
        ty += int(14 * k)
    text(d, (cx, ty + int(2 * k)), value, int(8.5 * k), accent, anchor="ma")


def draw_primary(d, th, x, y, w, k, label="+ НОВАЯ ЗАПИСЬ"):
    h = int(52 * k)
    d.rounded_rectangle([x, y, x + w, y + h], radius=int(26 * k), fill=th.primary)
    text(d, (x + w // 2, y + h // 2), label, int(13 * k), th.on_primary, bold=True, anchor="mm")


def draw_bottom_bar(d, th, x, y, w, h, k):
    d.rectangle([x, y, x + w, y + h], fill=th.surface)
    d.line([x, y, x + w, y], fill=th.outline, width=max(1, int(k)))
    items = [("ГЛАВНАЯ", True), ("АРХИВ", False), ("АНАЛИТИКА", False), ("НАСТРОЙКИ", False)]
    step = w / len(items)
    for i, (label, active) in enumerate(items):
        cx = x + step * i + step / 2
        pill_w, pill_h = int(56 * k), int(32 * k)
        if active:
            d.rounded_rectangle([cx - pill_w / 2, y + int(8 * k), cx + pill_w / 2, y + int(8 * k) + pill_h],
                                radius=int(16 * k), fill=th.hero)
        icon_r = int(12 * k)
        ink = th.primary if active else th.muted
        icy = y + int(8 * k) + pill_h / 2
        if i == 0:
            d.rounded_rectangle([cx - icon_r, icy - icon_r * 0.8, cx + icon_r, icy + icon_r * 0.5],
                                radius=int(3 * k), outline=ink, width=max(2, int(1.9 * k)))
            d.line([cx - icon_r * 0.5, icy + icon_r * 0.5, cx - icon_r * 0.5, icy + icon_r * 0.9], fill=ink,
                   width=max(2, int(1.9 * k)))
        elif i == 1:
            d.rounded_rectangle([cx - icon_r, icy - icon_r * 0.7, cx + icon_r, icy + icon_r * 0.7],
                                radius=int(3 * k), outline=ink, width=max(2, int(1.9 * k)))
            d.line([cx - icon_r * 0.6, icy - icon_r * 0.1, cx + icon_r * 0.6, icy - icon_r * 0.1], fill=ink,
                   width=max(2, int(1.9 * k)))
        elif i == 2:
            for b in range(3):
                bx = cx - icon_r + b * icon_r * 0.9
                bh = icon_r * (0.6 + 0.35 * b)
                d.rectangle([bx, icy + icon_r * 0.7 - bh, bx + icon_r * 0.5, icy + icon_r * 0.7], outline=ink,
                            width=max(2, int(1.9 * k)))
        else:
            d.ellipse([cx - icon_r * 0.5, icy - icon_r * 0.7, cx + icon_r * 0.5, icy + icon_r * 0.3],
                      outline=ink, width=max(2, int(1.9 * k)))
            for ang_x in (-0.35, 0.35):
                d.line([cx + icon_r * ang_x, icy + icon_r * 0.3, cx + icon_r * ang_x, icy + icon_r * 0.8],
                       fill=ink, width=max(2, int(1.9 * k)))
        text(d, (cx, y + h - int(16 * k)), label, int(8.5 * k), ink, bold=active, anchor="ma")


def screen_phone(th, w=360, h=780, k=3):
    img = Image.new("RGB", (int(w * k), int(h * k)), th.bg)
    d = ImageDraw.Draw(img)
    pad = int(16 * k)
    draw_header(d, th, pad, int(10 * k), w * k - pad * 2, k)
    hero_y = int(56 * k)
    draw_hero(d, th, pad, hero_y, w * k - pad * 2, k)
    # плитки 2 в ряд, свободное место распределено между рядами
    top = int(190 * k)
    bar_h = int(58 * k)
    bar_top = h * k - bar_h
    btn_h = int(52 * k)
    # кнопка стоит над нижним меню и не заезжает под него
    gap_btn = max(int(16 * k), 14)
    btn_y = bar_top - gap_btn - btn_h
    bottom = btn_y - int(10 * k)
    rows = 3
    tile_w = (w * k - pad * 2 - int(10 * k)) / 2
    tile_h = int(118 * k)
    # блок плиток центрируем по свободной высоте, промежутки одинаковые
    available = bottom - top
    gap = max(int(10 * k), min(int(34 * k), int((available - rows * tile_h) / (rows - 1))))
    block_h = rows * tile_h + (rows - 1) * gap
    start_y = top + max(0, int((available - block_h) / 2))
    for i, (key, title, value) in enumerate(TILES):
        col, row = i % 2, i // 2
        x = pad + col * (tile_w + int(10 * k))
        y = start_y + row * (tile_h + gap)
        draw_tile(d, th, x, y, tile_w, tile_h, key, title, value, k)
    draw_primary(d, th, pad, btn_y, w * k - pad * 2, k)
    draw_bottom_bar(d, th, 0, bar_top, w * k, bar_h, k)
    return img


def screen_wide(th, w=1104, h=884, k=1.35):
    img = Image.new("RGB", (int(w * k), int(h * k)), th.bg)
    d = ImageDraw.Draw(img)
    pad = int(18 * k)
    left_w = (w * k - pad * 3) * 0.38
    right_x = pad * 2 + left_w
    right_w = w * k - right_x - pad
    draw_header(d, th, pad, int(12 * k), left_w, k)
    draw_hero(d, th, pad, int(62 * k), left_w, k, compact=True)
    # три показателя слева
    kpi_y = int(210 * k)
    kpi_w = (left_w - int(10 * k) * 2) / 3
    for i, (label, value) in enumerate([("ЭКСПОРТ", "412,5 т"), ("ПО РБ", "96,8 т"), ("ТАРА", "1 240 шт")]):
        x = pad + i * (kpi_w + int(10 * k))
        d.rounded_rectangle([x, kpi_y, x + kpi_w, kpi_y + int(64 * k)], radius=int(16 * k), fill=th.card,
                            outline=th.outline, width=max(1, int(k)))
        text(d, (x + int(10 * k), kpi_y + int(10 * k)), label, int(8.5 * k), th.muted, bold=True)
        text(d, (x + int(10 * k), kpi_y + int(28 * k)), value, int(13 * k), th.text, bold=True)
    # правая панель: плитки 3 в ряд
    tile_h = int(118 * k)
    tile_w = (right_w - int(10 * k) * 2) / 3
    top = int(12 * k)
    pane_bottom = h * k - int(80 * k)
    # как в приложении: два ряда распределены по всей высоте панели
    free = pane_bottom - top - tile_h * 2
    gap = max(int(10 * k), min(int(34 * k), int(free / 3)))
    block = tile_h * 2 + gap
    start = top + max(0, int((free + tile_h * 2 - block) / 2))
    for i, (key, title, value) in enumerate(TILES):
        col, row = i % 3, i // 3
        x = right_x + col * (tile_w + int(10 * k))
        y = start + row * (tile_h + gap)
        draw_tile(d, th, x, y, tile_w, tile_h, key, title, value, k)
    btns_y = h * k - int(66 * k)
    draw_primary(d, th, right_x, btns_y, (right_w - int(10 * k)) / 2, k)
    bx = right_x + (right_w - int(10 * k)) / 2 + int(10 * k)
    d.rounded_rectangle([bx, btns_y, bx + (right_w - int(10 * k)) / 2, btns_y + int(52 * k)],
                        radius=int(26 * k), outline=th.primary, width=max(2, int(1.8 * k)))
    text(d, (bx + (right_w - int(10 * k)) / 4, btns_y + int(26 * k)), "ЗАКРЫТЬ СМЕНУ", int(12 * k),
         th.primary, bold=True, anchor="mm")
    return img


def wrap_device(screen, frame_color, bezel=26, radius=54, camera=True):
    w, h = screen.size
    body = Image.new("RGB", (w + bezel * 2, h + bezel * 2), frame_color)
    mask = Image.new("L", body.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, body.size[0] - 1, body.size[1] - 1], radius=radius, fill=255)
    out = Image.new("RGB", body.size, (255, 255, 255))
    out.paste(body, (0, 0), mask)
    smask = Image.new("L", screen.size, 0)
    ImageDraw.Draw(smask).rounded_rectangle([0, 0, w - 1, h - 1], radius=radius - bezel, fill=255)
    out.paste(screen, (bezel, bezel), smask)
    if camera:
        d = ImageDraw.Draw(out)
        cx, cy, r = out.size[0] // 2, bezel + 18, 7
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(38, 40, 46))
    return out


def compose(devices, gap=48, bg=(255, 255, 255)):
    height = max(dev.size[1] for dev in devices)
    width = sum(dev.size[0] for dev in devices) + gap * (len(devices) - 1)
    out = Image.new("RGB", (width, height), bg)
    x = 0
    for dev in devices:
        out.paste(dev, (x, (height - dev.size[1]) // 2))
        x += dev.size[0] + gap
    return out


def main():
    os.makedirs(MEDIA_DIR, exist_ok=True)

    for name, dark in (("light", False), ("dark", True)):
        th = Theme(dark)
        phone = wrap_device(screen_phone(th), th.body if dark else (222, 226, 236))
        phone.save(os.path.join(MEDIA_DIR, f"galaxy-s26-ultra-{name}.png"))

        folded = wrap_device(screen_phone(th, w=344, h=882, k=1.35), th.body if dark else (222, 226, 236))
        unfolded = wrap_device(screen_wide(th), th.body if dark else (222, 226, 236), bezel=34, radius=40)
        compose([folded, unfolded]).save(os.path.join(MEDIA_DIR, f"galaxy-fold-8-{name}.png"))
        print("готово:", name)


if __name__ == "__main__":
    main()
