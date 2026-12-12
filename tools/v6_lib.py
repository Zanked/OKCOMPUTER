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

