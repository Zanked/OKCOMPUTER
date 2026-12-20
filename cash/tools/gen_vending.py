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

CANS = [(214, 64, 70), (110, 190, 90), (80, 130, 220), (240, 150, 60), (236, 236, 240), (232, 120, 170), (240, 214, 80)]
FR = (204, 208, 218)
GL = (56, 64, 84)

def can(t, x, y, c, stripe):
    """банка 2x5: крышка, цветной корпус, светлая полоса этикетки, тень справа"""
    t.p(x, y, (214, 218, 226)); t.p(x + 1, y, (176, 182, 194))
    for j in range(1, 5):
        col = mix(c, WHITE, 0.7) if j == stripe else c
        t.p(x, y + j, lit(col, 0.2)); t.p(x + 1, y + j, tone(col, 0.8))

@P("glass", 17, 30)
def _(t, x, y, b, a, d):
    for j in range(30):
        for i in range(17): t.p(x + i, y + j, mix(GL, (30, 34, 48), (j % 15) / 18))
    rows = (1, 7, 17, 23)
    for r, ry in enumerate(rows):
        for c in range(5):
            can(t, x + 1 + c * 3 + (1 if c > 2 else 0), y + ry, CANS[(r * 2 + c * 3) % len(CANS)], 2 + (c + r) % 2)
        for i in range(17): t.p(x + i, y + ry + 5, (214, 218, 228)); t.p(x + i, y + ry + 6 if ry + 6 < 30 else y + ry + 5, (150, 156, 172))
    # световой конус и диагональный блик
    for j in range(30):
        half = 1 + (j % 15) // 3
        for i in range(8 - half, 9 + half):
            if 0 <= i < 17 and (j % 15) < 12: t.p(x + i, y + j, mix(t.g(x + i, y + j), WHITE, 0.08))
        i = 2 + j // 3
        if i < 17: t.p(x + i, y + j, mix(t.g(x + i, y + j), WHITE, 0.14))
@P("frame_h", 21, 2)
def _(t, x, y, b, a, d):
    for i in range(21): t.p(x + i, y, lit(FR, 0.45)); t.p(x + i, y + 1, tone(FR, 0.9))
@P("frame_v", 2, 34)
def _(t, x, y, b, a, d):
    for j in range(34): t.p(x, y + j, lit(FR, 0.35)); t.p(x + 1, y + j, tone(FR, 0.9))
@P("divider", 17, 3)
def _(t, x, y, b, a, d):
    for i in range(17): t.p(x + i, y, lit(FR, 0.5)); t.p(x + i, y + 1, FR); t.p(x + i, y + 2, tone(FR, 0.84))
@P("coin", 3, 12)
def _(t, x, y, b, a, d):
    soft(t, x, y, 3, 12, FR, 0.06, -0.06, rim=False)
    t.p(x + 1, y + 1, (44, 48, 60)); t.p(x + 1, y + 2, (110, 220, 140))                       # дисплей
    for j in (4, 5, 6): t.p(x + 1, y + j, (44, 48, 60))                                        # монетоприёмник
    t.p(x + 1, y + 8, a); t.p(x + 1, y + 10, (120, 124, 136))                                  # кнопка, возврат
@P("bill", 3, 3)
def _(t, x, y, b, a, d):
    t.rect(x, y, 3, 3, (60, 64, 76)); t.p(x + 1, y + 1, (20, 22, 28)); t.p(x + 2, y + 2, (110, 220, 140))
@P("tray", 16, 10)
def _(t, x, y, b, a, d):
    soft(t, x, y, 16, 10, FR, 0.06, -0.06)
    t.rect(x + 2, y + 2, 12, 6, (26, 28, 36))
    for i in range(2, 14):
        t.p(x + i, y + 2, (140, 144, 158)); t.p(x + i, y + 3, (112, 116, 130)); t.p(x + i, y + 4, (84, 88, 102))   # откидная крышка
        t.p(x + i, y + 8, lit(FR, 0.4))
@P("front", 27, 55)
def _(t, x, y, b, a, d):
    soft(t, x, y, 27, 55, b, 0.08, -0.06)
    for j in range(1, 54): t.p(x + 1, y + j, lit(b, 0.3)); t.p(x + 25, y + j, tone(b, 0.92))   # мягкое скругление краёв
    for i in range(3, 20): t.p(x + i, y + 36, lit(a, 0.35)); t.p(x + i, y + 37, a); t.p(x + i, y + 38, tone(a, 0.85))  # полоса бренда
    for i in range(3, 24): t.p(x + i, y + 52, tone(b, 0.9))
@P("slab_s", 2, 55)
def _(t, x, y, b, a, d):
    for j in range(55): t.p(x, y + j, lit(b, 0.3)); t.p(x + 1, y + j, tone(b, 0.96))
@P("slab_t", 27, 2)
def _(t, x, y, b, a, d):
    for i in range(27): t.p(x + i, y, lit(b, 0.45)); t.p(x + i, y + 1, lit(b, 0.2))
@P("side", 22, 56)
def _(t, x, y, b, a, d):
    soft(t, x, y, 22, 56, b, 0.07, -0.07)
    vline(t, x + 19, y + 1, 54, b, 0.9)
    for i in range(4, 16): t.p(x + i, y + 6, a); t.p(x + i, y + 7, tone(a, 0.85))
    for r in (44, 46, 48, 50): slit(t, x + 5, y + r, 10, b, 0.72)
@P("back", 29, 56)
def _(t, x, y, b, a, d):
    soft(t, x, y, 29, 56, tone(b, 0.97))
    for r in range(6, 18, 2): slit(t, x + 6, y + r, 17, b, 0.74)
    t.rect(x + 4, y + 40, 8, 5, (244, 242, 236)); t.p(x + 5, y + 41, a); t.p(x + 7, y + 41, (150, 150, 150)); t.p(x + 8, y + 43, (150, 150, 150))
    frame(t, x + 17, y + 36, 8, 12, tone(b, 0.97))
@P("cap_f", 30, 4)
def _(t, x, y, b, a, d):
    for i in range(30): t.p(x + i, y, lit(b, 0.6)); t.p(x + i, y + 1, lit(b, 0.3)); t.p(x + i, y + 2, lit(b, 0.1)); t.p(x + i, y + 3, tone(b, 0.82))
@P("cap_s", 24, 4)
def _(t, x, y, b, a, d):
    for i in range(24): t.p(x + i, y, lit(b, 0.6)); t.p(x + i, y + 1, lit(b, 0.3)); t.p(x + i, y + 2, lit(b, 0.1)); t.p(x + i, y + 3, tone(b, 0.82))
@P("cap_top", 30, 24)
def _(t, x, y, b, a, d):
    soft(t, x, y, 30, 24, lit(b, 0.12), 0.03, -0.02)
    for i in range(2, 28): t.p(x + i, y + 2, tone(b, 0.93)); t.p(x + i, y + 21, tone(b, 0.93))
@P("base_f", 31, 3)
def _(t, x, y, b, a, d):
    c = tone(b, 0.8)
    for i in range(31): t.p(x + i, y, lit(c, 0.3)); t.p(x + i, y + 1, c); t.p(x + i, y + 2, tone(c, 0.85))
@P("base_s", 24, 3)
def _(t, x, y, b, a, d):
    c = tone(b, 0.8)
    for i in range(24): t.p(x + i, y, lit(c, 0.3)); t.p(x + i, y + 1, c); t.p(x + i, y + 2, tone(c, 0.85))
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
    """два блока, во всю ширину: цоколь, корпус, передняя плита (ступенька = скруглённый край), широкая шапка,
    выпуклая рамка витрины, утопленное стекло, толстая перегородка, монетоприёмник, купюроприёмник, лоток"""
    fs = all6("frame_side")
    return [
        E("base", (0.4, 0, 2.6), (15.6, 1.4, 14.4), {"north": F("base_f"), "south": F("base_f"), "east": F("base_s", flip=True), "west": F("base_s"),
                                                   "up": F("dark"), "down": F("dark")}),
        E("body", (0.8, 1.4, 3.0), (15.2, 29.4, 14.0), {"north": F("dark"), "south": F("back"), "east": F("side", flip=True), "west": F("side"),
                                                      "up": F("flat"), "down": F("dark")}),
        E("slab", (1.2, 1.4, 2.4), (14.8, 29.0, 3.0), {"north": F("front"), "east": F("slab_s"), "west": F("slab_s"), "up": F("slab_t"), "down": F("dark")}),
        E("cap", (0.5, 29.0, 2.0), (15.5, 31.0, 14.2), {"north": F("cap_f"), "south": F("cap_f"), "east": F("cap_s", flip=True), "west": F("cap_s"),
                                                      "up": F("cap_top"), "down": F("dark")}),
        E("glass", (4.6, 12.2, 2.3), (13.0, 27.4, 2.4), {"north": F("glass")}, extra={"shade": False,
          "neoforge_data": {"block_light": 12, "sky_light": 15, "ambient_occlusion": False}}),
        E("frame_t", (3.8, 27.4, 1.8), (13.8, 28.2, 2.4), dict(fs, north=F("frame_h"), down=F("frame_h"))),
        E("frame_b", (3.8, 11.4, 1.8), (13.8, 12.2, 2.4), dict(fs, north=F("frame_h"), up=F("frame_h"))),
        E("frame_l", (3.8, 12.2, 1.8), (4.6, 27.4, 2.4), dict(fs, north=F("frame_v"), east=F("frame_v"))),
        E("frame_r", (13.0, 12.2, 1.8), (13.8, 27.4, 2.4), dict(fs, north=F("frame_v"), west=F("frame_v"))),
        E("divider", (4.6, 19.0, 1.9), (13.0, 20.4, 2.3), dict(fs, north=F("divider"), up=F("divider"), down=F("frame_side"))),
        E("coin", (1.7, 15.0, 2.0), (3.1, 21.0, 2.4), dict(fs, north=F("coin"))),
        E("bill", (1.7, 12.4, 1.7), (3.1, 13.8, 2.4), dict(fs, north=F("bill"))),
        E("tray", (4.8, 3.4, 2.0), (12.8, 8.4, 2.4), dict(fs, north=F("tray"))),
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
        if os.path.exists(f"{A_}/models/block/{bid}.json"): os.remove(f"{A_}/models/block/{bid}.json")
        wjson(f"{A_}/models/block/{bid}_lower.json", {"parent": "minecraft:block/block", "render_type": "minecraft:solid",
              "ambientocclusion": False, "textures": tex, "elements": els})
        wjson(f"{A_}/models/block/{bid}_upper.json", {"textures": {"particle": f"{mod}:block/{bid}"}})
        wjson(f"{A_}/models/item/{bid}.json", {"parent": f"{mod}:block/{bid}_lower", "display": {
            "gui": {"rotation": [25, 210, 0], "translation": [0, -4.4, 0], "scale": [0.48, 0.48, 0.48]},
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
