"""Банкомат (ATM): двухблочная lowpoly-модель в мягком «миниатюрном» стиле, текстуры 32x, четыре расцветки.

Вся модель лежит в нижней половине (элементы до y=31), верхняя половина — пустая модель только с частицами:
так ни одна деталь не режется по границе блоков и не мигает. Стекло наклонено на 22.5° (один поворотный элемент).
Числа стекла повторены в AtmGeo.java — меняя их здесь, поменяйте и там.

Атлас 64x64: 2 текселя на пиксель модели (32x); uv в модели = тексель / 4.
Экран в покое — отдельная текстура 128x96 (2 кадра анимации): белый минимализм, карта и стрелка.
"""
import json, math, os
from PIL import Image

PAL = {  # тело, светлая ниша, тёмная отделка, акцент
    "cream":  ("F1E9DA", "FBF7EE", "3E4357", "C98F45"),
    "honey":  ("F3CD6B", "FBE6AC", "4A4434", "D2862A"),
    "sky":    ("BFE2EB", "E1F3F8", "3A4560", "4E8FD8"),
    "sakura": ("F5C8D5", "FCE6EC", "574861", "D8628E"),
}
NAMES = {"cream": ("кремовый", "Cream"), "honey": ("медовый", "Honey"), "sky": ("небесный", "Sky Blue"), "sakura": ("сакура", "Sakura")}
DYE = {"cream": "minecraft:white_dye", "honey": "minecraft:yellow_dye", "sky": "minecraft:light_blue_dye", "sakura": "minecraft:pink_dye"}

# ---------------------------------------------------------------- стекло (то же в AtmGeo.java)
TILT = 22.5
O_Y, O_Z = 20.6, 6.6            # ось наклона: нижняя передняя кромка рамки
GX0, GX1 = 4.5, 11.5            # стекло по x
GT0, GT1 = 0.35, 5.6            # стекло вдоль наклона (от оси)
BEZ = (3.9, 12.1, 6.0)          # рамка: x0, x1, высота вдоль наклона

def hexc(s): return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), 255)
def mix(a, b, t): return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)
WHITE, BLACK = (255, 255, 255, 255), (0, 0, 0, 255)
def lt(c, t): return mix(c, WHITE, t)
def dk(c, t): return mix(c, BLACK, t)

# ---------------------------------------------------------------- регионы атласа (тексели, 64x64)
REG = {}
def reg(name, x, y, w, h): REG[name] = (x, y, w, h)
reg("front", 0, 0, 22, 33)       # лицевая сторона корпуса 11 x 16.5
reg("side", 22, 0, 18, 33)       # бок корпуса 9 x 16.5
reg("panel", 40, 0, 18, 12)      # панель выдачи 9 x 6
reg("hood_f", 0, 33, 22, 7)      # козырёк спереди
reg("hood_s", 22, 33, 18, 7)     # козырёк сбоку
reg("niche", 40, 12, 18, 16)     # задняя стенка ниши
reg("cheek", 0, 40, 18, 16)      # внутренняя щека ниши (тень к задней стенке)
reg("plinth", 18, 40, 22, 4)     # цоколь спереди
reg("lip", 18, 44, 22, 3)        # кромка полки (акцент)
reg("keypad", 40, 28, 8, 6)      # клавиатура сверху
reg("reader", 48, 28, 8, 4)      # картридер сверху
reg("reader_f", 48, 32, 8, 2)    # картридер спереди (щель)
reg("cam", 56, 28, 4, 4)         # глазок камеры
for i, n in enumerate(("body", "light", "trim", "bezel", "acc", "metal", "dark", "shade")):
    reg(n, 18 + (i % 4) * 4, 48 + (i // 4) * 4, 4, 4)

def uv(name, flip=False):
    x, y, w, h = REG[name]
    u0, v0, u1, v1 = x / 4, y / 4, (x + w) / 4, (y + h) / 4
    return [u1, v0, u0, v1] if flip else [u0, v0, u1, v1]

def atlas(name):
    body, light, trim, acc = (hexc(c) for c in PAL[name])
    bezel = hexc("2A2E39")
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0)); px = im.load()
    def rect(r, c, x0=0, y0=0, x1=None, y1=None):
        x, y, w, h = REG[r]
        x1 = w if x1 is None else x1; y1 = h if y1 is None else y1
        for yy in range(y0, y1):
            for xx in range(x0, x1): px[x + xx, y + yy] = c
    def bevel(r, c, top=0.10, left=0.05, bottom=0.07, right=0.03):
        """Мягкая фаска: светлая кромка сверху и слева, чуть темнее снизу и справа."""
        x, y, w, h = REG[r]
        rect(r, c)
        for xx in range(w):
            px[x + xx, y] = lt(c, top); px[x + xx, y + h - 1] = dk(c, bottom)
        for yy in range(1, h - 1):
            px[x, y + yy] = lt(c, left); px[x + w - 1, y + yy] = dk(c, right)
    # плоские заливки
    for n, c in (("body", body), ("light", light), ("trim", trim), ("bezel", bezel), ("acc", acc),
                 ("metal", hexc("C9CED6")), ("dark", hexc("1E2129")), ("shade", dk(light, 0.08))):
        rect(n, c)
    # корпус: фаска, тонкая полоска акцента под полкой и мягкая тень над цоколем
    bevel("front", body); bevel("side", body, left=0.02)
    x, y, w, h = REG["front"]
    for xx in range(1, w - 1):
        px[x + xx, y + h - 2] = dk(body, 0.05)
    # бок: две вентиляционные прорези внизу
    x, y, w, h = REG["side"]
    for k in range(4):
        for xx in range(5, w - 5):
            px[x + xx, y + h - 7 - k * 2] = dk(body, 0.12)
    # панель выдачи: тёмная рамка, две светлые вставки, металлическая щель с подсветкой и щель для карт
    x, y, w, h = REG["panel"]
    rect("panel", trim)
    for xx in range(w): px[x + xx, y] = lt(trim, 0.15)
    ins = lt(light, 0.2)
    for yy in list(range(2, 5)) + list(range(7, 10)):
        for xx in range(2, w - 2): px[x + xx, y + yy] = ins if yy not in (4, 9) else dk(ins, 0.06)
    for xx in range(3, w - 3):
        px[x + xx, y + 5] = hexc("C9CED6"); px[x + xx, y + 6] = hexc("1E2129")
    px[x + 2, y + 5] = acc; px[x + w - 3, y + 5] = acc
    # козырёк
    bevel("hood_f", body, top=0.14, bottom=0.12); bevel("hood_s", body, top=0.14, bottom=0.12, left=0.02)
    # ниша: светлая, мягкие тени сверху (под козырьком) и снизу; маленький логотип-монета
    x, y, w, h = REG["niche"]
    for yy in range(h):
        t = 0.16 if yy == 0 else 0.10 if yy == 1 else 0.05 if yy == 2 else 0.0
        t = max(t, 0.08 if yy == h - 1 else 0.0)
        for xx in range(w): px[x + xx, y + yy] = dk(light, t)
    for (dx, dy) in ((8, 3), (9, 3), (7, 4), (8, 4), (9, 4), (10, 4), (8, 5), (9, 5)): px[x + dx, y + dy] = acc
    px[x + 8, y + 4] = lt(acc, 0.5)
    # щёки: тень к задней стенке (u0 — задняя кромка)
    x, y, w, h = REG["cheek"]
    for xx in range(w):
        t = 0.14 * (1 - xx / (w - 1)) ** 1.6
        for yy in range(h): px[x + xx, y + yy] = dk(light, t + (0.06 if yy == 0 else 0))
    # цоколь и кромка полки
    bevel("plinth", trim, top=0.18, bottom=0.1)
    x, y, w, h = REG["lip"]
    for xx in range(w):
        px[x + xx, y] = lt(acc, 0.3); px[x + xx, y + 1] = acc; px[x + xx, y + 2] = dk(acc, 0.12)
    # клавиатура 8x6: тёмная плата, светлые кнопки, справа красная/жёлтая/зелёная
    x, y, w, h = REG["keypad"]
    rect("keypad", trim)
    key = lt(light, 0.4)
    for r in range(3):
        for c in range(3): px[x + 1 + c * 2, y + 1 + r * 2 - (1 if r == 2 else 0) * 0] = key if r < 2 or c == 1 else trim
    for r, col in enumerate(("E5534B", "F2C14E", "57C27A")): px[x + 7, y + 1 + r * 2 if r < 2 else y + 5] = hexc(col)
    # картридер сверху
reg("reader_f", 48, 32, 8, 2)    # картридер спереди (щель)
reg("cam", 56, 28, 4, 4)         # глазок камеры
for i, n in enumerate(("body", "light", "trim", "bezel", "acc", "metal", "dark", "shade")):
    reg(n, 18 + (i % 4) * 4, 48 + (i // 4) * 4, 4, 4)

def uv(name, flip=False):
    x, y, w, h = REG[name]
    u0, v0, u1, v1 = x / 4, y / 4, (x + w) / 4, (y + h) / 4
    return [u1, v0, u0, v1] if flip else [u0, v0, u1, v1]

def atlas(name):
    body, light, trim, acc = (hexc(c) for c in PAL[name])
    bezel = hexc("2A2E39")
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0)); px = im.load()
    def rect(r, c, x0=0, y0=0, x1=None, y1=None):
        x, y, w, h = REG[r]
        x1 = w if x1 is None else x1; y1 = h if y1 is None else y1
        for yy in range(y0, y1):
            for xx in range(x0, x1): px[x + xx, y + yy] = c
    def bevel(r, c, top=0.10, left=0.05, bottom=0.07, right=0.03):
        """Мягкая фаска: светлая кромка сверху и слева, чуть темнее снизу и справа."""
        x, y, w, h = REG[r]
        rect(r, c)
        for xx in range(w):
            px[x + xx, y] = lt(c, top); px[x + xx, y + h - 1] = dk(c, bottom)
        for yy in range(1, h - 1):
            px[x, y + yy] = lt(c, left); px[x + w - 1, y + yy] = dk(c, right)
    # плоские заливки
    for n, c in (("body", body), ("light", light), ("trim", trim), ("bezel", bezel), ("acc", acc),
                 ("metal", hexc("C9CED6")), ("dark", hexc("1E2129")), ("shade", dk(light, 0.08))):
        rect(n, c)
    # корпус: фаска, тонкая полоска акцента под полкой и мягкая тень над цоколем
    bevel("front", body); bevel("side", body, left=0.02)
    x, y, w, h = REG["front"]
    for xx in range(1, w - 1):
        px[x + xx, y + h - 2] = dk(body, 0.05)
    # бок: две вентиляционные прорези внизу
    x, y, w, h = REG["side"]
    for k in range(4):
        for xx in range(5, w - 5):
            px[x + xx, y + h - 7 - k * 2] = dk(body, 0.12)
    # панель выдачи: тёмная рамка, две светлые вставки, металлическая щель с подсветкой и щель для карт
    x, y, w, h = REG["panel"]
    rect("panel", trim)
    for xx in range(w): px[x + xx, y] = lt(trim, 0.15)
    ins = lt(light, 0.2)
    for yy in list(range(2, 5)) + list(range(7, 10)):
        for xx in range(2, w - 2): px[x + xx, y + yy] = ins if yy not in (4, 9) else dk(ins, 0.06)
    for xx in range(3, w - 3):
        px[x + xx, y + 5] = hexc("C9CED6"); px[x + xx, y + 6] = hexc("1E2129")
    px[x + 2, y + 5] = acc; px[x + w - 3, y + 5] = acc
    # козырёк
    bevel("hood_f", body, top=0.14, bottom=0.12); bevel("hood_s", body, top=0.14, bottom=0.12, left=0.02)
    # ниша: светлая, мягкие тени сверху (под козырьком) и снизу; маленький логотип-монета
    x, y, w, h = REG["niche"]
    for yy in range(h):
        t = 0.16 if yy == 0 else 0.10 if yy == 1 else 0.05 if yy == 2 else 0.0
        t = max(t, 0.08 if yy == h - 1 else 0.0)
        for xx in range(w): px[x + xx, y + yy] = dk(light, t)
    for (dx, dy) in ((8, 3), (9, 3), (7, 4), (8, 4), (9, 4), (10, 4), (8, 5), (9, 5)): px[x + dx, y + dy] = acc
    px[x + 8, y + 4] = lt(acc, 0.5)
    # щёки: тень к задней стенке (u0 — задняя кромка)
    x, y, w, h = REG["cheek"]
    for xx in range(w):
        t = 0.14 * (1 - xx / (w - 1)) ** 1.6
        for yy in range(h): px[x + xx, y + yy] = dk(light, t + (0.06 if yy == 0 else 0))
    # цоколь и кромка полки
    bevel("plinth", trim, top=0.18, bottom=0.1)
    x, y, w, h = REG["lip"]
    for xx in range(w):
        px[x + xx, y] = lt(acc, 0.3); px[x + xx, y + 1] = acc; px[x + xx, y + 2] = dk(acc, 0.12)
    # клавиатура 8x6: тёмная плата, светлые кнопки, справа красная/жёлтая/зелёная
    x, y, w, h = REG["keypad"]
    rect("keypad", trim)
    key = lt(light, 0.4)
    for r in range(3):
        for c in range(3): px[x + 1 + c * 2, y + 1 + r * 2 - (1 if r else 0) + (0 if r else 1) - 1 + 1] = key
    for r in range(3):
        for c in range(3): px[x + 1 + c * 2, y + 1 + r * 2 - 1 + 1] = key
    for r, col in enumerate(("E5534B", "F2C14E", "57C27A")): px[x + 7, y + 1 + r * 2 - 1 + 1] = hexc(col)
    px[x + 3, y + 5] = key
    # картридер
    rect("reader", light)
    x, y, w, h = REG["reader"]
    for xx in range(w): px[x + xx, y] = lt(light, 0.3)
    x, y, w, h = REG["reader_f"]
    rect("reader_f", light)
    for xx in range(1, w - 2): px[x + xx, y] = hexc("1E2129")
    px[x + w - 2, y] = hexc("57C27A")
    for xx in range(w): px[x + xx, y + 1] = dk(light, 0.06)
    # глазок
    rect("cam", hexc("1E2129")); x, y, w, h = REG["cam"]
    px[x + 1, y + 1] = hexc("4B5470"); px[x + 2, y + 1] = hexc("8E9BC2")
    return im

# ---------------------------------------------------------------- экран в покое (128x96, два кадра)
def idle_screen(name):
    acc = hexc(PAL[name][3])
    ink, sub, line = hexc("16181D"), hexc("8B8F98"), hexc("E9EAEE")
    frames = []
    for f in range(2):
        im = Image.new("RGBA", (128, 96), WHITE); px = im.load()
        def box(x0, y0, x1, y1, c):
            for y in range(y0, y1):
                for x in range(x0, x1): px[x, y] = c
        box(0, 10, 128, 11, line)                                   # строка состояния
        box(6, 4, 9, 7, acc)
        for i in range(3): box(110 + i * 4, 5, 112 + i * 4, 6, sub)
        # карта 40x26 с чипом и полосой
        cx, cy = 44, 26 + (0 if f == 0 else 2)
        box(cx + 1, cy, cx + 39, cy + 26, ink); box(cx, cy + 1, cx + 40, cy + 25, ink)
        box(cx + 1, cy + 1, cx + 39, cy + 25, WHITE)
        box(cx + 1, cy + 5, cx + 39, cy + 8, acc)
        box(cx + 5, cy + 12, cx + 12, cy + 17, hexc("E7C15A"))
        box(cx + 5, cy + 20, cx + 22, cy + 21, line); box(cx + 26, cy + 20, cx + 34, cy + 21, line)
        # стрелка вниз (прыгает)
        ay = 60 + (0 if f == 0 else 3)
        box(63, ay, 65, ay + 7, ink)
        for i in range(4): box(60 + i, ay + 4 + i, 68 - i, ay + 5 + i, ink)
        # щель и полоса прогресса
        box(40, 78, 88, 80, ink)
        box(54, 88, 74, 89, acc if f == 0 else lt(acc, 0.5))
        frames.append(im)
    out = Image.new("RGBA", (128, 192)); out.paste(frames[0], (0, 0)); out.paste(frames[1], (0, 96))
    return out

# ---------------------------------------------------------------- геометрия
def E(name, f, t, faces, rot=None, extra=None):
    e = {"name": name, "from": list(f), "to": list(t), "faces": faces}
    if rot: e["rotation"] = rot
    if extra: e.update(extra)
    return e

def F(r, tex="#t", flip=False, **kw):
    d = {"uv": uv(r, flip) if r != "full" else [0, 0, 16, 16], "texture": tex}
    d.update(kw)
    return d

def all6(r):
    return {k: F(r) for k in ("north", "south", "east", "west", "up", "down")}

def build():
    rot = {"angle": TILT, "axis": "x", "origin": [8, O_Y, O_Z]}
    els = [
        E("plinth", (2.7, 0, 3.6), (13.3, 2, 12.4), dict(all6("trim"), north=F("plinth"), south=F("plinth"), east=F("plinth"), west=F("plinth"))),
        E("body", (2.5, 2, 3.5), (13.5, 18.5, 12.5), {"north": F("front"), "south": F("side"), "east": F("side", flip=True), "west": F("side"),
                                                     "down": F("shade"), "up": F("light")}),
        E("panel", (3.6, 9.4, 3.2), (12.4, 15.4, 3.5), dict(all6("trim"), north=F("panel"))),
        E("deck", (2.5, 18.5, 3.0), (13.5, 19.8, 12.5), {"north": F("lip"), "east": F("body"), "west": F("body"), "south": F("body"),
                                                        "up": F("light"), "down": F("shade")}),
        E("keypad", (4.0, 19.8, 3.4), (7.4, 20.3, 5.4), dict(all6("trim"), up=F("keypad"))),
        E("reader", (8.6, 19.8, 3.5), (12.0, 20.5, 5.6), dict(all6("light"), up=F("reader"), north=F("reader_f"))),
        E("cheek_l", (2.5, 19.8, 3.5), (3.6, 27.6, 12.5), dict(all6("body"), east=F("cheek"))),
        E("cheek_r", (12.4, 19.8, 3.5), (13.5, 27.6, 12.5), dict(all6("body"), west=F("cheek", flip=True))),
        E("niche", (3.6, 19.8, 9.4), (12.4, 27.6, 12.5), dict(all6("body"), north=F("niche"))),
        E("hood", (2.5, 27.6, 3.3), (13.5, 31.0, 12.5), {"north": F("hood_f"), "south": F("hood_s"), "east": F("hood_s", flip=True), "west": F("hood_s"),
                                                        "up": F("light"), "down": F("shade")}),
        E("camera", (7.4, 29.0, 3.1), (8.6, 30.2, 3.3), dict(all6("dark"), north=F("cam"))),
        E("ledge", (3.9, 19.8, 6.2), (12.1, O_Y, 9.4), dict(all6("light"), north=F("shade"))),
        # наклонный экран: рамка и стекло вращаются вокруг нижней передней кромки
        E("bezel", (BEZ[0], O_Y, O_Z), (BEZ[1], O_Y + BEZ[2], O_Z + 0.6), all6("bezel"), rot),
        E("glass", (GX0, O_Y + GT0, O_Z - 0.05), (GX1, O_Y + GT1, O_Z), {"north": F("full", "#screen")}, rot,
          {"shade": False, "neoforge_data": {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}}),
    ]
    return els

def wjson(path, obj):
    with open(path, "w", encoding="utf-8") as f: json.dump(obj, f, ensure_ascii=False, indent=1)

def generate(root, mod="cash"):
    A_ = f"{root}/src/main/resources/assets/{mod}"; D_ = f"{root}/src/main/resources/data/{mod}"
    for d in (f"{A_}/models/block", f"{A_}/models/item", f"{A_}/blockstates", f"{A_}/textures/block", f"{D_}/loot_table/blocks",
              f"{D_}/recipe", f"{root}/src/main/resources/data/minecraft/tags/block/mineable"):
        os.makedirs(d, exist_ok=True)
    ru, en = {}, {}
    els = build()
    for name in PAL:
        bid = f"atm_{name}"
        atlas(name).save(f"{A_}/textures/block/{bid}.png")
        idle_screen(name).save(f"{A_}/textures/block/{bid}_screen.png")
        wjson(f"{A_}/textures/block/{bid}_screen.png.mcmeta", {"animation": {"frametime": 14, "width": 128, "height": 96}})
        tex = {"particle": f"{mod}:block/{bid}", "t": f"{mod}:block/{bid}", "screen": f"{mod}:block/{bid}_screen"}
        wjson(f"{A_}/models/block/{bid}_lower.json", {"parent": "minecraft:block/block", "render_type": "minecraft:solid",
              "ambientocclusion": False, "textures": tex, "elements": els})
        wjson(f"{A_}/models/block/{bid}_upper.json", {"textures": {"particle": f"{mod}:block/{bid}"}})
        wjson(f"{A_}/models/item/{bid}.json", {"parent": f"{mod}:block/{bid}_lower", "display": {
            "gui": {"rotation": [25, 210, 0], "translation": [0, -4.6, 0], "scale": [0.5, 0.5, 0.5]},
            "ground": {"translation": [0, 2, 0], "scale": [0.3, 0.3, 0.3]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, -4.5, 0], "scale": [0.5, 0.5, 0.5]},
            "head": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]},
            "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 1.5, 1.5], "scale": [0.25, 0.25, 0.25]},
            "thirdperson_lefthand": {"rotation": [75, 225, 0], "translation": [0, 1.5, 1.5], "scale": [0.25, 0.25, 0.25]},
            "firstperson_righthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.28, 0.28, 0.28]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.28, 0.28, 0.28]}}})
        vs = {}
        for i, face in enumerate(("north", "east", "south", "west")):
            for half in ("lower", "upper"):
                v = {"model": f"{mod}:block/{bid}_{half}"}
                if i: v["y"] = 90 * i
                vs[f"facing={face},half={half}"] = v
        wjson(f"{A_}/blockstates/{bid}.json", {"variants": vs})
        wjson(f"{D_}/loot_table/blocks/{bid}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{mod}:{bid}"}],
              "conditions": [{"condition": "minecraft:block_state_property", "block": f"{mod}:{bid}", "properties": {"half": "lower"}}, {"condition": "minecraft:survives_explosion"}]}],
              "random_sequence": f"{mod}:blocks/{bid}"})
        wjson(f"{D_}/recipe/{bid}.json", {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": ["IDI", "IGI", "IRI"],
              "key": {"I": {"item": "minecraft:iron_ingot"}, "D": {"item": DYE[name]}, "G": {"item": "minecraft:glass_pane"}, "R": {"item": "minecraft:redstone"}},
              "result": {"id": f"{mod}:{bid}", "count": 1}})
        ru[f"block.{mod}.{bid}"] = f"Банкомат ({NAMES[name][0]})"; en[f"block.{mod}.{bid}"] = f"ATM ({NAMES[name][1]})"
    wjson(f"{root}/src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json", {"replace": False, "values": [f"{mod}:atm_{n}" for n in PAL]})
    return ru, en
