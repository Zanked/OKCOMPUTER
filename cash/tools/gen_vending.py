"""Торговый автомат: двухблочная лёгкая lowpoly-модель (11 кубоидов), текстуры 32x в стиле компьютеров, 4 расцветки.
Плюс банки газировки (4 вкуса, спрайты 16x). Вся модель в нижнем блоке (y 0..31.2), верхний — только частицы.
"""
import json, os
from PIL import Image
from gen_atm import (PAL, NAMES, DYE, T, soft, slit, vline, frame, tone, edge, lit, mix, set_theme, E, wjson, WHITE)

AW, AH = 128, 128
PAINT = {}
def P(name, w, h):
    def deco(f): PAINT[name] = (w, h, f); return f
    return deco

GLASS_BG = (50, 58, 74)
CANS = [(214, 64, 70), (110, 190, 90), (80, 130, 220), (240, 150, 60), (236, 236, 240), (232, 120, 170), (240, 214, 80)]

def can(t, x, y, c):
    """банка 3x6: светлая крышка, бело-цветная этикетка, тень справа"""
    top = (200, 204, 212)
    for i in range(3): t.p(x + i, y, top)
    for j in range(1, 6):
        for i in range(3):
            col = c if j not in (3,) else mix(c, WHITE, 0.6)
            if i == 2: col = tone(col, 0.78)
            if i == 0: col = lit(col, 0.25)
            t.p(x + i, y + j, col)

@P("window", 20, 35)
def _(t, x, y, b, a, d):
    fr = (196, 200, 210)
    t.rect(x, y, 20, 35, fr)
    for i in range(20): t.p(x + i, y, (232, 234, 240)); t.p(x + i, y + 34, (150, 154, 166))
    for j in range(35): t.p(x, y + j, (226, 228, 234)); t.p(x + 19, y + j, (160, 164, 176))
    for j in range(1, 34):
        for i in range(1, 19): t.p(x + i, y + j, mix(GLASS_BG, (30, 34, 46), j / 40))
    k = 0
    shelves = (9, 17, 26, 34)
    for r, sy in enumerate(shelves):
        for c in range(4):
            can(t, x + 2 + c * 4, y + sy - 7 + (1 if r == 3 else 0) - (1 if r == 3 else 0), CANS[(r * 3 + c * 2 + k) % len(CANS)])
        if sy < 34:
            th = 2 if r == 1 else 1
            for i in range(1, 19):
                t.p(x + i, y + sy, (214, 218, 226))
                if th == 2: t.p(x + i, y + sy + 1, (170, 174, 186))
                else: t.p(x + i, y + sy + 1, mix(GLASS_BG, (0, 0, 0), 0.3))
    # блики стекла: две диагонали
    for j in range(1, 34):
        for i in (j // 2 + 3, j // 2 + 4, j // 2 + 9):
            if 1 <= i < 19: t.p(x + i, y + j, mix(t.g(x + i, y + j), WHITE, 0.10))
@P("control", 4, 24)
def _(t, x, y, b, a, d):
    c = (206, 210, 218)
    soft(t, x, y, 4, 24, c, 0.06, -0.06)
    t.p(x + 1, y + 2, (40, 44, 54)); t.p(x + 2, y + 2, (40, 44, 54))                 # дисплей
    t.p(x + 1, y + 3, (110, 220, 140)); t.p(x + 2, y + 3, (110, 220, 140))
    for j in range(6, 10): t.p(x + 2, y + j, (40, 44, 54))                             # монетоприёмник
    t.p(x + 1, y + 8, tone(c, 0.8))
    for j in (13, 15, 17): t.p(x + 1, y + j, a); t.p(x + 2, y + j, lit(a, 0.3))        # кнопки
    t.rect(x + 1, y + 20, 2, 2, (40, 44, 54)); t.p(x + 1, y + 21, (110, 220, 140))       # купюроприёмник
@P("tray", 17, 10)
def _(t, x, y, b, a, d):
    c = (196, 200, 210)
    soft(t, x, y, 17, 10, c, 0.06, -0.06)
    t.rect(x + 2, y + 2, 13, 6, (30, 32, 40))
    for i in range(2, 15):
        t.p(x + i, y + 2, (120, 124, 136)); t.p(x + i, y + 3, (96, 100, 112)); t.p(x + i, y + 4, (72, 76, 88))   # откидная крышка
        t.p(x + i, y + 8, lit(c, 0.4))
@P("front", 28, 56)
def _(t, x, y, b, a, d):
    soft(t, x, y, 28, 56, b)
    # полоса бренда между витриной и лотком: акцент и значок-банка
    for i in range(2, 22): t.p(x + i, y + 39, a); t.p(x + i, y + 38, lit(a, 0.35)); t.p(x + i, y + 40, tone(a, 0.85))
    slit(t, x + 2, y + 54, 24, b, 0.8)
@P("side", 21, 56)
def _(t, x, y, b, a, d):
    soft(t, x, y, 21, 56, b)
    vline(t, x + 2, y + 1, 54, b, 0.92)
    for i in range(4, 18): t.p(x + i, y + 6, a); t.p(x + i, y + 7, tone(a, 0.85))
    for r in (44, 46, 48): slit(t, x + 6, y + r, 10, b, 0.72)
@P("back", 28, 56)
def _(t, x, y, b, a, d):
    soft(t, x, y, 28, 56, tone(b, 0.97))
    for r in range(6, 16, 2): slit(t, x + 6, y + r, 16, b, 0.74)
    t.rect(x + 4, y + 46, 7, 5, (244, 242, 236)); t.p(x + 5, y + 47, a); t.p(x + 7, y + 47, (150, 150, 150)); t.p(x + 8, y + 49, (150, 150, 150))
    frame(t, x + 16, y + 40, 8, 10, tone(b, 0.97))
@P("top", 28, 21)
def _(t, x, y, b, a, d):
    soft(t, x, y, 28, 21, b, 0.03, -0.02)
    for i in range(1, 27): t.p(x + i, y + 1, tone(b, 0.9))
@P("cap_f", 29, 3)
def _(t, x, y, b, a, d):
    for i in range(29): t.p(x + i, y, lit(b, 0.5)); t.p(x + i, y + 1, lit(b, 0.15)); t.p(x + i, y + 2, tone(b, 0.84))
@P("cap_s", 23, 3)
def _(t, x, y, b, a, d):
    for i in range(23): t.p(x + i, y, lit(b, 0.5)); t.p(x + i, y + 1, lit(b, 0.15)); t.p(x + i, y + 2, tone(b, 0.84))
@P("base_f", 29, 3)
def _(t, x, y, b, a, d):
    c = tone(b, 0.82)
    for i in range(29): t.p(x + i, y, lit(c, 0.3)); t.p(x + i, y + 1, c); t.p(x + i, y + 2, tone(c, 0.85))
@P("base_s", 23, 3)
def _(t, x, y, b, a, d):
    c = tone(b, 0.82)
    for i in range(23): t.p(x + i, y, lit(c, 0.3)); t.p(x + i, y + 1, c); t.p(x + i, y + 2, tone(c, 0.85))
@P("frame_side", 4, 4)
def _(t, x, y, b, a, d): t.rect(x, y, 4, 4, (180, 184, 196))
@P("flat", 4, 4)
def _(t, x, y, b, a, d): soft(t, x, y, 4, 4, b, rim=False)
@P("dark", 4, 4)
def _(t, x, y, b, a, d): soft(t, x, y, 4, 4, tone(b, 0.82), rim=False)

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

def F(r, flip=False, **kw):
    d = {"uv": uv(r, flip), "texture": "#t"}; d.update(kw); return d
def all6(r): return {k: F(r) for k in ("north", "south", "east", "west", "up", "down")}

def atlas(name):
    base, acc = PAL[name]
    set_theme(base, acc)
    t = T(AW, AH)
    for n, (w, h, f) in PAINT.items():
        x, y, _, _ = REG[n]
        f(t, x, y, base + (255,), acc + (255,), None)
    return t.img

def build():
    win = dict(all6("frame_side"), north=F("window"))
    return [
        E("base", (0.8, 0, 3.4), (15.2, 1.6, 14.6), {"north": F("base_f"), "south": F("base_f"), "east": F("base_s", flip=True), "west": F("base_s"),
                                                   "up": F("dark"), "down": F("dark")}),
        E("body", (1, 1.6, 3.8), (15, 29.6, 14.2), {"north": F("front"), "south": F("back"), "east": F("side", flip=True), "west": F("side"),
                                                  "up": F("flat"), "down": F("dark")}),
        E("cap", (0.8, 29.6, 3.4), (15.2, 31.2, 14.6), {"north": F("cap_f"), "south": F("cap_f"), "east": F("cap_s", flip=True), "west": F("cap_s"),
                                                      "up": F("top"), "down": F("dark")}),
        E("window", (4.0, 11.6, 3.5), (14.2, 29.0, 3.8), win,
          extra={"shade": False, "neoforge_data": {"block_light": 12, "sky_light": 15, "ambient_occlusion": False}}),
        E("control", (1.6, 13.0, 3.5), (3.6, 25.0, 3.8), dict(all6("frame_side"), north=F("control"))),
        E("tray", (4.8, 3.6, 3.5), (13.4, 8.6, 3.8), dict(all6("frame_side"), north=F("tray"))),
    ]

# ---------------------------------------------------------------- газировка (спрайты 16x)
SODA = {"cherry": ((214, 64, 70), "Вишня", "Cherry"), "lime": ((110, 190, 90), "Лайм", "Lime"),
        "berry": ((90, 120, 220), "Черника", "Blueberry"), "orange": ((240, 150, 60), "Апельсин", "Orange")}

def soda_sprite(c):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); px = im.load()
    c = c + (255,)
    metal, metal_d = (214, 218, 226, 255), (150, 156, 170, 255)
    for y in range(2, 15):
        for x in range(5, 11):
            col = c
            if 7 <= y <= 10: col = mix(c, WHITE, 0.75) if y in (8, 9) else mix(c, WHITE, 0.35)
            if x == 5: col = lit(col, 0.3) if False else mix(col, WHITE, 0.25)
            if x == 10: col = mix(col, (0, 0, 0, 255), 0.25)
            px[x, y] = col
    for x in range(6, 10): px[x, 1] = metal; px[x, 15] = metal_d
    for x in range(5, 11): px[x, 2] = metal; px[x, 14] = metal_d
    px[5, 2] = px[10, 2] = metal_d
    px[8, 1] = (120, 126, 140, 255)                                    # язычок
    for y in (8, 9): px[7, y] = c; px[8, y] = mix(c, (0, 0, 0, 255), 0.1)     # логотип-капля
    for y in range(3, 7): px[6, y] = mix(px[6, y], WHITE, 0.35)          # блик
    return im

def generate(root, mod="cash"):
    A_ = f"{root}/src/main/resources/assets/{mod}"; D_ = f"{root}/src/main/resources/data/{mod}"
    for d_ in (f"{A_}/textures/item",):
        os.makedirs(d_, exist_ok=True)
    ru, en = {}, {}
    els = build()
    for name in PAL:
        bid = f"vending_{name}"
        atlas(name).save(f"{A_}/textures/block/{bid}.png")
        tex = {"particle": f"{mod}:block/{bid}", "t": f"{mod}:block/{bid}"}
        wjson(f"{A_}/models/block/{bid}_lower.json", {"parent": "minecraft:block/block", "render_type": "minecraft:solid",
              "ambientocclusion": False, "textures": tex, "elements": els})
        wjson(f"{A_}/models/block/{bid}_upper.json", {"textures": {"particle": f"{mod}:block/{bid}"}})
        wjson(f"{A_}/models/item/{bid}.json", {"parent": f"{mod}:block/{bid}_lower", "display": {
            "gui": {"rotation": [25, 210, 0], "translation": [0, -4.6, 0], "scale": [0.48, 0.48, 0.48]},
            "ground": {"translation": [0, 2, 0], "scale": [0.3, 0.3, 0.3]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, -4.5, 0], "scale": [0.48, 0.48, 0.48]},
            "head": {"rotation": [0, 180, 0], "scale": [0.6, 0.6, 0.6]},
            "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 1.5, 1.5], "scale": [0.25, 0.25, 0.25]},
            "thirdperson_lefthand": {"rotation": [75, 225, 0], "translation": [0, 1.5, 1.5], "scale": [0.25, 0.25, 0.25]},
            "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.28, 0.28, 0.28]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.28, 0.28, 0.28]}}})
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
        wjson(f"{D_}/recipe/{bid}.json", {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": ["IGI", "IDI", "IRI"],
              "key": {"I": {"item": "minecraft:iron_ingot"}, "D": {"item": DYE[name]}, "G": {"item": "minecraft:glass"}, "R": {"item": "minecraft:redstone"}},
              "result": {"id": f"{mod}:{bid}", "count": 1}})
        ru[f"block.{mod}.{bid}"] = f"Торговый автомат ({NAMES[name][0]})"; en[f"block.{mod}.{bid}"] = f"Vending machine ({NAMES[name][1]})"
    for f, (c, r, e) in SODA.items():
        soda_sprite(c).save(f"{A_}/textures/item/soda_{f}.png")
        wjson(f"{A_}/models/item/soda_{f}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{mod}:item/soda_{f}"}})
        ru[f"item.{mod}.soda_{f}"] = f"Газировка «{r}»"; en[f"item.{mod}.soda_{f}"] = f"{e} soda"
    ru.update({"msg.cash.vending_need": "Нужно %s: наличные в инвентаре или своя карта в руке", "msg.cash.vending_card": "%s — оплачено картой, %s",
               "msg.cash.vending_cash": "%s — оплачено наличными, %s", "gui.cash.h4": "Покупка: %s", "gui.cash.s4": "Покупка"})
    en.update({"msg.cash.vending_need": "Costs %s: carry cash or hold your own card", "msg.cash.vending_card": "%s — paid by card, %s",
               "msg.cash.vending_cash": "%s — paid in cash, %s", "gui.cash.h4": "Purchase: %s", "gui.cash.s4": "Purchase"})
    wjson(f"{root}/src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json", {"replace": False,
          "values": [f"{mod}:atm_{n}" for n in PAL] + [f"{mod}:vending_{n}" for n in PAL]})
    return ru, en
