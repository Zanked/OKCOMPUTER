"""Банкомат (ATM): двухблочная lowpoly-модель в мягком «миниатюрном» стиле, текстуры 32x, четыре расцветки.

Вся модель лежит в нижней половине (элементы до y=31), верхняя половина — пустая модель только с частицами:
так ни одна деталь не режется по границе блоков и не мигает. Стекло наклонено на 22.5° (один поворотный элемент).
Числа стекла повторены в AtmGeo.java — меняя их здесь, поменяйте и там.

Атлас 64x64: 2 текселя на пиксель модели (32x); uv в модели = тексель / 4.
Экран в покое — отдельная текстура 128x96 (2 кадра анимации): белый минимализм, карта и стрелка.
"""
import json, math, os
from PIL import Image

PAL = {  # тело и акцент — те же, что у ретро-компьютеров (tools/style_soft32.py)
    "cream":  ((236, 228, 210), (176, 132, 96)),
    "honey":  ((240, 208, 124), (186, 126, 50)),
    "sky":    ((190, 213, 236), (92, 128, 176)),
    "sakura": ((240, 214, 216), (196, 120, 136)),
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
def clamp(v): return max(0, min(255, int(round(v))))
def mix(a, b, t): return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)
WHITE, BLACK = (255, 255, 255, 255), (0, 0, 0, 255)
def lt(c, t): return mix(c, WHITE, t)
def dk(c, t): return mix(c, BLACK, t)

# ---------------------------------------------------------------- стиль «soft 32x», как у компьютеров
TH = {"SH": (58, 44, 92), "LT": (255, 251, 238)}
def set_theme(base, accent):
    TH["SH"] = mix(mix(accent, (40, 30, 80), 0.6), BLACK, 0.25)
    TH["LT"] = mix((255, 252, 240), base, 0.15)
def tone(c, k):
    """тени уходят в холодный оттенок темы, света — в тёплый"""
    if k < 1: return mix(c, TH["SH"], min(1, (1 - k) * 1.35))
    return mix(c, TH["LT"], min(1, (k - 1) * 1.6))
def edge(c): return tone(c, 0.80)
def lit(c, a=0.45): return mix(c, TH["LT"], a)

class T:
    def __init__(self, w, h): self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0)); self.px = self.img.load(); self.w, self.h = w, h
    def p(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h: self.px[int(x), int(y)] = tuple(c[:3]) + (255,)
    def g(self, x, y): return self.px[int(x), int(y)]
    def rect(self, x, y, w, h, c):
        for j in range(h):
            for i in range(w): self.p(x + i, y + j, c)

def soft(t, x, y, w, h, c, top=0.05, bot=-0.05, rim=True):
    """мягкий вертикальный градиент без шума; кромка: светлый верх, темнее низ и правый край"""
    for j in range(h):
        k = 1 + top + (bot - top) * (j / max(1, h - 1))
        for i in range(w): t.p(x + i, y + j, tone(c, k))
    if rim and w >= 3 and h >= 3:
        for i in range(w): t.p(x + i, y, lit(t.g(x + i, y), 0.5)); t.p(x + i, y + h - 1, edge(c))
        for j in range(1, h - 1): t.p(x + w - 1, y + j, mix(t.g(x + w - 1, y + j), edge(c), 0.6)); t.p(x, y + j, lit(t.g(x, y + j), 0.2))
        for (cx, cy) in ((x, y), (x + w - 1, y), (x, y + h - 1), (x + w - 1, y + h - 1)): t.p(cx, cy, mix(t.g(cx, cy), edge(c), 0.7))
def slit(t, x, y, w, c, depth=0.7):
    """гравированная линия в 1 px со светлой кромкой под ней"""
    for i in range(w):
        t.p(x + i, y, tone(c, depth if 0 < i < w - 1 else (depth + 1) / 2))
        t.p(x + i, y + 1, lit(t.g(x + i, y + 1), 0.35))
def vline(t, x, y, h, c, depth=0.9):
    for j in range(h): t.p(x, y + j, tone(c, depth))
def frame(t, x, y, w, h, c, depth=0.78):
    """гравированная рамка (дверца, люк): тёмная линия сверху/слева, светлая снизу/справа"""
    for i in range(w): t.p(x + i, y, tone(c, depth)); t.p(x + i, y + h - 1, lit(c, 0.4))
    for j in range(h): t.p(x, y + j, tone(c, depth)); t.p(x + w - 1, y + j, lit(c, 0.4))

# ---------------------------------------------------------------- художники граней
def P(name, w, h):
    def deco(f): PAINT[name] = (w, h, f); return f
    return deco
PAINT = {}

@P("front", 22, 33)
def _(t, x, y, b, a, d):
    soft(t, x, y, 22, 33, b)
    slit(t, x + 13, y + 3, 6, b, 0.6)                                  # щель чека
    t.p(x + 3, y + 3, a); t.p(x + 4, y + 3, lit(a, 0.4))               # значок
    frame(t, x + 3, y + 21, 16, 10, b)                                 # сервисная дверца
    t.p(x + 16, y + 25, tone(b, 0.62)); t.p(x + 16, y + 26, tone(b, 0.7))
    for i in range(5, 10): t.p(x + i, y + 23, tone(b, 0.86))          # табличка
@P("back", 22, 33)
def _(t, x, y, b, a, d):
    soft(t, x, y, 22, 33, tone(b, 0.97))
    for r in range(4, 12, 2): slit(t, x + 4, y + r, 14, b, 0.74)
    t.rect(x + 3, y + 26, 6, 4, (244, 242, 236)); t.p(x + 4, y + 27, a); t.p(x + 6, y + 27, (150, 150, 150)); t.p(x + 7, y + 28, (150, 150, 150))
    frame(t, x + 12, y + 24, 7, 6, tone(b, 0.97))
@P("side", 18, 33)
def _(t, x, y, b, a, d):
    soft(t, x, y, 18, 33, b)
    vline(t, x + 2, y + 1, 31, b, 0.92)
    for r in (24, 26, 28): slit(t, x + 6, y + r, 8, b, 0.72)
@P("panel", 18, 12)
def _(t, x, y, b, a, d):
    soft(t, x, y, 18, 12, d, 0.08, -0.06)
    ins = lit(b, 0.35)
    for (r0, r1) in ((2, 5), (7, 10)):
        soft(t, x + 2, y + r0, 14, r1 - r0, ins, 0.04, -0.06, rim=False)
        for i in range(2, 16): t.p(x + i, y + r1 - 1, tone(ins, 0.9))
    for i in range(3, 15): t.p(x + i, y + 5, (196, 200, 208)); t.p(x + i, y + 6, (30, 32, 40))
    t.p(x + 2, y + 5, a); t.p(x + 15, y + 5, (110, 200, 130))
@P("lip", 22, 3)
def _(t, x, y, b, a, d):
    for i in range(22): t.p(x + i, y, lit(a, 0.35)); t.p(x + i, y + 1, a); t.p(x + i, y + 2, tone(a, 0.82))
@P("lip_s", 19, 3)
def _(t, x, y, b, a, d):
    for i in range(19): t.p(x + i, y, lit(b, 0.3)); t.p(x + i, y + 1, b); t.p(x + i, y + 2, tone(b, 0.86))
@P("deck_top", 22, 19)
def _(t, x, y, b, a, d):
    c = lit(b, 0.25)
    soft(t, x, y, 22, 19, c, -0.04, 0.03, rim=False)                 # дальний край в тени
    for i in range(22): t.p(x + i, y + 18, lit(c, 0.5)); t.p(x + i, y, tone(c, 0.88))
@P("niche", 18, 16)
def _(t, x, y, b, a, d):
    c = lit(b, 0.18)
    soft(t, x, y, 18, 16, c, -0.10, 0.02, rim=False)
    for i in range(18): t.p(x + i, y, tone(c, 0.8)); t.p(x + i, y + 1, tone(c, 0.88))
    for (dx, dy) in ((8, 3), (9, 3), (7, 4), (8, 4), (9, 4), (10, 4), (8, 5), (9, 5)): t.p(x + dx, y + dy, a)
    t.p(x + 8, y + 4, lit(a, 0.5))
@P("cheek", 18, 16)
def _(t, x, y, b, a, d):                                               # внутренняя щека: u0 — задняя кромка (тень)
    c = lit(b, 0.12)
    for i in range(18):
        k = 0.86 + 0.14 * (i / 17) ** 0.8
        for j in range(16): t.p(x + i, y + j, tone(c, k - (0.05 if j == 0 else 0)))
    vline(t, x + 15, y + 1, 14, c, 0.9)
@P("cheek_o", 18, 16)
def _(t, x, y, b, a, d):
    soft(t, x, y, 18, 16, b, 0.03, -0.02)
    vline(t, x + 2, y, 16, b, 0.92)
@P("cheek_f", 2, 16)
def _(t, x, y, b, a, d):
    for j in range(16): t.p(x, y + j, lit(b, 0.35)); t.p(x + 1, y + j, tone(b, 0.95))
@P("hood_f", 22, 7)
def _(t, x, y, b, a, d):
    soft(t, x, y, 22, 7, b)
    for i in range(1, 21): t.p(x + i, y + 6, tone(b, 0.86))
@P("hood_s", 18, 7)
def _(t, x, y, b, a, d):
    soft(t, x, y, 18, 7, b)
    slit(t, x + 4, y + 3, 10, b, 0.76)
@P("hood_top", 22, 18)
def _(t, x, y, b, a, d):
    soft(t, x, y, 22, 18, b, 0.02, -0.02)
    for i in range(1, 21): t.p(x + i, y + 1, tone(b, 0.9))
    for r in (7, 10):
        for k in range(4, 18, 3): t.p(x + k, y + r, tone(b, 0.74)); t.p(x + k + 1, y + r, tone(b, 0.74))
@P("hood_under", 22, 18)
def _(t, x, y, b, a, d):                                               # потолок ниши с полоской подсветки
    c = tone(lit(b, 0.1), 0.9)
    soft(t, x, y, 22, 18, c, 0.0, -0.04, rim=False)
    for i in range(4, 18): t.p(x + i, y + 3, (255, 250, 236)); t.p(x + i, y + 4, lit(c, 0.6))
@P("plinth_f", 22, 4)
def _(t, x, y, b, a, d):
    soft(t, x, y, 22, 4, d, 0.1, -0.05)
    for k in range(2, 20, 3): t.p(x + k, y + 2, tone(d, 0.8))
@P("plinth_s", 18, 4)
def _(t, x, y, b, a, d):
    soft(t, x, y, 18, 4, d, 0.1, -0.05)
@P("bezel_f", 16, 12)
def _(t, x, y, b, a, d):
    c = (44, 46, 56)
    soft(t, x, y, 16, 12, c, 0.06, -0.04)
    t.p(x + 14, y + 11, (110, 200, 130))
@P("keypad", 8, 6)
def _(t, x, y, b, a, d):
    t.rect(x, y, 8, 6, (66, 64, 78))
    for i in range(8): t.p(x + i, y, (92, 90, 104))
    key = (236, 232, 226)
    for r in range(2):
        for c in range(3): t.p(x + 1 + c * 2, y + 1 + r * 2, key)
    t.p(x + 3, y + 5, key)
    for r, col in enumerate(((229, 83, 75), (242, 193, 78), (87, 194, 122))): t.p(x + 7, y + 1 + r * 2 if r < 2 else y + 5, col)
@P("reader", 8, 4)
def _(t, x, y, b, a, d):
    soft(t, x, y, 8, 4, lit(b, 0.3), 0.04, -0.04)
@P("reader_f", 8, 2)
def _(t, x, y, b, a, d):
    c = lit(b, 0.3)
    for i in range(8): t.p(x + i, y, c); t.p(x + i, y + 1, tone(c, 0.9))
    for i in range(1, 6): t.p(x + i, y, (30, 32, 40))
    t.p(x + 7, y, (87, 194, 122))
@P("cam", 4, 4)
def _(t, x, y, b, a, d):
    t.rect(x, y, 4, 4, (30, 32, 40)); t.p(x + 1, y + 1, (75, 84, 112)); t.p(x + 2, y + 1, (142, 155, 194))
for _n, _f in (("body", lambda b, a, d: b), ("light", lambda b, a, d: lit(b, 0.3)), ("trim", lambda b, a, d: d),
               ("bezel", lambda b, a, d: (44, 46, 56)), ("acc", lambda b, a, d: a), ("dark", lambda b, a, d: (30, 32, 40)),
               ("shade", lambda b, a, d: tone(b, 0.86))):
    PAINT[_n] = (4, 4, (lambda f: lambda t, x, y, b, a, d: soft(t, x, y, 4, 4, f(b, a, d), rim=False))(_f))

# ---------------------------------------------------------------- упаковка атласа 128x64
AW, AH = 128, 64
REG = {}
def pack():
    order = sorted(PAINT, key=lambda n: (-PAINT[n][1], -PAINT[n][0]))
    x = y = row = 0
    for n in order:
        w, h = PAINT[n][0], PAINT[n][1]
        if x + w > AW: x, y, row = 0, y + row, 0
        REG[n] = (x, y, w, h); x += w; row = max(row, h)
    assert y + row <= AH, "atlas overflow"
pack()

def uv(name, flip=False):
    x, y, w, h = REG[name]
    u0, v0, u1, v1 = x * 16 / AW, y * 16 / AH, (x + w) * 16 / AW, (y + h) * 16 / AH
    return [u1, v0, u0, v1] if flip else [u0, v0, u1, v1]

def atlas(name):
    base, acc = PAL[name]
    set_theme(base, acc)
    dark = tone(mix(base, (70, 64, 84), 0.55), 0.8)
    t = T(AW, AH)
    for n, (w, h, f) in PAINT.items():
        x, y, _, _ = REG[n]
        f(t, x, y, base + (255,), acc + (255,), dark)
    return t.img

# ---------------------------------------------------------------- экран в покое (128x96, два кадра)
def idle_screen(name):
    acc = PAL[name][1] + (255,)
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
        frame_c = (27, 29, 36, 255)                                 # тёмное поле вокруг картинки, как у живого экрана (AtmLayer.INSET)
        for y in range(96):
            for x in range(128):
                if x < 4 or x >= 124 or y < 3 or y >= 93: px[x, y] = frame_c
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
        E("plinth", (2.7, 0, 3.6), (13.3, 2, 12.4), {"north": F("plinth_f"), "south": F("plinth_f"), "east": F("plinth_s", flip=True),
                                                     "west": F("plinth_s"), "up": F("trim"), "down": F("trim")}),
        E("body", (2.5, 2, 3.5), (13.5, 18.5, 12.5), {"north": F("front"), "south": F("back"), "east": F("side", flip=True), "west": F("side"),
                                                     "down": F("shade"), "up": F("light")}),
        E("panel", (3.6, 9.4, 3.2), (12.4, 15.4, 3.5), dict(all6("trim"), north=F("panel"))),
        E("deck", (2.5, 18.5, 3.0), (13.5, 19.8, 12.5), {"north": F("lip"), "east": F("lip_s", flip=True), "west": F("lip_s"), "south": F("lip_s"),
                                                        "up": F("deck_top"), "down": F("shade")}),
        E("keypad", (4.0, 19.8, 3.4), (7.4, 20.3, 5.4), dict(all6("trim"), up=F("keypad"))),
        E("reader", (8.6, 19.8, 3.5), (12.0, 20.5, 5.6), dict(all6("light"), up=F("reader"), north=F("reader_f"))),
        E("cheek_l", (2.5, 19.8, 3.5), (3.6, 27.6, 12.5), dict(all6("body"), north=F("cheek_f"), east=F("cheek"), west=F("cheek_o"))),
        E("cheek_r", (12.4, 19.8, 3.5), (13.5, 27.6, 12.5), dict(all6("body"), north=F("cheek_f"), west=F("cheek", flip=True), east=F("cheek_o", flip=True))),
        E("niche", (3.6, 19.8, 9.4), (12.4, 27.6, 12.5), dict(all6("body"), north=F("niche"))),
        E("hood", (2.5, 27.6, 3.3), (13.5, 31.0, 12.5), {"north": F("hood_f"), "south": F("hood_f"), "east": F("hood_s", flip=True), "west": F("hood_s"),
                                                        "up": F("hood_top"), "down": F("hood_under")}),
        E("camera", (7.4, 29.0, 3.1), (8.6, 30.2, 3.3), dict(all6("dark"), north=F("cam"))),
        E("ledge", (3.9, 19.8, 6.2), (12.1, O_Y, 9.4), dict(all6("light"), north=F("shade"))),
        # наклонный экран: рамка и стекло вращаются вокруг нижней передней кромки
        E("bezel", (BEZ[0], O_Y, O_Z), (BEZ[1], O_Y + BEZ[2], O_Z + 0.6), dict(all6("bezel"), north=F("bezel_f")), rot),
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
