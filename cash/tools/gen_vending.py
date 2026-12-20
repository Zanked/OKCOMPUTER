"""Торговый автомат: двухблочная лёгкая lowpoly-модель (11 кубоидов), текстуры 32x в стиле компьютеров, 4 расцветки.
Плюс банки газировки (4 вкуса, спрайты 16x). Вся модель в нижнем блоке (y 0..31.2), верхний — только частицы.
"""
import json, os
from PIL import Image
from gen_atm import (PAL, NAMES, DYE, T, soft, slit, vline, frame, tone, edge, lit, mix, set_theme, E, wjson, WHITE)

AW, AH = 64, 64
PAINT = {}
def P(name, w, h):
    def deco(f): PAINT[name] = (w, h, f); return f
    return deco

CANS = [(214, 64, 70), (110, 190, 90), (80, 130, 220), (240, 150, 60), (236, 236, 240), (232, 120, 170), (240, 214, 80)]
FR = (200, 204, 214)

@P("glass", 14, 14)
def _(t, x, y, b, a, d):
    """витрина за стеклом: 4 полки по 4 банки, блики"""
    for j in range(14):
        for i in range(14): t.p(x + i, y + j, mix((54, 62, 80), (32, 36, 50), j / 14))
    k = 0
    for r, sy in enumerate((3, 6, 10, 13)):
        for c in range(4):
            col = CANS[(r * 3 + c * 2) % len(CANS)]
            cx = x + 1 + c * 3
            t.p(cx, y + sy - 2, lit(col, 0.35)); t.p(cx + 1, y + sy - 2, col)
            t.p(cx, y + sy - 1, mix(col, WHITE, 0.55)); t.p(cx + 1, y + sy - 1, tone(col, 0.8))
        for i in range(14): t.p(x + i, y + sy, (176, 182, 196))
    for j in range(14):
        for i in (j // 2 + 2, j // 2 + 7):
            if 0 <= i < 14: t.p(x + i, y + j, mix(t.g(x + i, y + j), WHITE, 0.12))
@P("frame", 16, 4)
def _(t, x, y, b, a, d):
    soft(t, x, y, 16, 4, FR, 0.08, -0.08)
@P("frame_v", 2, 14)
def _(t, x, y, b, a, d):
    for j in range(14): t.p(x, y + j, lit(FR, 0.3)); t.p(x + 1, y + j, tone(FR, 0.88))
@P("divider", 14, 2)
def _(t, x, y, b, a, d):
    for i in range(14): t.p(x + i, y, lit(FR, 0.35)); t.p(x + i, y + 1, tone(FR, 0.82))
@P("control", 4, 12)
def _(t, x, y, b, a, d):
    soft(t, x, y, 4, 12, FR, 0.06, -0.06)
    t.p(x + 1, y + 1, (40, 44, 54)); t.p(x + 2, y + 1, (110, 220, 140))              # дисплей
    t.p(x + 2, y + 3, (40, 44, 54)); t.p(x + 2, y + 4, (40, 44, 54))                  # монетоприёмник
    t.p(x + 1, y + 6, a); t.p(x + 2, y + 6, lit(a, 0.3))                                # кнопки
    t.p(x + 1, y + 7, a); t.p(x + 2, y + 7, lit(a, 0.3))
    t.p(x + 1, y + 9, (40, 44, 54)); t.p(x + 2, y + 9, (40, 44, 54)); t.p(x + 2, y + 10, (110, 220, 140))   # купюры
@P("tray", 14, 7)
def _(t, x, y, b, a, d):
    soft(t, x, y, 14, 7, FR, 0.06, -0.06)
    t.rect(x + 1, y + 1, 12, 5, (28, 30, 38))
    for i in range(1, 13):
        t.p(x + i, y + 1, (128, 132, 146)); t.p(x + i, y + 2, (98, 102, 116))            # откидная крышка
        t.p(x + i, y + 6, lit(FR, 0.4))
@P("front", 21, 27)
def _(t, x, y, b, a, d):
    soft(t, x, y, 21, 27, b, 0.07, -0.05)
    for i in range(1, 15): t.p(x + i, y + 18, a); t.p(x + i, y + 17, lit(a, 0.35)); t.p(x + i, y + 19, tone(a, 0.85))   # полоса бренда
    for i in range(2, 19): t.p(x + i, y + 25, tone(b, 0.9))
@P("slab_s", 2, 27)
def _(t, x, y, b, a, d):
    for j in range(27): t.p(x, y + j, lit(b, 0.3)); t.p(x + 1, y + j, tone(b, 0.95))
@P("slab_t", 21, 2)
def _(t, x, y, b, a, d):
    for i in range(21): t.p(x + i, y, lit(b, 0.45)); t.p(x + i, y + 1, lit(b, 0.2))
@P("side", 16, 28)
def _(t, x, y, b, a, d):
    soft(t, x, y, 16, 28, b, 0.06, -0.06)
    vline(t, x + 13, y + 1, 26, b, 0.9)
    for i in range(3, 11): t.p(x + i, y + 4, a); t.p(x + i, y + 5, tone(a, 0.85))
    for r in (20, 22, 24): slit(t, x + 4, y + r, 7, b, 0.72)
@P("back", 22, 28)
def _(t, x, y, b, a, d):
    soft(t, x, y, 22, 28, tone(b, 0.97))
    for r in range(4, 12, 2): slit(t, x + 5, y + r, 12, b, 0.74)
    t.rect(x + 3, y + 19, 6, 4, (244, 242, 236)); t.p(x + 4, y + 20, a); t.p(x + 6, y + 20, (150, 150, 150))
    frame(t, x + 13, y + 17, 6, 7, tone(b, 0.97))
@P("cap_f", 24, 3)
def _(t, x, y, b, a, d):
    for i in range(24): t.p(x + i, y, lit(b, 0.55)); t.p(x + i, y + 1, lit(b, 0.2)); t.p(x + i, y + 2, tone(b, 0.82))
@P("cap_s", 17, 3)
def _(t, x, y, b, a, d):
    for i in range(17): t.p(x + i, y, lit(b, 0.55)); t.p(x + i, y + 1, lit(b, 0.2)); t.p(x + i, y + 2, tone(b, 0.82))
@P("cap_top", 24, 17)
def _(t, x, y, b, a, d):
    soft(t, x, y, 24, 17, lit(b, 0.1), 0.03, -0.02)
    for i in range(1, 23): t.p(x + i, y + 1, tone(b, 0.92)); t.p(x + i, y + 15, tone(b, 0.92))
@P("base_f", 24, 2)
def _(t, x, y, b, a, d):
    c = tone(b, 0.78)
    for i in range(24): t.p(x + i, y, lit(c, 0.25)); t.p(x + i, y + 1, tone(c, 0.85))
@P("base_s", 18, 2)
def _(t, x, y, b, a, d):
    c = tone(b, 0.78)
    for i in range(18): t.p(x + i, y, lit(c, 0.25)); t.p(x + i, y + 1, tone(c, 0.85))
@P("frame_side", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, tone(FR, 0.86))
@P("flat", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, b)
@P("dark", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, tone(b, 0.78))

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
    """один блок: цоколь, корпус, передняя плита (ступенька = скруглённый край), шапка с выступом,
    объёмная рамка витрины с утопленным стеклом и перегородкой, выступающий пульт, утопленный лоток"""
    fs = all6("frame_side")
    return [
        E("base", (2.2, 0, 3.4), (13.8, 1, 12.6), {"north": F("base_f"), "south": F("base_f"), "east": F("base_s", flip=True), "west": F("base_s"),
                                                 "up": F("dark"), "down": F("dark")}),
        E("body", (2.5, 1, 4.2), (13.5, 15, 12.2), {"north": F("dark"), "south": F("back"), "east": F("side", flip=True), "west": F("side"),
                                                  "up": F("flat"), "down": F("dark")}),
        E("slab", (2.8, 1, 3.5), (13.2, 14.6, 4.2), {"north": F("front"), "east": F("slab_s"), "west": F("slab_s"), "up": F("slab_t"), "down": F("dark")}),
        E("cap", (2.2, 14.6, 3.2), (13.8, 16, 12.6), {"north": F("cap_f"), "south": F("cap_f"), "east": F("cap_s", flip=True), "west": F("cap_s"),
                                                    "up": F("cap_top"), "down": F("dark")}),
        E("glass", (5.8, 6.4, 3.45), (12.6, 13.4, 3.5), {"north": F("glass")}, extra={"shade": False,
          "neoforge_data": {"block_light": 12, "sky_light": 15, "ambient_occlusion": False}}),
        E("frame_t", (5.2, 13.4, 3.0), (13.2, 14.2, 3.5), dict(fs, north=F("frame"), down=F("frame"))),
        E("frame_b", (5.2, 5.6, 3.0), (13.2, 6.4, 3.5), dict(fs, north=F("frame"), up=F("frame"))),
        E("frame_l", (12.6, 6.4, 3.0), (13.2, 13.4, 3.5), dict(fs, north=F("frame_v"), west=F("frame_v"))),
        E("frame_r", (5.2, 6.4, 3.0), (5.8, 13.4, 3.5), dict(fs, north=F("frame_v"), east=F("frame_v"))),
        E("divider", (5.8, 9.7, 3.2), (12.6, 10.3, 3.45), dict(fs, north=F("divider"), up=F("divider"))),
        E("control", (3.0, 7.2, 3.1), (4.8, 13.2, 3.5), dict(fs, north=F("control"))),
        E("tray", (5.6, 1.6, 3.2), (12.6, 4.6, 3.5), dict(fs, north=F("tray"))),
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
        for old in (f"{A_}/models/block/{bid}_lower.json", f"{A_}/models/block/{bid}_upper.json"):
            if os.path.exists(old): os.remove(old)
        wjson(f"{A_}/models/block/{bid}.json", {"parent": "minecraft:block/block", "render_type": "minecraft:solid",
              "ambientocclusion": False, "textures": tex, "elements": els, "display": {
            "gui": {"rotation": [25, 210, 0], "translation": [0, 0, 0], "scale": [0.68, 0.68, 0.68]},
            "ground": {"translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.6, 0.6, 0.6]},
            "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
            "thirdperson_lefthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
            "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]}}})
        wjson(f"{A_}/models/item/{bid}.json", {"parent": f"{mod}:block/{bid}"})
        vs = {}
        for i, face in enumerate(("north", "east", "south", "west")):
            v = {"model": f"{mod}:block/{bid}"}
            if i: v["y"] = 90 * i
            vs[f"facing={face}"] = v
        wjson(f"{A_}/blockstates/{bid}.json", {"variants": vs})
        wjson(f"{D_}/loot_table/blocks/{bid}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{mod}:{bid}"}],
              "conditions": [{"condition": "minecraft:survives_explosion"}]}], "random_sequence": f"{mod}:blocks/{bid}"})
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
