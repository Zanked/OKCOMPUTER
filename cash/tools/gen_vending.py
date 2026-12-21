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

# свои цвета автоматов (ярче, как у настоящих): белый, жёлтый, синий, красный — id блоков прежние
VPAL = {"cream": ((236, 234, 228), (214, 70, 64)), "honey": ((240, 186, 58), (196, 70, 40)),
        "sky": ((62, 120, 196), (240, 200, 70)), "sakura": ((206, 48, 60), (250, 250, 250))}
VNAMES = {"cream": ("белый", "White"), "honey": ("жёлтый", "Yellow"), "sky": ("синий", "Blue"), "sakura": ("красный", "Red")}
DRINKS = [(214, 64, 70), (110, 190, 90), (80, 130, 220), (240, 150, 60), (236, 236, 240), (232, 120, 170), (240, 214, 80), (120, 80, 60)]
FR = (206, 210, 220)
WHT = (255, 255, 255, 255)

def drink(t, x, y, c, bottle):
    """напиток 3x6: банка или бутылка с горлышком; блик слева, тень справа"""
    if bottle:
        t.p(x + 1, y, (230, 232, 236)); t.p(x + 1, y + 1, lit(c, 0.3))
        y0 = 2
    else:
        for i in range(3): t.p(x + i, y + 1, (214, 218, 226))
        y0 = 2
    for j in range(y0, 6):
        col = mix(c, WHT, 0.7) if j == 3 else c
        t.p(x, y + j, lit(col, 0.3)); t.p(x + 1, y + j, col); t.p(x + 2, y + j, tone(col, 0.8))

WH = 38                                                                      # высота витрины в пикселях (19 ед. модели)
@P("window", 26, WH)
def _(t, x, y, b, a, d):
    """ниша витрины: светлый подсвеченный интерьер и пустые полки (товары настраивают в игре, рисовать напитки не надо)"""
    for j in range(WH):
        for i in range(26): t.p(x + i, y + j, (238, 240, 244) if j > 1 else (255, 253, 240))
    for i in range(26): t.p(x + i, y + 2, (214, 218, 226))                 # тень под лампой
    for bottom in (11, 21, 31, 37):
        for i in range(26):
            t.p(x + i, y + bottom, (200, 204, 214))                          # полка
            if bottom < 37: t.p(x + i, y + bottom + 1, (226, 228, 236))      # тень от полки
        for k in range(6): t.p(x + 3 + k * 4, y + bottom, (236, 238, 244)); t.p(x + 4 + k * 4, y + bottom, (236, 238, 244))   # ценники
    for j in range(WH): t.p(x, y + j, tone((238, 240, 244), 0.88)); t.p(x + 25, y + j, tone((238, 240, 244), 0.92))
@P("strip", 26, 2)
def _(t, x, y, b, a, d):
    """полоса кнопок выбора: белая, под каждым напитком подсвеченная кнопка"""
    for i in range(26): t.p(x + i, y, (250, 250, 252)); t.p(x + i, y + 1, (214, 218, 226))
    for k in range(6): t.p(x + 3 + k * 4, y, (70, 210, 130)); t.p(x + 3 + k * 4, y + 1, (40, 150, 90))
@P("strip_top", 26, 2)
def _(t, x, y, b, a, d):
    for i in range(26): t.p(x + i, y, (236, 238, 242)); t.p(x + i, y + 1, (250, 250, 252))
@P("lower", 32, 20)
def _(t, x, y, b, a, d):
    """нижняя панель: рекламный щит (свой рисунок), место монетоприёмника, сдача, лоток, цоколь"""
    soft(t, x, y, 32, 20, b, 0.05, -0.05, rim=False)
    for i in range(32): t.p(x + i, y, tone(b, 0.8))                         # тень под нишей
    W_ = (250, 250, 250)
    t.rect(x + 3, y + 2, 18, 10, W_)                                         # щит
    for i in range(3, 21): t.p(x + i, y + 11, (220, 222, 228))
    for i in range(18):                                                      # волна акцента
        h = 2 + round(1.5 * (1 + __import__("math").sin(i / 2.6)))
        for j in range(h): t.p(x + 3 + i, y + 11 - j, b)
    coin = (242, 196, 70)                                                    # монета вместо банок
    for j in range(2, 8):
        for i in range(10, 16):
            if (i in (10, 15) and j in (2, 7)): continue
            t.p(x + i, y + j, coin if i < 14 else tone(coin, 0.82))
    for j in range(3, 7): t.p(x + 12, y + j, tone(coin, 0.65))
    t.p(x + 11, y + 3, lit(coin, 0.6))
    t.rect(x + 24, y + 11, 4, 2, (40, 42, 52))                               # возврат сдачи
    for i in range(32): t.p(x + i, y + 19, tone(b, 0.75))
@P("top_f", 32, 4)
def _(t, x, y, b, a, d):
    soft(t, x, y, 32, 4, b, 0.1, -0.05)
    for i in range(2, 30): t.p(x + i, y + 3, tone(b, 0.85))
@P("pillar", 3, WH)
def _(t, x, y, b, a, d):
    for j in range(WH): t.p(x, y + j, lit(b, 0.2)); t.p(x + 1, y + j, b); t.p(x + 2, y + j, tone(b, 0.86))
@P("inner_side", 2, WH)
def _(t, x, y, b, a, d):
    for j in range(WH): t.p(x, y + j, (214, 218, 226)); t.p(x + 1, y + j, (226, 228, 234))
@P("side", 24, 55)
def _(t, x, y, b, a, d):
    """бок: свой крупный рисунок — светлый круг с бутылкой и косые полосы"""
    soft(t, x, y, 24, 55, b, 0.06, -0.06)
    import math
    cx, cy, r = 12, 16, 9
    for j in range(55):
        for i in range(24):
            dd = math.hypot(i - cx + 0.5, j - cy + 0.5)
            if dd <= r: t.p(x + i, y + j, (250, 250, 250))
            elif dd <= r + 1: t.p(x + i, y + j, tone(b, 0.85))
    for j in range(8, 25):                                                   # в круге — монета с прорезью
        for i in range(24):
            dd = math.hypot(i - cx + 0.5, j - cy + 0.5 - 0.0)
            if dd <= 5.2: t.p(x + i, y + j, b if dd > 3.6 else mix(b, WHT, 0.35))
    for j in range(12, 21): t.p(x + 11, y + j, tone(b, 0.8)); t.p(x + 12, y + j, tone(b, 0.8))
    for k in range(3):                                                       # косые полосы внизу
        for j in range(30, 52):
            i = (j - 30) // 2 + k * 6 - 4
            for w in range(2):
                if 0 <= i + w < 24: t.p(x + i + w, y + j, mix(b, WHT, 0.75) if k != 1 else a)
    for i in range(24): t.p(x + i, y + 53, tone(b, 0.75)); t.p(x + i, y + 54, tone(b, 0.68))
@P("back", 32, 55)
def _(t, x, y, b, a, d):
    soft(t, x, y, 32, 55, tone(b, 0.95), 0.05, -0.05)
    for r in range(8, 20, 2): slit(t, x + 8, y + r, 14, tone(b, 0.95), 0.74)
    t.rect(x + 4, y + 40, 9, 6, (244, 242, 236)); t.p(x + 5, y + 41, a); t.p(x + 7, y + 41, (150, 150, 150)); t.p(x + 8, y + 43, (150, 150, 150))
@P("top", 32, 24)
def _(t, x, y, b, a, d):
    soft(t, x, y, 32, 24, tone(b, 0.97), 0.03, -0.03)
    for i in range(2, 30): t.p(x + i, y + 2, tone(b, 0.9)); t.p(x + i, y + 21, tone(b, 0.9))
@P("sign", 32, 12)
def _(t, x, y, b, a, d):
    """вывеска: светлая табличка в рамке цвета автомата, монета и три строки"""
    soft(t, x, y, 32, 12, b, 0.08, -0.06)
    t.rect(x + 2, y + 2, 28, 8, (250, 250, 250))
    for i in range(2, 30): t.p(x + i, y + 9, (222, 224, 230))
    coin = (242, 196, 70)
    for j in range(3, 9):
        for i in range(4, 10):
            if i in (4, 9) and j in (3, 8): continue
            t.p(x + i, y + j, coin if i < 9 else tone(coin, 0.82))
    for j in range(4, 8): t.p(x + 7, y + j, tone(coin, 0.65))
    for k, w in enumerate((14, 10, 12)):
        for i in range(w): t.p(x + 12 + i, y + 3 + k * 2, a if k == 0 else (200, 204, 214))
@P("tray", 20, 6)
def _(t, x, y, b, a, d):
    t.rect(x, y, 20, 6, (60, 62, 72))
    for i in range(20): t.p(x + i, y, (110, 114, 126))
    for i in range(1, 19):
        t.p(x + i, y + 1, (150, 154, 166)); t.p(x + i, y + 2, (128, 132, 144)); t.p(x + i, y + 3, (106, 110, 122))   # откидная крышка
        t.p(x + i, y + 4, (30, 32, 40)); t.p(x + i, y + 5, (44, 46, 56))
@P("coin", 4, 7)
def _(t, x, y, b, a, d):
    soft(t, x, y, 4, 7, FR, 0.06, -0.06)
    t.p(x + 1, y + 1, (40, 44, 54)); t.p(x + 2, y + 1, (110, 220, 140))                # дисплей
    t.p(x + 2, y + 3, (40, 44, 54)); t.p(x + 2, y + 4, (40, 44, 54))                    # монетоприёмник
    t.p(x + 1, y + 5, (40, 44, 54)); t.p(x + 2, y + 5, (40, 44, 54))                    # купюры
@P("kick", 4, 4)
def _(t, x, y, b, a, d): t.rect(x, y, 4, 4, (70, 72, 82))
@P("metal", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, (150, 154, 166))
@P("flat", 2, 2)
def _(t, x, y, b, a, d): t.rect(x, y, 2, 2, b)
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
    base, acc = VPAL[name]
    set_theme(base, acc)
    t = T(AW, AH)
    for n, (w, h, f) in PAINT.items():
        x, y, _, _ = REG[n]
        f(t, x, y, base + (255,), acc + (255,), None)
    return t.img

def build():
    """два блока в полный рост (32 ед.), во всю ширину и почти на всю глубину: корпус, рама фасада, ниша витрины
    с четырьмя полками и полосами кнопок, нижняя панель со щитом, монетоприёмник, лоток, цоколь"""
    return widen([
        E("kick", (0.5, 0, 1.0), (15.5, 0.8, 15.5), {k: F("kick") for k in ("north", "south", "east", "west", "down")}),
        E("core", (0, 0.8, 2.0), (16, 32, 15.5), {"north": F("dark"), "south": F("back"), "east": F("side", flip=True), "west": F("side"),
                                                "up": F("top"), "down": F("dark")}),
        E("window", (1.6, 11.0, 1.9), (14.4, 30.0, 2.0), {"north": F("window")}, extra={"shade": False,
          "neoforge_data": {"block_light": 12, "sky_light": 15, "ambient_occlusion": False}}),
        E("top_f", (0, 30.0, 1.0), (16, 32.0, 2.0), {"north": F("top_f"), "east": F("flat"), "west": F("flat"), "up": F("flat"), "down": F("dark")}),
        E("pillar_l", (14.4, 11.0, 1.0), (16, 30.0, 2.0), {"north": F("pillar"), "east": F("flat"), "west": F("inner_side")}),
        E("pillar_r", (0, 11.0, 1.0), (1.6, 30.0, 2.0), {"north": F("pillar"), "west": F("flat"), "east": F("inner_side")}),
        E("lower", (0, 0.8, 1.0), (16, 11.0, 2.0), {"north": F("lower"), "east": F("flat"), "west": F("flat"), "up": F("strip_top")}),
        E("strip1", (1.6, 11.0, 1.2), (14.4, 12.0, 2.0), {"north": F("strip"), "up": F("strip_top")}),
        E("strip2", (1.6, 14.0, 1.2), (14.4, 15.0, 2.0), {"north": F("strip"), "up": F("strip_top"), "down": F("strip_top")}),
        E("strip3", (1.6, 19.0, 1.2), (14.4, 20.0, 2.0), {"north": F("strip"), "up": F("strip_top"), "down": F("strip_top")}),
        E("strip4", (1.6, 24.0, 1.2), (14.4, 25.0, 2.0), {"north": F("strip"), "up": F("strip_top"), "down": F("strip_top")}),
        E("coin", (2.2, 6.0, 0.7), (4.2, 9.4, 1.0), {"north": F("coin"), "east": F("metal"), "west": F("metal"), "up": F("metal"), "down": F("metal")}),
        E("tray", (3.0, 1.6, 0.7), (13.0, 4.4, 1.0), {"north": F("tray"), "east": F("metal"), "west": F("metal"), "up": F("metal"), "down": F("metal")}),
    ])

WIDE = 1.5                                                                  # ширина относительно блока: выступает за блок поровну с обеих сторон
def widen(els):
    for e in els:
        e["from"][0] = round((e["from"][0] - 8) * WIDE + 8, 3); e["to"][0] = round((e["to"][0] - 8) * WIDE + 8, 3)
    return els

def build_sign():
    """вывеска над автоматом: лежит в верхней половине модели и торчит выше блока (координаты 16..22), светится"""
    return widen([
        E("sign", (0.5, 16.0, 1.5), (15.5, 21.5, 11.0), {"north": F("sign"), "south": F("flat"), "east": F("flat"), "west": F("flat"),
                                                      "up": F("top_f"), "down": F("dark")},
          extra={"neoforge_data": {"block_light": 12, "sky_light": 15, "ambient_occlusion": False}}),
    ])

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
        wjson(f"{A_}/models/block/{bid}_upper.json", {"parent": "minecraft:block/block", "render_type": "minecraft:solid",
              "ambientocclusion": False, "textures": tex, "elements": build_sign()})
        wjson(f"{A_}/models/item/{bid}.json", {"parent": f"{mod}:block/{bid}_lower", "display": {
            "gui": {"rotation": [25, 210, 0], "translation": [0, -3.6, 0], "scale": [0.45, 0.45, 0.45]},
            "ground": {"translation": [0, 2, 0], "scale": [0.3, 0.3, 0.3]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, -3.4, 0], "scale": [0.42, 0.42, 0.42]},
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
        ru[f"block.{mod}.{bid}"] = f"Торговый автомат ({VNAMES[name][0]})"; en[f"block.{mod}.{bid}"] = f"Vending machine ({VNAMES[name][1]})"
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
