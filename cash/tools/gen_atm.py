"""Банкомат (ATM): двухблочная модель lowpoly, текстура 32x, четыре расцветки как у ретро-компьютеров.

Модель собрана из кубоидов; каждая грань берёт участок из атласа 32x32 (регионы REG). Нижняя половина блока — всё ниже y=16,
верхняя — выше (сдвинута на -16), поэтому ни один элемент не пересекает границу половин.
"""
import json, math, os
from PIL import Image

PAL = {  # тело, светлое тело, тёмная отделка, акцент
    "cream":  ("F2E8CF", "FBF4E0", "4B4A58", "D9A66A"),
    "honey":  ("F1C65A", "FBE08A", "4A4636", "C77B1E"),
    "sky":    ("B7E0EE", "D5F0F8", "3C4766", "4F8FD6"),
    "sakura": ("F4C2D2", "FBDDE7", "5B4660", "D96A94"),
}
NAMES = {"cream": ("кремовый", "Cream"), "honey": ("медовый", "Honey"), "sky": ("небесный", "Sky Blue"), "sakura": ("сакура", "Sakura")}
DYE = {"cream": "minecraft:white_dye", "honey": "minecraft:yellow_dye", "sky": "minecraft:light_blue_dye", "sakura": "minecraft:pink_dye"}
MAPC = {"cream": "SAND", "honey": "COLOR_YELLOW", "sky": "COLOR_LIGHT_BLUE", "sakura": "COLOR_PINK"}

REG = {  # регион атласа: (u0, v0, u1, v1) в пикселях 32x32
    "body": (0, 0, 8, 8), "hi": (8, 0, 16, 8), "trim": (16, 0, 24, 8), "cam": (24, 0, 28, 4), "accent": (28, 0, 32, 4),
    "screen": (0, 8, 16, 20), "keypad": (16, 8, 24, 16), "cash": (0, 20, 16, 28), "cardslot": (16, 16, 24, 20),
    "receipt": (24, 8, 32, 12), "metal": (24, 12, 32, 16),
}

def hexc(s): return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), 255)
def mix(a, b, t): return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(4))

def atlas(name):
    body, hi, trim, acc = (hexc(c) for c in PAL[name])
    W = (255, 255, 255, 255)
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); px = im.load()
    def fill(r, c):
        for y in range(r[1], r[3]):
            for x in range(r[0], r[2]): px[x, y] = c
    fill(REG["body"], body); fill(REG["hi"], hi); fill(REG["trim"], trim); fill(REG["accent"], acc)
    for x in range(8): px[x, 7] = mix(body, (0, 0, 0, 255), 0.1)               # нижняя кромка тела чуть темнее
    # камера: тёмный глазок с бликом
    fill(REG["cam"], mix(trim, (0, 0, 0, 255), 0.45)); px[24 + 1, 1] = mix(W, trim, 0.2); px[24 + 2, 2] = mix(acc, trim, 0.4)
    # экран 16x12: тёмное стекло, шапка банка, строки меню и блик
    s0 = REG["screen"]; dk, dk2 = hexc("1D2438"), hexc("2A3552")
    for y in range(12):
        for x in range(16):
            px[s0[0] + x, s0[1] + y] = mix(dk, dk2, y / 11.0)
    for x in range(16):
        for y in range(2): px[s0[0] + x, s0[1] + y] = mix(acc, W, 0.25 if y == 0 else 0.0)
    for k, (y, w) in enumerate(((4, 9), (6, 7), (8, 10))):
        for x in range(2, 2 + w): px[s0[0] + x, s0[1] + y] = mix(hexc("8FA3CC"), dk, 0.25)
    for x in range(10, 14):
        for y in range(8, 11): px[s0[0] + x, s0[1] + y] = mix(acc, dk, 0.35)
    for y in range(12):
        for x in range(16):
            if 0 <= (x + y * 1.5) - 14 < 2: px[s0[0] + x, s0[1] + y] = mix(px[s0[0] + x, s0[1] + y], W, 0.12)
    # клавиатура 8x8: 3x4 цифр и три цветные клавиши
    k0 = REG["keypad"]; fill(k0, mix(trim, (0, 0, 0, 255), 0.2))
    for ry in range(4):
        for rx in range(3): px[k0[0] + 1 + rx * 2, k0[1] + 1 + ry * 2] = mix(body, W, 0.4)
    for ry, c in enumerate(("49B25A", "F0C24A", "E0584E")): px[k0[0] + 7, k0[1] + 1 + ry * 2] = hexc(c)
    # приём и выдача наличных 16x8
    c0 = REG["cash"]; fill(c0, mix(trim, (0, 0, 0, 255), 0.1))
    for y in range(2, 6):
        for x in range(2, 14): px[c0[0] + x, c0[1] + y] = mix(trim, W, 0.25 + 0.05 * (y % 2))
    for x in range(2, 14): px[c0[0] + x, c0[1] + 4] = mix(trim, (0, 0, 0, 255), 0.5)
    for x in range(3, 13): px[c0[0] + x, c0[1] + 6] = mix(acc, W, 0.55)
    # слот карты 8x4 со светодиодом
    d0 = REG["cardslot"]; fill(d0, mix(trim, (0, 0, 0, 255), 0.25))
    for x in range(1, 6): px[d0[0] + x, d0[1] + 2] = mix(W, trim, 0.1)
    px[d0[0] + 7, d0[1] + 1] = hexc("49B25A")
    r0 = REG["receipt"]; fill(r0, mix(trim, (0, 0, 0, 255), 0.25))
    for x in range(1, 7): px[r0[0] + x, r0[1] + 2] = mix(W, trim, 0.3)
    m0 = REG["metal"]
    for y in range(4):
        for x in range(8): px[m0[0] + x, m0[1] + y] = mix(hexc("C9CED8"), hexc("8E95A4"), y / 3.0)
    return im

def uvr(name):
    u0, v0, u1, v1 = REG[name]
    return [u0 / 2, v0 / 2, u1 / 2, v1 / 2]

# (имя, от, до, {грань: регион}, высота-половина) — координаты целого банкомата 0..28, перед на севере (z меньше)
def side_all(r): return {f: r for f in ("north", "south", "east", "west", "up", "down")}
BOXES = [
    ("plinth", [2, 0, 3], [14, 2, 13], side_all("trim")),
    ("cabinet", [2.5, 2, 3.5], [13.5, 14, 12.5], {"north": "body", "south": "body", "east": "body", "west": "body"}),
    ("cash_panel", [4, 7, 3.2], [12, 12.5, 3.5], {"north": "cash", "east": "trim", "west": "trim", "up": "trim", "down": "trim"}),
    ("deck", [2.5, 14, 2], [13.5, 16, 12.5], {"north": "accent", "south": "body", "east": "body", "west": "body", "up": "hi", "down": "trim"}),
    ("keypad", [8, 16, 3], [12.5, 16.9, 6.2], {"north": "metal", "east": "metal", "west": "metal", "south": "metal", "up": "keypad"}),
    ("reader", [3.6, 16, 2.6], [6.6, 17.2, 5], {"north": "cardslot", "east": "trim", "west": "trim", "up": "trim", "south": "trim"}),
    ("back", [2.5, 16, 9], [13.5, 25, 12.5], {"north": "body", "south": "body", "east": "body", "west": "body"}),
    ("bezel", [3.8, 17.8, 8.7], [12.2, 24.2, 9], side_all("trim")),
    ("screen", [4.3, 18.3, 8.6], [11.7, 23.7, 8.7], {"north": "screen"}),
    ("slit_l", [4.6, 16.3, 8.7], [7.2, 17.1, 9], {"north": "receipt", "east": "trim", "west": "trim", "up": "trim"}),
    ("slit_r", [8.8, 16.3, 8.7], [11.4, 17.1, 9], {"north": "receipt", "east": "trim", "west": "trim", "up": "trim"}),
    ("wall_l", [2.5, 16, 3.5], [4, 25, 12.5], {"north": "body", "south": "body", "east": "body", "west": "body", "up": "hi"}),
    ("wall_r", [12, 16, 3.5], [13.5, 25, 12.5], {"north": "body", "south": "body", "east": "body", "west": "body", "up": "hi"}),
    ("hood", [2.5, 25, 3], [13.5, 28, 12.5], {"north": "body", "south": "body", "east": "body", "west": "body", "up": "hi", "down": "body"}),
    ("band", [2.5, 25.2, 2.9], [13.5, 26.2, 3], {"north": "accent"}),
    ("cam", [7.2, 26.8, 2.8], [8.8, 27.8, 3], {"north": "cam", "east": "trim", "west": "trim", "up": "trim", "down": "trim"}),
]

def elements(shift):
    els = []
    for name, f, t, faces in BOXES:
        if shift == 0 and f[1] >= 16: continue
        if shift == 16 and f[1] < 16: continue
        el = {"name": name, "from": [f[0], f[1] - shift, f[2]], "to": [t[0], t[1] - shift, t[2]],
              "faces": {face: {"uv": uvr(reg), "texture": "#t"} for face, reg in faces.items()}}
        els.append(el)
    return els

def wjson(path, obj):
    with open(path, "w", encoding="utf-8") as f: json.dump(obj, f, ensure_ascii=False, indent=1)

def generate(root, mod="cash"):
    A_ = f"{root}/src/main/resources/assets/{mod}"; D_ = f"{root}/src/main/resources/data/{mod}"
    for d in (f"{A_}/models/block", f"{A_}/blockstates", f"{A_}/textures/block", f"{D_}/loot_table/blocks", f"{root}/src/main/resources/data/minecraft/tags/block/mineable"):
        os.makedirs(d, exist_ok=True)
    ru, en = {}, {}
    for name in PAL:
        bid = f"atm_{name}"
        atlas(name).save(f"{A_}/textures/block/{bid}.png")
        tex = {"particle": f"{mod}:block/{bid}", "t": f"{mod}:block/{bid}"}
        base = {"parent": "minecraft:block/block", "render_type": "minecraft:solid", "ambientocclusion": False, "textures": tex}
        wjson(f"{A_}/models/block/{bid}_lower.json", dict(base, elements=elements(0)))
        wjson(f"{A_}/models/block/{bid}_upper.json", dict(base, elements=elements(16)))
        wjson(f"{A_}/models/item/{bid}.json", {"parent": "minecraft:block/block", "textures": tex, "elements": [
            e for e in (elements(0) + [dict(x, **{"from": [x["from"][0], x["from"][1] + 16, x["from"][2]], "to": [x["to"][0], x["to"][1] + 16, x["to"][2]]}) for x in elements(16)])],
            "display": {
                "gui": {"rotation": [28, 215, 0], "translation": [0, -3.5, 0], "scale": [0.46, 0.46, 0.46]},
                "ground": {"translation": [0, 3, 0], "scale": [0.28, 0.28, 0.28]},
                "fixed": {"rotation": [0, 180, 0], "translation": [0, -4, 0], "scale": [0.4, 0.4, 0.4]},
                "thirdperson_righthand": {"rotation": [0, 225, 0], "translation": [0, 2, 0], "scale": [0.24, 0.24, 0.24]},
                "firstperson_righthand": {"rotation": [0, 225, 0], "translation": [0, 3, 0], "scale": [0.24, 0.24, 0.24]}}})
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
