"""Перекус · еда: low-poly модели из коробок и восьмигранников, текстуры 32x (2 px на единицу), всё рисуется кодом.
Тако, пицца в коробке (3 вида, открывается, берёшь по куску), шаурма, бургер, рамен, курочка в ведре, картошка фри,
наггетсы, сэндвич, хот-дог, суши. Названия и упаковка — свои.

usage: python3 tools/gen_food.py .
"""
import json, math, os, sys
import numpy as np
from PIL import Image

root = sys.argv[1] if len(sys.argv) > 1 else "."
MOD = "perekus"
A_ = f"{root}/src/main/resources/assets/{MOD}"
D_ = f"{root}/src/main/resources/data/{MOD}"
PX = 2
T225 = math.tan(math.radians(22.5))

def hsh(x, y, s):
    v = (int(x) * 374761393 + int(y) * 668265263 + s * 2147483647) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((v ^ (v >> 16)) & 0xFFFF) / 65535.0

FONT = {"A": ["010", "101", "111", "101", "101"], "Z": ["111", "001", "010", "100", "111"], "P": ["110", "101", "110", "100", "100"],
        "I": ["111", "010", "010", "010", "111"], "F": ["111", "100", "110", "100", "100"], "R": ["110", "101", "110", "101", "101"],
        "E": ["111", "100", "110", "100", "111"], "S": ["011", "100", "010", "001", "110"]}

# ------------------------------------------------------------------ лист текстуры и модель
class Model:
    def __init__(self, size=128):
        self.size = size
        self.a = np.zeros((size, size, 4), np.float32)
        self.x = self.y = self.row = 0
        self.els = []
        self.cache = {}

    def alloc(self, w, h):
        w, h = max(1, w), max(1, h)
        if self.x + w > self.size: self.x = 0; self.y += self.row; self.row = 0
        if self.y + h > self.size: raise RuntimeError("texture sheet full")
        r = (self.x, self.y); self.x += w; self.row = max(self.row, h)
        return r

    def uv(self, x0, y0, w, h):
        k = 16 / self.size
        return [round(x0 * k, 4), round(y0 * k, 4), round((x0 + w) * k, 4), round((y0 + h) * k, 4)]

    def region(self, paint, w, h, face):
        key = (id(paint), w, h, face)
        if key not in self.cache:
            x0, y0 = self.alloc(w, h)
            paint(self.a, x0, y0, w, h, face)
            self.cache[key] = self.uv(x0, y0, w, h)
        return self.cache[key]

    def box(self, fr, to, paint, faces=("north", "south", "east", "west", "up", "down"), rot=None, name="part"):
        dx, dy, dz = (to[0] - fr[0]) * PX, (to[1] - fr[1]) * PX, (to[2] - fr[2]) * PX
        dims = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
        fs = {}
        for f in faces:
            w, h = dims[f]
            p = paint.get(f) if isinstance(paint, dict) else paint
            if p is None: continue
            fs[f] = {"uv": self.region(p, int(math.ceil(w - 0.01)), int(math.ceil(h - 0.01)), f), "texture": "#t"}
            if f == "down" and fr[1] <= 0.001: fs[f]["cullface"] = "down"
        e = {"name": name, "from": [round(v, 4) for v in fr], "to": [round(v, 4) for v in to], "faces": fs}
        if rot:
            axis, ang = rot[0], rot[1]
            origin = rot[2] if len(rot) > 2 else [(fr[i] + to[i]) / 2 for i in range(3)]
            e["rotation"] = {"origin": [round(v, 4) for v in origin], "axis": axis, "angle": ang}
        self.els.append(e)

    def octagon(self, cx, cz, w, y0, y1, side, cap_up=None, cap_down=None, name="oct"):
        """Восьмигранник вдоль y: 4 элемента, видны только торцевые грани; side — покраска боковой полосы."""
        s = w * T225
        for i, (ex, ez, rot, faces) in enumerate(((w, s, 0, ("east", "west")), (s, w, 0, ("north", "south")),
                                                   (w, s, 45, ("east", "west")), (s, w, 45, ("north", "south")))):
            st = i * 0.004
            fr, to = [cx - ex / 2, y0 - st, cz - ez / 2], [cx + ex / 2, y1 + st, cz + ez / 2]
            p = {f: side for f in faces}
            if cap_up: p["up"] = cap_up
            if cap_down: p["down"] = cap_down
            self.box(fr, to, p, tuple(p.keys()), ("y", rot, [cx, (y0 + y1) / 2, cz]) if rot else None, name)

    def octagon_x(self, cy, cz, w, x0, x1, side, end_e=None, end_w=None, top=None, name="octx"):
        """Восьмигранник, лежащий вдоль x (шаурма, сосиска)."""
        s = w * T225
        for i, (ey, ez, rot, faces) in enumerate(((s, w, 0, ("north", "south")), (w, s, 0, ("up", "down")),
                                                   (s, w, 45, ("north", "south")), (w, s, 45, ("up", "down")))):
            st = i * 0.004
            fr, to = [x0 - st, cy - ey / 2, cz - ez / 2], [x1 + st, cy + ey / 2, cz + ez / 2]
            p = {f: side for f in faces}
            if top and i == 1: p["up"] = top
            if end_e: p["east"] = end_e
            if end_w: p["west"] = end_w
            self.box(fr, to, p, tuple(p.keys()), ("x", rot, [(x0 + x1) / 2, cy, cz]) if rot else None, name)

    def disc(self, cx, cz, w, y, paint, name="disc"):
        """Круглая картинка сверху восьмигранника: квадрат, вписанный в восьмигранник (углы прозрачные)."""
        q = w * 0.765 / 2
        self.box([cx - q, y + 0.01, cz - q], [cx + q, y + 0.01, cz + q], {"up": paint}, ("up",), name=name)

    def image(self):
        return Image.fromarray(np.clip(self.a, 0, 255).astype(np.uint8), "RGBA")

    def bbox(self):
        lo = [min(e["from"][i] for e in self.els) for i in range(3)]
        hi = [max(e["to"][i] for e in self.els) for i in range(3)]
        return [round(max(0, v), 2) for v in lo] + [round(min(16, v), 2) for v in hi]

# ------------------------------------------------------------------ краски
LIGHT = {"north": 1.0, "south": 0.9, "east": 0.86, "west": 0.94, "up": 1.1, "down": 0.7}

def fill(base, var=0.10, seed=1, edge=True, spots=None, alpha=255):
    """Сплошной материал: объём (светлее сверху/слева), шум, вкрапления spots=[(цвет, частота)]."""
    def p(a, x0, y0, w, h, f):
        for y in range(h):
            for x in range(w):
                k = LIGHT[f] * (1 + (hsh(x0 + x, y0 + y, seed) - 0.5) * var * 2)
                if edge and f not in ("up", "down"):
                    k *= 1.06 - 0.14 * (y / max(1, h - 1))
                    if x == 0: k *= 1.06
                    if x == w - 1: k *= 0.86
                c = base
                if spots:
                    r = hsh(x0 + x * 7, y0 + y * 13, seed + 5)
                    acc = 0
                    for sc, fr in spots:
                        acc += fr
                        if r < acc: c = sc; break
                a[y0 + y, x0 + x] = (c[0] * k, c[1] * k, c[2] * k, alpha)
    return p

def layered(rows, seed=3):
    """Полосы по высоте (снизу вверх): rows = [(доля, цвет, шум)] — сэндвич, бургер на срезе."""
    def p(a, x0, y0, w, h, f):
        ys = []
        for frac, c, v in rows: ys += [(c, v)] * max(1, int(round(frac * h)))
        ys = (ys + [ys[-1]] * h)[:h][::-1]
        for y in range(h):
            c, v = ys[y]
            for x in range(w):
                k = LIGHT[f] * (1 + (hsh(x0 + x, y0 + y, seed) - 0.5) * v * 2)
                wob = hsh(x0 + x, 0, seed + 1)
                a[y0 + y, x0 + x] = (c[0] * k, c[1] * k, c[2] * k, 255)
    return p

def put(a, x0, y0, rows, pal):
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != "." and 0 <= y0 + j < a.shape[0] and 0 <= x0 + i < a.shape[1]:
                c = pal[ch]; a[y0 + j, x0 + i] = (c[0], c[1], c[2], 255)

def text(a, x0, y0, s, c):
    for i, ch in enumerate(s):
        for j, row in enumerate(FONT[ch]):
            for q, b in enumerate(row):
                if b == "1": a[y0 + j, x0 + i * 4 + q] = (c[0], c[1], c[2], 255)

def over(base, deco):
    """Сначала материал, потом рисунок deco(a, x0, y0, w, h, f)."""
    def p(a, x0, y0, w, h, f):
        base(a, x0, y0, w, h, f); deco(a, x0, y0, w, h, f)
    return p

# материалы
BUN = fill((214, 146, 72), 0.08, 11)
BUN_TOP = fill((206, 132, 58), 0.08, 12, spots=[((250, 236, 200), 0.05)])
PATTY = fill((96, 56, 36), 0.18, 13, spots=[((70, 40, 26), 0.25)])
CHEESE = fill((246, 196, 64), 0.06, 14)
LETTUCE = fill((112, 178, 64), 0.14, 15, spots=[((150, 210, 90), 0.2)])
TOMATO = fill((210, 52, 40), 0.10, 16, spots=[((236, 110, 90), 0.12)])
LAVASH = fill((236, 208, 156), 0.08, 17, spots=[((190, 130, 70), 0.10), ((214, 168, 104), 0.12)])
MEAT = fill((140, 84, 50), 0.16, 18, spots=[((100, 56, 32), 0.25), ((176, 112, 70), 0.15)])
SHELL = fill((228, 170, 70), 0.08, 19, spots=[((196, 130, 46), 0.12)])
CRISPY = fill((206, 138, 52), 0.16, 20, spots=[((150, 90, 30), 0.22), ((236, 180, 90), 0.18)])
FRY = fill((242, 206, 92), 0.06, 21, edge=False)
SAUSAGE = fill((176, 64, 44), 0.06, 22)
MUSTARD = fill((240, 196, 40), 0.04, 23, edge=False)
RICE = fill((246, 244, 236), 0.05, 24, spots=[((226, 222, 214), 0.25)])
NORI = fill((34, 44, 34), 0.12, 25)
WOOD = fill((224, 186, 130), 0.06, 26, spots=[((206, 166, 110), 0.2)])
KRAFT = fill((204, 160, 108), 0.07, 27)
WHITE_CARD = fill((244, 238, 226), 0.04, 28)
STICK = fill((176, 120, 70), 0.06, 29)
CHASHU = fill((196, 126, 100), 0.10, 30, spots=[((236, 190, 170), 0.2)])
EGG = fill((248, 244, 232), 0.03, 31)

def circle_cap(draw, alpha_out=0):
    """Круглая картинка на квадратной грани (пицца, рамен, суши): снаружи круга — прозрачно."""
    def p(a, x0, y0, w, h, f):
        cx, cy, r = (w - 1) / 2, (h - 1) / 2, min(w, h) / 2
        for y in range(h):
            for x in range(w):
                d = math.hypot(x - cx, y - cy) / r
                c = draw(x, y, w, h, d)
                if c is None: a[y0 + y, x0 + x] = (0, 0, 0, alpha_out)
                else: a[y0 + y, x0 + x] = (c[0], c[1], c[2], 255)
    return p

# ------------------------------------------------------------------ блюда
def taco():
    m = Model()
    m.box([3, 0, 7], [13, 1, 9], SHELL, name="shell_bottom")
    m.box([3, 0.6, 6.2], [13, 6.2, 7.0], SHELL, rot=("x", -22.5, [8, 0.6, 6.6]), name="shell_l")
    m.box([3, 0.6, 9.0], [13, 6.2, 9.8], SHELL, rot=("x", 22.5, [8, 0.6, 9.4]), name="shell_r")
    m.box([3.4, 1, 7.0], [12.6, 3.8, 9.0], MEAT, ("north", "south", "east", "west", "up"), name="meat")
    for i, (x, z, hh) in enumerate(((3.6, 6.6, 1.8), (5.8, 7.6, 2.2), (8.0, 6.4, 1.9), (10.2, 7.4, 2.3), (4.8, 8.6, 1.6), (9.4, 8.8, 1.8), (11.6, 8.2, 1.5))):
        m.box([x, 3.6, z], [x + 2.4, 3.6 + hh, z + 1.6], LETTUCE, name=f"lettuce{i}")
    for i, (x, z) in enumerate(((4.6, 7.4), (7.2, 8.4), (9.8, 7.0), (11.4, 8.0))):
        m.box([x, 5.2, z], [x + 1.2, 6.4, z + 1.2], TOMATO, name=f"tomato{i}")
    for i, (x, z) in enumerate(((6.0, 7.0), (8.6, 8.6), (10.8, 7.2))):
        m.box([x, 5.6, z], [x + 1.6, 5.9, z + 0.4], CHEESE, rot=("y", 22.5), name=f"cheese{i}")
    return m

PIZZAS = {
    "pepperoni": ((196, 52, 40), lambda x, y, w, h, d, s: (178, 40, 36) if hsh(x // 3, y // 3, s) > 0.72 and d < 0.75 else None),
    "margherita": ((90, 150, 60), lambda x, y, w, h, d, s: (70, 150, 60) if hsh(x // 2, y // 2, s) > 0.86 and d < 0.7 else
                   (250, 246, 226) if hsh(x // 3 + 9, y // 3, s) > 0.78 and d < 0.75 else None),
    "mushroom": ((140, 100, 70), lambda x, y, w, h, d, s: (190, 170, 150) if hsh(x // 2, y // 2, s) > 0.8 and d < 0.75 else
                 (150, 120, 96) if hsh(x // 2 + 3, y // 2 + 5, s) > 0.9 and d < 0.75 else None),
}

def pizza_face(kind):
    _, topping = PIZZAS[kind]
    def draw(x, y, w, h, d):
        if d > 1.0: return None
        if d > 0.86: return (214, 150, 76) if d < 0.95 else (178, 112, 52)          # корочка
        t = topping(x, y, w, h, d, 7)
        if t: return t
        n = hsh(x, y, 3)
        return (246, 206, 96) if n > 0.35 else (226, 96, 52) if n < 0.12 else (250, 220, 120)   # сыр и соус
    return circle_cap(draw)

def quarter(paint, qx, qy):
    """Четверть круглой картинки: рисуем целую 24x24 во временный массив и берём нужный угол."""
    def p(a, x0, y0, w, h, f):
        tmp = np.zeros((h * 2, w * 2, 4), np.float32)
        paint(tmp, 0, 0, w * 2, h * 2, f)
        a[y0:y0 + h, x0:x0 + w] = tmp[qy * h:(qy + 1) * h, qx * w:(qx + 1) * w]
    return p

def box_print(kind):
    col = PIZZAS[kind][0]
    def deco(a, x0, y0, w, h, f):
        tmp = np.zeros((h, w, 4), np.float32); tmp[:] = a[y0:y0 + h, x0:x0 + w]
        deco0(tmp, 0, 0, w, h, f)
        a[y0:y0 + h, x0:x0 + w] = tmp[::-1, ::-1] if f == "up" else tmp       # сверху — повернуть к смотрящему спереди
    def deco0(a, x0, y0, w, h, f):
        cx, cy = w // 2, h // 2
        for y in range(h):
            for x in range(w):
                d = math.hypot(x - cx + 0.5, y - cy + 0.5)
                if 7.5 < d < 9: a[y0 + y, x0 + x, :3] = col
        text(a, x0 + cx - 9, y0 + cy - 3, "PIZZA", (255, 250, 240))
        put(a, x0 + cx - 2, y0 + cy + 3, ["aaaaa", ".aba.", "..a.."], {"a": (230, 170, 80), "b": col})
    return deco

def pizza_models(kind):
    """Закрытая коробка и открытая с 4..0 кусками."""
    out = {}
    face = pizza_face(kind)
    def base(m):
        return m
    # закрытая
    m = Model()
    m.box([1, 0, 1], [15, 2.6, 15], {"north": KRAFT, "south": KRAFT, "east": KRAFT, "west": KRAFT, "up": over(KRAFT, box_print(kind)), "down": KRAFT})
    out["closed"] = m
    for n in range(5):
        m = Model()
        m.box([1, 0, 1], [15, 1.4, 15], {"north": KRAFT, "south": KRAFT, "east": KRAFT, "west": KRAFT, "up": WHITE_CARD, "down": KRAFT}, name="tray")
        m.box([1, 1.4, 14.4], [15, 15.4, 15], {"north": over(WHITE_CARD, lambda a, x0, y0, w, h, f: None), "south": over(KRAFT, box_print(kind)),
                                               "east": KRAFT, "west": KRAFT, "up": KRAFT}, name="lid")
        quads = [(2, 2, 0, 0), (8, 2, 1, 0), (2, 8, 0, 1), (8, 8, 1, 1)]
        for i in range(n):
            x, z, qx, qy = quads[i]
            m.box([x, 1.4, z], [x + 6, 2.2, z + 6], {"up": quarter(face, qx, qy), "north": fill((214, 150, 76), 0.06, 40),
                                                       "south": fill((214, 150, 76), 0.06, 40), "east": fill((214, 150, 76), 0.06, 40),
                                                       "west": fill((214, 150, 76), 0.06, 40)}, name=f"slice{i}")
        out[str(n)] = m
    return out

def shawarma():
    m = Model()
    def filling(a, x0, y0, w, h, f):
        for y in range(h):
            for x in range(w):
                r = hsh(x0 + x, y0 + y, 51)
                c = (150, 90, 52) if r < 0.4 else (110, 176, 64) if r < 0.6 else (206, 60, 50) if r < 0.72 else (236, 230, 220) if r < 0.82 else (190, 120, 160)
                a[y0 + y, x0 + x] = (*c, 255)
        for x in range(w): a[y0, x0 + x, :3] = (236, 208, 156); a[y0 + h - 1, x0 + x, :3] = (214, 180, 120)
    paper = over(WHITE_CARD, lambda a, x0, y0, w, h, f: [a.__setitem__((y0 + y, x0 + x), (70, 130, 190, 255))
                                                            for y in range(h) for x in range(w) if (x + y) % 6 == 0])
    m.octagon_x(2.5, 8, 5.0, 2.5, 12.6, LAVASH, end_e=filling, end_w=LAVASH, name="wrap")
    m.octagon_x(2.6, 8, 5.4, 2.3, 7.4, paper, end_w=WHITE_CARD, name="paper")
    for i, (y, z, c) in enumerate(((3.6, 7.0, LETTUCE), (2.0, 9.0, TOMATO), (3.0, 8.6, MEAT))):
        m.box([12.4, y, z], [13.4, y + 1.2, z + 1.2], c, name=f"bit{i}")
    return m

def burger():
    m = Model()
    m.octagon(8, 8, 9.0, 0, 1.6, BUN, cap_down=BUN, name="bun_bottom")
    m.octagon(8, 8, 9.6, 1.6, 3.0, PATTY, cap_up=PATTY, name="patty")
    m.box([3.6, 3.0, 3.6], [12.4, 3.4, 12.4], CHEESE, ("north", "south", "east", "west", "up"), rot=("y", 22.5), name="cheese")
    m.octagon(8, 8, 10.0, 3.4, 4.0, LETTUCE, cap_up=LETTUCE, name="lettuce")
    m.octagon(8, 8, 8.4, 4.0, 4.6, TOMATO, name="tomato")
    m.octagon(8, 8, 9.2, 4.6, 6.6, BUN_TOP, cap_up=BUN_TOP, name="bun_top")
    m.octagon(8, 8, 7.4, 6.6, 7.6, BUN_TOP, cap_up=BUN_TOP, name="bun_dome")
    m.octagon(8, 8, 4.6, 7.6, 8.2, BUN_TOP, cap_up=BUN_TOP, name="bun_cap")
    return m

def ramen():
    m = Model()
    def bowl_side(a, x0, y0, w, h, f):
        fill((248, 246, 240), 0.03, 60)(a, x0, y0, w, h, f)
        for x in range(w):                                                  # красный узор-меандр
            for y in range(h):
                if y in (1, h - 2): a[y0 + y, x0 + x, :3] = (200, 50, 50)
                elif 3 <= y <= h - 4 and ((x % 6 in (0, 1) and y % 2 == 1) or (y == 3 and x % 6 < 4) or (y == h - 4 and x % 6 > 1)):
                    a[y0 + y, x0 + x, :3] = (210, 60, 56)
    def broth(x, y, w, h, d):
        if d > 1: return None
        if d > 0.93: return (200, 50, 50)
        egg = math.hypot(x - w * 0.68, y - h * 0.36)
        if egg < w * 0.09: return (250, 190, 50)
        if egg < w * 0.15: return (250, 248, 240)
        nar = math.hypot(x - w * 0.3, y - h * 0.62)
        if nar < w * 0.1: return (240, 120, 150) if int(nar) % 2 else (250, 246, 246)
        if hsh(x // 2, y // 2, 61) > 0.86: return (120, 180, 70)
        return (240, 210, 130) if (x + y // 2) % 3 else (214, 170, 90)          # лапша в бульоне
    m.octagon(8, 8, 7.0, 0, 0.8, fill((236, 232, 224), 0.03, 62), cap_down=fill((236, 232, 224), 0.03, 62), name="foot")
    m.octagon(8, 8, 11.0, 0.8, 3.0, bowl_side, name="bowl_low")
    m.octagon(8, 8, 13.4, 3.0, 6.0, bowl_side, cap_up=fill((248, 246, 240), 0.03, 63), name="bowl")
    m.disc(8, 8, 13.4, 6.0, circle_cap(broth), name="broth")
    m.box([4.6, 6.0, 9.0], [7.6, 6.6, 11.4], CHASHU, ("north", "south", "east", "west", "up"), rot=("y", 22.5), name="chashu")
    for i, dz in enumerate((0, 1.0)):
        m.box([2.0, 6.4, 4.0 + dz], [14.5, 6.9, 4.5 + dz], STICK, rot=("y", -22.5, [8, 6.6, 6.0]), name=f"chopstick{i}")
    return m

def bucket():
    m = Model()
    def print_(a, x0, y0, w, h, f):
        fill((244, 236, 218), 0.04, 70)(a, x0, y0, w, h, f)
        for x in range(w):
            for y in range(int(h * 0.25), int(h * 0.62)): a[y0 + y, x0 + x, :3] = (232, 120, 40)
        if f in ("north", "south"):
            put(a, x0 + w // 2 - 3, y0 + int(h * 0.25) + 1, ["..aa..", ".abba.", "abbbba", ".bbbb.", "..cc.."],
                {"a": (210, 40, 40), "b": (255, 250, 240), "c": (250, 200, 60)})
    m.box([4.6, 0, 4.6], [11.4, 5, 11.4], print_, ("north", "south", "east", "west", "down"), name="bucket_low")
    m.box([4.2, 5, 4.2], [11.8, 8.4, 11.8], fill((244, 236, 218), 0.04, 71), ("north", "south", "east", "west", "up"), name="bucket_top")
    for i, (x, z, y, s) in enumerate(((4.8, 4.8, 8.4, 3.2), (8.2, 4.6, 8.6, 3.0), (5.2, 8.2, 8.5, 3.0), (8.4, 8.0, 8.3, 3.4), (6.6, 6.4, 9.6, 3.0))):
        m.box([x, y - 0.6, z], [x + s, y + 1.8, z + s * 0.9], CRISPY, rot=("y", 22.5 if i % 2 else -22.5), name=f"chicken{i}")
    return m

def fries():
    m = Model()
    def carton(a, x0, y0, w, h, f):
        fill((214, 50, 44), 0.04, 80)(a, x0, y0, w, h, f)
        if f in ("north", "south"):
            for x in range(w): a[y0 + 1, x0 + x, :3] = (250, 206, 60); a[y0 + h - 2, x0 + x, :3] = (250, 206, 60)
            put(a, x0 + w // 2 - 3, y0 + h // 2 - 2, ["a.a.a.", "a.a.a.", "aaaaa.", ".aaa.."], {"a": (250, 210, 70)})
    m.box([5, 0, 6.2], [11, 6, 9.8], carton, name="carton")
    m.box([5, 6, 6.2], [11, 7.2, 6.8], carton, ("north", "south", "east", "west", "up"), name="carton_lip")
    for i in range(12):
        x = 5.3 + (i % 6) * 0.9; z = 6.9 + (i // 6) * 1.2
        hh = 3.4 + hsh(i, 1, 81) * 2.6
        m.box([x, 4.5, z], [x + 0.8, 4.5 + hh, z + 0.8], FRY, ("north", "south", "east", "west", "up"),
              rot=("z", (-22.5 if i % 3 == 0 else 22.5) if i % 4 == 1 else 0, [x + 0.4, 4.5, z + 0.4]) if i % 4 == 1 else None, name=f"fry{i}")
    return m

def nuggets():
    m = Model()
    def box_print_(a, x0, y0, w, h, f):
        fill((246, 240, 228), 0.04, 90)(a, x0, y0, w, h, f)
        for y in range(h):
            for x in range(int(w * 0.36), int(w * 0.64)): a[y0 + y, x0 + x, :3] = (236, 130, 40)
    def inside(a, x0, y0, w, h, f):
        CRISPY(a, x0, y0, w, h, f)
    m.box([3.5, 0, 5], [12.5, 3, 11], {"north": box_print_, "south": box_print_, "east": box_print_, "west": box_print_, "up": inside, "down": box_print_}, name="box")
    m.box([3.5, 3, 11], [12.5, 8, 11.4], {"north": fill((246, 240, 228), 0.04, 91), "south": box_print_, "east": box_print_, "west": box_print_, "up": box_print_}, name="lid")
    for i, (x, z) in enumerate(((4.4, 6.0), (7.0, 5.6), (9.6, 6.2), (5.4, 8.4), (8.4, 8.6))):
        m.box([x, 3, z], [x + 2.2, 3.8, z + 1.7], CRISPY, rot=("y", 22.5 if i % 2 else -22.5), name=f"nugget{i}")
    return m

def sandwich():
    m = Model()
    L = 10
    def tri(base):
        def p(a, x0, y0, w, h, f):
            base(a, x0, y0, w, h, f)
            for y in range(h):
                for x in range(w):
                    if x + y > w - 1: a[y0 + y, x0 + x] = 0
                    elif f == "up" and (x - y) % 5 == 0: a[y0 + y, x0 + x, :3] *= 0.72        # полоски гриля
        return p
    BREAD = fill((236, 196, 140), 0.06, 100, spots=[((210, 160, 100), 0.15)])
    CRUST = fill((196, 136, 70), 0.06, 101)
    FILL_SIDE = layered([(0.35, (112, 178, 64), 0.15), (0.35, (236, 170, 160), 0.06), (0.30, (210, 60, 46), 0.08)], 102)
    for (y0, y1, side, name) in ((0, 1.4, CRUST, "bread_bottom"), (1.4, 3.0, FILL_SIDE, "filling"), (3.0, 4.4, CRUST, "bread_top")):
        p = {"north": side, "west": side}
        if name == "bread_top": p["up"] = tri(BREAD)
        m.box([3, y0, 3], [3 + L, y1, 3 + L], p, tuple(p.keys()), name=name)
    cut = layered([(0.32, (236, 200, 150), 0.08), (0.12, (112, 178, 64), 0.15), (0.12, (236, 170, 160), 0.06), (0.12, (210, 60, 46), 0.08), (0.32, (236, 200, 150), 0.08)], 103)
    m.box([8 - L * 0.7071, 0, 7.95], [8 + L * 0.7071, 4.4, 8.05], {"south": cut}, ("south",), rot=("y", 45, [8, 2.2, 8]), name="cut")
    return m

def hotdog():
    m = Model()
    m.box([2.5, 0, 5.8], [13.5, 2.4, 10.2], BUN, ("north", "south", "east", "west", "up", "down"), name="bun")
    m.box([2.8, 2.4, 5.8], [13.2, 3.8, 6.9], BUN, ("north", "south", "east", "west", "up"), name="bun_l")
    m.box([2.8, 2.4, 9.1], [13.2, 3.8, 10.2], BUN, ("north", "south", "east", "west", "up"), name="bun_r")
    m.octagon_x(3.4, 8, 2.6, 1.8, 14.2, SAUSAGE, end_e=SAUSAGE, end_w=SAUSAGE, name="sausage")
    for i in range(6):
        x = 3.2 + i * 1.75
        m.box([x, 4.6, 7.6], [x + 2.0, 4.9, 8.4], MUSTARD, ("north", "south", "east", "west", "up"), rot=("y", 22.5 if i % 2 else -22.5), name=f"mustard{i}")
    return m

def sushi():
    m = Model()
    m.box([1.5, 0, 3.5], [14.5, 1.2, 12.5], WOOD, name="board")
    def maki_top(x, y, w, h, d):
        if d > 1: return None
        if d < 0.34: return (140, 200, 90)
        return (246, 244, 236) if hsh(x, y, 111) > 0.2 else (226, 222, 214)
    for i, (x, z) in enumerate(((3.6, 5.6), (6.6, 5.6), (3.6, 8.6), (6.6, 8.6))):
        m.octagon(x, z, 2.8, 1.2, 3.4, NORI, cap_up=RICE, name=f"maki{i}")
        m.box([x - 0.5, 3.41, z - 0.5], [x + 0.5, 3.6, z + 0.5], fill((140, 200, 90), 0.08, 115), ("north", "south", "east", "west", "up"), name=f"maki_fill{i}")
    SALMON = fill((246, 140, 90), 0.05, 112, spots=[((252, 210, 190), 0.28)])
    TUNA = fill((214, 70, 90), 0.06, 113)
    TAMAGO = fill((248, 214, 90), 0.04, 114)
    for i, (x, z, fish) in enumerate(((9.0, 4.4, SALMON), (11.6, 4.4, TUNA), (9.0, 8.4, SALMON), (11.6, 8.4, TAMAGO))):
        m.box([x, 1.2, z], [x + 2.0, 2.6, z + 3.0], RICE, ("north", "south", "east", "west", "up"), name=f"rice{i}")
        m.box([x - 0.2, 2.6, z - 0.2], [x + 2.2, 3.3, z + 3.2], fish, ("north", "south", "east", "west", "up"), name=f"fish{i}")
        if fish is TAMAGO: m.box([x - 0.3, 1.2, z + 1.2], [x + 2.3, 3.5, z + 1.8], NORI, ("north", "south", "east", "west", "up"), name="band")
    return m

FOODS = {
    # имя: (модель, en, ru, сытость, насыщение, остаётся)
    "taco": (taco, "Taco", "Тако", 6, 0.6, "none"),
    "shawarma": (shawarma, "Shawarma", "Шаурма", 8, 0.8, "none"),
    "burger": (burger, "Burger", "Бургер", 8, 0.8, "none"),
    "ramen": (ramen, "Ramen", "Рамен", 7, 0.7, "bowl"),
    "chicken_bucket": (bucket, "Crispy Hen Bucket", "Ведёрко «Хрусть-курочка»", 10, 0.8, "none"),
    "fries": (fries, "Fries", "Картошка фри", 4, 0.4, "none"),
    "nuggets": (nuggets, "Nuggets", "Наггетсы", 5, 0.5, "none"),
    "sandwich": (sandwich, "Sandwich", "Сэндвич", 6, 0.6, "none"),
    "hotdog": (hotdog, "Hot Dog", "Хот-дог", 6, 0.6, "none"),
    "sushi_set": (sushi, "Sushi Set", "Сет суши", 8, 0.8, "none"),
}
PIZZA_NAMES = {"pepperoni": ("Pepperoni", "пепперони"), "margherita": ("Margherita", "маргарита"), "mushroom": ("Mushroom", "грибная")}

DISPLAY = {
    "gui": {"rotation": [30, 210, 0], "translation": [0, 0.5, 0], "scale": [0.72, 0.72, 0.72]},
    "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [-90, 0, 0], "translation": [0, 0, -2], "scale": [0.8, 0.8, 0.8]},
    "head": {"translation": [0, 8, 0], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [70, 200, 0], "translation": [0, 3, 1.5], "scale": [0.45, 0.45, 0.45]},
    "thirdperson_lefthand": {"rotation": [70, 160, 0], "translation": [0, 3, 1.5], "scale": [0.45, 0.45, 0.45]},
    "firstperson_righthand": {"rotation": [0, 200, 10], "translation": [1, 3, 0], "scale": [0.55, 0.55, 0.55]},
    "firstperson_lefthand": {"rotation": [0, 160, -10], "translation": [1, 3, 0], "scale": [0.55, 0.55, 0.55]},
}

def write_model(name, m, display=True):
    m.image().save(f"{A_}/textures/block/{name}.png")
    j = {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": "minecraft:cutout",
         "textures": {"t": f"{MOD}:block/{name}", "particle": f"{MOD}:block/{name}"}, "elements": m.els}
    if display: j["display"] = DISPLAY
    json.dump(j, open(f"{A_}/models/block/{name}.json", "w"), separators=(",", ":"))
    return sum(len(e["faces"]) for e in m.els)

ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
for d in ("textures/block", "textures/item", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
os.makedirs(f"{D_}/loot_table/blocks", exist_ok=True)
lang = {"en_us": {}, "ru_ru": {}}
specs = []
quads = 0
for name, (fn, en, ru, nut, sat, leaves) in FOODS.items():
    m = fn()
    quads += write_model(name, m)
    json.dump({"variants": {f"facing={f}": ({"model": f"{MOD}:block/{name}", "y": r} if r else {"model": f"{MOD}:block/{name}"}) for f, r in ROT.items()}},
              open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/{name}"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
    json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}]}]},
              open(f"{D_}/loot_table/blocks/{name}.json", "w"), indent=2)
    lang["en_us"][f"block.{MOD}.{name}"] = en; lang["ru_ru"][f"block.{MOD}.{name}"] = ru
    specs.append((name, "food", nut, sat, leaves, m.bbox()))

def slice_icon(kind):
    face = pizza_face(kind)
    tmp = np.zeros((32, 32, 4), np.float32)
    face(tmp, 0, 0, 32, 32, "up")
    out = np.zeros((32, 32, 4), np.float32)
    for y in range(32):                                                     # треугольный кусок: вершина внизу
        for x in range(32):
            if y >= 3 and abs(x - 15.5) <= (30 - y) * 0.5 and y <= 29:
                out[y, x] = tmp[min(31, y // 2 + 2), x] if y > 6 else (214, 150, 76, 255)
            if y in (3, 4) and abs(x - 15.5) <= (30 - y) * 0.5: out[y, x] = (196, 132, 60, 255)
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA")

for kind, (en, ru) in PIZZA_NAMES.items():
    name = f"pizza_{kind}"
    ms = pizza_models(kind)
    variants = {}
    for key, m in ms.items():
        mname = f"{name}_{key}"
        quads += write_model(mname, m, key == "closed")
    # одна текстура на все состояния коробки: модели используют свои листы
    for f, r in ROT.items():
        v = {"model": f"{MOD}:block/{name}_closed"}
        if r: v["y"] = r
        variants[f"facing={f},open=false"] = v
        for n in range(5):
            v = {"model": f"{MOD}:block/{name}_{n}"}
            if r: v["y"] = r
            variants[f"facing={f},open=true,slices={n}"] = v
    json.dump({"variants": variants}, open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/{name}_closed"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
    slice_icon(kind).save(f"{A_}/textures/item/{name}_slice.png")
    json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{name}_slice"}}, open(f"{A_}/models/item/{name}_slice.json", "w"), indent=2)
    json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}],
               "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{name}", "properties": {"open": "false"}}]}]},
              open(f"{D_}/loot_table/blocks/{name}.json", "w"), indent=2)
    lang["en_us"][f"block.{MOD}.{name}"] = f"{en} Pizza Box"; lang["ru_ru"][f"block.{MOD}.{name}"] = f"Пицца {ru} в коробке"
    lang["en_us"][f"item.{MOD}.{name}_slice"] = f"{en} Pizza Slice"; lang["ru_ru"][f"item.{MOD}.{name}_slice"] = f"Кусок пиццы ({ru})"
    specs.append((name, "pizza", 4, 0.5, "none", [1, 0, 1, 15, 2.6, 15]))

lang["en_us"].update({"tooltip.perekus.food": "Right-click: eat · Shift+right-click a block: put down · empty hand: pick up",
                      "tooltip.perekus.pizza": "Place it · right-click: open, then take slices · Shift: close a full box"})
lang["ru_ru"].update({"tooltip.perekus.food": "ПКМ — съесть · Shift+ПКМ по блоку — поставить · пустой рукой — забрать",
                      "tooltip.perekus.pizza": "Поставь · ПКМ — открыть, дальше брать по куску · Shift — закрыть полную"})
for lg, d in lang.items():
    lp = f"{A_}/lang/{lg}.json"
    cur = json.load(open(lp, encoding="utf-8")) if os.path.exists(lp) else {}
    cur.update(d)
    json.dump(cur, open(lp, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
J = f"{root}/src/main/java/com/perekus/gen"
os.makedirs(J, exist_ok=True)
with open(f"{J}/FoodList.java", "w") as f:
    f.write("// GENERATED by perekus/tools/gen_food.py — do not edit by hand.\npackage com.perekus.gen;\n\nimport java.util.List;\n\n")
    f.write("public final class FoodList {\n    private FoodList() {}\n\n")
    f.write("    /** kind: food или pizza; leaves: none, bowl; box: хитбокс для стороны north (x0 y0 z0 x1 y1 z1). */\n")
    f.write("    public record Food(String name, String kind, int nutrition, float saturation, String leaves, double[] box) {}\n\n")
    f.write("    public static final List<Food> FOODS = List.of(\n")
    f.write(",\n".join(f'            new Food("{n}", "{k}", {nu}, {sa}F, "{lv}", new double[] {{{", ".join(str(v) for v in bb)}}})' for n, k, nu, sa, lv, bb in specs))
    f.write(");\n}\n")
print("foods:", len(specs), "quads:", quads)
