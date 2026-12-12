"""RetroTech computer — 64px/block (4px per model unit), 64x64 textures. Original procedural pixel art."""
import json, math, os, random, sys
from PIL import Image

OUT = sys.argv[1]
MOD = "retrotech"
A_ = f"{OUT}/src/main/resources/assets/{MOD}"
for d in ("textures/block", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
D = 4          # px per model unit
S = 64         # sheet size

def clamp(v): return max(0, min(255, int(round(v))))
def mul(c, k): return tuple(clamp(v * k) for v in c[:3])
def mix(a, b, t): return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3))
WHITE = (255, 255, 255); BLACK = (0, 0, 0)
PAL = {"SH": (58, 44, 92), "LT": (255, 251, 238)}   # per-theme shadow / light (set in set_theme)
def set_theme(V):
    PAL["SH"] = mix(mix(V["accent"], (40, 30, 80), 0.6), BLACK, 0.25)
    PAL["LT"] = mix((255, 252, 240), V["base"], 0.15)
def shade(c, k):
    """designer shading: darker tones drift to a cool theme shadow, lighter ones to warm light"""
    if k < 1: return mix(c, PAL["SH"], min(1, (1 - k) * 1.35))
    return mix(c, PAL["LT"], min(1, (k - 1) * 1.6))

class Noise:
    def __init__(self, seed, cell=6):
        r = random.Random(seed); self.g = [[r.uniform(-1, 1) for _ in range(24)] for _ in range(24)]; self.c = cell
    def __call__(self, x, y):
        fx, fy = x / self.c, y / self.c; ix, iy = int(fx), int(fy); tx, ty = fx - ix, fy - iy
        tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty); g = self.g
        a = g[iy % 24][ix % 24] * (1 - tx) + g[iy % 24][(ix + 1) % 24] * tx
        b = g[(iy + 1) % 24][ix % 24] * (1 - tx) + g[(iy + 1) % 24][(ix + 1) % 24] * tx
        return a * (1 - ty) + b * ty

class Tex:
    def __init__(self, seed=0):
        self.img = Image.new("RGBA", (S, S), (0, 0, 0, 255)); self.n = Noise(seed); self.n2 = Noise(seed + 7, 2.5)
    def p(self, x, y, c):
        if 0 <= x < S and 0 <= y < S: self.img.putpixel((int(x), int(y)), tuple(c[:3]) + (255,))
    def g(self, x, y): return self.img.getpixel((int(x), int(y)))[:3]
    def tint(self, x, y, c, t):
        if c == BLACK: c, t = PAL["SH"], t * 1.15
        elif c == WHITE: c = PAL["LT"]
        if 0 <= x < S and 0 <= y < S: self.p(x, y, mix(self.g(x, y), c, t))
    def rect(self, x, y, w, h, c):
        for j in range(h):
            for i in range(w): self.p(x + i, y + j, c)
    def trect(self, x, y, w, h, c, t):
        for j in range(h):
            for i in range(w): self.tint(x + i, y + j, c, t)
    def face(self, x, y, w, h, base, light=0.09, grain=0.014, rim=True, ao=0.08, sheen=True):
        """plastic: top-lit hue-shifted gradient, very soft grain, glossy sheen band, rounded rim, bottom AO"""
        for j in range(h):
            for i in range(w):
                t = j / max(1, h - 1)
                k = 1 + light * (0.5 - t) + grain * self.n(x + i, y + j) + grain * 0.3 * self.n2(x + i, y + j)
                if sheen and w >= 8 and h >= 8:
                    d = (i + j * 0.55) / (w + h * 0.55)
                    k += 0.045 * max(0, 1 - abs(d - 0.28) / 0.07) + 0.02 * max(0, 1 - abs(d - 0.40) / 0.03)
                if ao and j >= h - 3: k -= ao * (j - (h - 4)) / 3
                self.p(x + i, y + j, shade(base, k))
        if rim:
            for i in range(w): self.tint(x + i, y, WHITE, 0.42); self.tint(x + i, y + 1, WHITE, 0.10)
            for j in range(h): self.tint(x, y + j, WHITE, 0.18); self.tint(x + w - 1, y + j, BLACK, 0.12)
            for i in range(w): self.tint(x + i, y + h - 1, BLACK, 0.10)
            for (cx, cy) in ((x, y), (x + w - 1, y), (x, y + h - 1), (x + w - 1, y + h - 1)): self.tint(cx, cy, BLACK, 0.22)
    def groove_h(self, x, y, w, depth=0.38):
        """engraved horizontal line: dark line + highlight below, soft ends"""
        for i in range(w):
            e = 0.55 if i in (0, w - 1) else 1
            self.tint(x + i, y, BLACK, depth * e); self.tint(x + i, y + 1, WHITE, 0.30 * e)
    def groove_v(self, x, y, h, depth=0.32):
        for j in range(h):
            e = 0.55 if j in (0, h - 1) else 1
            self.tint(x, y + j, BLACK, depth * e); self.tint(x + 1, y + j, WHITE, 0.22 * e)
    def slot(self, x, y, w, h=2, depth=0.55):
        """pill-shaped vent: deep centre, soft rounded ends, lit lower lip, faint top shadow"""
        for j in range(h):
            for i in range(w):
                e = 0.45 if i in (0, w - 1) else (0.85 if i in (1, w - 2) else 1)
                self.tint(x + i, y + j, BLACK, depth * e * (1 - 0.2 * j / max(1, h - 1)))
        for i in range(1, w - 1): self.tint(x + i, y + h, WHITE, 0.38); self.tint(x + i, y - 1, BLACK, 0.06)
    def inset(self, x, y, w, h, depth=0.18):
        """recessed panel: shadow on top/left inner edge, light on bottom/right"""
        for i in range(w): self.tint(x + i, y, BLACK, depth); self.tint(x + i, y + h - 1, WHITE, depth * 1.4)
        for j in range(h): self.tint(x, y + j, BLACK, depth * 0.8); self.tint(x + w - 1, y + j, WHITE, depth)
    def raised(self, x, y, w, h, c):
        self.rect(x, y, w, h, c)
        for i in range(w): self.p(x + i, y, mix(c, PAL["LT"], 0.45)); self.p(x + i, y + h - 1, shade(c, 0.80))
        for j in range(1, h - 1): self.p(x, y + j, mix(c, PAL["LT"], 0.18)); self.p(x + w - 1, y + j, shade(c, 0.88))
    def screw(self, x, y, base):
        self.p(x, y, mul(base, 0.72)); self.tint(x + 1, y + 1, WHITE, 0.35)
    def shape(self, x0, y0, w, h, inside, fill, outline=None, hi=None):
        """procedural shape with 1px outline, vertical shading, top-left highlight"""
        m = [[inside(i + 0.5, j + 0.5) for i in range(w)] for j in range(h)]
        for j in range(h):
            for i in range(w):
                if not m[j][i]: continue
                edge = any(not (0 <= j + dy < h and 0 <= i + dx < w and m[j + dy][i + dx]) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                if edge and outline: self.p(x0 + i, y0 + j, outline); continue
                c = mul(fill, 1.06 - 0.14 * j / h)
                if hi and (j < h * 0.4 and i < w * 0.5) and not edge:
                    up = not (j - 1 >= 0 and m[j - 1][i]) or not (j - 2 >= 0 and m[j - 2][i])
                    if up: c = mix(c, hi, 0.55)
                self.p(x0 + i, y0 + j, c)
    def save(self, p): self.img.save(p)

VARIANTS = {
    "cream":    {"base": (232, 222, 199), "accent": (205, 120, 92),  "accent2": (120, 160, 190), "motif": "dots",    "emblem": "stripes",   "wall": "classic"},
    "honey":    {"base": (238, 202, 128), "accent": (226, 132, 36),  "accent2": (255, 248, 230), "motif": "daisy",   "emblem": "honeycomb", "wall": "honey"},
    "sky":      {"base": (182, 200, 224), "accent": (64, 98, 168),   "accent2": (255, 222, 120), "motif": "star",    "emblem": "star",      "wall": "night"},
    "sakura":   {"base": (242, 210, 218), "accent": (222, 106, 148), "accent2": (255, 250, 250), "motif": "blossom", "emblem": "blossom",   "wall": "sakura"},
    "mint":     {"base": (207, 228, 214), "accent": (76, 156, 120),  "accent2": (250, 214, 110), "motif": "leaf",    "emblem": "clover",    "wall": "meadow"},
    "lavender": {"base": (214, 203, 234), "accent": (128, 118, 210), "accent2": (255, 236, 250), "motif": "sparkle", "emblem": "sparkle",   "wall": "synth"},
}

MOTIF5 = {
    "daisy":   ["P.P.P", ".PPP.", "PPCPP", ".PPP.", "P.P.P"],
    "star":    ["..S..", ".SSS.", "SSsSS", ".SSS.", ".S.S."],
    "blossom": [".P.P.", "PPPPP", ".PCP.", "PPPPP", ".P.P."],
    "leaf":    ["..LLl", ".LLLl", "LLLL.", "LLL..", "S...."],
    "sparkle": ["..S..", "..S..", "SSWSS", "..S..", "..S.."],
    "dots":    ["A...B", ".....", "..A..", ".....", "B...A"],
}
def motif5(t, x, y, kind, V, shadow=True):
    a, b = V["accent"], V["accent2"]
    col = {"P": b, "C": a, "S": a, "s": mix(a, WHITE, .4), "L": a, "l": mix(a, WHITE, .4), "W": b, "A": a, "B": b}
    if kind == "daisy": col.update(P=(255, 253, 246), C=(246, 178, 48))
    if kind == "blossom": col.update(P=mix(a, WHITE, .45), C=(250, 210, 90))
    if kind == "star": col.update(S=b, s=mix(b, WHITE, .5))
    if kind == "leaf": col["S"] = mul(a, .6)
    rows = MOTIF5[kind]
    if shadow:
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != "." and (i + 1 >= 5 or rows[j][i + 1] == ".") : t.tint(x + i + 1, y + j, BLACK, 0.10)
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != ".": t.p(x + i, y + j, col[ch])

def hexin(cx, cy, r):
    return lambda x, y: (abs(x - cx) * 0.866 + abs(y - cy) * 0.5 <= r * 0.866 and abs(y - cy) <= r * 0.866)
def starin(cx, cy, R, r, pts=5, rot=-math.pi / 2):
    poly = []
    for k in range(pts * 2):
        rad = R if k % 2 == 0 else r; a = rot + k * math.pi / pts
        poly.append((cx + rad * math.cos(a), cy + rad * math.sin(a)))
    def f(x, y):
        c = False
        for i in range(len(poly)):
            (x1, y1), (x2, y2) = poly[i], poly[i - 1]
            if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1: c = not c
        return c
    return f

def diecut(t, x, y, w, h, draw):
    """draw something, then give it a white die-cut sticker border + soft drop shadow"""
    before = {(i, j): t.g(x + i, y + j) for i in range(-2, w + 3) for j in range(-2, h + 3)}
    draw()
    after = {k: t.g(x + k[0], y + k[1]) for k in before}
    mask = {k for k in before if before[k] != after[k]}
    for k, c in before.items(): t.p(x + k[0], y + k[1], c)
    border = {(i + dx, j + dy) for (i, j) in mask for dx in (-1, 0, 1) for dy in (-1, 0, 1)} - mask
    for (i, j) in border | mask: t.tint(x + i + 1, y + j + 1, BLACK, 0.22)
    for (i, j) in border: t.p(x + i, y + j, (252, 250, 244))
    for (i, j) in mask: t.p(x + i, y + j, after[(i, j)])

def emblem(t, x, y, V):
    diecut(t, x, y, 13, 14, lambda: _emblem(t, x, y, V))

def _emblem(t, x, y, V):
    """13x13 emblem on tower side"""
    kind = V["emblem"]; a, b, base = V["accent"], V["accent2"], V["base"]
    if kind == "stripes":
        t.raised(x, y + 1, 13, 10, (248, 246, 240))
        for i in range(1, 12):
            t.p(x + i, y + 3, a); t.p(x + i, y + 4, a); t.p(x + i, y + 5, mix(a, b, .5)); t.p(x + i, y + 6, mix(a, b, .5)); t.p(x + i, y + 7, b); t.p(x + i, y + 8, b)
        for i in range(13): t.tint(x + i + 1, y + 11, BLACK, .14)
        return
    if kind == "honeycomb":
        honey, dark = (252, 190, 60), (200, 120, 30)
        for cx, cy in ((4, 4), (9, 4), (6.5, 8.5)):
            t.shape(x + int(cx - 3.5), y + int(cy - 3.5), 8, 8, hexin(4, 4, 3.9), honey, dark, (255, 240, 170))
        t.p(x + 7, y + 12, honey); t.p(x + 7, y + 13, mul(honey, .9))       # drip
        return
    if kind == "star":
        t.shape(x, y, 13, 13, starin(6.5, 7, 6.6, 2.8), b, mul(b, .72), WHITE); return
    if kind == "sparkle":
        f = lambda X, Y: (abs(X - 6.5) ** .5 + abs(Y - 6.5) ** .5) <= 6.5 ** .5
        t.shape(x, y, 13, 13, f, a, mul(a, .72), WHITE)
        t.shape(x + 9, y, 4, 4, lambda X, Y: (abs(X - 2) ** .5 + abs(Y - 2) ** .5) <= 2 ** .5, b, None); return
    if kind == "blossom":
        pet = mix(a, WHITE, .45)
        def f(X, Y):
            for k in range(5):
                ang = -math.pi / 2 + k * 2 * math.pi / 5
                if math.hypot(X - 6.5 - 3.4 * math.cos(ang), Y - 6.5 - 3.4 * math.sin(ang)) <= 2.9: return True
            return math.hypot(X - 6.5, Y - 6.5) <= 2.5
        t.shape(x, y, 13, 13, f, pet, a, WHITE)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                if abs(dx) + abs(dy) < 2: t.p(x + 6 + dx, y + 6 + dy, (250, 206, 80))
        return
    if kind == "clover":
        def f(X, Y):
            for (cx, cy) in ((4.3, 4.3), (8.7, 4.3), (4.3, 8.0), (8.7, 8.0)):
                if math.hypot(X - cx, Y - cy) <= 2.7: return True
            return False
        t.shape(x, y, 13, 11, f, a, mul(a, .7), mix(a, WHITE, .6))
        for j in range(10, 13): t.p(x + 7, y + j, mul(a, .6))
        return

# ---------------- texture regions (px on 64x64 sheets) ----------------
REG = {}
def reg(name, sheet, x, y, w, h): REG[name] = (sheet, x, y, w, h)
reg("mon_front", "monitor", 0, 0, 36, 32)
reg("bezel_side", "monitor", 36, 0, 12, 32)
reg("crt1_side", "monitor", 48, 0, 10, 28)
reg("bezel_top", "monitor", 0, 32, 36, 12)
reg("crt2_back", "monitor", 36, 32, 22, 20)
reg("crt1_top", "monitor", 0, 44, 30, 10)
reg("lip", "monitor", 0, 54, 36, 4)
reg("mon_plain", "monitor", 0, 58, 36, 6)
reg("tower_side", "tower", 0, 0, 36, 40)
reg("tower_top", "tower", 36, 0, 14, 36)
reg("tower_plate", "tower", 50, 0, 12, 36)
reg("plinth", "tower", 0, 40, 34, 2)
reg("stand_top", "tower", 0, 42, 20, 18)
reg("tower_plain", "tower", 20, 42, 28, 18)
reg("keys_top", "parts", 0, 0, 32, 10)
reg("keys_front", "parts", 0, 10, 32, 2)
reg("kb_top", "parts", 0, 12, 36, 14)
reg("kb_front", "parts", 0, 26, 36, 2)
reg("dark", "parts", 0, 28, 36, 4)
reg("pad_top", "parts", 36, 0, 18, 12)
reg("pad_edge", "parts", 36, 12, 18, 2)
reg("mouse_top", "parts", 54, 0, 6, 8)
reg("mouse_side", "parts", 54, 8, 8, 2)
reg("floppy_top", "parts", 36, 14, 10, 10)
reg("floppy_edge", "parts", 36, 24, 10, 2)
reg("note", "parts", 46, 14, 6, 6)
reg("pbutton", "parts", 46, 20, 4, 4)
reg("pot_side", "parts", 52, 14, 6, 4)
reg("soil", "parts", 52, 18, 6, 6)
reg("cactus_side", "parts", 58, 14, 4, 8)
reg("cactus_top", "parts", 58, 22, 4, 4)
reg("led_off", "parts", 60, 0, 2, 2)
reg("led_green", "parts", 62, 0, 2, 2)
reg("led_amber", "parts", 60, 2, 2, 2)
reg("led_dark", "parts", 62, 2, 2, 2)
for s_ in ("monitor", "tower", "parts"):
    occ = {}
    for n, (sh, x, y, w, h) in REG.items():
        if sh != s_: continue
        assert x + w <= S and y + h <= S, n
        for j in range(h):
            for i in range(w):
                assert (x + i, y + j) not in occ, f"overlap {n}/{occ[(x+i,y+j)]}"
                occ[(x + i, y + j)] = n

def colorblock(t, x, y, w, h, V, k=0.20):
    """lower two-tone band in a soft accent tint + engraved split line on top"""
    tone = mix(V["base"], V["accent"], 0.55)
    t.trect(x, y, w, h, tone, k)
    t.groove_h(x, y, w, 0.22)

def paint_case(var, V):
    base, acc, acc2 = V["base"], V["accent"], V["accent2"]
    seed = sum(map(ord, var))
    M = Tex(seed); T = Tex(seed + 50)
    # ===== monitor front 36x32; screen opening cols 4..31, rows 4..25
    M.face(0, 0, 36, 32, base, light=0.07)
    colorblock(M, 0, 26, 36, 6, V, 0.16)
    for i in range(3, 33): M.tint(i, 3, BLACK, 0.30); M.tint(i, 2, BLACK, 0.08); M.tint(i, 26, WHITE, 0.45); M.tint(i, 27, WHITE, 0.12)
    for j in range(3, 27): M.tint(3, j, BLACK, 0.22); M.tint(32, j, WHITE, 0.35)
    for i in range(36): M.tint(i, 31, BLACK, 0.16); M.tint(i, 30, BLACK, 0.06)
    M.trect(15, 1, 6, 1, BLACK, 0.12); M.trect(15, 2, 6, 1, WHITE, 0.2)                # embossed logo bar
    motif5(M, 2, 27, V["motif"], V); motif5(M, 8, 27, V["motif"], V)
    M.groove_h(15, 28, 8, 0.45)                                                       # model slot
    for i in range(0, 36): M.tint(i, 28 - 0, acc, 0.0)
    for i in range(15, 23): M.tint(i, 30, acc2 if acc2 != (255, 248, 230) else acc, 0.35)
    for bx in (25, 27):
        M.p(bx, 28, shade(base, 0.70)); M.p(bx, 29, shade(base, 0.80)); M.tint(bx, 30, WHITE, .3)
    M.trect(29, 27, 3, 3, BLACK, 0.22)                                                  # LED socket
    # ===== frame lip (inner faces)
    for j in range(4):
        for i in range(36): M.p(i, 54 + j, shade(base, 0.52 + 0.07 * j + 0.02 * M.n(i, j)))
    # ===== bezel side 12x32
    M.face(36, 0, 12, 32, base, light=0.10)
    colorblock(M, 36, 26, 12, 6, V, 0.16)
    M.groove_v(38, 1, 30, 0.18)
    for r in range(5): M.slot(41, 17 + r * 3, 5, 1, 0.45)
    # ===== bezel top 36x12 (row0 = front)
    M.face(0, 32, 36, 12, base, light=0.04)
    M.groove_h(1, 34, 34, 0.18)
    for row in (37, 40):
        for k in range(6): M.slot(4 + k * 5, row, 4, 1, 0.5)
    # ===== crt1 side 10x28 & top 30x10: darker towards the back
    for j in range(28):
        for i in range(10): M.p(48 + i, j, shade(base, 0.98 - 0.07 * i / 9 + 0.02 * M.n(48 + i, j)))
    for r in range(6): M.slot(50, 5 + r * 3, 5, 1, 0.42)
    for j in range(10):
        for i in range(30): M.p(i, 44 + j, shade(base, 0.99 - 0.07 * j / 9 + 0.02 * M.n(i, 44 + j)))
    for k in range(5): M.slot(3 + k * 5, 47, 4, 1, 0.45); M.slot(5 + k * 5, 50, 3, 1, 0.4)
    # ===== crt2 back 22x20
    M.face(36, 32, 22, 20, shade(base, 0.93), light=0.05)
    for r in range(4):
        for k in range(4): M.slot(39 + k * 4, 35 + r * 3, 3, 1, 0.5)
    M.raised(40, 47, 8, 4, (246, 245, 240)); M.p(41, 48, acc); M.p(42, 48, acc); M.trect(41, 49, 5, 1, BLACK, .2)
    M.rect(50, 47, 5, 3, shade(base, 0.45)); M.trect(51, 48, 3, 1, (30, 30, 34), .6)       # port
    # ===== plain
    M.face(0, 58, 36, 6, base, rim=False, light=0.0)

    # ===== tower side 36x40 (col0 = front edge)
    T.face(0, 0, 36, 40, base, light=0.09)
    colorblock(T, 0, 26, 36, 14, V, 0.18)
    T.groove_v(3, 0, 40, 0.28)
    T.inset(7, 3, 27, 34, 0.14)
    for (sx, sy) in ((9, 5), (31, 5), (9, 34), (31, 34)): T.screw(sx, sy, base)
    for r in range(6): T.slot(24, 8 + r * 3, 7, 1, 0.5)
    for r in range(2): T.slot(24, 31 + r * 3, 7, 1, 0.5)
    for i in range(0, 36): T.tint(i, 28, acc, 0.40)
    emblem(T, 10, 9, V)
    motif5(T, 13, 31, V["motif"], V)
    # ===== tower top 14x36 (row0 = front)
    T.face(36, 0, 14, 36, base, light=0.04)
    T.groove_h(36, 3, 14, 0.25)
    for r in range(5): T.slot(39, 22 + r * 3, 8, 1, 0.48)
    # ===== tower front plate 12x36
    px = 50
    T.face(px, 0, 12, 36, base, light=0.08)
    colorblock(T, px, 24, 12, 12, V, 0.18)
    def bay(r):
        T.inset(px + 1, r, 10, 7, 0.28)
        T.trect(px + 2, r + 1, 8, 5, WHITE, 0.08)
        T.groove_h(px + 2, r + 3, 6, 0.5)
        T.raised(px + 8, r + 4, 2, 1, shade(base, 0.9))
    bay(2); bay(10)
    T.inset(px + 1, 18, 10, 5, 0.22)
    T.rect(px + 2, 20, 6, 1, (44, 40, 48)); T.tint(px + 2, 21, WHITE, .3)             # floppy slot
    T.raised(px + 8, 21, 2, 1, shade(base, 0.85)); T.p(px + 9, 19, acc)
    T.inset(px + 1, 25, 7, 6, 0.30)                                                       # power button recess
    T.trect(px + 8, 26, 2, 2, BLACK, 0.3)                                                 # led socket
    for r in range(3): T.slot(px + 2, 32 + r * 1, 8, 1, 0.35) if r == 0 else None
    T.groove_h(px + 2, 33, 8, 0.35)
    for j in range(2, 34): T.tint(px + 11, j, acc, 0.5)                                  # accent edge line
    for i in range(12): T.tint(px + i, 35, BLACK, 0.2)
    # ===== plinth, stand, plain
    for i in range(34): T.p(i, 40, (78, 72, 82)); T.p(i, 41, (56, 52, 60))
    T.face(0, 42, 20, 18, base, light=0.04)
    for j in range(18):
        for i in range(20):
            d = math.hypot((i - 9.5) / 10, (j - 8.5) / 9)
            if d > 0.92: T.tint(i, 42 + j, BLACK, 0.14)
            elif d < 0.3: T.tint(i, 42 + j, BLACK, 0.10 * (1 - d / 0.3))
    T.face(20, 42, 28, 18, base, rim=False, light=0.0)
    return M, T

def paint_parts(V):
    P = Tex(4242)
    A1, A2, BASE = V["accent"], V["accent2"], V["base"]
    # ===== keyboard keys 32x10
    kx, ky = 0, 0
    P.rect(kx, ky, 32, 10, shade(BASE, 0.42))
    cap = mix(BASE, WHITE, 0.45); cap_d = shade(BASE, 0.86); acc = A1; acc2 = mix(A1, A2, 0.5)
    def k(x, y, w, c=cap):
        for i in range(w):
            e = (i == 0 or i == w - 1)
            P.p(kx + x + i, ky + y, mix(c, PAL["LT"], 0.38 if not e else 0.22)); P.p(kx + x + i, ky + y + 1, shade(c, 0.80 if not e else 0.74))
    k(0, 0, 2, acc2)
    for x0 in (3, 12):
        for i in range(3): k(x0 + i * 3, 0, 2, cap_d)
    k(21, 0, 2, cap_d)
    for y, off in ((3, 0), (5, 1), (7, 2)):
        x = off
        while x + 2 <= 20: k(x, y, 2); x += 3
    k(21, 3, 2, acc); k(21, 5, 2, acc)
    k(4, 8, 13, cap); k(0, 8, 3, cap_d); k(18, 8, 3, cap_d)
    for y in (0, 3, 5):
        for x in (25, 28): k(x, y, 2, cap_d)
    k(25, 8, 5, cap_d); k(31, 3, 1, acc); k(31, 5, 1, acc)
    for i in range(32): P.tint(i, 9, BLACK, 0.2)
    for i in range(32): P.p(i, 10, mix(cap, BLACK, 0.25)); P.p(i, 11, shade(BASE, 0.5))
    # ===== keyboard base 36x14 (+ front)
    P.face(0, 12, 36, 14, BASE, light=0.05)
    P.inset(1, 13, 34, 12, 0.3)
    P.p(30, 24, (120, 220, 140)); P.p(32, 24, (120, 220, 140)); P.p(34, 24, (90, 120, 100))
    for i in range(36): P.p(i, 26, shade(BASE, 0.86)); P.p(i, 27, shade(BASE, 0.74))
    P.rect(0, 28, 36, 4, shade(BASE, 0.35))
    # ===== mousepad 18x12
    for j in range(12):
        for i in range(18):
            P.p(36 + i, j, mul(mix(shade(A1, 0.95), mix(A1, A2, 0.5), j / 11), 1 + 0.03 * P.n(i, j)))
    for i in range(0, 18, 2): P.tint(36 + i, 0, WHITE, .3); P.tint(36 + i, 11, WHITE, .2)
    sub_v = {"accent": mix(A1, WHITE, .55), "accent2": A2}
    motif5(P, 38, 2, V["motif"], sub_v); motif5(P, 47, 5, V["motif"], sub_v)
    for i in range(18): P.p(36 + i, 12, shade(A1, 0.6)); P.p(36 + i, 13, shade(A1, 0.45))
    # ===== mouse 6x8 top + side 8x2
    mb = mix(BASE, WHITE, .35)
    P.rect(54, 0, 6, 8, mb)
    for (i, j) in ((0, 0), (5, 0), (0, 7), (5, 7)): P.p(54 + i, j, shade(mb, .8))
    P.tint(54, 1, WHITE, .3); P.tint(55, 0, WHITE, .3)
    for j in range(3): P.p(57, j, shade(mb, .7))
    P.p(56, 3, shade(mb, .8)); P.p(57, 3, shade(mb, .7)); P.p(58, 3, shade(mb, .8))
    P.p(57, 1, A1); P.p(56, 1, shade(A1, .8)) if False else None
    for i in range(6): P.tint(54 + i, 6, BLACK, .08); P.tint(54 + i, 7, BLACK, .15)
    for i in range(8): P.p(54 + i, 8, shade(mb, .88)); P.p(54 + i, 9, shade(mb, .72))
    # ===== floppy 10x10 + edge
    fc = shade(A1, 0.78)
    P.rect(36, 14, 10, 10, fc)
    P.tint(36, 14, WHITE, .3)
    P.rect(38, 14, 6, 4, (196, 202, 212)); P.trect(38, 17, 6, 1, BLACK, .2); P.rect(41, 15, 2, 2, (110, 114, 126))
    P.raised(37, 19, 8, 5, (248, 246, 238)); P.groove_h(38, 20, 5, .2); P.p(38, 22, A2 if A2 != (255, 248, 230) else A1); P.p(39, 22, A1)
    P.p(45, 23, shade(fc, .7))
    for i in range(10): P.p(36 + i, 24, shade(fc, .7)); P.p(36 + i, 25, shade(fc, .55))
    # ===== sticker 6x6 (round)
    for j in range(6):
        for i in range(6):
            if (i in (0, 5) and j in (0, 5)): P.p(46 + i, 14 + j, mix(V["base"], BLACK, 0.1)); continue
            P.p(46 + i, 14 + j, (250, 248, 242))
    motif5(P, 46, 14, V["motif"], V, shadow=False) if False else motif5(P, 46 + 0, 14 + 0, V["motif"], V, shadow=False)
    # ===== power button 4x4
    P.raised(46, 20, 4, 4, mix(BASE, WHITE, .4)); P.p(47, 21, shade(BASE, .7)); P.p(48, 21, shade(BASE, .7)); P.p(47, 22, shade(BASE, .75))
    # ===== pot 6x4, soil 6x6
    tc = (198, 112, 78)
    P.rect(52, 14, 6, 4, tc)
    for i in range(6): P.p(52 + i, 14, mix(tc, WHITE, .25)); P.p(52 + i, 15, shade(tc, .85)); P.p(52 + i, 17, shade(tc, .8))
    P.rect(52, 18, 6, 6, (88, 62, 46))
    for (i, j) in ((1, 1), (4, 2), (2, 4)): P.p(52 + i, 18 + j, (120, 90, 66))
    for i in range(6): P.p(52 + i, 18, shade(tc, .9)); P.p(52 + i, 23, shade(tc, .9))
    for j in range(6): P.p(52, 18 + j, shade(tc, .9)); P.p(57, 18 + j, shade(tc, .9))
    # ===== cactus 4x8 + top 4x4
    cg = (100, 166, 98)
    for j in range(8):
        P.p(58, 14 + j, shade(cg, .8)); P.p(59, 14 + j, mix(cg, WHITE, .15)); P.p(60, 14 + j, cg); P.p(61, 14 + j, shade(cg, .82))
    for (i, j) in ((1, 1), (2, 4), (1, 6), (3, 3)): P.p(58 + i, 14 + j, (244, 244, 226))
    P.rect(58, 22, 4, 4, cg); P.tint(58, 22, WHITE, .2)
    P.p(59, 23, (255, 150, 190)); P.p(60, 23, (255, 170, 200)); P.p(59, 24, (255, 170, 200)); P.p(60, 24, (240, 120, 170))
    # ===== leds 2x2
    def led(x, y, c, lit):
        P.rect(x, y, 2, 2, c)
        if lit: P.p(x, y, mix(c, WHITE, .6))
    led(60, 0, (76, 82, 80), False); led(62, 0, (130, 255, 160), True)
    led(60, 2, (255, 196, 96), True); led(62, 2, (72, 66, 62), False)
    return P

# ---------------- screens (32x32 frames, visible 32x25) ----------------
SW, SH = 32, 25
def crt_post(img, glow=True):
    for y in range(SH):
        for x in range(SW):
            r, g, b = img.getpixel((x, y))[:3]
            nx, ny = (x - 15.5) / 16, (y - 12) / 12.5
            v = 1 - 0.22 * (nx * nx + ny * ny) ** 1.3
            k = v * (0.92 if y % 2 else 1.0)
            c = (r * k, g * k, b * k)
            # glass glare (soft diagonal)
            d = (x - 2) + (y - 0) * 1.1
            if 6 <= d <= 9 and y < 10: c = mix(c, WHITE, 0.10)
            if x <= 6 and y <= 4 and x + y <= 6: c = mix(c, WHITE, 0.08)
            img.putpixel((x, y), tuple(clamp(v_) for v_ in c) + (255,))
    for y in range(SH, 32):
        for x in range(SW): img.putpixel((x, y), (0, 0, 0, 255))

def strip(frames):
    s = Image.new("RGBA", (32, 32 * len(frames)))
    for i, f in enumerate(frames): s.paste(f, (0, 32 * i))
    return s

def desktop_chrome(P, f, V, icons=True, bar=None):
    a, b = V["accent"], V["accent2"]
    if icons:
        for n, c in enumerate([mix(a, WHITE, .55), (255, 226, 140), mix(b, WHITE, .3), (240, 240, 248)]):
            y0 = 2 + n * 5
            for x in range(2, 5):
                for y in range(y0, y0 + 3): P(x, y, c)
            P(2, y0 - 1, mul(c, .8)); P(3, y0 - 1, mul(c, .8)); P(4, y0 + 2, mul(c, .85))
    bar = bar or mul(a, 0.85)
    for x in range(SW): P(x, 23, mix(bar, WHITE, .2)); P(x, 24, bar)
    for x in range(1, 5): P(x, 23, mix(b, WHITE, .3)); P(x, 24, b)
    for x in (7, 10, 13): P(x, 23, mix(bar, WHITE, .55)); P(x + 1, 23, mix(bar, WHITE, .55))
    if f % 2 == 0: P(30, 23, WHITE)

def flower(P, cx, cy, petal, center, f=0):
    for dx, dy in ((0, -1), (-1, 0), (1, 0), (0, 1)): P(cx + dx, cy + dy, petal)
    if f % 4 in (1, 2):
        for dx, dy in ((-1, -1), (1, -1), (-1, 1), (1, 1)): P(cx + dx, cy + dy, mix(petal, center, .3))
    P(cx, cy, center)

def screen_desktop(V):
    kind = V["wall"]; frames = []
    rnd = random.Random(11)
    petals = [(rnd.randint(0, 31), rnd.randint(0, 24), rnd.choice((1, 2))) for _ in range(9)]
    for f in range(8):
        im = Image.new("RGBA", (32, 32))
        def P(x, y, c):
            if 0 <= x < 32 and 0 <= y < 32: im.putpixel((x, y), tuple(c[:3]) + (255,))
        def grad(top, bot):
            for y in range(SH):
                for x in range(SW): P(x, y, mix(top, bot, y / 22))
        if kind == "classic":
            grad((40, 150, 150), (24, 118, 128))
            for cx0, cy, ln in ((8, 4, 8), (22, 9, 6), (2, 14, 5)):
                cx = (cx0 + f) % 40 - 5
                for x in range(cx, cx + ln): P(x, cy, (236, 246, 246))
                for x in range(cx + 1, cx + ln - 2): P(x, cy - 1, WHITE)
            wx, wy = 10, 6
            for x in range(wx, wx + 14):
                for y in range(wy, wy + 10): P(x, y, (230, 230, 226))
            for x in range(wx, wx + 14): P(x, wy, (30, 60, 140)); P(x, wy + 1, (60, 100, 180))
            P(wx + 12, wy, (230, 230, 226))
            for n in range(5):
                h = [3, 6, 4, 7, 5, 2, 6, 4][(n + f) % 8]
                for y in range(h): P(wx + 2 + n * 2, wy + 9 - y, V["accent"] if n % 2 else V["accent2"])
            desktop_chrome(P, f, V, bar=(190, 186, 180))
        elif kind == "honey":
            for y in range(SH):
                for x in range(SW):
                    d = math.hypot(x - 17, (y - 11) * 1.2) / 18
                    P(x, y, mix((255, 196, 90), (214, 96, 24), min(1, d)))
            for y in range(0, SH, 4):              # faint honeycomb
                for x in range((y // 4) % 2 * 3, SW, 6):
                    for dx in range(3): im.putpixel((x + dx, y), mix(im.getpixel((x + dx, y)), (255, 224, 150), .18) + (255,)) if x + dx < 32 else None
            r = 5 + (1 if f % 4 in (1, 2) else 0)      # big pulsing daisy in the middle
            for k in range(8):
                ang = k * math.pi / 4 + f * 0.1
                for t in range(2, r + 1):
                    for w in (-0.5, 0.5):
                        px_ = 17 + math.cos(ang) * t - math.sin(ang) * w; py_ = 11 + (math.sin(ang) * t + math.cos(ang) * w) * 0.9
                        P(int(round(px_)), int(round(py_)), (255, 252, 240) if t < r else (240, 226, 210))
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    if dx * dx + dy * dy <= 5: P(17 + dx, 11 + dy, (250, 180, 40) if dx + dy < 1 else (226, 140, 30))
            for n, (x, y) in enumerate([(8, 4), (27, 4), (9, 17), (26, 16), (22, 21), (12, 10), (28, 10)]):
                flower(P, x, y, (255, 250, 236), (250, 190, 50), f + n)
            desktop_chrome(P, f, V, bar=(150, 70, 20))
        elif kind == "night":
            grad((18, 26, 70), (70, 74, 150))
            for n, (x, y) in enumerate([(4, 3), (11, 1), (19, 4), (27, 2), (14, 8), (24, 9), (8, 10), (30, 7)]):
                if (n + f) % 3: P(x, y, (255, 250, 220) if (n + f) % 3 == 1 else (170, 180, 230))
            for dx in range(-3, 4):                 # crescent moon
                for dy in range(-3, 4):
                    if dx * dx + dy * dy <= 9 and (dx - 1.5) ** 2 + (dy + 1) ** 2 > 6: P(25 + dx, 6 + dy, (255, 232, 150))
            sx = 2 + f * 3                          # shooting star
            if f < 6:
                P(sx, 3 + f, WHITE); P(sx - 1, 3 + f - 1, (180, 190, 255)); P(sx - 2, 3 + f - 1, (120, 130, 220))
            for x in range(SW):                     # hills
                h = int(18 + 2 * math.sin(x / 5) + math.sin(x / 2.3))
                for y in range(h, 23): P(x, y, (30, 40, 90))
            for x in (6, 15, 23): P(x, 19, (255, 220, 120))
            desktop_chrome(P, f, V, bar=(40, 56, 120))
        elif kind == "sakura":
            grad((255, 214, 226), (246, 160, 190))
            for x in range(0, 16):                  # branch
                y = int(2 + x * 0.35)
                P(x, y, (120, 72, 70)); P(x, y + 1, (96, 56, 56)) if x < 8 else None
            for (x, y) in [(3, 1), (6, 4), (9, 2), (12, 5), (14, 3), (5, 6)]:
                flower(P, x, y, (255, 236, 244), (236, 96, 140), 0)
            for (x0, y0, sp) in petals:
                x = (x0 + f * sp) % 34 - 1; y = (y0 + f * 2) % 25
                P(x, y, (255, 240, 246)); P(x + 1, y, (250, 190, 214))
            for x in range(SW):
                for y in range(20, 23): P(x, y, (230, 140, 176) if (x + y) % 5 else (220, 120, 160))
            desktop_chrome(P, f, V, bar=(206, 96, 140))
        elif kind == "meadow":
            grad((140, 210, 250), (210, 240, 250))
            for dx in range(-3, 4):
                for dy in range(-3, 4):
                    if dx * dx + dy * dy <= 8: P(26 + dx, 5 + dy, (255, 230, 120))
            for cx0, cy in ((4, 6), (16, 3)):
                cx = (cx0 + f) % 40 - 6
                for x in range(cx, cx + 7): P(x, cy, WHITE)
                for x in range(cx + 1, cx + 5): P(x, cy - 1, WHITE)
            for x in range(SW):
                h1 = int(15 + 2 * math.sin(x / 4)); h2 = int(18 + 1.5 * math.sin(x / 3 + 2))
                for y in range(h1, 23): P(x, y, (126, 200, 110))
                for y in range(h2, 23): P(x, y, (96, 176, 90))
            for n, (x, y) in enumerate([(7, 19), (13, 20), (20, 18), (26, 20), (29, 17)]):
                flower(P, x, y, [(255, 255, 255), (255, 200, 90), (250, 150, 190)][n % 3], (250, 200, 60), f + n)
            desktop_chrome(P, f, V, bar=(60, 140, 100))
        else:  # synth
            for y in range(SH):
                t = y / 20
                c = mix((58, 54, 128), (150, 96, 170), min(1, t * 1.4)) if t < .6 else mix((150, 96, 170), (250, 168, 160), (t - .6) / .4)
                for x in range(SW): P(x, y, c)
            for y in range(12, 20):
                for x in range(18, 28):
                    if math.hypot(x - 22.5, y - 16.5) < 4.2 and (y % 3 != 0 or y < 15): P(x, y, mix((255, 214, 140), (255, 140, 150), (y - 12) / 8))
            for y in range(19, 23):
                for x in range(SW): P(x, y, (70, 40, 110))
            for x in range(-8, 40, 4):
                for y in range(19, 23): P(int(16 + (x - 16) * (1 + (y - 19) * 0.6)), y, (240, 120, 200))
            if 19 + f % 4 < 23:
                for x in range(SW): P(x, 19 + f % 4, (200, 100, 190))
            for x in range(SW): P(x, 19, (255, 150, 210))
            for k, (x, y) in enumerate([(4, 2), (12, 1), (20, 3), (28, 2), (16, 6), (25, 7), (8, 8)]):
                if (k + f) % 4: P(x, y, (255, 245, 255) if (k + f) % 4 == 1 else (200, 190, 240))
            desktop_chrome(P, f, V, bar=(90, 80, 160))
        crt_post(im); frames.append(im)
    return strip(frames)

def screen_game():
    frames = []
    for f in range(8):
        im = Image.new("RGBA", (32, 32)); P = lambda x, y, c: im.putpixel((x, y), tuple(c) + (255,)) if 0 <= x < 32 and 0 <= y < 32 else None
        for y in range(SH):
            for x in range(SW): P(x, y, mix((110, 170, 250), (190, 225, 255), y / 24))
        # clouds parallax
        for cx0, cy in ((4, 4), (22, 7)):
            cx = (cx0 - f) % 40 - 6
            for x in range(cx, cx + 7): P(x, cy, WHITE)
            for x in range(cx + 1, cx + 5): P(x, cy - 1, WHITE)
        # hills
        for x in range(SW):
            h = int(17 + 2 * math.sin((x + f * 0.5) / 4))
            for y in range(h, 20): P(x, y, (120, 196, 120))
        # ground scrolling
        for x in range(SW):
            for y in range(20, SH):
                c = (110, 190, 80) if y == 20 else ((176, 112, 70) if ((x + f * 2) // 4 + y) % 2 else (150, 92, 58))
                P(x, y, c)
        # brick + coin block
        bx = 18 - (f * 2) % 8
        for x in range(bx, bx + 8):
            for y in range(11, 14): P(x, y, (200, 110, 70) if (x + y) % 4 else (150, 76, 50))
        for x in range(bx + 3, bx + 5):
            for y in range(11, 14): P(x, y, (255, 200, 60))
        P(bx + 3, 12, (200, 130, 30))
        # coin bobbing
        cy = 8 - (1 if f % 4 < 2 else 0)
        P(bx + 4, cy, (255, 230, 90)); P(bx + 4, cy + 1, (230, 180, 40))
        # hero (4x6), running animation, jump on frames 4..6
        hy = 14 - [0, 0, 0, 0, 2, 3, 2, 0][f]
        hx = 8
        body = ["..RR", ".RRR", ".SSE", ".BBB", ".BB.", "B..B" if f % 2 else ".BB."]
        cols = {"R": (230, 70, 80), "S": (255, 210, 170), "E": (40, 30, 30), "B": (70, 90, 200)}
        for j, row in enumerate(body):
            for i, ch in enumerate(row):
                if ch != ".": P(hx + i, hy + j, cols[ch])
        # score
        for i in range(5): P(1 + i * 2, 1, WHITE)
        for i in range(3): P(24 + i * 2, 1, (255, 230, 90) if i <= f % 3 else (255, 255, 255))
        crt_post(im); frames.append(im)
    return strip(frames)

def screen_terminal():
    r = random.Random(7)
    lines = []
    for _ in range(40):
        L = []; x = r.randint(0, 3)
        while x < 30:
            w = r.randint(1, 5)
            if x + w > 30: break
            L.append((x, w)); x += w + 1
            if r.random() < 0.25: break
        lines.append(L)
    frames = []
    for f in range(8):
        im = Image.new("RGBA", (32, 32)); P = lambda x, y, c: im.putpixel((x, y), tuple(c) + (255,)) if 0 <= x < 32 and 0 <= y < 32 else None
        for y in range(SH):
            for x in range(SW): P(x, y, (8, 22, 14))
        for row in range(8):
            y = 1 + row * 3
            L = lines[(row + f) % len(lines)]
            for (x, w) in L:
                for i in range(w):
                    c = (90, 255, 140) if (x < 3) else (60, 210, 110)
                    P(1 + x + i, y, c); P(1 + x + i, y + 1, mul(c, 0.35))
        # prompt + blinking cursor
        P(1, 23, (90, 255, 140)); P(2, 23, (60, 200, 110))
        if f % 2 == 0: P(4, 23, (180, 255, 200)); P(5, 23, (180, 255, 200))
        crt_post(im); frames.append(im)
    return strip(frames)

def screen_off():
    im = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            c = mix((30, 36, 34), (52, 60, 58), (x + y) / 56)
            im.putpixel((x, y), c + (255,))
    crt_post(im)
    # stronger glass reflection on the dark glass
    for y in range(SH):
        for x in range(SW):
            d = x + y * 1.1
            if 8 <= d <= 11 and y < 14: im.putpixel((x, y), mix(im.getpixel((x, y)), (140, 150, 150), 0.25) + (255,))
    return im

# ---------------- write textures ----------------
TX = f"{A_}/textures/block"
for f_ in os.listdir(TX): os.remove(f"{TX}/{f_}")
for var, V in VARIANTS.items():
    set_theme(V)
    M, T = paint_case(var, V)
    M.save(f"{TX}/computer_{var}_monitor.png"); T.save(f"{TX}/computer_{var}_tower.png")
    paint_parts(V).save(f"{TX}/computer_{var}_parts.png")
    screen_desktop(V).save(f"{TX}/screen_desktop_{var}.png")
    json.dump({"animation": {"frametime": 6}}, open(f"{TX}/screen_desktop_{var}.png.mcmeta", "w"))
SCREENS = {"game": (screen_game, 4), "terminal": (screen_terminal, 5)}
for k, (fn, ft) in SCREENS.items():
    fn().save(f"{TX}/screen_{k}.png")
    json.dump({"animation": {"frametime": ft}}, open(f"{TX}/screen_{k}.png.mcmeta", "w"))
screen_off().save(f"{TX}/screen_off.png")

# ---------------- model ----------------
def uv_of(name, fw, fh):
    sh, x, y, w, h = REG[name]
    if fw <= w and fh <= h: w, h = fw, fh
    return [x / 4, y / 4, (x + w) / 4, (y + h) / 4], f"#{sh}"

def box(name, u0, u1, d0, d1, y0, y1, faces, emissive=False, rot=None):
    x0, x1 = 16 - u1, 16 - u0
    el = {"name": name, "from": [x0, y0, d0], "to": [x1, y1, d1], "faces": {}}
    W, DD, H = (u1 - u0) * D, (d1 - d0) * D, (y1 - y0) * D
    dims = {"north": (W, H), "south": (W, H), "east": (DD, H), "west": (DD, H), "up": (W, DD), "down": (W, DD)}
    for f, spec in faces.items():
        if isinstance(spec, dict): el["faces"][f] = spec; continue
        cull = None
        if isinstance(spec, tuple): spec, cull = spec
        fw, fh = dims[f]
        uv, tex = uv_of(spec, max(1, round(fw)), max(1, round(fh)))
        face = {"uv": uv, "texture": tex}
        if cull: face["cullface"] = cull
        el["faces"][f] = face
    if rot:
        axis, ang = rot
        el["rotation"] = {"angle": ang, "axis": axis, "origin": [(x0 + x1) / 2, (y0 + y1) / 2, (d0 + d1) / 2]}
    if emissive:
        el["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
        el["shade"] = False
    return el

def sub(name, px, py, pw, ph):
    """explicit sub-rect (in px) of a region"""
    sh, x, y, w, h = REG[name]
    return {"uv": [(x + px) / 4, (y + py) / 4, (x + px + pw) / 4, (y + py + ph) / 4], "texture": f"#{sh}"}

def all6(n, skip=()):
    return {f: n for f in ("north", "south", "east", "west", "up", "down") if f not in skip}

def build(mode):
    on = mode != "off"
    E = []
    # ---- monitor: recessed frame + CRT
    E.append(box("frame_top", 1.5, 10.5, 5.5, 6, 9, 10, {"north": sub("mon_front", 0, 0, 36, 4), "up": "lip", "down": "lip", "east": "lip", "west": "lip"}))
    E.append(box("frame_bottom", 1.5, 10.5, 5.5, 6, 2, 3.5, {"north": sub("mon_front", 0, 26, 36, 6), "up": sub("mon_front", 0, 26, 36, 2), "down": "lip", "east": "lip", "west": "lip"}))
    E.append(box("frame_left", 1.5, 2.5, 5.5, 6, 3.5, 9, {"north": sub("mon_front", 0, 4, 4, 22), "east": "lip", "west": "lip"}))
    E.append(box("frame_right", 9.5, 10.5, 5.5, 6, 3.5, 9, {"north": sub("mon_front", 32, 4, 4, 22), "east": "lip", "west": "lip"}))
    scr_tex = "#screen"
    E.append(box("screen", 2.5, 9.5, 6, 6, 3.5, 9, {"north": {"uv": [0, 0, 16, 12.5], "texture": scr_tex}}, emissive=on))
    E.append(box("bezel", 1.5, 10.5, 6, 9, 2, 10, {"south": "crt2_back", "east": "bezel_side", "west": "bezel_side", "up": "bezel_top", "down": "mon_plain"}))
    E.append(box("crt_body", 2.25, 9.75, 9, 11.5, 2.5, 9.5, {"south": "crt2_back", "east": "crt1_side", "west": "crt1_side", "up": "crt1_top", "down": "mon_plain"}))
    E.append(box("crt_neck", 3.25, 8.75, 11.5, 13.5, 3.5, 8.5, {"south": "crt2_back", "east": "crt1_side", "west": "crt1_side", "up": "crt1_top", "down": "mon_plain"}))
    E.append(box("power_led", 8.75, 9.25, 5.45, 5.5, 2.5, 3, {"north": "led_green" if on else "led_off"}, emissive=on))
    E.append(box("stand_neck", 5, 7, 7, 9, 1, 2, {"north": "tower_plain", "south": "tower_plain", "east": "tower_plain", "west": "tower_plain"}))
    E.append(box("stand_base", 3.5, 8.5, 6, 10.5, 0, 1, {"up": "stand_top", "north": "tower_plain", "south": "tower_plain", "east": "tower_plain", "west": "tower_plain", "down": ("tower_plain", "down")}))
    E.append(box("sticky_note", 9, 10.5, 5.45, 5.45, 8.25, 9.75, {"north": "note"}, rot=("z", 22.5)))
    E.append(box("cactus_pot", 3, 4.5, 6.75, 8.25, 10, 11, {"north": "pot_side", "south": "pot_side", "east": "pot_side", "west": "pot_side", "up": "soil"}))
    E.append(box("cactus", 3.25, 4.25, 7, 8, 11, 13, {"north": "cactus_side", "south": "cactus_side", "east": "cactus_side", "west": "cactus_side", "up": "cactus_top"}, rot=("y", 22.5)))
    # ---- tower
    E.append(box("tower", 11.75, 15.25, 4.5, 13.5, 0.5, 10.5, {"north": "tower_plain", "south": "tower_top", "east": "tower_side", "west": "tower_side", "up": "tower_top", "down": "plinth"}))
    E.append(box("tower_plinth", 12, 15, 4.75, 13.25, 0, 0.5, {"north": "plinth", "south": "plinth", "east": "plinth", "west": "plinth", "down": ("plinth", "down")}))
    E.append(box("tower_plate", 12, 15, 4.25, 4.5, 1, 10, {"north": "tower_plate", "east": "plinth", "west": "plinth", "up": "plinth"}))
    E.append(box("power_button", 12.5, 13.5, 4, 4.25, 2.5, 3.5, {"north": "pbutton", "east": "pbutton", "west": "pbutton", "up": "pbutton"}))
    E.append(box("hdd_led", 14, 14.5, 4.1, 4.25, 3, 3.5, {"north": "led_amber" if on else "led_dark"}, emissive=on))
    E.append(box("floppy", 12.25, 14.75, 5.5, 8, 10.5, 11, {"up": "floppy_top", "north": "floppy_edge", "south": "floppy_edge", "east": "floppy_edge", "west": "floppy_edge"}, rot=("y", -22.5)))
    # ---- desk stuff
    E.append(box("keyboard", 1, 10, 1, 4.5, 0, 0.5, {"up": "kb_top", "north": "kb_front", "south": "kb_front", "east": "kb_front", "west": "kb_front", "down": ("kb_front", "down")}))
    E.append(box("keys", 1.5, 9.5, 1.5, 4, 0.5, 1, {"up": "keys_top", "north": "keys_front", "south": "keys_front", "east": "keys_front", "west": "keys_front"}))
    E.append(box("mousepad", 11, 15.5, 0.5, 3.5, 0, 0.5, {"up": "pad_top", "north": "pad_edge", "south": "pad_edge", "east": "pad_edge", "west": "pad_edge", "down": ("pad_edge", "down")}))
    E.append(box("mouse", 12.75, 14.25, 1, 3, 0.5, 1, {"up": "mouse_top", "north": "mouse_side", "south": "mouse_side", "east": "mouse_side", "west": "mouse_side"}, rot=("y", 22.5)))
    return E

def model(var, mode):
    return {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:solid",
        "ambientocclusion": False,
        "textures": {
            "particle": f"{MOD}:block/computer_{var}_tower",
            "monitor": f"{MOD}:block/computer_{var}_monitor",
            "tower": f"{MOD}:block/computer_{var}_tower",
            "parts": f"{MOD}:block/computer_{var}_parts",
            "screen": f"{MOD}:block/screen_{mode}_{var}" if mode == "desktop" else f"{MOD}:block/screen_{mode}",
        },
        "elements": build(mode),
        "display": {
            "gui": {"rotation": [25, 210, 0], "translation": [0, 0.5, 0], "scale": [0.68, 0.68, 0.68]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.55, 0.55, 0.55]},
            "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
            "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]},
        },
    }

MODES = ["off", "desktop", "game", "terminal"]
# clean old v1 files
for f in os.listdir(f"{A_}/models/block"): os.remove(f"{A_}/models/block/{f}")
for f in os.listdir(f"{A_}/models/item"): os.remove(f"{A_}/models/item/{f}")
for f in os.listdir(f"{A_}/blockstates"): os.remove(f"{A_}/blockstates/{f}")
for var in VARIANTS:
    for mode in MODES:
        json.dump(model(var, mode), open(f"{A_}/models/block/computer_{var}_{mode}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/computer_{var}_desktop"}, open(f"{A_}/models/item/computer_{var}.json", "w"), indent=2)
    variants = {}
    for i, f in enumerate(("north", "east", "south", "west")):
        for mode in MODES:
            v = {"model": f"{MOD}:block/computer_{var}_{mode}"}
            if i: v["y"] = 90 * i
            variants[f"facing={f},screen={mode}"] = v
    json.dump({"variants": variants}, open(f"{A_}/blockstates/computer_{var}.json", "w"), indent=2)

E = build("desktop")
print("elements", len(E), "quads", sum(len(e["faces"]) for e in E))
