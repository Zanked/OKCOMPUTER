"""Деньги (Cash): купюры, монеты и карточки. Текстуры 32x, модели lowpoly из элементов, масштаб как в жизни.

Масштаб модели: 0,1 px на миллиметр (16 px — это 160 мм).
  купюра 156,1 x 66,3 мм  -> 15,6 x 6,6 px      монеты 17,9–26,5 мм -> 1,8–2,6 px (диаметр), толщина 1,4–2,0 мм
  карточка 85,6 x 54 мм   -> 8,6 x 5,4 px
В инвентаре (display.gui) каждый класс предметов увеличен своим множителем, чтобы значок читался, но внутри класса
пропорции настоящие: четвертак крупнее цента, доллар-монета крупнее четвертака. В руке и на земле монеты ×2 и карточка ×1,4.

Монета — восьмигранник из четырёх элементов (два прямые, два повёрнуты на 45°): видны только торцы, то есть 8 боковых
граней, плюс лицо и оборот одним плоским квадратом с вырезанными углами. Всего 10 четырёхугольников на монету.
Все рисунки выдуманные: узоры, эмблемы и надписи не повторяют настоящие деньги.

usage: python3 tools/gen_cash.py .
"""
import json, math, os, sys
from PIL import Image

root = sys.argv[1] if len(sys.argv) > 1 else "."
MOD = "cash"
A_ = f"{root}/src/main/resources/assets/{MOD}"
D_ = f"{root}/src/main/resources/data/{MOD}"
for d in (f"{A_}/models/item", f"{A_}/textures/item", f"{A_}/lang", f"{D_}/recipe"):
    os.makedirs(d, exist_ok=True)

def hexc(s, a=255):
    s = s.lstrip("#"); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)
def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(4))
BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]

# ------------------------------------------------------------------ шрифт 3x5 (цифры) и знаки 3x7
DIG = {
    "0": ["111", "101", "101", "101", "111"], "1": ["010", "110", "010", "010", "111"], "2": ["111", "001", "111", "100", "111"],
    "3": ["111", "001", "111", "001", "111"], "4": ["101", "101", "111", "001", "001"], "5": ["111", "100", "111", "001", "111"],
    "6": ["111", "100", "111", "101", "111"], "7": ["111", "001", "010", "010", "010"], "8": ["111", "101", "111", "101", "111"],
    "9": ["111", "101", "111", "001", "111"],
}
SIGN = {"$": ["010", "111", "100", "111", "001", "111", "010"], "c": ["010", "111", "100", "100", "100", "111", "010"]}

def glyph(ch):
    return DIG[ch] if ch in DIG else SIGN[ch]

def text_w(s, sc):
    return (len(s) * 4 - 1) * sc

def draw_text(im, x, y, s, sc, col, shadow=None):
    """Строка 3x5/3x7 с масштабом sc; цифры стоят по центру знаков высотой 7."""
    px = im.load()
    for pass_ in ((shadow, 1), (col, 0)) if shadow else ((col, 0),):
        c, off = pass_
        for i, ch in enumerate(s):
            g = glyph(ch); gy = (7 - len(g)) // 2 * sc if len(g) < 7 else 0
            for r, row in enumerate(g):
                for k, v in enumerate(row):
                    if v != "1": continue
                    for dx in range(sc):
                        for dy in range(sc):
                            X, Y = x + i * 4 * sc + k * sc + dx + off, y + gy + r * sc + dy + off
                            if 0 <= X < im.width and 0 <= Y < im.height: px[X, Y] = c

# ------------------------------------------------------------------ монеты
COINS = [  # имя, номинал (центы), мм диаметр, мм толщина, металл
    ("coin_1c", 1, 19.05, 1.52, "copper"), ("coin_5c", 5, 21.21, 1.95, "nickel"), ("coin_10c", 10, 17.91, 1.35, "silver"),
    ("coin_25c", 25, 24.26, 1.75, "silver"), ("coin_1d", 100, 26.49, 2.00, "gold"),
]
METAL = {  # свет, середина, тень, глубокая тень
    "copper": ("FFC089", "E3905A", "B25F34", "7B3C20"), "nickel": ("F4F6FA", "CDD2DC", "9AA2B2", "666F82"),
    "silver": ("FFFFFF", "DDE3EC", "A8B1C2", "6E7890"), "gold": ("FFEFA0", "F3C94A", "CC9322", "8A5A12"),
}

def coin_face(value, metal):
    n = 32
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0)); px = im.load()
    L, M, S, DK = (hexc(c) for c in METAL[metal])
    R = 16.0
    cut = R * (1 + math.tan(math.radians(22.5)))      # |x|+|y| <= cut — срез углов восьмигранника
    inside = lambda x, y: abs(x - 15.5) <= R - 0.01 and abs(y - 15.5) <= R - 0.01 and abs(x - 15.5) + abs(y - 15.5) <= cut + 0.2
    for y in range(n):
        for x in range(n):
            if not inside(x, y): continue
            dx, dy = x - 15.5, y - 15.5
            d = math.hypot(dx, dy)
            t = (dx + dy) / 44.0 + 0.5                        # свет из верхнего левого угла
            t = max(0.0, min(1.0, t))
            col = mix(L, S, t)
            if (BAYER[y % 4][x % 4] / 16.0 - 0.5) * 0.3 + t > 0.62: col = mix(M, S, (t - 0.5) * 1.2)
            px[x, y] = col
    # ободок: светлая кромка сверху-слева, тёмная снизу-справа, внутри бороздка
    for y in range(n):
        for x in range(n):
            if not inside(x, y): continue
            edge = not (inside(x - 1, y) and inside(x + 1, y) and inside(x, y - 1) and inside(x, y + 1))
            if edge: px[x, y] = DK if (x + y) > 31 else L
            elif not (inside(x - 2, y) and inside(x + 2, y) and inside(x, y - 2) and inside(x, y + 2)):
                px[x, y] = mix(px[x, y], DK, 0.35) if (x + y) > 31 else mix(px[x, y], L, 0.5)
    # внутреннее кольцо из точек
    for k in range(24):
        a = k * math.tau / 24
        X, Y = round(15.5 + 12.4 * math.cos(a)), round(15.5 + 12.4 * math.sin(a))
        if inside(X, Y): px[X, Y] = DK
    # звёзды на 9 и 3 часа и номинал в центре
    for sx in (5, 26):
        for (ox, oy) in ((0, 0), (-1, 0), (1, 0), (0, -1), (0, 1)):
            px[sx + ox, 15 + oy] = DK
    s = f"{value // 100}" if value >= 100 else f"{value}"
    label = ("$" + s) if value >= 100 else (s + "c")
    sc = 3 if len(label) <= 2 else 2
    tw, th = text_w(label, sc), 7 * sc
    draw_text(im, (n - tw) // 2 - (1 if sc == 3 else 0), (n - th) // 2, label, sc, DK, shadow=L)
    # блик
    for (bx, by) in ((6, 8), (7, 7), (8, 6), (9, 6)):
        if inside(bx, by): px[bx, by] = (255, 255, 255, 255)
    return im

def rim_tex(metal):
    L, M, S, DK = (hexc(c) for c in METAL[metal])
    im = Image.new("RGBA", (16, 16)); px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = mix(L, DK, 0.25) if x % 2 == 0 else mix(M, DK, 0.55)     # рубчатый гурт
            if y in (0, 15): px[x, y] = mix(px[x, y], DK, 0.4)
    return im

def disp(gui, hand, ground, fixed, rot=(22, -32, 0)):
    s = lambda k: [k, k, k]
    return {
        "gui": {"rotation": list(rot), "translation": [0, 0, 0], "scale": s(gui)},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": s(ground)},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": s(fixed)},
        "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": s(1)},
        "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": s(0.55 * hand)},
        "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": s(0.55 * hand)},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": s(0.68 * hand)},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": s(0.68 * hand)},
    }

def coin_model(name, D, T, metal):
    R, w, z0, z1 = D / 2, D * math.tan(math.radians(22.5)), 8 - T / 2, 8 + T / 2
    rim = lambda f: {"uv": [0, 0, 8, 4], "texture": "#rim"}
    def bar(w_, h_, rot=None, faces=("east", "west")):
        e = {"from": [8 - w_ / 2, 8 - h_ / 2, z0], "to": [8 + w_ / 2, 8 + h_ / 2, z1], "faces": {f: rim(f) for f in faces}}
        if rot is not None: e["rotation"] = {"angle": rot, "axis": "z", "origin": [8, 8, 8]}
        return e
    els = [
        {"from": [8 - R, 8 - R, z1], "to": [8 + R, 8 + R, z1], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#face"}}},
        {"from": [8 - R, 8 - R, z0], "to": [8 + R, 8 + R, z0], "faces": {"north": {"uv": [16, 0, 0, 16], "texture": "#face"}}},
        bar(2 * R, w), bar(w, 2 * R, None, ("up", "down")), bar(2 * R, w, 45), bar(2 * R, w, -45),
    ]
    return {"textures": {"particle": f"{MOD}:item/{name}", "face": f"{MOD}:item/{name}", "rim": f"{MOD}:item/rim_{metal}"},
            "gui_light": "front", "elements": els, "display": disp(4.0, 2.0, 2.0, 2.5, (26, -34, 0))}

# ------------------------------------------------------------------ купюры 32x14 (лицо) и 32x14 (оборот) на листе 32x32
BILLS = [  # имя, номинал, цвет фона, цвет узора, цвет акцента
    ("bill_1", 1, "A9DBA4", "6FB36A", "2F7A3A"), ("bill_5", 5, "A6DCCB", "5FB5A0", "1F7466"), ("bill_10", 10, "EBD68E", "CFAE4C", "8A6A14"),
    ("bill_20", 20, "93D3A8", "4FAE74", "1C6B3E"), ("bill_50", 50, "EFB2BC", "D07C8C", "8E3346"), ("bill_100", 100, "A9BFEF", "6C8BD6", "29427F"),
]
BW, BH, BT = 15.61, 6.63, 0.12

def star(px, cx, cy, col, r=2):
    for (dx, dy) in ((0, 0), (-1, 0), (1, 0), (0, -1), (0, 1)):
        px[cx + dx, cy + dy] = col
    if r > 1:
        for (dx, dy) in ((-2, 0), (2, 0), (0, -2), (0, 2)):
            px[cx + dx, cy + dy] = col

def bill_side(value, bg, pat, acc, back):
    im = Image.new("RGBA", (32, 14), hexc(bg)); px = im.load()
    BG, PAT, ACC = hexc(bg), hexc(pat), hexc(acc)
    LIGHT = mix(BG, (255, 255, 255, 255), 0.55)
    # диагональный узор «гильош» в двух тонах
    for y in range(14):
        for x in range(32):
            if (x + y) % 4 == 0: px[x, y] = mix(BG, PAT, 0.55)
            elif (x - y) % 8 == 0: px[x, y] = mix(BG, PAT, 0.3)
    # рамка: светлая полоса внутри тёмной
    for x in range(32):
        for y in (0, 13): px[x, y] = ACC
        for y in (1, 12): px[x, y] = LIGHT
    for y in range(14):
        for x in (0, 31): px[x, y] = ACC
        for x in (1, 30): px[x, y] = LIGHT
    # медальон в центре
    cx, cy = 15.5, 6.5
    rx = 3.8 if len(str(value)) > 2 else 5.6
    for y in range(14):
        for x in range(32):
            d = math.hypot((x - cx) / rx, (y - cy) / 4.4)
            if d <= 1.0: px[x, y] = LIGHT if d > 0.82 else mix(BG, (255, 255, 255, 255), 0.78)
            if 0.82 < d <= 1.0 and (x + y) % 2 == 0: px[x, y] = PAT
    s = str(value)
    sc = 1
    tw = text_w(s, sc)
    wide = len(s) > 2                                          # «100»: цифры в углах, в медальоне — звезда
    draw_text(im, 2 if wide else 3, 3, s, 1, ACC)
    draw_text(im, 29 - tw + 1, 6, s, 1, ACC)
    if back or wide:
        star(px, 16 if wide else 15, 6, ACC, 1 if wide else 2)                                   # оборот: звезда в медальоне
        for k in range(3): px[13 + k * 2, 10] = PAT
    else:
        draw_text(im, 16 - tw // 2, 4, s, sc, ACC)             # лицо: номинал в медальоне
        px[14, 9] = ACC; px[15, 9] = ACC; px[16, 9] = ACC
    star(px, 5, 10, PAT, 1) if not back else None
    star(px, 26, 3, PAT, 1)
    return im

def bill_sheet(value, bg, pat, acc):
    sheet = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    sheet.paste(bill_side(value, bg, pat, acc, False), (0, 0))
    sheet.paste(bill_side(value, bg, pat, acc, True), (0, 14))
    return sheet

def edge_tex(col):
    return Image.new("RGBA", (4, 4), hexc(col))

def bill_model(name, edge):
    x0, x1, y0, y1, z0, z1 = 8 - BW / 2, 8 + BW / 2, 8 - BH / 2, 8 + BH / 2, 8 - BT / 2, 8 + BT / 2
    e = lambda: {"uv": [0, 0, 4, 4], "texture": "#edge"}
    el = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {
        "south": {"uv": [0, 0, 16, 7], "texture": "#sheet"}, "north": {"uv": [16, 7, 0, 14], "texture": "#sheet"},
        "up": e(), "down": e(), "east": e(), "west": e()}}
    return {"textures": {"particle": f"{MOD}:item/{name}", "sheet": f"{MOD}:item/{name}", "edge": f"{MOD}:item/{edge}"},
            "gui_light": "front", "elements": [el], "display": disp(0.98, 1.0, 1.0, 1.0, (24, -30, 0))}

# ------------------------------------------------------------------ карточки 64x32: лицо 32x20 слева, оборот 32x20 справа
CARDS = [  # имя, верх, низ градиента, акцент, чип
    ("card_classic", "5BB8F5", "2866C9", "FFFFFF", "F3C94A"), ("card_gold", "FFE08A", "C88F2A", "5E3C0A", "FFF3C0"),
    ("card_black", "4A4F5C", "15171D", "D9DEE8", "C9A24A"),
]
CW, CH, CT = 8.56, 5.40, 0.30
CHAMFER = 0.55

def card_front(top, bot, acc, chip):
    im = Image.new("RGBA", (32, 20)); px = im.load()
    T, B, ACC, CHIP = hexc(top), hexc(bot), hexc(acc), hexc(chip)
    for y in range(20):
        for x in range(32):
            t = (y * 1.2 + x * 0.5) / 31.0
            c = mix(T, B, max(0.0, min(1.0, t)))
            if (BAYER[y % 4][x % 4] / 16.0 - 0.5) * 0.18 + t > 0.5 and t < 0.75: c = mix(T, B, min(1.0, t + 0.12))
            px[x, y] = c
    for y in range(20):                                                                 # мягкая диагональная полоса блика
        for x in range(32):
            if 0 <= (x + y * 1.4) - 22 < 3: px[x, y] = mix(px[x, y], (255, 255, 255, 255), 0.16)
    for x in range(32):
        px[x, 0] = mix(px[x, 0], (255, 255, 255, 255), 0.35); px[x, 19] = mix(px[x, 19], (0, 0, 0, 255), 0.3)
    x0, y0, x1, y1 = 4, 5, 10, 10                                                        # чип 7x6 с дорожками
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px[x, y] = mix(CHIP, (0, 0, 0, 255), 0.22) if (x in (x0, x1) or y in (y0, y1)) else CHIP
    for y in range(y0 + 1, y1): px[x0 + 3, y] = mix(CHIP, (0, 0, 0, 255), 0.28)
    for x in range(x0 + 1, x1): px[x, y0 + 2] = mix(CHIP, (0, 0, 0, 255), 0.28)
    px[x0 + 1, y0 + 1] = mix(CHIP, (255, 255, 255, 255), 0.55); px[x0 + 4, y1 - 1] = mix(CHIP, (255, 255, 255, 255), 0.4)
    for k, rr in enumerate((2.2, 3.8, 5.4)):                                            # значок бесконтактной оплаты
        for deg in range(-55, 56, 8):
            X, Y = round(14 + rr * math.cos(math.radians(deg))) + k, round(7.5 + rr * math.sin(math.radians(deg)))
            if 0 <= X < 32 and 0 <= Y < 20: px[X, Y] = ACC
    for gx in range(4):                                                                 # •••• •••• •••• 4821
        for k in range(4):
            px[4 + gx * 6 + k, 14] = ACC if (k in (0, 1) or gx == 3) else px[4 + gx * 6 + k, 14]
    for (cx, col) in ((23, "FF6B6B"), (26, "FFC24B")):                                  # два пересечённых круга-«логотип»
        for y in range(20):
            for x in range(32):
                if math.hypot(x - cx, y - 15) <= 3.2:
                    px[x, y] = mix(px[x, y], hexc(col), 0.9)
    return im

def card_back(top, bot, acc):
    im = Image.new("RGBA", (32, 20)); px = im.load()
    T, B, ACC = hexc(top), hexc(bot), hexc(acc)
    for y in range(20):
        for x in range(32):
            px[x, y] = mix(mix(T, B, 0.55), B, y / 40.0)
    for y in range(3, 7):
        for x in range(32): px[x, y] = (18, 19, 24, 255)                                  # магнитная полоса
    for y in range(10, 14):
        for x in range(3, 22): px[x, y] = (244, 244, 240, 255) if (x + y) % 3 else (216, 216, 210, 255)   # подпись
    for y in range(10, 14):
        for x in range(23, 29): px[x, y] = (244, 244, 240, 255)
    for x in range(32):
        px[x, 0] = mix(px[x, 0], (255, 255, 255, 255), 0.3); px[x, 19] = mix(px[x, 19], (0, 0, 0, 255), 0.35)
    for k in range(6): px[4 + k * 4, 16] = ACC
    return im

def card_model(name, edge, chip_uv):
    x0, x1, y0, y1 = 8 - CW / 2, 8 + CW / 2, 8 - CH / 2, 8 + CH / 2
    z0, z1 = 8 - CT / 2, 8 + CT / 2
    U = 8.0 / CW           # единиц uv (из 16 по ширине листа 64 px) на единицу модели; лицо = 8 единиц шириной
    V = 10.0 / CH          # лицо высотой 20 px из 32 = 10 единиц
    def part(xa, xb, ya, yb):
        fu = lambda x: (x - x0) * U
        fb = lambda x: 8 + (x1 - x) * U
        v1, v2 = (y1 - yb) * V, (y1 - ya) * V
        return {"from": [xa, ya, z0], "to": [xb, yb, z1], "faces": {
            "south": {"uv": [fu(xa), v1, fu(xb), v2], "texture": "#sheet"},
            "north": {"uv": [fb(xa), v1, fb(xb), v2], "texture": "#sheet"}}}
    c = CHAMFER
    main = part(x0, x1, y0 + c, y1 - c)
    top = part(x0 + c, x1 - c, y1 - c, y1)
    bot = part(x0 + c, x1 - c, y0, y0 + c)
    edges = []
    # торцы: основная часть (бока) и две полоски (верх и низ) + скошенные углы 45°
    main["faces"].update({"east": {"uv": [0, 0, 4, 4], "texture": "#edge"}, "west": {"uv": [0, 0, 4, 4], "texture": "#edge"}})
    top["faces"].update({"up": {"uv": [0, 0, 4, 4], "texture": "#edge"}})
    bot["faces"].update({"down": {"uv": [0, 0, 4, 4], "texture": "#edge"}})
    for sx, sy, ang in ((-1, 1, 45), (1, 1, -45), (-1, -1, -45), (1, -1, 45)):         # срезанные углы
        L = c * math.sqrt(2)
        cx, cy = 8 + sx * (CW / 2 - c / 2), 8 + sy * (CH / 2 - c / 2)
        edges.append({"from": [cx - L / 2, cy - 0.01, z0], "to": [cx + L / 2, cy + 0.01, z1], "faces": {
            "up": {"uv": [0, 0, 4, 4], "texture": "#edge"}, "down": {"uv": [0, 0, 4, 4], "texture": "#edge"}},
            "rotation": {"angle": ang, "axis": "z", "origin": [cx, cy, 8]}})
    # выпуклый чип поверх лица: +0.07 px
    cx0, cx1, cy0, cy1 = x0 + 4 / 32 * CW, x0 + 10 / 32 * CW, y1 - 11 / 20 * CH, y1 - 6 / 20 * CH
    chip = {"from": [cx0, cy0, z1], "to": [cx1, cy1, z1 + 0.07], "faces": {
        "south": {"uv": [(cx0 - x0) * U, (y1 - cy1) * V, (cx1 - x0) * U, (y1 - cy0) * V], "texture": "#sheet"},
        "up": {"uv": [0, 0, 1, 1], "texture": "#edge"}, "down": {"uv": [0, 0, 1, 1], "texture": "#edge"},
        "east": {"uv": [0, 0, 1, 1], "texture": "#edge"}, "west": {"uv": [0, 0, 1, 1], "texture": "#edge"}}}
    return {"textures": {"particle": f"{MOD}:item/{name}", "sheet": f"{MOD}:item/{name}", "edge": f"{MOD}:item/{edge}"},
            "gui_light": "front", "elements": [main, top, bot] + edges + [chip], "display": disp(1.75, 1.4, 1.4, 1.6, (22, -30, 0))}

# ------------------------------------------------------------------ запись
def save(img, name):
    img.save(f"{A_}/textures/item/{name}.png")

def wjson(path, obj):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)

items = []   # (имя, ру, en, тип, центы)
for name, value, dmm, tmm, metal in COINS:
    D, T = dmm * 0.1, tmm * 0.1
    save(coin_face(value, metal), name)
    save(rim_tex(metal), f"rim_{metal}")
    wjson(f"{A_}/models/item/{name}.json", coin_model(name, D, T, metal))
    ru = f"Монета {value}¢" if value < 100 else "Монета $1"
    en = f"{value}¢ Coin" if value < 100 else "$1 Coin"
    items.append((name, ru, en, "coin", value))
for name, value, bg, pat, acc in BILLS:
    save(bill_sheet(value, bg, pat, acc), name)
    save(edge_tex(acc), f"edge_{name}")
    wjson(f"{A_}/models/item/{name}.json", bill_model(name, f"edge_{name}"))
    items.append((name, f"Купюра ${value}", f"${value} Bill", "bill", value * 100))
CARD_NAMES = {"card_classic": ("Банковская карта", "Bank Card"), "card_gold": ("Золотая карта", "Gold Card"), "card_black": ("Чёрная карта", "Black Card")}
for name, top, bot, acc, chip in CARDS:
    sheet = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    sheet.paste(card_front(top, bot, acc, chip), (0, 0)); sheet.paste(card_back(top, bot, acc), (32, 0))
    save(sheet, name)
    e = mix(hexc(bot), (0, 0, 0, 255), 0.45)
    save(edge_tex("%02X%02X%02X" % e[:3]), f"edge_{name}")
    wjson(f"{A_}/models/item/{name}.json", card_model(name, f"edge_{name}", None))
    items.append((name, *CARD_NAMES[name], "card", 0))

# ------------------------------------------------------------------ рецепты
def ing(n): return {"item": f"{MOD}:{n}"}
def shapeless(out, count, ings, vanilla=None):
    lst = [ing(i) for i in ings]
    for v in (vanilla or []): lst.append({"item": v})
    return {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": lst, "result": {"id": f"{MOD}:{out}", "count": count}}

R = {}
R["coin_1c_from_copper"] = shapeless("coin_1c", 10, [], ["minecraft:copper_ingot"])
R["mint_bills"] = shapeless("bill_1", 2, [], ["minecraft:paper", "minecraft:green_dye"])
up = [("coin_5c", 5, "coin_1c"), ("coin_10c", 2, "coin_5c"), ("coin_1d", 4, "coin_25c"), ("bill_5", 5, "bill_1"), ("bill_10", 2, "bill_5"),
      ("bill_20", 2, "bill_10"), ("bill_100", 2, "bill_50")]
for out, n, src in up: R[f"{out}_from_{src}"] = shapeless(out, 1, [src] * n)
R["coin_25c_from_10c_5c"] = shapeless("coin_25c", 1, ["coin_10c", "coin_10c", "coin_5c"])
R["bill_50_from_20_10"] = shapeless("bill_50", 1, ["bill_20", "bill_20", "bill_10"])
R["bill_1_from_coin"] = shapeless("bill_1", 1, ["coin_1d"])
R["coin_1d_from_bill"] = shapeless("coin_1d", 1, ["bill_1"])
down = [("coin_1c", 5, "coin_5c"), ("coin_5c", 2, "coin_10c"), ("coin_5c", 5, "coin_25c"), ("coin_25c", 4, "coin_1d"), ("bill_1", 5, "bill_5"),
        ("bill_5", 2, "bill_10"), ("bill_10", 2, "bill_20"), ("bill_10", 5, "bill_50"), ("bill_50", 2, "bill_100")]
for out, n, src in down: R[f"{out}_x{n}_from_{src}"] = shapeless(out, n, [src])
R["card_classic"] = shapeless("card_classic", 1, [], ["minecraft:iron_ingot", "minecraft:paper", "minecraft:blue_dye"])
R["card_gold"] = shapeless("card_gold", 1, ["card_classic"], ["minecraft:gold_ingot"])
R["card_black"] = shapeless("card_black", 1, ["card_gold"], ["minecraft:black_dye"])
for k, v in R.items(): wjson(f"{D_}/recipe/{k}.json", v)

# ------------------------------------------------------------------ тексты
ru = {f"item.{MOD}.{n}": r for n, r, e, t, v in items}
en = {f"item.{MOD}.{n}": e for n, r, e, t, v in items}
ru.update({"itemGroup.cash.money": "Деньги", "tooltip.cash.value": "Номинал: %s", "tooltip.cash.total": "Всего: %s",
           "tooltip.cash.card": "Привяжите к банку в компьютере"})
en.update({"itemGroup.cash.money": "Cash", "tooltip.cash.value": "Value: %s", "tooltip.cash.total": "Total: %s",
           "tooltip.cash.card": "Link it to a bank in your computer"})
wjson(f"{A_}/lang/ru_ru.json", ru); wjson(f"{A_}/lang/en_us.json", en)
print(f"items {len(items)}, recipes {len(R)}")
