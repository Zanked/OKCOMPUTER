"""Перекус · напитки: банки газировки своих (выдуманных) марок. Текстуры 32x (2 px на единицу модели).

Банка — восьмигранник из четырёх элементов (два прямые, два повёрнуты на 45°): у каждого видны только две
торцевые грани, внутренние не рисуются, поэтому восьмигранная банка — это 8 боковых граней + крышка и дно.
Этикетка — полоса 40x20 px, обёрнутая вокруг (8 граней по 5 px), логотип спереди и сзади.

usage: python3 tools/gen_drinks.py .
"""
import json, math, os, sys
import numpy as np
from PIL import Image

root = sys.argv[1] if len(sys.argv) > 1 else "."
MOD = "perekus"
A_ = f"{root}/src/main/resources/assets/{MOD}"
D_ = f"{root}/src/main/resources/data/{MOD}"
SW, SH = 64, 32                      # лист текстуры банки
S = 2.5                              # ширина грани восьмигранника, единиц модели (5 px)
W = S / math.tan(math.radians(22.5)) # поперечник банки ≈ 6.04
Y0, Y1, YN = 0.6, 10.6, 11.3         # низ корпуса, верх корпуса, верх горлышка

def h(x, y, s):
    v = (x * 374761393 + y * 668265263 + s * 2147483647) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((v ^ (v >> 16)) & 0xFFFF) / 65535.0

# ------------------------------------------------------------------ пиксельный шрифт 3x5
FONT = {
    "A": ["010", "101", "111", "101", "101"], "B": ["110", "101", "110", "101", "110"], "C": ["011", "100", "100", "100", "011"],
    "D": ["110", "101", "101", "101", "110"], "E": ["111", "100", "110", "100", "111"], "G": ["011", "100", "101", "101", "011"],
    "I": ["111", "010", "010", "010", "111"], "L": ["100", "100", "100", "100", "111"], "M": ["101", "111", "111", "101", "101"],
    "N": ["101", "111", "111", "111", "101"], "O": ["010", "101", "101", "101", "010"], "P": ["110", "101", "110", "100", "100"],
    "R": ["110", "101", "110", "101", "101"], "S": ["011", "100", "010", "001", "110"], "U": ["101", "101", "101", "101", "011"],
    "Y": ["101", "101", "010", "010", "010"], "Z": ["111", "001", "010", "100", "111"], " ": ["000"] * 5,
}

class Label:
    """Этикетка 40x20, по горизонтали бесшовная (x берётся по модулю 40)."""
    def __init__(self, bg):
        self.a = np.zeros((20, 40, 3), np.float32); self.a[:] = bg
    def px(self, x, y, c):
        if 0 <= y < 20: self.a[y, int(x) % 40] = c
    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1):
            for x in range(x0, x1): self.px(x, y, c)
    def text(self, t, cx, y, c, shadow=None):
        w = len(t) * 4 - 1
        x = int(round(cx - w / 2))
        for ch in t:
            g = FONT[ch]
            for j, row in enumerate(g):
                for i, b in enumerate(row):
                    if b == "1":
                        if shadow: self.px(x + i + 1, y + j + 1, shadow)
            for j, row in enumerate(g):
                for i, b in enumerate(row):
                    if b == "1": self.px(x + i, y + j, c)
            x += 4
    def sprite(self, rows, cx, cy, pal):
        hh, ww = len(rows), len(rows[0])
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != ".": self.px(cx - ww // 2 + i, cy - hh // 2 + j, pal[ch])
    def shade(self):
        """Лёгкий блик по высоте и шум металла."""
        for y in range(20):
            for x in range(40):
                k = 1 + 0.05 * (h(x, y, 3) - 0.5)
                if y == 1: k *= 1.08
                self.a[y, x] *= k
        return self.a

FRONT, BACK, GAP1, GAP2 = 12.5, 32.5, 2.5, 22.5          # центры: перед (грань 2), зад (6), между ними

def label_rubi():
    L = Label((196, 30, 42))
    L.rect(0, 0, 40, 2, (132, 14, 24)); L.rect(0, 17, 40, 18, (230, 184, 74)); L.rect(0, 18, 40, 20, (132, 14, 24))
    for k in range(28):
        L.px(int(h(k, 1, 9) * 40), 3 + int(h(k, 2, 9) * 13), (226, 92, 104))
    gem = [".aaa.", "abbba", ".bcb.", "..b.."]
    for cx in (FRONT, BACK):
        L.text("RUBI", cx, 5, (255, 250, 244))
        L.text("COLA", cx, 11, (240, 196, 86))
    for cx in (GAP1, GAP2):
        L.sprite(gem, cx, 9, {"a": (255, 190, 200), "b": (240, 90, 110), "c": (255, 255, 255)})
    return L.shade()

def label_polar():
    L = Label((30, 70, 156))
    for x in range(40):                                                     # снежная шапка с подтёками
        d = 3 + (1 if h(x, 0, 4) > 0.6 else 0) + (1 if h(x, 1, 4) > 0.85 else 0)
        L.rect(x, 0, x + 1, d, (236, 244, 252))
    L.rect(0, 18, 40, 20, (18, 40, 96))
    for k in range(18):
        L.px(int(h(k, 5, 7) * 40), 6 + int(h(k, 6, 7) * 11), (120, 160, 220))
    flake = ["..a..", "a.a.a", ".aaa.", "a.a.a", "..a.."]
    for cx in (FRONT, BACK):
        L.text("POLAR", cx, 7, (255, 255, 255))
        L.text("COLA", cx, 13, (140, 200, 255))
    return L.shade()

def label_sunny():
    L = Label((244, 138, 32))
    for y in range(20):
        for x in range(40):
            t = y / 19
            L.a[y, x] = (244 - 14 * t, 150 - 50 * t, 36 - 16 * t)
    L.rect(0, 0, 40, 1, (255, 214, 90)); L.rect(0, 18, 40, 20, (170, 60, 10))
    sun = ["a.a.a", ".bbb.", "abbba", ".bbb.", "a.a.a"]
    for cx in (GAP1, GAP2):
        L.sprite(sun, cx, 9, {"a": (255, 236, 120), "b": (255, 210, 60)})
    for cx in (FRONT, BACK):
        L.text("SUNNY", cx, 5, (255, 252, 236))
        L.text("SODA", cx, 11, (255, 226, 96))
    return L.shade()

def label_lime():
    L = Label((90, 170, 60))
    for y in range(20):
        for x in range(40):
            t = y / 19
            L.a[y, x] = (150 - 70 * t, 212 - 60 * t, 84 - 30 * t)
    L.rect(0, 0, 40, 1, (222, 246, 150)); L.rect(0, 18, 40, 20, (40, 96, 34))
    lime = [".aaa.", "abcba", "acbca", "abcba", ".aaa."]
    for cx in (GAP1, GAP2):
        L.sprite(lime, cx, 9, {"a": (60, 130, 40), "b": (190, 236, 110), "c": (240, 255, 200)})
    for cx in (FRONT, BACK):
        L.text("LIME", cx, 5, (255, 255, 255))
        L.text("POP", cx, 11, (250, 246, 130))
    return L.shade()

def sheet(label):
    t = np.zeros((SH, SW, 4), np.float32)
    t[0:20, 0:40, :3] = label; t[0:20, 0:40, 3] = 255
    for y in range(32):                                                     # металл: крышка, дно, горлышко, ключ
        for x in range(40, 64):
            n = (h(x, y, 11) - 0.5) * 10
            t[y, x] = (196 + n, 198 + n, 204 + n, 255) if y < 16 else (150 + n, 152 + n, 158 + n, 255)
    for y in range(20, 24):
        for x in range(0, 40):
            k = (1.15, 1.0, 0.86, 0.78)[y - 20]
            t[y, x] = (186 * k, 188 * k, 194 * k, 255)
    for y in range(0, 8):
        for x in range(56, 64):
            edge = x in (56, 63) or y in (0, 7)
            hole = 58 <= x <= 61 and 2 <= y <= 3
            c = (120, 122, 128) if hole else (226, 228, 232) if not edge else (160, 162, 168)
            t[y, x] = c + (255,)
    return Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGBA")

def uv(x0, y0, x1, y1): return [round(x0 * 16 / SW, 4), round(y0 * 16 / SH, 4), round(x1 * 16 / SW, 4), round(y1 * 16 / SH, 4)]
def face(u, cull=None):
    f = {"uv": u, "texture": "#t"}
    if cull: f["cullface"] = cull
    return f

def octagon(cx, cz, w, y0, y1, side, cap_up=None, cap_down=None, name="can"):
    """Восьмигранник из 4 элементов; side(k) — uv грани k (k=0 — восток, дальше по часовой, если смотреть сверху)."""
    s = w * math.tan(math.radians(22.5))
    els = []
    for i, (dx, dz, rot, faces) in enumerate((
            (w, s, 0, {"east": 0, "west": 4}), (s, w, 0, {"north": 2, "south": 6}),
            (w, s, 45, {"east": 1, "west": 5}), (s, w, 45, {"south": 7, "north": 3}))):
        st = i * 0.003                                                      # крышки чуть разной высоты — без мерцания
        fs = {d: face(side(k)) for d, k in faces.items()}
        if cap_up: fs["up"] = face(cap_up)
        if cap_down: fs["down"] = face(cap_down, "down" if y0 <= 0.001 else None)
        e = {"name": name, "from": [round(cx - dx / 2, 4), round(y0 - st, 4), round(cz - dz / 2, 4)],
             "to": [round(cx + dx / 2, 4), round(y1 + st, 4), round(cz + dz / 2, 4)], "faces": fs}
        if rot: e["rotation"] = {"origin": [cx, (y0 + y1) / 2, cz], "axis": "y", "angle": rot}
        els.append(e)
    return els

def can(cx, cz):
    lid, bot, tab = uv(40, 0, 56, 16), uv(40, 16, 56, 32), uv(56, 0, 64, 8)
    els = []
    els += octagon(cx, cz, W * 0.86, 0, Y0, lambda k: uv(5 * k, 21, 5 * k + 5, 23), cap_down=bot, name="bottom")
    els += octagon(cx, cz, W, Y0, Y1, lambda k: uv(5 * k, 0, 5 * k + 5, 20), cap_up=lid, cap_down=bot, name="body")
    els += octagon(cx, cz, W * 0.84, Y1, YN, lambda k: uv(5 * k, 20, 5 * k + 5, 22), cap_up=lid, name="neck")
    t0 = YN + 0.01
    els.append({"name": "tab", "from": [cx - 0.75, t0, cz - 1.7], "to": [cx + 0.75, t0 + 0.2, cz + 0.3],
                "faces": {d: face(tab) for d in ("up", "north", "south", "east", "west")}})
    return els

POS = {1: [(8, 8)], 2: [(4.75, 8), (11.25, 8)], 3: [(4.75, 5), (11.25, 5), (8, 11.25)],
       4: [(4.75, 4.75), (11.25, 4.75), (4.75, 11.25), (11.25, 11.25)]}

DISPLAY = {
    "gui": {"rotation": [22, 200, 0], "translation": [0, 1.6, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 1, 0], "scale": [0.9, 0.9, 0.9]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 6, 0], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [5, 200, 0], "translation": [0, 2.2, 1.6], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [5, 160, 0], "translation": [0, 2.2, 1.6], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, 160, 8], "translation": [1.2, 3.2, 1.0], "scale": [0.68, 0.68, 0.68]},
    "firstperson_lefthand": {"rotation": [0, 200, -8], "translation": [1.2, 3.2, 1.0], "scale": [0.68, 0.68, 0.68]},
}

DRINKS = {
    "rubi_cola": (label_rubi, "Rubi Cola", "Руби-кола", "speed"),
    "polar_cola": (label_polar, "Polar Cola", "Полар-кола", "haste"),
    "sunny_soda": (label_sunny, "Sunny Soda", "Санни апельсиновая", "regeneration"),
    "lime_pop": (label_lime, "Lime Pop", "Лайм-поп", "jump"),
}

def empty_can_icon():
    im = np.zeros((32, 32, 4), np.uint8)
    pts = [(10, 9), (22, 7), (24, 12), (21, 16), (24, 21), (21, 26), (9, 25), (11, 20), (8, 15), (11, 12)]
    from PIL import ImageDraw
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    d.polygon(pts, fill=(176, 178, 186, 255), outline=(96, 98, 106, 255))
    d.line([(11, 12), (21, 16)], fill=(130, 132, 140, 255)); d.line([(11, 20), (21, 21)], fill=(130, 132, 140, 255))
    d.line([(12, 10), (20, 9)], fill=(226, 228, 234, 255)); d.line([(10, 17), (16, 18)], fill=(214, 216, 222, 255))
    d.rectangle([13, 13, 18, 15], fill=(196, 40, 52, 255))
    return img

for d in ("textures/block", "textures/item", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
os.makedirs(f"{D_}/loot_table/blocks", exist_ok=True)
lang = {"en_us": {}, "ru_ru": {}}
quads = 0
for name, (lab, en, ru, eff) in DRINKS.items():
    sheet(lab()).save(f"{A_}/textures/block/{name}.png")
    variants = {}
    for n, pos in POS.items():
        els = [e for (x, z) in pos for e in can(x, z)]
        quads += sum(len(e["faces"]) for e in els)
        m = {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": "minecraft:cutout",
             "textures": {"t": f"{MOD}:block/{name}", "particle": f"{MOD}:block/{name}"}, "elements": els}
        if n == 1: m["display"] = DISPLAY
        json.dump(m, open(f"{A_}/models/block/{name}_{n}.json", "w"), separators=(",", ":"))
        for f, r in {"north": 0, "east": 90, "south": 180, "west": 270}.items():
            v = {"model": f"{MOD}:block/{name}_{n}"}
            if r: v["y"] = r
            variants[f"count={n},facing={f}"] = v
    json.dump({"variants": variants}, open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/{name}_1"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
    lang["en_us"][f"block.{MOD}.{name}"] = en; lang["ru_ru"][f"block.{MOD}.{name}"] = ru
    entries = [{"type": "minecraft:item", "name": f"{MOD}:{name}", "functions": [
        {"function": "minecraft:set_count", "count": c, "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{name}", "properties": {"count": str(c)}}]}
        for c in (2, 3, 4)]}]
    json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": entries}]}, open(f"{D_}/loot_table/blocks/{name}.json", "w"), indent=2)
empty_can_icon().save(f"{A_}/textures/item/empty_can.png")
json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/empty_can"}}, open(f"{A_}/models/item/empty_can.json", "w"), indent=2)
lang["en_us"].update({"item.perekus.empty_can": "Empty Can", "itemGroup.perekus.food": "Snacks",
                      "tooltip.perekus.can": "Right-click: drink · Shift+right-click a block: put down · empty hand on a can: pick up",
                      "tooltip.perekus.effect.speed": "Fizzy boost: Speed", "tooltip.perekus.effect.haste": "Ice cold: Haste",
                      "tooltip.perekus.effect.regeneration": "Vitamin sun: Regeneration", "tooltip.perekus.effect.jump": "Bouncy bubbles: Jump Boost"})
lang["ru_ru"].update({"item.perekus.empty_can": "Пустая банка", "itemGroup.perekus.food": "Перекус",
                      "tooltip.perekus.can": "ПКМ — выпить · Shift+ПКМ по блоку — поставить · пустой рукой по банке — забрать",
                      "tooltip.perekus.effect.speed": "Бодрые пузырьки: скорость", "tooltip.perekus.effect.haste": "Ледяная: спешка",
                      "tooltip.perekus.effect.regeneration": "Солнечные витамины: регенерация", "tooltip.perekus.effect.jump": "Прыгучие пузырьки: прыгучесть"})
os.makedirs(f"{A_}/lang", exist_ok=True)
for lg, d in lang.items():
    lp = f"{A_}/lang/{lg}.json"
    cur = json.load(open(lp, encoding="utf-8")) if os.path.exists(lp) else {}
    cur.update(d)
    json.dump(cur, open(lp, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
J = f"{root}/src/main/java/com/perekus/gen"
os.makedirs(J, exist_ok=True)
with open(f"{J}/DrinkList.java", "w") as f:
    f.write("// GENERATED by perekus/tools/gen_drinks.py — do not edit by hand.\npackage com.perekus.gen;\n\nimport java.util.List;\n\n")
    f.write("public final class DrinkList {\n    private DrinkList() {}\n\n    /** Имя напитка и эффект. */\n    public record Drink(String name, String effect) {}\n\n")
    f.write("    public static final List<Drink> DRINKS = List.of(" + ", ".join(f'new Drink("{n}", "{v[3]}")' for n, v in DRINKS.items()) + ");\n}\n")
print("drinks:", len(DRINKS), "quads:", quads, "per can:", sum(len(e["faces"]) for e in can(8, 8)))
