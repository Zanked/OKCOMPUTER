"""Деньги (Cash): купюры, монеты и карточки. Текстуры 64x, модели lowpoly из элементов, масштаб как в жизни.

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
    ("coin_25c", 25, 24.26, 1.75, "silver"),
]
METAL = {  # свет, середина, тень, глубокая тень
    "copper": ("FFC089", "E3905A", "B25F34", "7B3C20"), "nickel": ("F4F6FA", "CDD2DC", "9AA2B2", "666F82"),
    "silver": ("FFFFFF", "DDE3EC", "A8B1C2", "6E7890"), "gold": ("FFEFA0", "F3C94A", "CC9322", "8A5A12"),
}

# ------------------------------------------------------------------ 64x: шрифт 5x7 и примитивы
F57 = {
    "0": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"], "1": ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    "2": ["01110", "10001", "00001", "00010", "00100", "01000", "11111"], "3": ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    "4": ["00010", "00110", "01010", "10010", "11111", "00010", "00010"], "5": ["11111", "10000", "11110", "00001", "00001", "10001", "01110"],
    "6": ["00110", "01000", "10000", "11110", "10001", "10001", "01110"], "7": ["11111", "00001", "00010", "00100", "01000", "01000", "01000"],
    "8": ["01110", "10001", "10001", "01110", "10001", "10001", "01110"], "9": ["01110", "10001", "10001", "01111", "00001", "00010", "01100"],
}
def tw64(s, sc, gap): return len(s) * 5 * sc + (len(s) - 1) * gap
def text64(im, x, y, s, sc, col, gap=None):
    """Строка шрифтом 5x7 с масштабом sc; верхний левый угол (x, y)."""
    px = im.load(); gap = sc * 2 if gap is None else gap
    for i, ch in enumerate(s):
        for r, row in enumerate(F57[ch]):
            for k, v in enumerate(row):
                if v != "1": continue
                for dx in range(sc):
                    for dy in range(sc):
                        X, Y = x + i * (5 * sc + gap) + k * sc + dx, y + r * sc + dy
                        if 0 <= X < im.width and 0 <= Y < im.height: px[X, Y] = col
W_ = (255, 255, 255, 255); K_ = (0, 0, 0, 255)
def disc64(px, w, h, cx, cy, r, f):
    for y in range(max(0, int(cy - r - 1)), min(h, int(cy + r + 2))):
        for x in range(max(0, int(cx - r - 1)), min(w, int(cx + r + 2))):
            if math.hypot(x + 0.5 - cx, y + 0.5 - cy) <= r:
                c = f(x, y) if callable(f) else f
                if c is not None: px[x, y] = c

# ------------------------------------------------------------------ монеты 64x64
def coin_face(value, metal):
    n = 64
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0)); px = im.load()
    L, M, S, DK = (hexc(c) for c in METAL[metal])
    R = 32.0
    cut = R * (1 + math.tan(math.radians(22.5)))
    inside = lambda x, y: abs(x - 31.5) <= R - 0.01 and abs(y - 31.5) <= R - 0.01 and abs(x - 31.5) + abs(y - 31.5) <= cut + 0.4
    ramp = [mix(L, W_, 0.4), L, mix(L, M, 0.55), M, mix(M, S, 0.55), S]
    for y in range(n):
        for x in range(n):
            if not inside(x, y): continue
            t = ((x - 31.5) + (y - 31.5)) / 88.0 + 0.5
            px[x, y] = ramp[max(0, min(5, int(t * 6)))]
    for y in range(n):                                                    # ободок-фаска 4 px и ободок-канавка
        for x in range(n):
            if not inside(x, y): continue
            hi = (x + y) <= 63
            k = 0
            while k < 5 and inside(x - k, y) and inside(x + k, y) and inside(x, y - k) and inside(x, y + k): k += 1
            if k == 1: px[x, y] = W_ if hi else DK
            elif k == 2: px[x, y] = mix(L, W_, 0.5) if hi else mix(S, DK, 0.6)
            elif k == 3: px[x, y] = L if hi else S
            elif k == 4: px[x, y] = mix(M, L, 0.5) if hi else mix(M, S, 0.5)
    for y in range(n):                                                    # поле монеты внутри канавки
        for x in range(n):
            d = math.hypot(x - 31.5, y - 31.5)
            if not inside(x, y) or d >= 24.5: continue
            px[x, y] = mix(px[x, y], M, 0.4)
            if 23.0 <= d < 24.5: px[x, y] = DK if (x + y) > 63 else W_
    for k in range(36):                                                   # бусины между фаской и канавкой
        a = k * math.tau / 36
        X, Y = int(31.5 + 27.3 * math.cos(a)), int(31.5 + 27.3 * math.sin(a))
        if inside(X, Y) and inside(X + 3, Y + 3) and inside(X - 3, Y - 3):
            px[X, Y] = mix(S, DK, 0.7); 
            if X + 1 < n and Y + 1 < n: px[X + 1, Y + 1] = mix(L, W_, 0.6)
    s = str(value // 100) if value >= 100 else str(value)
    sc = 4 if len(s) == 1 else 3
    w = tw64(s, sc, sc); h = 7 * sc
    ox, oy = (n - w) // 2, (n - h) // 2
    body = mix(S, DK, 0.5)
    text64(im, ox + 1, oy + 1, s, sc, mix(W_, L, 0.3), sc)               # гравировка: светлая кромка и тёмное тело
    text64(im, ox, oy, s, sc, body, sc)
    for dx in range(-7, 8):                                               # короткие дуги выше и ниже числа
        a = abs(dx) // 4
        for (yy, col) in ((oy - 6 + a, body), (oy + h + 5 - a, body)):
            px[32 + dx, yy] = col
            if 0 <= yy + 1 < n: px[32 + dx, yy + 1] = mix(W_, L, 0.3)
    for (bx, by) in ((10, 20), (11, 19), (12, 18), (13, 17), (14, 16), (11, 20), (12, 19), (13, 18)):   # блик
        if inside(bx, by): px[bx, by] = W_
    return im

def rim_tex(metal):
    L, M, S, DK = (hexc(c) for c in METAL[metal])
    im = Image.new("RGBA", (32, 8)); px = im.load()
    for y in range(8):
        for x in range(32):
            px[x, y] = mix(L, M, 0.3) if x % 2 == 0 else mix(M, DK, 0.6)    # рубчатый гурт
            if y in (0, 7): px[x, y] = mix(px[x, y], DK, 0.45)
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
BILLS = [  # имя, номинал, основной цвет (по рудам майнкрафта), -, -
    ("bill_1", 1, "8CC47A", "", ""), ("bill_5", 5, "7F9EE0", "", ""), ("bill_10", 10, "E6C256", "", ""),
    ("bill_20", 20, "E07A6E", "", ""), ("bill_50", 50, "6FD0CB", "", ""), ("bill_100", 100, "B38AE6", "", ""),
]
BW, BH, BT = 15.61, 6.63, 0.12

def star(px, cx, cy, col, r=2):
    for (dx, dy) in ((0, 0), (-1, 0), (1, 0), (0, -1), (0, 1)):
        px[cx + dx, cy + dy] = col
    if r > 1:
        for (dx, dy) in ((-2, 0), (2, 0), (0, -2), (0, 2)):
            px[cx + dx, cy + dy] = col

from PIL import ImageDraw
# профессии жителей: цвет верха головы, цвет одежды, доп. элементы
VILL = {
    "farmer":    dict(top="D9B85C", robe="8A5A2B", hat=True),
    "librarian": dict(top=None, robe="EDEDED", hat=False),
    "butcher":   dict(top=None, robe="E9E4DA", hat=False, apron="B8352E"),
    "cleric":    dict(top=None, robe="7B3F9E", hat=False),
    "smith":     dict(top=None, robe="3B3B40", hat=False, apron="5A5A62"),
    "trader":    dict(top="3C4FB5", robe="2E3C8F", hat=False, hood=True),
}
BILL_VILL = {1: "farmer", 5: "librarian", 10: "butcher", 20: "cleric", 50: "smith", 100: "trader"}
def jit(c, k):                                                            # лёгкий «шум» в стиле майнкрафтовских текстур
    return (max(0, min(255, c[0] + k)), max(0, min(255, c[1] + k)), max(0, min(255, c[2] + k)), 255)
def villager(im, x0, y0, kind, seed):
    """Житель 16x20 px, плоские цвета без шума. Левый верхний угол (x0, y0)."""
    px = im.load()
    SK, SKL, SKD, NO, NOD = hexc("D9A07C"), hexc("E8B692"), hexc("BC8161"), hexc("BC8161"), hexc("9C6548")
    BR, EYW, EYG = hexc("4A2D1E"), hexc("FFFFFF"), hexc("3FA040")
    v = VILL[kind]
    ROBE = hexc(v["robe"]); ROBEL = mix(ROBE, W_, 0.25); ROBED = mix(ROBE, K_, 0.2)
    def put(x, y, c):
        if 0 <= x < 16 and 0 <= y < 20: px[x0 + x, y0 + y] = c
    for y in range(18):                                                   # голова: тон кожи, светлый лоб, тёмные бока
        for x in range(16):
            c = SK
            if 3 <= y <= 5 and 2 <= x <= 13: c = SKL
            if x in (0, 15) and y >= 3: c = SKD
            if y == 17: c = SKD
            put(x, y, c)
    for x in range(2, 14):                                                # единая бровь
        put(x, 6, BR); put(x, 7, BR)
    for (xa, xb, ca, cb) in ((2, 3, EYW, EYG), (4, 5, EYG, EYG)):        # глаза: белок снаружи, зрачок у носа
        pass
    for y in (8, 9):
        for x in (2, 3): put(x, y, EYW)
        for x in (4, 5): put(x, y, EYG)
        for x in (10, 11): put(x, y, EYG)
        for x in (12, 13): put(x, y, EYW)
    for y in range(9, 16):                                                # большой нос
        for x in range(6, 10):
            c = NO
            if x == 6 and 10 <= y <= 13: c = mix(NO, SKL, 0.4)
            if y >= 14 or x == 9: c = NOD
            put(x, y, c)
    for y in range(18, 20):                                               # одежда
        for x in range(16): put(x, y, ROBE)
    for x in range(5, 11): put(x, 18, ROBEL)
    if v.get("apron"):
        for y in range(18, 20):
            for x in range(4, 12): put(x, y, hexc(v["apron"]))
    if kind == "cleric":
        for x in range(6, 10): put(x, 19, hexc("E2B93B"))
    if kind == "farmer":                                                  # соломенная шляпа с полями
        HAT, HATD = hexc("E3BF5B"), hexc("B8932F")
        for y in range(0, 3):
            for x in range(16): put(x, y, HAT)
        for x in range(16): put(x, 2, HATD); put(x, 3, HATD) if x in (0, 1, 14, 15) else None
        for x in range(0, 16): put(x, 0, mix(HAT, W_, 0.25)) if 2 <= x <= 13 else None
    if kind == "trader":                                                  # синий капюшон
        HD, HDL = hexc("3E54C4"), hexc("5871DD")
        for y in range(0, 3):
            for x in range(16): put(x, y, HD)
        for y in range(3, 16):
            for x in (0, 1, 14, 15): put(x, y, HD)
        for x in range(16): put(x, 0, HDL) if 2 <= x <= 13 else None
        for x in range(2, 14): put(x, 3, hexc("2F409C"))

def text35(im, x, y, s, sc, col, gap):
    """Цифры 3x5 с масштабом sc, левый верх (x, y)."""
    px = im.load()
    for i, ch in enumerate(s):
        for r, row in enumerate(DIG[ch]):
            for k, v in enumerate(row):
                if v != "1": continue
                for dx in range(sc):
                    for dy in range(sc):
                        X, Y = x + i * (3 * sc + gap) + k * sc + dx, y + r * sc + dy
                        if 0 <= X < im.width and 0 <= Y < im.height: px[X, Y] = col
def tw35(s, sc, gap): return len(s) * 3 * sc + (len(s) - 1) * gap

def bill_side(value, bg, pat, acc, back):
    C = hexc(bg)
    GR = (118, 124, 116, 255)
    BG = mix(C, W_, 0.68); BAND = mix(C, GR, 0.55); BANDL = mix(C, W_, 0.35); LINE = mix(C, W_, 0.86)
    TAN = mix(hexc("D6BC6A"), C, 0.22); TAND = mix(TAN, K_, 0.12)
    NUM = mix(C, K_, 0.32); NUMD = mix(C, K_, 0.55)
    w, h = 64, 28
    im = Image.new("RGBA", (w, h), BG); px = im.load()
    for x in range(w):                                                    # рамка: тёмный контур, полоса со светлыми блоками, светлая линия
        for y in (0, h - 1): px[x, y] = mix(BAND, K_, 0.15)
        for y in (1, 2, h - 3, h - 2): px[x, y] = BANDL if (x // 4) % 3 == 1 else BAND
    for y in range(h):
        for x in (0, w - 1): px[x, y] = mix(BAND, K_, 0.15)
        for x in (1, 2, w - 3, w - 2): px[x, y] = BANDL if (y // 4) % 3 == 1 else BAND
    for x in range(3, w - 3):
        px[x, 3] = LINE; px[x, h - 4] = LINE
    for y in range(3, h - 3):
        px[3, y] = LINE; px[w - 4, y] = LINE
    cx, cy = 32.0, 14.0
    for y in range(h):                                                    # медальон-«восьмигранник» песочного цвета
        for x in range(w):
            dx, dy = abs(x + 0.5 - cx) / 10.8, abs(y + 0.5 - cy) / 11.5
            if max(dx, dy) <= 1.0 and dx + dy <= 1.45 and 4 <= y < h - 4:
                px[x, y] = TAN
    s = str(value)
    if len(s) > 2:                                                        # «100»: шрифт 5x7 в натуральный размер, чтобы влезло рядом с медальоном
        wn = tw64(s, 1, 1)
        for nx in (4, w - 5 - wn):
            text64(im, nx, 10, s, 1, NUM, 1); text64(im, nx + 1, 10, s, 1, NUM, 1)        # полужирно: смещение на 1 px
    else:
        sc, gp = 2, 1
        wn = tw35(s, sc, gp)
        for nx in (6, w - 6 - wn):
            text35(im, nx, 9, s, sc, NUM, gp)
    if not back:
        villager(im, 24, 4, BILL_VILL[value], value)
    else:
        d = ImageDraw.Draw(im)
        G, GL, GD = mix(C, W_, 0.3), mix(C, W_, 0.8), mix(C, K_, 0.3)
        P = [(cx - 7, 6), (cx + 7, 6), (cx + 11, 11), (cx, 23), (cx - 11, 11)]
        d.polygon(P, fill=G)
        d.polygon([(cx - 5, 7), (cx + 5, 7), (cx + 3, 11), (cx - 3, 11)], fill=GL)
        d.polygon([(cx - 10, 11), (cx - 7, 7), (cx - 4, 11)], fill=mix(G, GL, 0.4))
        d.polygon([(cx + 10, 11), (cx + 7, 7), (cx + 4, 11)], fill=mix(G, GD, 0.3))
        d.polygon([(cx - 10, 12), (cx - 3, 12), (cx, 21)], fill=mix(G, GD, 0.15))
        d.polygon([(cx + 10, 12), (cx + 3, 12), (cx, 21)], fill=GD)
        d.polygon(P, outline=NUMD)
        for (x, y) in ((cx - 3, 8), (cx - 2, 8), (cx - 4, 9)): px[x, y] = W_
    return im

def bill_sheet(value, bg, pat, acc):
    sheet = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    sheet.paste(bill_side(value, bg, pat, acc, False), (0, 0))
    sheet.paste(bill_side(value, bg, pat, acc, True), (0, 28))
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
    w, h = 64, 40
    im = Image.new("RGBA", (w, h)); px = im.load()
    T, B, ACC, CHIP = hexc(top), hexc(bot), hexc(acc), hexc(chip)
    for y in range(h):
        for x in range(w):
            t = max(0.0, min(1.0, (y * 1.25 + (63 - x) * 0.3) / 52.0))
            px[x, y] = mix(T, B, int(t * 8) / 8.0)                         # 8 ровных ступеней градиента
    for y in range(h):                                                    # широкие диагональные полосы света
        for x in range(w):
            v = x + y * 1.5
            if 52 <= v < 60: px[x, y] = mix(px[x, y], W_, 0.13)
            elif 64 <= v < 67: px[x, y] = mix(px[x, y], W_, 0.08)
            elif 70 <= v < 71: px[x, y] = mix(px[x, y], W_, 0.1)
    for x in range(w):
        for k, a in ((0, 0.45), (1, 0.18)): px[x, k] = mix(px[x, k], W_, a)
        for k, a in ((0, 0.4), (1, 0.18)): px[x, h - 1 - k] = mix(px[x, h - 1 - k], K_, a)
    for y in range(h):
        px[0, y] = mix(px[0, y], W_, 0.22); px[w - 1, y] = mix(px[w - 1, y], K_, 0.28)
    x0, y0, x1, y1 = 8, 12, 20, 22                                        # чип 13x11, скруглённый, с дорожками
    DKC = mix(CHIP, K_, 0.4); MID = mix(CHIP, K_, 0.22); HI = mix(CHIP, W_, 0.55)
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            corner = (x in (x0, x1)) and (y in (y0, y1))
            if corner: continue
            px[x, y] = DKC if (x in (x0, x1) or y in (y0, y1)) else CHIP
    for y in range(y0 + 1, y1):
        for x in range(x0 + 1, x1):
            if x in (x0 + 4, x1 - 4) or y in (y0 + 3, y1 - 3): px[x, y] = MID
    for x in range(x0 + 4, x1 - 3):
        for y in range(y0 + 4, y1 - 3): px[x, y] = CHIP
    for (x, y) in ((x0 + 1, y0 + 1), (x0 + 2, y0 + 1), (x0 + 1, y0 + 2), (x0 + 2, y0 + 2)): px[x, y] = HI
    cx, cy = 29.0, 17.0
    for k, r in enumerate((5.0, 9.0, 13.0)):                              # значок бесконтактной оплаты
        for y in range(h):
            for x in range(w):
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                d = math.hypot(dx, dy)
                if abs(d - r) <= 1.0 and dx > 0 and abs(math.degrees(math.atan2(dy, dx))) <= 48: px[x, y] = ACC
    for k in range(4):                                                    # номер карты: скрытые группы и последние цифры
        for kk in range(4):
            if k < 3:
                for dx in range(2):
                    for dy in range(2): px[8 + k * 16 + kk * 4 + dx, 29 + dy] = ACC
    text64(im, 8 + 3 * 16 - 1, 27, "4821", 1, ACC, 2) if False else None
    for x in range(8, 24): px[x, 34] = mix(ACC, px[x, 34], 0.45); px[x, 35] = mix(ACC, px[x, 35], 0.45)       # имя владельца
    for x in range(8, 16): px[x, 37] = mix(ACC, px[x, 37], 0.3)
    disc64(px, w, h, 46, 32, 6.6, hexc("E8504F")); disc64(px, w, h, 53, 32, 6.6, hexc("F5B93C"))             # логотип
    for y in range(h):
        for x in range(w):
            if math.hypot(x + 0.5 - 46, y + 0.5 - 32) <= 6.6 and math.hypot(x + 0.5 - 53, y + 0.5 - 32) <= 6.6: px[x, y] = hexc("F08A3A")
    return im

def card_back(top, bot, acc):
    w, h = 64, 40
    im = Image.new("RGBA", (w, h)); px = im.load()
    T, B, ACC = hexc(top), hexc(bot), hexc(acc)
    for y in range(h):
        for x in range(w):
            px[x, y] = mix(mix(T, B, 0.5), B, int(y / h * 5) / 5 * 0.6)
    for y in range(6, 15):
        for x in range(w): px[x, y] = (20, 21, 26, 255)
    for x in range(w): px[x, 6] = (52, 54, 62, 255); px[x, 14] = (10, 10, 14, 255)
    for y in range(20, 29):                                               # поле подписи с волнистой разлиновкой
        for x in range(6, 44): px[x, y] = (246, 246, 242, 255) if (x // 3 + y) % 3 else (224, 224, 218, 255)
        for x in range(48, 58): px[x, y] = (246, 246, 242, 255)
    for x in range(8, 40, 2): px[x, 25] = (120, 120, 130, 255)
    for x in range(50, 56): px[x, 24] = (90, 90, 100, 255); px[x, 25] = (90, 90, 100, 255)
    for x in range(w):
        px[x, 0] = mix(px[x, 0], W_, 0.3); px[x, h - 1] = mix(px[x, h - 1], K_, 0.35)
    for x in range(6, 36): px[x, 33] = mix(ACC, px[x, 33], 0.45)
    for x in range(6, 24): px[x, 36] = mix(ACC, px[x, 36], 0.3)
    disc64(px, w, h, 52, 34, 3.5, mix(hexc(top), W_, 0.5))
    return im

def card_model(name, edge, chip_uv, sheet=None):
    """Карта из вертикальных полос по маске альфы лица: рёбра повторяют скруглённые углы текстуры (без торчащих уголков).
    Лицо — левая половина листа (64x40), оборот — правая; оборот виден со спины незеркальным."""
    x0, x1, y0, y1 = 8 - CW / 2, 8 + CW / 2, 8 - CH / 2, 8 + CH / 2
    z0, z1 = 8 - CT / 2, 8 + CT / 2
    E = {"uv": [0, 0, 4, 4], "texture": "#edge"}
    spans = []                                                             # (c0, c1, r0, r1) — столбцы текселей с одинаковой высотой
    for c in range(64):
        rows = [r for r in range(40) if sheet is None or sheet.getpixel((c, r))[3] > 0]
        r0, r1 = (rows[0], rows[-1] + 1) if rows else (0, 40)
        if spans and spans[-1][2:] == (r0, r1) and spans[-1][1] == c: spans[-1] = (spans[-1][0], c + 1, r0, r1)
        else: spans.append((c, c + 1, r0, r1))
    els = []
    for c0, c1, r0, r1 in spans:
        fx0, fx1 = x0 + c0 / 64 * CW, x0 + c1 / 64 * CW
        fy0, fy1 = y1 - r1 / 40 * CH, y1 - r0 / 40 * CH
        els.append({"from": [fx0, fy0, z0], "to": [fx1, fy1, z1], "faces": {
            "south": {"uv": [c0 / 8, r0 / 4, c1 / 8, r1 / 4], "texture": "#sheet"},
            "north": {"uv": [(128 - c1) / 8, r0 / 4, (128 - c0) / 8, r1 / 4], "texture": "#sheet"},
            "east": E, "west": E, "up": E, "down": E}})
    U, V = 8.0 / CW, 10.0 / CH                                            # выпуклый чип поверх лица (+0.07 px)
    cx0, cx1, cy0, cy1 = x0 + 8 / 64 * CW, x0 + 20 / 64 * CW, y1 - 22 / 40 * CH, y1 - 12 / 40 * CH
    F = {"uv": [0, 0, 1, 1], "texture": "#edge"}
    chip = {"from": [cx0, cy0, z1], "to": [cx1, cy1, z1 + 0.07], "faces": {
        "south": {"uv": [(cx0 - x0) * U, (y1 - cy1) * V, (cx1 - x0) * U, (y1 - cy0) * V], "texture": "#sheet"},
        "up": F, "down": F, "east": F, "west": F}}
    return {"textures": {"particle": f"{MOD}:item/{name}", "sheet": f"{MOD}:item/{name}", "edge": f"{MOD}:item/{edge}"},
            "gui_light": "front", "elements": els + [chip], "display": disp(1.75, 1.4, 1.4, 1.6, (22, -30, 0))}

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
    save(edge_tex("%02X%02X%02X" % mix(hexc(bg), (118, 124, 116, 255), 0.55)[:3]), f"edge_{name}")
    wjson(f"{A_}/models/item/{name}.json", bill_model(name, f"edge_{name}"))
    items.append((name, f"Купюра ${value}", f"${value} Bill", "bill", value * 100))
CARD_NAMES = {"card_classic": ("Банковская карта", "Bank Card"), "card_gold": ("Золотая карта", "Gold Card"), "card_black": ("Чёрная карта", "Black Card")}
for name, top, bot, acc, chip in CARDS:
    sheet = Image.new("RGBA", (128, 64), (0, 0, 0, 0))
    sheet.paste(card_front(top, bot, acc, chip), (0, 0)); sheet.paste(card_back(top, bot, acc), (64, 0))
    sp = sheet.load()
    for ox in (0, 64):
        for k, cut in enumerate((4, 2, 1, 1)):
            for i in range(cut):
                for (X, Y) in ((ox + i, k), (ox + 63 - i, k), (ox + i, 39 - k), (ox + 63 - i, 39 - k)): sp[X, Y] = (0, 0, 0, 0)
    save(sheet, name)
    e = mix(hexc(bot), (0, 0, 0, 255), 0.45)
    save(edge_tex("%02X%02X%02X" % e[:3]), f"edge_{name}")
    wjson(f"{A_}/models/item/{name}.json", card_model(name, f"edge_{name}", None, sheet.convert("RGBA")))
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
up = [("coin_5c", 5, "coin_1c"), ("coin_10c", 2, "coin_5c"), ("bill_1", 4, "coin_25c"), ("bill_5", 5, "bill_1"), ("bill_10", 2, "bill_5"),
      ("bill_20", 2, "bill_10"), ("bill_100", 2, "bill_50")]
for out, n, src in up: R[f"{out}_from_{src}"] = shapeless(out, 1, [src] * n)
R["coin_25c_from_10c_5c"] = shapeless("coin_25c", 1, ["coin_10c", "coin_10c", "coin_5c"])
R["bill_50_from_20_10"] = shapeless("bill_50", 1, ["bill_20", "bill_20", "bill_10"])
down = [("coin_1c", 5, "coin_5c"), ("coin_5c", 2, "coin_10c"), ("coin_5c", 5, "coin_25c"), ("coin_25c", 4, "bill_1"), ("bill_1", 5, "bill_5"),
        ("bill_5", 2, "bill_10"), ("bill_10", 2, "bill_20"), ("bill_10", 5, "bill_50"), ("bill_50", 2, "bill_100")]
for out, n, src in down: R[f"{out}_x{n}_from_{src}"] = shapeless(out, n, [src])
R["card_classic"] = shapeless("card_classic", 1, [], ["minecraft:iron_ingot", "minecraft:paper", "minecraft:blue_dye"])
R["card_gold"] = shapeless("card_gold", 1, ["card_classic"], ["minecraft:gold_ingot"])
R["card_black"] = shapeless("card_black", 1, ["card_gold"], ["minecraft:black_dye"])
import glob
for f in glob.glob(f"{D_}/recipe/*.json"): os.remove(f)
for k, v in R.items(): wjson(f"{D_}/recipe/{k}.json", v)


UI_RU = {'gui.cash.bank': 'МОНЕТА БАНК', 'gui.cash.insert': 'Вставьте карту', 'gui.cash.insert_hint': 'Карта должна быть в руке или в инвентаре', 'gui.cash.enter_pin': 'Введите PIN-код', 'gui.cash.set_pin': 'Придумайте PIN-код', 'gui.cash.repeat_pin': 'Повторите PIN-код', 'gui.cash.confirm_bind': 'Введите ваш PIN-код', 'gui.cash.new_card': 'Новая карта', 'gui.cash.step': 'Шаг %s из %s', 'gui.cash.tries': 'Осталось попыток: %s', 'gui.cash.old_pin': 'Текущий PIN-код', 'gui.cash.new_pin': 'Новый PIN-код', 'gui.cash.confirm_pin': 'Повторите новый PIN', 'gui.cash.pin_mismatch': 'PIN-коды не совпали', 'gui.cash.foreign_title': 'Чужая карта', 'gui.cash.foreign': 'Эта карта привязана к игроку %s. Вставьте свою.', 'gui.cash.locked_title': 'Карта заблокирована', 'gui.cash.locked': 'Слишком много неверных PIN-кодов. Подождите %s с или сбросьте PIN.', 'gui.cash.balance': 'Баланс', 'gui.cash.cash_on_hand': 'Наличные: %s', 'gui.cash.recent': 'Недавние', 'gui.cash.empty': 'Пока пусто', 'gui.cash.m_deposit': 'Внести', 'gui.cash.m_withdraw': 'Снять', 'gui.cash.m_send': 'Перевести', 'gui.cash.m_history': 'История', 'gui.cash.m_pin': 'PIN-код', 'gui.cash.m_exit': 'Завершить', 'gui.cash.t_deposit': 'Внесение наличных', 'gui.cash.t_withdraw': 'Снятие наличных', 'gui.cash.t_send': 'Перевод', 'gui.cash.t_history': 'История операций', 'gui.cash.t_pin': 'Смена PIN-кода', 'gui.cash.exit': 'Выйти', 'gui.cash.cancel': 'Отмена', 'gui.cash.you_have': 'У вас: %s', 'gui.cash.shift_one': 'Shift — по одной', 'gui.cash.deposit_all': 'Внести всё', 'gui.cash.available': 'Доступно: %s', 'gui.cash.do_withdraw': 'Снять', 'gui.cash.do_send': 'Перевести', 'gui.cash.pick': 'Кому', 'gui.cash.nobody': 'Других игроков сейчас нет в сети', 'gui.cash.no_ops': 'Операций пока нет', 'gui.cash.h0': 'Внесение наличных', 'gui.cash.h1': 'Снятие наличных', 'gui.cash.h2': 'Перевод игроку %s', 'gui.cash.h3': 'Перевод от %s', 'gui.cash.s0': 'Внесение', 'gui.cash.s1': 'Снятие', 'gui.cash.when': 'День %s, %s', 'gui.cash.r_deposit': 'Внесено %s', 'gui.cash.r_withdraw': 'Заберите наличные: %s', 'gui.cash.r_sent': 'Отправлено %s', 'gui.cash.r_bad_pin': 'Неверный PIN-код', 'gui.cash.r_no_funds': 'Недостаточно средств', 'gui.cash.r_no_cash': 'Нет таких денег', 'gui.cash.r_pin_changed': 'PIN-код изменён', 'gui.cash.r_activated': 'Карта привязана к вам', 'gui.cash.r_locked': 'Карта заблокирована', 'gui.cash.r_too_much': 'Слишком большая сумма', 'gui.cash.r_no_target': 'Игрок вышел из сети', 'gui.cash.r_fail': 'Не получилось', 'gui.cash.r_timeout': 'Сеанс завершён', 'gui.cash.bye': 'Заберите карту', 'gui.cash.forgot': 'Сбросить PIN', 'gui.cash.forgot_q': 'Забыли PIN-код?', 'gui.cash.t_reset': 'Восстановление доступа', 'gui.cash.r_pin_reset': 'Новый PIN-код сохранён', 'gui.cash.bye2': 'Спасибо, до свидания!', 'gui.cash.tier0': 'Классическая', 'gui.cash.tier1': 'Золотая', 'gui.cash.tier2': 'Чёрная', 'chat.cash.received': 'Вам перевели %s от %s', 'item.cash.card_owned': '%s · %s'}
UI_EN = {'gui.cash.bank': 'COIN BANK', 'gui.cash.insert': 'Insert your card', 'gui.cash.insert_hint': 'Hold the card or keep it in your inventory', 'gui.cash.enter_pin': 'Enter your PIN', 'gui.cash.set_pin': 'Choose a PIN', 'gui.cash.repeat_pin': 'Repeat your PIN', 'gui.cash.confirm_bind': 'Enter your PIN', 'gui.cash.new_card': 'New card', 'gui.cash.step': 'Step %s of %s', 'gui.cash.tries': 'Attempts left: %s', 'gui.cash.old_pin': 'Current PIN', 'gui.cash.new_pin': 'New PIN', 'gui.cash.confirm_pin': 'Repeat the new PIN', 'gui.cash.pin_mismatch': 'PINs do not match', 'gui.cash.foreign_title': 'Not your card', 'gui.cash.foreign': 'This card belongs to %s. Please use your own.', 'gui.cash.locked_title': 'Card locked', 'gui.cash.locked': 'Too many wrong PINs. Wait %s s or reset your PIN.', 'gui.cash.balance': 'Balance', 'gui.cash.cash_on_hand': 'Cash: %s', 'gui.cash.recent': 'Recent', 'gui.cash.empty': 'Nothing yet', 'gui.cash.m_deposit': 'Deposit', 'gui.cash.m_withdraw': 'Withdraw', 'gui.cash.m_send': 'Transfer', 'gui.cash.m_history': 'History', 'gui.cash.m_pin': 'PIN', 'gui.cash.m_exit': 'Finish', 'gui.cash.t_deposit': 'Deposit cash', 'gui.cash.t_withdraw': 'Withdraw cash', 'gui.cash.t_send': 'Transfer', 'gui.cash.t_history': 'History', 'gui.cash.t_pin': 'Change PIN', 'gui.cash.exit': 'Exit', 'gui.cash.cancel': 'Cancel', 'gui.cash.you_have': 'You have: %s', 'gui.cash.shift_one': 'Shift: one piece', 'gui.cash.deposit_all': 'Deposit all', 'gui.cash.available': 'Available: %s', 'gui.cash.do_withdraw': 'Withdraw', 'gui.cash.do_send': 'Send', 'gui.cash.pick': 'To', 'gui.cash.nobody': 'No other players are online', 'gui.cash.no_ops': 'No transactions yet', 'gui.cash.h0': 'Cash deposit', 'gui.cash.h1': 'Cash withdrawal', 'gui.cash.h2': 'Sent to %s', 'gui.cash.h3': 'From %s', 'gui.cash.s0': 'Deposit', 'gui.cash.s1': 'Withdrawal', 'gui.cash.when': 'Day %s, %s', 'gui.cash.r_deposit': 'Deposited %s', 'gui.cash.r_withdraw': 'Take your cash: %s', 'gui.cash.r_sent': 'Sent %s', 'gui.cash.r_bad_pin': 'Wrong PIN', 'gui.cash.r_no_funds': 'Insufficient funds', 'gui.cash.r_no_cash': 'No such cash', 'gui.cash.r_pin_changed': 'PIN changed', 'gui.cash.r_activated': 'Card linked to you', 'gui.cash.r_locked': 'Card locked', 'gui.cash.r_too_much': 'Amount too large', 'gui.cash.r_no_target': 'Player went offline', 'gui.cash.r_fail': 'Something went wrong', 'gui.cash.r_timeout': 'Session ended', 'gui.cash.bye': 'Take your card', 'gui.cash.forgot': 'Reset PIN', 'gui.cash.forgot_q': 'Forgot your PIN?', 'gui.cash.t_reset': 'Restore access', 'gui.cash.r_pin_reset': 'New PIN saved', 'gui.cash.bye2': 'Thank you, goodbye!', 'gui.cash.tier0': 'Classic', 'gui.cash.tier1': 'Gold', 'gui.cash.tier2': 'Black', 'chat.cash.received': 'You received %s from %s', 'item.cash.card_owned': '%s · %s'}

# ------------------------------------------------------------------ тексты
ru = {f"item.{MOD}.{n}": r for n, r, e, t, v in items}
en = {f"item.{MOD}.{n}": e for n, r, e, t, v in items}
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_atm
atm_ru, atm_en = gen_atm.generate(root)
ru.update(atm_ru); en.update(atm_en)
import gen_vending
v_ru, v_en = gen_vending.generate(root)
ru.update(v_ru); en.update(v_en)
ru.update(UI_RU); en.update(UI_EN)
ru.update({"itemGroup.cash.money": "Деньги", "tooltip.cash.value": "Номинал: %s", "tooltip.cash.total": "Всего: %s",
           "tooltip.cash.card_free": "Не активирована: вставьте в банкомат", "tooltip.cash.card_owner": "Владелец: %s"})
en.update({"itemGroup.cash.money": "Cash", "tooltip.cash.value": "Value: %s", "tooltip.cash.total": "Total: %s",
           "tooltip.cash.card_free": "Not activated: use it at an ATM", "tooltip.cash.card_owner": "Owner: %s"})
wjson(f"{A_}/lang/ru_ru.json", ru); wjson(f"{A_}/lang/en_us.json", en)
print(f"items {len(items)}, recipes {len(R)}")
