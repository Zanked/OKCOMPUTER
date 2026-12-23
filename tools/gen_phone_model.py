"""Телефон — тонкая лоуполи-раскладушка: срезанные грани, металлические клавиши с подсветкой в щелях, клин-подбородок,
снаружи тёмное стекло с часами, камерой и лампочками. Пишет models/phone/phone.mesh и textures/item/phone_<цвет>.png.

usage: python3 tools/gen_phone_model.py <project-root>

Строим в удобных единицах: ширина 30, корпус лежит лицом вверх (Z), низ корпуса — Y = 0, шарнир — Y = HB. Крышка строится
разложенной «в линию» (Y от HB вверх, экран вверх). При записи всё переводится в координаты PhoneMesh.java: X вправо,
Y к шарниру, Z к лицу, телефон закрыт. Те же числа (экран, часы, лампочки) стоят в PhoneMesh.java — менять вместе.
"""
import math, struct, sys
import numpy as np
from PIL import Image
W, HB, HL, PZ = 30.0, 50.0, 43.8, 3.7                 # ширина, корпус, крышка, высота оси шарнира
K, OY, OZ = 0.56 / 30, 0.48, 0.0                      # масштаб модели и где в ней шарнир
SW, SH, S0 = 24.0, 24.0 * 160 / 124, 7.3              # дисплей: размер и отступ от шарнира
INK, WHITE, GREEN, RED = (48, 44, 62), (255, 255, 255), (104, 204, 122), (240, 104, 104)
PAL = {
    "sakura": dict(body=(243, 158, 194), lid=(248, 182, 210), b1=(246, 118, 176), b2=(126, 216, 240)),
    "sky": dict(body=(126, 182, 242), lid=(152, 204, 246), b1=(92, 150, 244), b2=(252, 150, 190)),
    "honey": dict(body=(246, 190, 66), lid=(250, 210, 104), b1=(247, 132, 92), b2=(120, 214, 238)),
    "cream": dict(body=(236, 198, 154), lid=(243, 214, 178), b1=(246, 150, 130), b2=(136, 224, 170)),
}
mix = lambda a, b, t: tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
lit = lambda c, t: mix(c, WHITE, t)
tone = lambda c, k: tuple(v * k for v in c)
STEEL = (208, 212, 226)
# материал -> цвет для расцветки; «_e» — та же деталь на срезанной грани (ловит свет)
MAT = {
    "body": lambda V: V["body"], "body_e": lambda V: lit(V["body"], .38), "body_d": lambda V: tone(V["body"], .8),
    "lid": lambda V: V["lid"], "lid_e": lambda V: lit(V["lid"], .45), "lid_d": lambda V: tone(V["lid"], .84),
    "plate": lambda V: lit(V["body"], .2), "plate_e": lambda V: lit(V["body"], .5),
    "steel": lambda V: STEEL, "steel_e": lambda V: lit(STEEL, .6), "steel_d": lambda V: tone(STEEL, .72),
    "key": lambda V: mix(STEEL, V["body"], .22), "key_e": lambda V: lit(mix(STEEL, V["body"], .22), .6), "key_d": lambda V: tone(mix(STEEL, V["body"], .3), .8),
    "ok": lambda V: V["b1"], "ok_e": lambda V: lit(V["b1"], .45), "call": lambda V: GREEN, "call_e": lambda V: lit(GREEN, .4),
    "end": lambda V: RED, "end_e": lambda V: lit(RED, .4), "ink": lambda V: INK, "glass": lambda V: (26, 24, 35), "glass_e": lambda V: (62, 58, 80),
    "shine": lambda V: (44, 41, 58), "lens": lambda V: (58, 70, 140), "lens_e": lambda V: (170, 206, 255), "black": lambda V: (42, 40, 52), "white": lambda V: WHITE,
    "glow": lambda V: lit(V["b2"], .3), "lamp1": lambda V: (255, 112, 170), "lamp2": lambda V: (255, 190, 84), "lamp3": lambda V: (120, 230, 140), "home": lambda V: (150, 146, 170),
}
GLYPH = {"1": (".#.", "##.", ".#.", ".#.", "###"), "2": ("##.", "..#", ".#.", "#..", "###"), "3": ("##.", "..#", ".#.", "..#", "##."),
         "4": ("#.#", "#.#", "###", "..#", "..#"), "5": ("###", "#..", "##.", "..#", "##."), "6": (".##", "#..", "###", "#.#", "###"),
         "7": ("###", "..#", ".#.", ".#.", ".#."), "8": ("###", "#.#", "###", "#.#", "###"), "9": ("###", "#.#", "###", "..#", "##."),
         "0": ("###", "#.#", "#.#", "#.#", "###"), "*": ("...", "#.#", ".#.", "#.#", "..."), "#": ("#.#", "###", "#.#", "###", "#.#"), ":": (".", "#", ".", "#", ".")}
CALL = ("##....", "###...", "##....", ".##.##", "..####", "...##.")
HANG = (".#####.", "#######", "##...##")
S = 128                                                # сторона атласа
CELL = {n: (i % 16 * 4, i // 16 * 4) for i, n in enumerate(MAT)}              # образцы цвета 4x4
PIC = {}                                               # рисунки: имя -> (x, y, w, h, строки, цвет)
def pic_at(name, x, y, rows, col): PIC[name] = (x, y, len(rows[0]), len(rows), rows, col)
for i, c in enumerate("0123456789:"): pic_at("c" + c, i * 4, 16, GLYPH[c], WHITE)       # часы: Java берёт их по этим местам
for i, c in enumerate("1234567890*#"): pic_at("k" + c, i * 4, 24, GLYPH[c], INK)
pic_at("call", 0, 32, CALL, WHITE); pic_at("hang", 8, 32, HANG, WHITE)

# ------------------------------------------------------------------ геометрия
TRIS = []                                              # (часть, 3 точки, 3 uv)
PART, MTX = "Base", [np.eye(4)]
def uv_of(m): return ((CELL[m][0] + 2) / S, (CELL[m][1] + 2) / S)
def tri(a, b, c, m, uv=None):
    M = MTX[-1]
    TRIS.append((PART, [tuple(M[:3, :3] @ np.array(p, float) + M[:3, 3]) for p in (a, b, c)], uv or [uv_of(m)] * 3))
def quad(a, b, c, d, m, uv=None):
    tri(a, b, c, m, uv and [uv[0], uv[1], uv[2]]); tri(a, c, d, m, uv and [uv[0], uv[2], uv[3]])
def rrect(x, y, w, h, r, n=2):
    r = min(r, w / 2 - 1e-3, h / 2 - 1e-3); o = []
    for (cx, cy, a0) in ((x + w - r, y + h - r, 0), (x + r, y + h - r, 90), (x + r, y + r, 180), (x + w - r, y + r, 270)):
        for i in range(n + 1): a = math.radians(a0 + 90 * i / n); o.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return o
def circ(x, y, r, n): return [(x + r * math.cos(2 * math.pi * (i + .5) / n), y + r * math.sin(2 * math.pi * (i + .5) / n)) for i in range(n)]
def loft(rings, mats, top=None, bottom=None):
    """Стенки между контурами (снизу вверх) и крышки."""
    n = len(rings[0][0])
    for i in range(len(rings) - 1):
        (a, za), (b, zb) = rings[i], rings[i + 1]
        for j in range(n):
            k = (j + 1) % n; quad((*a[j], za), (*a[k], za), (*b[k], zb), (*b[j], zb), mats[i] if isinstance(mats, (list, tuple)) else mats)
    for m, (o, z), up in ((bottom, rings[0], 0), (top, rings[-1], 1)):
        if m:
            for j in range(1, n - 1): tri((*o[0], z), (*o[j if up else j + 1], z), (*o[j + 1 if up else j], z), m)
def slab(x, y, w, h, r, prof, mats, top=None, bottom=None, n=2):
    loft([(rrect(x + i, y + i, w - 2 * i, h - 2 * i, max(.05, r - i * .7), n), z) for i, z in prof], mats, top, bottom)
def disc(x, y, prof, mats, top=None, n=12): loft([(circ(x, y, r, n), z) for r, z in prof], mats, top)
def pic(name, cx, cy, px, z):
    x, y, w, h = PIC[name][:4]; a, b = w * px / 2, h * px / 2; u0, v0, u1, v1 = x / S, y / S, (x + w) / S, (y + h) / S
    quad((cx - a, cy - b, z), (cx + a, cy - b, z), (cx + a, cy + b, z), (cx - a, cy + b, z), None, [(u0, v1), (u1, v1), (u1, v0), (u0, v0)])
def tube(x0, x1, y, z, r, side, edge, cap, n=10, bev=.45):
    prof = [(x0, r - bev), (x0 + bev, r), (x1 - bev, r), (x1, r - bev)]
    ring = [[(px, y + q * math.cos(2 * math.pi * (i + .5) / n), z + q * math.sin(2 * math.pi * (i + .5) / n)) for i in range(n)] for px, q in prof]
    for i in range(3):
        for j in range(n): k = (j + 1) % n; quad(ring[i][j], ring[i][k], ring[i + 1][k], ring[i + 1][j], side if i == 1 else edge)
    for j in range(1, n - 1): tri(ring[0][0], ring[0][j + 1], ring[0][j], cap); tri(ring[3][0], ring[3][j], ring[3][j + 1], cap)
def pear(cx, cy, z, k):
    p = [(0, -3), (1.9, -2.5), (2.6, -1.1), (2.1, .4), (1.2, 1.5), (.9, 2.5), (0, 2.9), (-.9, 2.5), (-1.2, 1.5), (-2.1, .4), (-2.6, -1.1), (-1.9, -2.5)]
    loft([([(cx + x * k, cy + y * k) for x, y in p], z), ([(cx + x * k * .84, cy + y * k * .87) for x, y in p], z + .35)], "steel_e", "steel")
    q = [(.2, 3.1), (1.3, 3.3), (2, 4.4), (.9, 4.3)]; loft([([(cx + x * k, cy + y * k) for x, y in q], z), ([(cx + x * k, cy + y * k) for x, y in q], z + .25)], "steel_e", "steel_e")
class at:
    def __init__(s, M): s.M = np.array(M, float)
    def __enter__(s): MTX.append(MTX[-1] @ s.M)
    def __exit__(s, *a): MTX.pop()
BACK = [[-1, 0, 0, W], [0, 1, 0, 0], [0, 0, -1, 0], [0, 0, 0, 1]]              # спинка корпуса
OUT = [[1, 0, 0, 0], [0, -1, 0, HB + HL], [0, 0, -1, .1], [0, 0, 0, 1]]         # крышка снаружи: низ — дальний от шарнира край

# --- корпус: бока, рамка вокруг клавиатуры, утопленная панель со светом
o, z = (lambda i, r: rrect(i, i, W - 2 * i, HB - .6 - 2 * i, r)), 3.6
loft([(o(1.2, 2.4), 0), (o(0, 3.4), 1.1), (o(0, 3.4), 2.7), (o(.7, 2.9), z)], ["body_e", "body", "body_e"], None, "body")
KX, KY, KW, KH = 1.3, 7.0, W - 2.6, HB - 10.6
hole = rrect(KX, KY, KW, KH, 1.5); loft([(o(.7, 2.9), z), (hole, z), (hole, 2.7)], ["body", "body_d"])
PART = "Glow"; loft([(hole, 2.7), (hole, 2.7001)], "glow", "glow"); PART = "Base"
loft([(rrect(.7, .5, W - 1.4, 5.5, 2.4), 3.5), (rrect(1.2, 1, W - 2.4, 4.1, 2), 5.3)], "body_e", "body")   # клин-подбородок
slab(10.5, 2.2, 9, 1.6, .75, [(0, 5.3), (.2, 5.6)], "steel_e", "steel", n=1)
def key(x, y, w, h, m, r=.9, top=3.65): slab(x, y, w, h, r, [(0, 2.7), (.05, top - .3), (.45, top)], ["key_d" if m == "key" else m, m + "_e"], m, n=1)
for i, c in enumerate("123456789*0#"):
    x, y = 1.6 + i % 3 * 9.1, 27.9 - i // 3 * 6.75
    key(x, y, 8.6, 6.25, "key"); pic("k" + c, x + 4.3, y + 3.1, .78, 3.68)
disc(15, 40.7, [(5, 2.7), (4.95, 3.5), (4.5, 3.8), (2.9, 3.7), (2.75, 3.1)], ["key_d", "key_e", "key", "key_d"], "glow", 16)
slab(13, 38.7, 4, 4, 1.1, [(0, 3), (.05, 3.75), (.5, 4)], ["ok", "ok_e"], "ok", n=1)
for x in (1.6, 20.6):
    key(x, 41.4, 7.8, 3.6, "key", 1); quad((x + 2.6, 42.95, 3.68), (x + 5.2, 42.95, 3.68), (x + 5.2, 43.45, 3.68), (x + 2.6, 43.45, 3.68), "ink")
key(1.6, 35.5, 7.8, 5.4, "call", 1); pic("call", 5.5, 38.2, .56, 3.68); key(20.6, 35.5, 7.8, 5.4, "end", 1); pic("hang", 24.5, 38.2, .56, 3.68)
with at(BACK):
    slab(3, 11, 24, 30, 2, [(0, 0), (.5, .35)], "plate_e", "plate"); pear(15, 26, .35, 1.2)
    slab(9, 6, 12, 1, .4, [(0, 0), (.1, .06)], "black", "black", n=1)
for x0, x1 in ((.6, 6.6), (23.4, 29.4)): tube(x0, x1, HB, PZ, 2.4, "steel", "steel_e", "steel_d")
# --- крышка: внутри — стекло почти до краёв, снаружи — окошко, камера, лампочки
PART = "Lid"
q = lambda i, r: rrect(i, HB + .6 + i, W - 2 * i, HL - .6 - 2 * i, r)
loft([(q(1.4, 2.4), .1), (q(0, 3.6), 1.2), (q(0, 3.6), 2.8), (q(.5, 3.2), 3.4)], ["lid_e", "lid", "lid_e"], None, "lid")
g0, g1 = rrect(1.2, HB + 3.2, W - 2.4, HL - 4.4, 2.6), rrect(1.5, HB + 3.5, W - 3, HL - 5, 2.4)
loft([(q(.5, 3.2), 3.4), (g0, 3.4), (g1, 3.52)], ["lid", "glass_e"], "glass")
slab(10.5, HB + HL - 3.9, 9, .8, .35, [(0, 3.5), (.12, 3.62)], "steel_d", "steel", n=1)                # динамик
slab(12.6, HB + 4.35, 4.8, 1.9, .9, [(0, 3.5), (.12, 3.6)], "home", "home", n=2); slab(12.95, HB + 4.7, 4.1, 1.2, .55, [(0, 3.6), (.01, 3.61)], "glass", "glass", n=2)   # «Домой»
tube(6.9, 23.1, HB, PZ, 2.3, "lid", "lid_e", "lid_d")
with at(OUT):
    slab(2.6, 16.6, 24.8, 20.6, 2.4, [(0, 0), (.3, .3)], "glass_e", "glass")
    quad((19.6, 36.7, .32), (23.4, 36.7, .32), (14.2, 26, .32), (10.4, 26, .32), "shine"); quad((24.4, 36.7, .32), (25.6, 36.7, .32), (16.4, 26, .32), (15.2, 26, .32), "shine")
    disc(22.6, 21.6, [(3, .25), (2.9, .8), (2.35, 1.1), (1.9, .8)], ["steel", "steel_e", "steel_d"], "black"); disc(22.6, 21.6, [(1.2, .8), (.8, 1.05)], "lens", "lens", 8)
    quad((21.9, 22, 1.08), (22.5, 22, 1.08), (22.5, 22.6, 1.08), (21.9, 22.6, 1.08), "lens_e")
    slab(2.6, 13.9, 24.8, 1.1, .4, [(0, 0), (.15, .25)], "steel_e", "steel", n=1); pear(15, 7, 0, .95)
# погасший дисплей: стекло с бликом
PART = "Screen"
x0, x1, y0, y1 = (W - SW) / 2, (W + SW) / 2, HB + S0, HB + S0 + SH
quad((x0, y0, 3.56), (x1, y0, 3.56), (x1, y1, 3.56), (x0, y1, 3.56), "glass")
quad((x0 + 3, y1 - 17, 3.57), (x0 + 3, y1 - 21, 3.57), (x0 + 16, y1 - 2, 3.57), (x0 + 12.6, y1 - 2, 3.57), "shine")

# ------------------------------------------------------------------ в координаты игры, запечённое затенение, запись
def place(part, p):
    x, y, z = p
    if part in ("Lid", "Screen"): y, z = 2 * HB - y, 2 * PZ - z                 # закрыли крышку
    return ((x - W / 2) * K, (y - HB) * K + OY, (z - PZ) * K + OZ)
def shade(part):
    """Насколько вершина открыта свету: лучи по полусфере до других деталей той же половины. 0.62…1."""
    own = ("Base", "Glow") if part in ("Base", "Glow") else ("Lid",)
    T = np.array([t[1] for t in TRIS if t[0] in own]); a, e1, e2 = T[:, 0], T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]
    rs = np.random.RandomState(7).normal(size=(72, 3)); rs /= np.linalg.norm(rs, axis=1, keepdims=True); cache = {}
    def f(p, n, c):
        k = tuple(np.round((*p, *n), 2))
        if k in cache: return cache[k]
        o = np.array(p) + (np.array(c) - p) * .06 + np.array(n) * .03; d = rs + n; d /= np.linalg.norm(d, axis=1, keepdims=True)
        h = np.cross(d[:, None], e2[None]); D = (h * e1).sum(2); D = np.where(abs(D) < 1e-9, 1e-9, D); s = o - a
        u = (h * s).sum(2) / D; q = np.cross(s, e1); v = (d @ q.T) / D; t = (e2 * q).sum(1) / D
        hit = ((u >= 0) & (v >= 0) & (u + v <= 1) & (t > 1e-3) & (t < 9)).any(1).mean(); cache[k] = 1 - .42 * hit; return cache[k]
    return f
if __name__ == "__main__":
    A = f"{sys.argv[1]}/src/main/resources/assets/retrotech"
    for var, V in PAL.items():
        im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        for n, (x, y) in CELL.items(): im.paste(tuple(int(round(v)) for v in MAT[n](V)) + (255,), (x, y, x + 4, y + 4))
        for x, y, w, h, rows, col in PIC.values():
            for j, r in enumerate(rows):
                for i, c in enumerate(r):
                    if c == "#": im.putpixel((x + i, y + j), (*col, 255))
        im.save(f"{A}/textures/item/phone_{var}.png")
    with open(f"{A}/models/phone/phone.mesh", "wb") as f:
        f.write(b"RTPH" + struct.pack("<i", 2)); total = []
        for part in ("Base", "Glow", "Lid", "Screen"):
            ts = [t for t in TRIS if t[0] == part]; f.write(struct.pack("<i", len(ts))); total.append(f"{part} {len(ts)}"); sh = shade(part)
            for _, p, uv in ts:
                q = [place(part, v) for v in p]; n = np.cross(np.subtract(q[1], q[0]), np.subtract(q[2], q[0])); n = n / (np.linalg.norm(n) + 1e-12)
                m = np.cross(np.subtract(p[1], p[0]), np.subtract(p[2], p[0])); m = m / (np.linalg.norm(m) + 1e-12); c = np.mean(p, 0)
                for i in range(3): f.write(struct.pack("<9f", *q[i], *uv[i], *n, 1.0 if part == "Glow" else sh(p[i], m, c)))
    y = lambda v: OY - v * K
    print("phone:", ", ".join(total))
    print(f"PhoneMesh.java: SX = {SW / 2 * K:.4f}, SY_TOP = {y(S0 + SH):.4f}, SY_BOTTOM = {y(S0):.4f}, SZ = {(PZ - 3.57) * K:.4f}; домой y {y(6.6):.3f}…{y(4):.3f}")
