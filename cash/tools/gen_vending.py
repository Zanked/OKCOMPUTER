"""Торговый автомат: двухблочная лёгкая lowpoly-модель (11 кубоидов), текстуры 32x в стиле компьютеров, 4 расцветки.
Плюс банки газировки (4 вкуса, спрайты 16x). Вся модель в нижнем блоке (y 0..31.2), верхний — только частицы.
"""
import json, os
from PIL import Image
from gen_atm import (PAL, NAMES, DYE, T, soft, slit, vline, frame, tone, edge, lit, mix, set_theme, E, wjson, WHITE)

AW, AH = 128, 64
PAINT = {}
def P(name, w, h):
    def deco(f): PAINT[name] = (w, h, f); return f
    return deco

CANS = [(214, 64, 70), (110, 190, 90), (80, 130, 220), (240, 150, 60), (236, 236, 240), (232, 120, 170), (240, 214, 80)]
FR = (206, 210, 220)
WHT = (255, 255, 255, 255)

def can(t, x, y, c, kind):
    """банка 2x4: крышка, корпус; kind 0 — светлая полоса, 1 — диагональ, 2 — сплошная"""
    t.p(x, y, (222, 226, 234)); t.p(x + 1, y, (180, 186, 198))
    for j in range(1, 4):
        cl = mix(c, WHT, 0.75) if (kind == 0 and j == 2) or (kind == 1 and j == 3) else c
        cr = mix(c, WHT, 0.75) if (kind == 0 and j == 2) or (kind == 1 and j == 2) else c
        t.p(x, y + j, lit(cl, 0.2)); t.p(x + 1, y + j, tone(cr, 0.82))

@P("glass", 17, 27)
def _(t, x, y, b, a, d):
    for j in range(27):
        for i in range(17): t.p(x + i, y + j, mix((62, 96, 106), (38, 56, 66), (j % 14) / 14))
    for r, ry in enumerate((1, 7, 15, 21)):
        for c in range(6): can(t, x + c * 3, y + ry, CANS[(r * 5 + c * 3) % len(CANS)], (c + r) % 3)
        sy = ry + 4
        for i in range(17): t.p(x + i, y + sy, (228, 232, 238))                        # полка
        if sy + 1 < 27:
            for i in range(17): t.p(x + i, y + sy + 1, (64, 94, 106))
            for c in range(6): t.p(x + c * 3, y + sy + 1, (38, 66, 78)); t.p(x + c * 3 + 1, y + sy + 1, (38, 66, 78))   # ценники
    for top in (0, 14):                                                                  # световые конусы
        for j in range(12):
            h = max(0, 3 - j // 3)
            for i in range(8 - h, 9 + h):
                if 0 <= i < 17 and top + j < 27: t.p(x + i, y + top + j, mix(t.g(x + i, y + top + j), WHT, 0.16))
    for j in range(27):                                                                  # блик стекла
        i = 1 + j // 3
        if i < 17: t.p(x + i, y + j, mix(t.g(x + i, y + j), WHT, 0.1))
@P("frame_h", 20, 2)
def _(t, x, y, b, a, d):
    for i in range(20): t.p(x + i, y, lit(FR, 0.5)); t.p(x + i, y + 1, tone(FR, 0.9))
    t.p(x, y, tone(FR, 0.9)); t.p(x + 19, y, tone(FR, 0.9))                              # скруглённые углы
@P("frame_v", 2, 27)
def _(t, x, y, b, a, d):
    for j in range(27): t.p(x, y + j, lit(FR, 0.4)); t.p(x + 1, y + j, tone(FR, 0.9))
@P("divider", 17, 3)
def _(t, x, y, b, a, d):
    for i in range(17):
        t.p(x + i, y, (238, 240, 244)); t.p(x + i, y + 1, (208, 212, 220) if i % 5 else (192, 196, 206)); t.p(x + i, y + 2, (168, 172, 184))
@P("coin", 3, 8)
def _(t, x, y, b, a, d):
    soft(t, x, y, 3, 8, (236, 238, 242), 0.04, -0.06)
    t.p(x + 1, y + 1, (180, 190, 205)); t.p(x + 1, y + 2, (60, 66, 80))                   # окошко
    t.p(x + 1, y + 4, (60, 66, 80)); t.p(x + 1, y + 6, (80, 84, 96))                     # щель, рычаг возврата
@P("bill", 3, 3)
def _(t, x, y, b, a, d):
    t.rect(x, y, 3, 3, (96, 100, 112)); t.p(x + 1, y + 1, (40, 200, 110)); t.p(x, y, (150, 154, 166))
@P("tray", 11, 7)
def _(t, x, y, b, a, d):
    soft(t, x, y, 11, 7, (214, 218, 226), 0.06, -0.06)
    t.rect(x + 1, y + 1, 9, 5, (40, 42, 52))
    for i in range(1, 10):                                                               # металлическая заслонка
        t.p(x + i, y + 3, (190, 196, 206)); t.p(x + i, y + 4, (160, 166, 178)); t.p(x + i, y + 5, (132, 138, 150))
@P("front", 26, 41)
def _(t, x, y, b, a, d):
    soft(t, x, y, 26, 41, b, 0.08, -0.06)
    for j in range(41): t.p(x, y + j, lit(b, 0.35)); t.p(x + 25, y + j, tone(b, 0.9))
@P("skin_s", 2, 41)
def _(t, x, y, b, a, d):
    for j in range(41): t.p(x, y + j, lit(b, 0.25)); t.p(x + 1, y + j, tone(b, 0.94))
@P("side", 19, 42)
def _(t, x, y, b, a, d):
    soft(t, x, y, 19, 42, b, 0.08, -0.08)
@P("back", 26, 41)
def _(t, x, y, b, a, d):
    soft(t, x, y, 26, 41, tone(b, 0.98), 0.06, -0.05)
@P("round", 28, 19)
def _(t, x, y, b, a, d):
    soft(t, x, y, 28, 19, lit(b, 0.15), 0.03, -0.02)
@P("bevel", 4, 4)
def _(t, x, y, b, a, d): t.rect(x, y, 4, 4, lit(b, 0.3))
@P("round_f", 28, 2)
def _(t, x, y, b, a, d):
    for i in range(28): t.p(x + i, y, lit(b, 0.5)); t.p(x + i, y + 1, lit(b, 0.25))
@P("round_s", 19, 2)
def _(t, x, y, b, a, d):
    for i in range(19): t.p(x + i, y, lit(b, 0.5)); t.p(x + i, y + 1, lit(b, 0.25))
@P("base_f", 30, 3)
def _(t, x, y, b, a, d):
    for i in range(30): t.p(x + i, y, lit(b, 0.35)); t.p(x + i, y + 1, tone(b, 0.95)); t.p(x + i, y + 2, tone(b, 0.84))
@P("base_s", 24, 3)
def _(t, x, y, b, a, d):
    for i in range(24): t.p(x + i, y, lit(b, 0.35)); t.p(x + i, y + 1, tone(b, 0.95)); t.p(x + i, y + 2, tone(b, 0.84))
@P("frame_side", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, tone(FR, 0.86))
@P("recess", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, tone(b, 0.8))
@P("flat", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, lit(b, 0.15))
@P("dark", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, tone(b, 0.8))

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
    """один блок, модель 1.5 блока в высоту (как у забора), во всю ширину: цоколь, корпус со скруглёнными рёбрами
    (передняя и задняя «кожа» уже корпуса), скруглённый ступенями верх, выпуклая рамка витрины с утопленным стеклом,
    металлическая перегородка, монетоприёмник, купюроприёмник, утопленный лоток"""
    fs = all6("frame_side")
    side = {"east": F("side", flip=True), "west": F("side")}
    return [
        E("base", (0.6, 0, 2.2), (15.4, 1.2, 13.8), {"north": F("base_f"), "south": F("base_f"), "east": F("base_s", flip=True), "west": F("base_s"),
                                                   "up": F("dark"), "down": F("dark")}),
        E("core", (1.0, 1.2, 3.4), (15.0, 21.0, 12.8), dict(side, north=F("dark"), south=F("dark"), up=F("flat"), down=F("dark"))),
        E("skin_f", (1.4, 1.2, 2.8), (14.6, 21.0, 3.4), {"north": F("front"), "east": F("skin_s"), "west": F("skin_s"), "up": F("bevel"), "down": F("dark")}),
        E("skin_b", (1.4, 1.2, 12.8), (14.6, 21.0, 13.4), {"south": F("back"), "east": F("skin_s"), "west": F("skin_s"), "up": F("bevel"), "down": F("dark")}),
        # верх: середина и два угла, срезанных по диагонали (брусок, повёрнутый на 45° вокруг оси z)
        E("top", (2.4, 21.0, 3.4), (13.6, 22.4, 12.8), {"north": F("bevel"), "south": F("bevel"), "up": F("round")}),
        E("corner_l", (1.41, 20.01, 2.8), (3.39, 21.99, 13.4), {k: F("bevel") for k in ("north", "south", "east", "west", "up", "down")},
          {"angle": 45, "axis": "z", "origin": [2.4, 21.0, 8]}),
        E("corner_r", (12.61, 20.01, 2.8), (14.59, 21.99, 13.4), {k: F("bevel") for k in ("north", "south", "east", "west", "up", "down")},
          {"angle": 45, "axis": "z", "origin": [13.6, 21.0, 8]}),
        # фаска передней и задней верхних кромок (брусок, повёрнутый на 45° вокруг оси x)
        E("bevel_f", (2.4, 20.58, 2.98), (13.6, 21.42, 3.82), {"north": F("bevel"), "up": F("bevel")}, {"angle": 45, "axis": "x", "origin": [8, 21.0, 3.4]}),
        E("bevel_b", (2.4, 20.58, 12.38), (13.6, 21.42, 13.22), {"south": F("bevel"), "up": F("bevel")}, {"angle": 45, "axis": "x", "origin": [8, 21.0, 12.8]}),
        E("glass", (4.9, 6.3, 2.65), (13.3, 19.7, 2.7), {"north": F("glass")}, extra={"shade": False,
          "neoforge_data": {"block_light": 12, "sky_light": 15, "ambient_occlusion": False}}),
        E("frame_t", (4.2, 19.7, 2.3), (14.0, 20.4, 2.8), dict(fs, north=F("frame_h"), down=F("frame_h"))),
        E("frame_b", (4.2, 5.6, 2.3), (14.0, 6.3, 2.8), dict(fs, north=F("frame_h"), up=F("frame_h"))),
        E("frame_l", (13.3, 6.3, 2.3), (14.0, 19.7, 2.8), dict(fs, north=F("frame_v"), west=F("frame_v"))),
        E("frame_r", (4.2, 6.3, 2.3), (4.9, 19.7, 2.8), dict(fs, north=F("frame_v"), east=F("frame_v"))),
        E("divider", (4.9, 12.4, 2.4), (13.3, 13.6, 2.65), dict(fs, north=F("divider"), up=F("divider"))),
        E("coin", (2.0, 10.6, 2.5), (3.4, 14.6, 2.8), dict(fs, north=F("coin"))),
        E("bill", (1.9, 8.2, 2.2), (3.5, 9.6, 2.8), dict(fs, north=F("bill"))),
        E("tray", (6.4, 1.6, 2.5), (11.8, 5.0, 2.8), dict(fs, north=F("tray"))),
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
            "gui": {"rotation": [25, 210, 0], "translation": [0, -2.2, 0], "scale": [0.56, 0.56, 0.56]},
            "ground": {"translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, -2, 0], "scale": [0.55, 0.55, 0.55]},
            "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.33, 0.33, 0.33]},
            "thirdperson_lefthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.33, 0.33, 0.33]},
            "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.35, 0.35, 0.35]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.35, 0.35, 0.35]}}})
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
    ru.update({"gui.cash.vending": "Торговый автомат", "gui.cash.v_cash": "Наличные: %s", "gui.cash.v_card": "Карта: %s",
               "gui.cash.v_no_card_short": "Карты нет", "gui.cash.v_empty": "Автомат пуст", "gui.cash.v_pick": "Выберите товар слева",
               "gui.cash.v_pack": "В покупке: %s шт.", "gui.cash.v_each": "Цена: %s", "gui.cash.v_total": "Итого: %s",
               "gui.cash.v_pay_card": "Картой", "gui.cash.v_pay_cash": "Наличными", "gui.cash.v_bought": "Куплено за %s",
               "gui.cash.v_no_card": "Нужна своя привязанная карта", "gui.cash.v_added": "Товар добавлен", "gui.cash.v_removed": "Товар убран",
               "gui.cash.v_price": "Новая цена: %s", "gui.cash.v_full": "Не больше %s товаров", "gui.cash.v_empty_hand": "Возьмите предмет в руку",
               "gui.cash.v_denied": "Только для админов", "gui.cash.v_bad_price": "Неверная цена", "gui.cash.v_setup": "Настройка",
               "gui.cash.v_done": "Готово", "gui.cash.v_setup_title": "Настройка витрины",
               "gui.cash.v_setup_hint": "«+» — предмет из руки. Выручка идёт на ваш счёт.",
               "gui.cash.v_add": "Из руки", "gui.cash.v_price_label": "Цена за покупку", "gui.cash.v_save": "Сохранить",
               "gui.cash.v_remove": "Убрать товар", "gui.cash.h5": "Продажа: %s", "gui.cash.s5": "Продажа"})
    en.update({"gui.cash.vending": "Vending machine", "gui.cash.v_cash": "Cash: %s", "gui.cash.v_card": "Card: %s",
               "gui.cash.v_no_card_short": "No card", "gui.cash.v_empty": "The machine is empty", "gui.cash.v_pick": "Pick an item on the left",
               "gui.cash.v_pack": "Per purchase: %s pcs", "gui.cash.v_each": "Price: %s", "gui.cash.v_total": "Total: %s",
               "gui.cash.v_pay_card": "By card", "gui.cash.v_pay_cash": "In cash", "gui.cash.v_bought": "Bought for %s",
               "gui.cash.v_no_card": "You need your own linked card", "gui.cash.v_added": "Item added", "gui.cash.v_removed": "Item removed",
               "gui.cash.v_price": "New price: %s", "gui.cash.v_full": "At most %s items", "gui.cash.v_empty_hand": "Hold an item in your hand",
               "gui.cash.v_denied": "Admins only", "gui.cash.v_bad_price": "Invalid price", "gui.cash.v_setup": "Setup",
               "gui.cash.v_done": "Done", "gui.cash.v_setup_title": "Shelf setup",
               "gui.cash.v_setup_hint": "\"+\" adds the item in your hand. Sales go to your account.",
               "gui.cash.v_add": "From hand", "gui.cash.v_price_label": "Price per purchase", "gui.cash.v_save": "Save",
               "gui.cash.v_remove": "Remove item", "gui.cash.h5": "Sale: %s", "gui.cash.s5": "Sale"})
    ru.update({"msg.cash.vending_need": "Нужно %s: наличные в инвентаре или своя карта в руке", "msg.cash.vending_card": "%s — оплачено картой, %s",
               "msg.cash.vending_cash": "%s — оплачено наличными, %s", "gui.cash.h4": "Покупка: %s", "gui.cash.s4": "Покупка"})
    en.update({"msg.cash.vending_need": "Costs %s: carry cash or hold your own card", "msg.cash.vending_card": "%s — paid by card, %s",
               "msg.cash.vending_cash": "%s — paid in cash, %s", "gui.cash.h4": "Purchase: %s", "gui.cash.s4": "Purchase"})
    wjson(f"{root}/src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json", {"replace": False,
          "values": [f"{mod}:atm_{n}" for n in PAL] + [f"{mod}:vending_{n}" for n in PAL]})
    return ru, en
