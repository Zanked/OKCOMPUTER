"""Uyut — cosy decor in the MiniaTuria spirit: own geometry, 32px-per-block textures painted procedurally with
realistic materials (wood grain through paint, mottled tin, soft plastic with baked edge shadows, brushed metal,
woven fabric), anti-aliased round details and a gentle soft focus. Every item has one 64x64 sheet per colourway.

usage: python3 uyut/tools/gen_deco.py uyut
"""
import json, math, os, sys, zlib
from PIL import Image, ImageFilter

MOD = "uyut"
D, S = 2, 64          # px per model unit, sheet size
SS = 3                # supersampling per axis (anti-aliasing)

# ===================================================================== colour helpers
def clamp(v): return max(0, min(255, int(round(v))))
def mix(a, b, t): return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
SHADOW, LIGHT = (40, 34, 38), (255, 250, 240)
def tone(c, k):
    """k < 1 darkens towards a warm-neutral shadow, k > 1 lightens towards warm light"""
    return mix(c, SHADOW, min(1, (1 - k) * 1.25)) if k < 1 else mix(c, LIGHT, min(1, (k - 1) * 1.4))

# realistic material colours
WOOD = (176, 128, 82)        # light oak
WOOD_DARK = (112, 74, 46)
METAL = (176, 178, 180)
STONE = (190, 186, 176)
SAND = (222, 198, 150)
WATER = (96, 164, 200)
GLASS = (22, 26, 30)
RUBBER = (46, 46, 50)

SETS = {
    "home": {"white": {"base": (232, 230, 224)}, "black": {"base": (54, 54, 58)},
             "mint": {"base": (150, 198, 178)}, "red": {"base": (176, 64, 56)}},
    "yard": {"red": {"base": (186, 72, 60)}, "blue": {"base": (72, 118, 178)},
             "mint": {"base": (128, 188, 160)}, "yellow": {"base": (222, 180, 78)}},
}
NAMES = {"white": ("White", "белый"), "black": ("Black", "чёрный"), "mint": ("Mint", "мятный"), "red": ("Red", "красный"),
         "blue": ("Blue", "синий"), "yellow": ("Yellow", "жёлтый")}
SET_TITLES = {"home": ("Uyut · Modern Home", "Уют · Современный дом"), "yard": ("Uyut · Yard & Playground", "Уют · Двор и площадка")}
def dark_variant(V): return 0.3 * V["base"][0] + 0.59 * V["base"][1] + 0.11 * V["base"][2] < 80

# ===================================================================== noise
def _h(ix, iy, seed):
    n = (ix * 374761393 + iy * 668265263 + seed * 982451653) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0
def vnoise(x, y, seed=0):
    ix, iy = math.floor(x), math.floor(y); fx, fy = x - ix, y - iy
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b = _h(ix, iy, seed), _h(ix + 1, iy, seed)
    c, d = _h(ix, iy + 1, seed), _h(ix + 1, iy + 1, seed)
    return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy
def fbm(x, y, seed=0, octaves=3):
    v, amp, tot = 0, 1, 0
    for o in range(octaves):
        v += amp * vnoise(x, y, seed + o * 17); tot += amp; x *= 2.03; y *= 2.03; amp *= 0.5
    return v / tot

# ===================================================================== texture + rasteriser
class Tex:
    def __init__(self): self.img = Image.new("RGBA", (S, S), (0, 0, 0, 0)); self.px = self.img.load()
    def put(self, x, y, c):
        if 0 <= x < S and 0 <= y < S: self.px[x, y] = tuple(clamp(v) for v in c[:3]) + (clamp(c[3]) if len(c) > 3 else 255,)

def raster(t, x, y, w, h, fn):
    """fn(u, v) -> (r, g, b[, a]) in face pixel coords (0..w, 0..h); supersampled for smooth round shapes"""
    inv = 1.0 / (SS * SS)
    for j in range(h):
        for i in range(w):
            r = g = b = a = 0.0
            for sj in range(SS):
                for si in range(SS):
                    c = fn(i + (si + 0.5) / SS, j + (sj + 0.5) / SS)
                    al = c[3] / 255.0 if len(c) > 3 else 1.0
                    r += c[0] * al; g += c[1] * al; b += c[2] * al; a += al
            if a > 0: t.put(x + i, y + j, (r / a, g / a, b / a, 255 * a * inv))

def seed_of(k): return zlib.crc32(k.encode()) & 0xFFFF

# ===================================================================== shapes (signed distance, px)
def circle(u, v, cx, cy, r): return math.hypot(u - cx, v - cy) - r
def rrect(u, v, x0, y0, x1, y1, r):
    qx = abs(u - (x0 + x1) / 2) - ((x1 - x0) / 2 - r); qy = abs(v - (y0 + y1) / 2) - ((y1 - y0) / 2 - r)
    return math.hypot(max(qx, 0), max(qy, 0)) + min(max(qx, qy), 0) - r
def edge_ao(u, v, w, h, k=0.16, falloff=0.9):
    d = min(u, w - u, v, h - v)
    return 1 - k * math.exp(-d / falloff)

# ===================================================================== materials
def plastic(c, u, v, w, h, seed, gloss=1.0):
    """moulded plastic: top-lit gradient, baked edge shadow, lit top lip, almost invisible grain"""
    k = 1 + 0.07 * (0.5 - v / max(1, h)) * gloss
    k *= edge_ao(u, v, w, h, 0.18, 0.8)
    if v < 0.7: k *= 1.07
    k += 0.025 * (fbm(u * 0.6, v * 0.6, seed) - 0.5)
    return tone(c, k)
def tin(c, u, v, w, h, seed):
    """painted metal sheet: mottled paint like old toys and garden furniture"""
    k = 1 + 0.06 * (0.5 - v / max(1, h))
    k *= edge_ao(u, v, w, h, 0.2, 0.9)
    k += 0.09 * (fbm(u * 0.45, v * 0.45, seed, 4) - 0.5)
    return tone(c, k)
def wood(c, u, v, w, h, seed, vertical=None, plank=0):
    """natural wood with flowing grain"""
    if vertical is None: vertical = h > w
    a, b = (v, u) if vertical else (u, v)
    warp = fbm(a * 0.06, b * 0.35, seed) * 5
    ring = 0.5 + 0.5 * math.sin((b * 1.25 + warp) * 1.7)
    fine = fbm(a * 0.9, b * 3.0, seed + 5)
    k = 0.86 + 0.13 * ring + 0.08 * (fine - 0.5)
    if plank and (int(b) % plank == plank - 1): k *= 0.78                      # plank seam
    k *= edge_ao(u, v, w, h, 0.22, 0.7)
    return tone(c, k)
def painted_wood(c, u, v, w, h, seed, vertical=None, plank=0):
    if vertical is None: vertical = h > w
    a, b = (v, u) if vertical else (u, v)
    warp = fbm(a * 0.06, b * 0.35, seed) * 5
    ring = 0.5 + 0.5 * math.sin((b * 1.25 + warp) * 1.7)
    k = 0.93 + 0.07 * ring + 0.05 * (fbm(a * 0.9, b * 3, seed + 5) - 0.5)
    if plank and (int(b) % plank == plank - 1): k *= 0.82
    if v < 0.6: k *= 1.06
    k *= edge_ao(u, v, w, h, 0.2, 0.8)
    return tone(c, k)
def metal(c, u, v, w, h, seed):
    """brushed metal with a soft highlight band"""
    k = 1 + 0.10 * math.exp(-((v / max(1, h) - 0.3) ** 2) / 0.02) - 0.05 * (v / max(1, h))
    k += 0.05 * (fbm(u * 2.5, v * 0.25, seed) - 0.5)
    k *= edge_ao(u, v, w, h, 0.15, 0.6)
    return tone(c, k)
def fabric(c, u, v, w, h, seed):
    k = 1 + 0.035 * (((int(u * 2) + int(v * 2)) % 2) - 0.5) + 0.05 * (fbm(u * 0.5, v * 0.5, seed) - 0.5)
    k *= edge_ao(u, v, w, h, 0.14, 1.0)
    return tone(c, k)
def screen(u, v, w, h, seed, tint=(40, 52, 64)):
    """dark glass with a soft vignette and one diagonal reflection"""
    nx, ny = u / w - 0.5, v / h - 0.5
    c = mix(tint, GLASS, min(1, (nx * nx + ny * ny) * 2.2))
    d = (u / w) + (v / h) * 0.7
    c = mix(c, (190, 200, 210), 0.10 * math.exp(-((d - 0.42) ** 2) / 0.004) + 0.05 * math.exp(-((d - 0.55) ** 2) / 0.002))
    return c
def rubber(u, v, w, h, seed): return tone(RUBBER, 1 + 0.06 * (fbm(u, v, seed) - 0.5))
def stone_mat(u, v, w, h, seed, course=4):
    row = int(v // course); off = (row % 2) * 3.5
    k = 0.97 + 0.08 * (fbm(u * 0.5, v * 0.5, seed, 4) - 0.5) + 0.05 * (_h(int((u + off) // 7), row, seed) - 0.5)
    if (v % course) < 0.55 or ((u + off) % 7) < 0.55: k *= 0.84                  # mortar
    return tone(STONE, k * edge_ao(u, v, w, h, 0.12, 0.8))
def water_mat(u, v, w, h, seed):
    n = fbm(u * 0.35, v * 0.35, seed, 4)
    c = mix(WATER, (150, 206, 228), n)
    caustic = abs(math.sin((u * 0.7 + fbm(u * 0.2, v * 0.2, seed + 3) * 6))) * abs(math.sin(v * 0.6 + n * 4))
    return mix(c, (226, 244, 250), 0.35 * caustic ** 6)
def sand_mat(u, v, w, h, seed):
    k = 1 + 0.08 * (fbm(u * 0.4, v * 0.4, seed, 4) - 0.5) + 0.06 * (_h(int(u * 2), int(v * 2), seed) - 0.5)
    return tone(SAND, k)
def soil_mat(u, v, w, h, seed):
    k = 1 + 0.15 * (fbm(u * 0.6, v * 0.6, seed, 4) - 0.5)
    return tone((104, 74, 52), k)

# ===================================================================== geometry
ITEMS = {}
class Item:
    def __init__(self, name, ru, en, hitbox, wall=False, cutout=False, sound="metal", set="home"):
        self.name, self.ru, self.en, self.hitbox, self.wall, self.cutout, self.sound, self.set = name, ru, en, hitbox, wall, cutout, sound, set
        self.G, self.PAINT, self.STRETCH = [], {}, {}
        ITEMS[name] = self
    def B(self, name, u0, u1, y0, y1, d0, d1, faces, rot=None):
        """viewer coords: u left->right seen from the front, d depth from the front (model faces north: x = 16-u, z = d)"""
        e = {"name": name, "from": [16 - u1, y0, d0], "to": [16 - u0, y1, d1], "faces": dict(faces)}
        if rot:
            ou, oy, od = rot[2]
            e["rotation"] = {"angle": rot[1], "axis": rot[0], "origin": [16 - ou, oy, od]}
        self.G.append(e)
    def paint(self, kind, stretch=None):
        def deco(fn):
            self.PAINT[kind] = fn
            if stretch: self.STRETCH[kind] = stretch
            return fn
        return deco
def LR(k): return {"east": k, "west": k}
def SIDES4(k): return {"north": k, "south": k, "east": k, "west": k}

def M(fn):
    """turn a material(u, v, w, h, seed) into a face painter"""
    def painter(t, x, y, w, h, V, kind=""):
        raster(t, x, y, w, h, lambda u, v: fn(u, v, w, h, V))
    return painter

def _seed(V, k): return seed_of(k + str(V["base"]))
GENERIC = {
    "body": M(lambda u, v, w, h, V: plastic(V["base"], u, v, w, h, _seed(V, "body"))),
    "body_top": M(lambda u, v, w, h, V: plastic(tone(V["base"], 1.04), u, v, w, h, _seed(V, "top"), 0.4)),
    "side": M(lambda u, v, w, h, V: plastic(tone(V["base"], 0.95), u, v, w, h, _seed(V, "side"))),
    "under": M(lambda u, v, w, h, V: tone(V["base"], 0.6)),
    "trim": M(lambda u, v, w, h, V: plastic(tone(V["base"], 0.88), u, v, w, h, _seed(V, "trim"), 0.3)),
    "back": M(lambda u, v, w, h, V: plastic(tone(V["base"], 0.92), u, v, w, h, _seed(V, "back"), 0.5)),
    "metal": M(lambda u, v, w, h, V: metal(METAL, u, v, w, h, 11)),
    "chrome": M(lambda u, v, w, h, V: metal((206, 208, 212), u, v, w, h, 12)),
    "dark": M(lambda u, v, w, h, V: plastic((48, 48, 52), u, v, w, h, 13, 0.4)),
    "rubber": M(lambda u, v, w, h, V: rubber(u, v, w, h, 14)),
    "wood": M(lambda u, v, w, h, V: wood(WOOD, u, v, w, h, 21)),
    "wood_end": M(lambda u, v, w, h, V: tone(WOOD, 0.8 + 0.06 * (fbm(u, v, 22) - 0.5))),
    "pwood": M(lambda u, v, w, h, V: painted_wood(V["base"], u, v, w, h, _seed(V, "pw"))),
    "pwood_dark": M(lambda u, v, w, h, V: painted_wood(tone(V["base"], 0.82), u, v, w, h, _seed(V, "pwd"))),
    "tin": M(lambda u, v, w, h, V: tin(V["base"], u, v, w, h, _seed(V, "tin"))),
    "tin_dark": M(lambda u, v, w, h, V: tin(tone(V["base"], 0.8), u, v, w, h, _seed(V, "tind"))),
    "stone": M(lambda u, v, w, h, V: stone_mat(u, v, w, h, 31)),
    "water": M(lambda u, v, w, h, V: water_mat(u, v, w, h, 41)),
    "rope": M(lambda u, v, w, h, V: tone((214, 196, 158), 0.92 + 0.12 * ((int(v * 1.5 + u) % 2)))),
}
GENERIC_STRETCH = {"under": (4, 4), "back": (8, 8)}

def over(base, col, cov):
    """blend colour col over base with coverage cov in 0..1"""
    cov = max(0.0, min(1.0, cov))
    return mix(base, col, cov)
def cov(d, soft=0.35):
    """coverage of a shape from its signed distance (smooth edge)"""
    return max(0.0, min(1.0, 0.5 - d / soft))

# ######################################################################## SET: MODERN HOME
# --------------------------------------------------------------------- 1. TV on a stand
it = Item("tv", "Телевизор", "TV", [(0.5, 15.5, 0, 11.5, 5, 10.5)])
it.B("panel", 0.5, 15.5, 3, 11.5, 7, 8, {"north": "tv_front", "south": "tv_back", "up": "trim", "down": "trim", **LR("trim")})
it.B("neck", 7, 9, 0.5, 3, 7.25, 8.25, {**SIDES4("chrome")})
it.B("foot", 4, 12, 0, 0.5, 5, 10.5, {"up": "foot_top", "down": "under", **SIDES4("chrome")})
@it.paint("tv_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "tvf")
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd, 0.3)
        g = rrect(u, v, 1, 1, w - 1, h - 2, 0.4)
        if g < 0.3:
            c = over(c, screen(u - 1, v - 1, w - 2, h - 3, sd), cov(g))
        if circle(u, v, w - 2.5, h - 1, 0.45) < 0: c = (120, 210, 150)               # standby LED
        if circle(u, v, w / 2, h - 1, 0.6) < 0: c = tone(V["base"], 0.75)            # logo
        return c
    raster(t, x, y, w, h, f)
@it.paint("tv_back")
def _(t, x, y, w, h, V):
    sd = _seed(V, "tvb")
    def f(u, v):
        c = plastic(tone(V["base"], 0.95), u, v, w, h, sd, 0.4)
        r = rrect(u, v, w / 2 - 6, 2.5, w / 2 + 6, h - 3, 1.5)
        c = over(c, tone(V["base"], 0.88), cov(r) * 0.8)
        if r < 0 and 4 < v < h - 5 and (int(v) % 2 == 0) and abs(u - w / 2) < 4.5: c = tone(c, 0.7)     # vents
        return c
    raster(t, x, y, w, h, f)
it.paint("foot_top")(M(lambda u, v, w, h, V: metal((206, 208, 212), u, v, w, h, 3)))

# --------------------------------------------------------------------- 2. wall TV
it = Item("tv_wall", "Телевизор на стену", "Wall TV", [(0.5, 15.5, 3.5, 12, 14.5, 16)], wall=True)
it.B("panel", 0.5, 15.5, 3.5, 12, 14.5, 16, {"north": "tv_front", "up": "trim", "down": "trim", **LR("trim")})
it.PAINT["tv_front"] = ITEMS["tv"].PAINT["tv_front"]

# --------------------------------------------------------------------- 3. laptop
it = Item("laptop", "Ноутбук", "Laptop", [(3, 13, 0, 7, 3.5, 12)])
it.B("base", 3, 13, 0, 0.5, 3.5, 10.5, {"up": "keyboard", "down": "under", "north": "trim", **LR("trim"), "south": "trim"})
it.B("lid", 3, 13, 0.5, 7.5, 10, 10.5, {"north": "screen", "south": "lid_back", "up": "trim", **LR("trim")},
     rot=("x", 22.5, (8, 0.5, 10.5)))
@it.paint("keyboard")
def _(t, x, y, w, h, V):
    sd = _seed(V, "kb"); keycol = (40, 40, 44) if not dark_variant(V) else (30, 30, 32)
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd, 0.2)
        if rrect(u, v, w / 2 - 3.2, 0.8, w / 2 + 3.2, 4.6, 0.6) < 0: c = tone(V["base"], 0.92)          # touchpad (front)
        if 5.6 <= v < 13.2 and 1.2 < u < w - 1.2:                                   # keyboard well with fine key grid
            c = tone(keycol, 1.0 + 0.05 * (fbm(u, v, 3) - 0.5))
            row = (v - 5.6) / 1.9
            if (v - 5.6) % 1.9 < 0.35: c = tone(keycol, 1.35)
            elif int(row) > 0 and (u - 1.2 + (int(row) % 2) * 0.8) % 1.8 < 0.3: c = tone(keycol, 1.35)
        return c
    raster(t, x, y, w, h, f)
@it.paint("screen")
def _(t, x, y, w, h, V):
    sd = _seed(V, "scr")
    def f(u, v):
        c = plastic(tone(V["base"], 0.9), u, v, w, h, sd, 0.2)
        if 0.8 < u < w - 0.8 and 0.8 < v < h - 1.8:
            su, sv = (u - 0.8) / (w - 1.6), (v - 0.8) / (h - 2.6)
            sky = mix((92, 150, 210), (190, 220, 240), sv)
            hill = sv > 0.72 + 0.08 * math.sin(su * 6)
            c = mix((96, 150, 96), (74, 124, 80), sv) if hill else sky
            if 0.38 < su < 0.62 and sv > 0.9: c = (230, 236, 240)                  # dock
            c = mix(c, (255, 255, 255), 0.08 * math.exp(-((su + sv * 0.6 - 0.45) ** 2) / 0.01))
        return c
    raster(t, x, y, w, h, f)
@it.paint("lid_back")
def _(t, x, y, w, h, V):
    sd = _seed(V, "lid")
    raster(t, x, y, w, h, lambda u, v: over(plastic(V["base"], u, v, w, h, sd, 0.3), tone(V["base"], 1.15), cov(circle(u, v, w / 2, h / 2, 1.5))))

# --------------------------------------------------------------------- 4. game console + controller
it = Item("console", "Приставка", "Game Console", [(3.5, 12.5, 0, 1.5, 6, 12), (5.5, 10.5, 0, 0.75, 0.75, 4)])
it.B("body", 3.5, 12.5, 0, 1.5, 6, 12, {"north": "console_front", "south": "back", "up": "console_top", "down": "under", **LR("side")})
it.B("pad", 5.5, 10.5, 0, 0.75, 1.5, 4, {"up": "pad_top", "north": "pad_edge", "south": "pad_edge", **LR("pad_edge"), "down": "under"})
it.B("grip_l", 5.5, 6.75, 0, 0.75, 0.75, 1.5, {"up": "pad_edge", "north": "pad_edge", **LR("pad_edge"), "down": "under"})
it.B("grip_r", 9.25, 10.5, 0, 0.75, 0.75, 1.5, {"up": "pad_edge", "north": "pad_edge", **LR("pad_edge"), "down": "under"})
@it.paint("console_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "cf")
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd)
        if 2.5 < u < 10.5 and 1.1 < v < 1.7: c = (30, 30, 34)                      # disc slot
        if circle(u, v, w - 2.5, 1.5, 0.5) < 0: c = (130, 200, 250)
        return c
    raster(t, x, y, w, h, f)
@it.paint("console_top")
def _(t, x, y, w, h, V):
    sd = _seed(V, "ct")
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd, 0.3)
        if u > w - 7.5 and u < w - 1.5 and 2 < v < h - 2 and int(v) % 2 == 0: c = tone(c, 0.72)   # vents
        return c
    raster(t, x, y, w, h, f)
def pad_col(V): return (236, 234, 228) if dark_variant(V) else tone(V["base"], 0.98)
@it.paint("pad_top")
def _(t, x, y, w, h, V):
    sd = _seed(V, "pad"); pc = pad_col(V)
    def f(u, v):
        c = plastic(pc, u, v, w, h, sd, 0.3)
        for (cx, cy) in ((2.5, 2.6), (7.2, 3.6)):
            if circle(u, v, cx, cy, 0.8) < 0: c = (54, 54, 58)                     # sticks
        for (cx, cy, col) in ((7.6, 1.2, (110, 190, 130)), (8.6, 2.1, (220, 110, 100)), (6.6, 2.1, (100, 150, 220))):
            if circle(u, v, cx, cy, 0.42) < 0: c = col
        if (abs(u - 1.5) < 0.35 and 2.9 < v < 4.6) or (abs(v - 3.7) < 0.35 and 0.6 < u < 2.4): c = (70, 70, 74)
        return c
    raster(t, x, y, w, h, f)
it.paint("pad_edge")(M(lambda u, v, w, h, V: plastic(tone(pad_col(V), 0.86), u, v, w, h, 5, 0.2)))

# --------------------------------------------------------------------- 5. floor speaker
it = Item("speaker", "Колонка", "Speaker", [(4, 12, 0, 13.5, 4.5, 12)], sound="wood")
it.B("box", 4.5, 11.5, 0.5, 13.5, 5, 11.5, {"north": "speaker_front", "south": "back", "up": "speaker_top", **LR("speaker_side")})
it.B("plinth", 4, 12, 0, 0.5, 4.5, 12, {"up": "chrome", "down": "under", **SIDES4("chrome")})
def cabinet(V): return WOOD_DARK if dark_variant(V) else V["base"]
@it.paint("speaker_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "spk"); cone = (36, 36, 40)
    def f(u, v):
        c = painted_wood(cabinet(V), u, v, w, h, sd, True)
        for (cy, r) in ((5, 2.4), (15.5, 4.6)):
            d = circle(u, v, w / 2, cy, r)
            if d < 0.9:
                surround = metal((150, 152, 156), u, v, w, h, 7)
                c = over(c, surround, cov(d - 0.9))
                if d < 0:
                    k = 0.75 + 0.5 * max(0, 1 - math.hypot(u - w / 2 + 0.6, v - cy + 0.6) / r)
                    c = tone(cone, k)
                    if math.hypot(u - w / 2, v - cy) < r * 0.3: c = tone((70, 70, 76), 1.1)
        return c
    raster(t, x, y, w, h, f)
it.paint("speaker_side")(M(lambda u, v, w, h, V: painted_wood(cabinet(V), u, v, w, h, _seed(V, "spks"), True)))
it.paint("speaker_top")(M(lambda u, v, w, h, V: painted_wood(tone(cabinet(V), 1.03), u, v, w, h, _seed(V, "spkt"))))

# --------------------------------------------------------------------- 6. desk fan
it = Item("fan", "Вентилятор", "Desk Fan", [(4, 12, 0, 1, 5, 11), (3, 13, 2.5, 12.5, 6.75, 11)], cutout=True)
it.B("base", 5, 11, 0, 1, 5, 11, {"up": "fan_base", "down": "under", **SIDES4("trim")})
it.B("pole", 7.5, 8.5, 1, 6, 8.25, 9.25, {**SIDES4("chrome")})
it.B("motor", 6.5, 9.5, 6, 9, 8.5, 11, {"south": "motor_back", "up": "side", "down": "side", **LR("side")})
it.B("guard_front", 3, 13, 2.5, 12.5, 7, 7, {"north": "guard", "south": "guard"})
it.B("blades", 3.5, 12.5, 3, 12, 7.6, 7.6, {"north": "blades", "south": "blades"})
it.B("hub", 7.25, 8.75, 6.75, 8.25, 6.75, 7, {"north": "hub", **LR("trim"), "up": "trim", "down": "trim"})
@it.paint("guard")
def _(t, x, y, w, h, V):
    cx, cy, R = w / 2, h / 2, w / 2 - 0.3
    def f(u, v):
        d = math.hypot(u - cx, v - cy)
        col = metal((156, 160, 166), u, v, w, h, 9)
        a = 0.0
        a = max(a, cov(abs(d - R + 0.55) - 0.55, 0.3))                    # outer ring
        a = max(a, cov(abs(d - R * 0.62) - 0.3, 0.3))                    # inner ring
        if d > 1.6 and d < R: a = max(a, cov(min(abs(u - cx), abs(v - cy)) - 0.28, 0.3) * 0.95)
        return col + (255 * (1 if a > 0.45 else 0),)
    raster(t, x, y, w, h, f)
@it.paint("blades")
def _(t, x, y, w, h, V):
    cx, cy = w / 2, h / 2
    def f(u, v):
        d = math.hypot(u - cx, v - cy); a = math.atan2(v - cy, u - cx)
        lobe = math.cos(3 * (a - 0.25 * d / (w / 2)))
        on = 1.5 < d < w / 2 - 1 and lobe > 0.35
        c = plastic((176, 204, 222), u, v, w, h, 4, 0.2)                          # clear blue blades, as on real fans
        return tone(c, 1.0 - 0.02 * d) + ((255 if on else 0),)
    raster(t, x, y, w, h, f)
it.paint("hub")(M(lambda u, v, w, h, V: plastic(tone(V["base"], 1.05), u, v, w, h, 6)))
@it.paint("fan_base")
def _(t, x, y, w, h, V):
    sd = _seed(V, "fb")
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd, 0.4)
        for k in range(3):
            if circle(u, v, 3.5 + k * 2, 2.5, 0.6) < 0: c = (120, 200, 150) if k == 0 else tone(V["base"], 0.75)
        return c
    raster(t, x, y, w, h, f)
@it.paint("motor_back")
def _(t, x, y, w, h, V):
    sd = _seed(V, "mb")
    raster(t, x, y, w, h, lambda u, v: tone(plastic(tone(V["base"], 0.95), u, v, w, h, sd), 0.75 if 1 < u < w - 1 and int(v) % 2 == 1 else 1))

# --------------------------------------------------------------------- 7. air conditioner
it = Item("aircon", "Кондиционер", "Air Conditioner", [(1, 15, 10.5, 14.5, 12.5, 16)], wall=True)
it.B("unit", 1, 15, 10.5, 14.5, 12.5, 16, {"north": "ac_front", "down": "ac_bottom", "up": "body_top", **LR("side")})
@it.paint("ac_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "ac")
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd)
        if abs(v - 2.2) < 0.25 and 1.5 < u < w - 1.5: c = tone(c, 0.86)
        if circle(u, v, w - 3.5, 4.5, 0.45) < 0: c = (120, 200, 250)
        if 1.5 < u < 6 and abs(v - 4.5) < 0.3: c = tone(V["base"], 0.8)
        return c
    raster(t, x, y, w, h, f)
@it.paint("ac_bottom")
def _(t, x, y, w, h, V):
    sd = _seed(V, "acb")
    raster(t, x, y, w, h, lambda u, v: tone(plastic(tone(V["base"], 0.9), u, v, w, h, sd), 0.45 if 1 < v < 5 and 1 < u < w - 1 and int(v * 2) % 2 == 0 else 1))

# --------------------------------------------------------------------- 8. washing machine (on small feet)
it = Item("washer", "Стиральная машина", "Washing Machine", [(1, 15, 0, 15, 1, 15.5)])
it.B("body", 1, 15, 0.75, 15, 1.5, 15.5, {"north": "washer_front", "south": "back", "up": "washer_top", "down": "under", **LR("side")})
it.B("knob", 11, 12.5, 12.5, 14, 1, 1.5, {"north": "knob", **LR("chrome"), "up": "chrome", "down": "chrome"})
for k, (u0, d0) in enumerate(((1.5, 2), (13.5, 2), (1.5, 14), (13.5, 14))):
    it.B(f"foot_{k}", u0, u0 + 1, 0, 0.75, d0, d0 + 1, {**SIDES4("rubber"), "down": "rubber"})
@it.paint("washer_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "wf")
    cx, cy = w / 2, 17.5
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd)
        if abs(v - 6.3) < 0.3: c = tone(c, 0.84)                                   # control panel seam
        if rrect(u, v, 2, 1.6, 8.5, 4.6, 0.5) < 0: c = tone(V["base"], 0.93 if v > 2 else 0.85)     # drawer
        if rrect(u, v, 12, 1.8, 19, 4.4, 0.4) < 0:                                 # display
            c = (36, 44, 42)
            if (abs(v - 3.1) < 0.45) and (13 < u < 14 or 15 < u < 16): c = (120, 220, 160)
        d = math.hypot(u - cx, v - cy)
        ring = metal((196, 198, 202), u, v, w, h, 8)
        ring = tone(ring, 1.12 - 0.25 * ((v - cy) / 9 + 0.5))                      # lit from above
        c = over(c, tone(V["base"], 0.8), cov(d - 9.4, 0.5) * 0.7)                  # soft seat shadow
        c = over(c, ring, cov(d - 9.0))
        glass_c = mix((70, 84, 100), (28, 32, 40), min(1, d / 6.5))
        if d < 5.5 and v > cy: glass_c = mix(glass_c, tone(V["base"] if not dark_variant(V) else (190, 150, 160), 0.8), 0.35)  # laundry
        glass_c = mix(glass_c, (230, 240, 250), 0.35 * cov(abs(d - 4.8) - 0.5) * (1 if (u < cx and v < cy) else 0))
        c = over(c, glass_c, cov(d - 6.6))
        if rrect(u, v, cx + 7.4, cy - 1.5, cx + 8.4, cy + 1.5, 0.4) < 0: c = tone((196, 198, 202), 0.85)   # handle
        return c
    raster(t, x, y, w, h, f)
it.paint("washer_top")(M(lambda u, v, w, h, V: plastic(tone(V["base"], 1.03), u, v, w, h, _seed(V, "wt"), 0.3)))
@it.paint("knob")
def _(t, x, y, w, h, V):
    raster(t, x, y, w, h, lambda u, v: (60, 62, 68) if abs(u - w / 2) < 0.3 and v < h / 2 else metal((206, 208, 212), u, v, w, h, 2))

# --------------------------------------------------------------------- 9. robot vacuum
it = Item("vacuum", "Робот-пылесос", "Robot Vacuum", [(3, 13, 0, 1.25, 3, 13)])
it.B("main", 4, 12, 0, 1, 3, 13, {"up": "vac_top", "north": "vac_bumper", "south": "vac_side", "down": "under"})
it.B("side_l", 3, 4, 0, 1, 4, 12, {"up": "vac_rim", "east": "vac_side", "north": "vac_side", "south": "vac_side", "down": "under"})
it.B("side_r", 12, 13, 0, 1, 4, 12, {"up": "vac_rim", "west": "vac_side", "north": "vac_side", "south": "vac_side", "down": "under"})
it.B("button", 7, 9, 1, 1.25, 7, 9, {"up": "vac_button", **SIDES4("trim")})
@it.paint("vac_top")
def _(t, x, y, w, h, V):
    sd = _seed(V, "vt")
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd, 0.3)
        if abs(v - 4.2) < 0.3: c = tone(c, 0.8)                                    # bumper seam (front = top row)
        if rrect(u, v, w / 2 - 2.2, 0.8, w / 2 + 2.2, 2.6, 0.6) < 0: c = (40, 42, 48)
        c = over(c, tone(V["base"], 0.9), cov(abs(math.hypot(u - w / 2, v - h / 2) - 5.5) - 0.25) * 0.6)
        return c
    raster(t, x, y, w, h, f)
it.paint("vac_rim")(M(lambda u, v, w, h, V: plastic(tone(V["base"], 0.94), u, v, w, h, _seed(V, "vr"), 0.2)))
it.paint("vac_side")(M(lambda u, v, w, h, V: plastic(tone(V["base"], 0.78), u, v, w, h, _seed(V, "vs"), 0.2)))
it.paint("vac_bumper")(M(lambda u, v, w, h, V: plastic((56, 58, 64), u, v, w, h, 3, 0.4)))
@it.paint("vac_button")
def _(t, x, y, w, h, V):
    raster(t, x, y, w, h, lambda u, v: (120, 210, 255) if abs(math.hypot(u - w / 2, v - h / 2) - 1.1) < 0.3 else plastic(tone(V["base"], 0.92), u, v, w, h, 2))

# --------------------------------------------------------------------- 10. router
it = Item("router", "Роутер", "Router", [(4.5, 11.5, 0, 5.5, 6.5, 10.5)])
it.B("body", 4.5, 11.5, 0, 1.5, 6.5, 10.5, {"north": "router_front", "south": "back", "up": "router_top", "down": "under", **LR("side")})
it.B("ant_l", 5, 5.5, 1.5, 5.5, 9.5, 10, {**SIDES4("antenna"), "up": "antenna"})
it.B("ant_r", 10.5, 11, 1.5, 5.5, 9.5, 10, {**SIDES4("antenna"), "up": "antenna"})
@it.paint("router_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "rf")
    def f(u, v):
        c = plastic(V["base"], u, v, w, h, sd)
        for k in range(4):
            if circle(u, v, 3.5 + k * 2, 1.4, 0.42) < 0: c = (120, 220, 150) if k != 2 else (250, 200, 90)
        return c
    raster(t, x, y, w, h, f)
@it.paint("router_top")
def _(t, x, y, w, h, V):
    sd = _seed(V, "rt")
    raster(t, x, y, w, h, lambda u, v: tone(plastic(V["base"], u, v, w, h, sd, 0.3), 0.75 if 2 < u < w - 2 and 1.5 < v < h - 1.5 and int(u) % 2 == 0 and int(v) % 2 == 0 else 1))
it.paint("antenna")(M(lambda u, v, w, h, V: plastic(tone(V["base"], 0.7) if not dark_variant(V) else (40, 40, 44), u, v, w, h, 1, 0.2)))

# ######################################################################## SET: YARD & PLAYGROUND
# --------------------------------------------------------------------- 11. swing (A-frame)
it = Item("swing", "Качели", "Swing", [(0.5, 15.5, 0, 15.5, 1.5, 14.5)], set="yard", sound="wood")
for side, (u0, u1) in (("l", (1, 2)), ("r", (14, 15))):
    for k, ang in (("f", -22.5), ("b", 22.5)):
        it.B(f"leg_{side}{k}", u0, u1, 0, 15, 7.5, 8.5, {**SIDES4("wood"), "down": "wood_end"}, rot=("x", ang, ((u0 + u1) / 2, 15, 8)))
it.B("beam", 0.5, 15.5, 14.5, 15.5, 7.5, 8.5, {"north": "wood", "south": "wood", "up": "wood", "down": "wood", **LR("wood_end")})
it.B("chain_l", 4, 4.25, 4, 14.5, 7.875, 8.125, {**SIDES4("chain")})
it.B("chain_r", 11.75, 12, 4, 14.5, 7.875, 8.125, {**SIDES4("chain")})
it.B("seat", 3.5, 12.5, 3.5, 4, 6.5, 9.5, {"up": "seat_top", "down": "pwood_dark", **SIDES4("pwood_dark")})
it.paint("chain")(M(lambda u, v, w, h, V: metal((150, 152, 156), u, v, w, h, 2) if int(v * 2) % 2 else tone(METAL, 0.7)))
it.paint("seat_top")(M(lambda u, v, w, h, V: painted_wood(V["base"], u, v, w, h, _seed(V, "seat"), False, 6)))

# --------------------------------------------------------------------- 12. slide
it = Item("slide", "Горка", "Slide", [(3, 13, 0, 13, 11, 15), (3.5, 12.5, 0, 10, 1, 11)], set="yard")
for side, (u0, u1) in (("l", (3, 4)), ("r", (12, 13))):
    it.B(f"rail_{side}", u0, u1, 0, 13, 14, 15, {**SIDES4("wood"), "up": "wood_end", "down": "wood_end"})
    it.B(f"guard_{side}", u0, u1, 9.5, 13, 11, 14, {"north": "pwood", "up": "pwood", **LR("pwood")})
for k, y in enumerate((2.5, 5, 7.5)):
    it.B(f"rung_{k}", 4, 12, y, y + 0.5, 14.25, 14.75, {"north": "wood", "south": "wood", "up": "wood", "down": "wood"})
it.B("platform", 4, 12, 9.5, 10, 11, 14, {"up": "deck", "down": "wood", "north": "wood"})
it.B("chute", 4, 12, 9.5, 10, -3.14, 11, {"up": "chute", "down": "tin_dark", **LR("tin_dark")}, rot=("x", -45, (8, 10, 11)))
for side, (u0, u1) in (("l", (3.5, 4)), ("r", (12, 12.5))):
    it.B(f"lip_{side}", u0, u1, 9.5, 11, -3.14, 11, {"up": "tin", **LR("tin"), "down": "tin_dark"}, rot=("x", -45, (8, 10, 11)))
@it.paint("chute")
def _(t, x, y, w, h, V):
    sd = _seed(V, "chute")
    def f(u, v):
        c = tin(tone(V["base"], 1.05), u, v, w, h, sd)
        c = tone(c, 1 + 0.12 * math.exp(-((u - w * 0.35) ** 2) / 4))             # glossy run line
        return c
    raster(t, x, y, w, h, f)
it.paint("deck")(M(lambda u, v, w, h, V: wood(WOOD, u, v, w, h, 23, False, 2)))

# --------------------------------------------------------------------- 13. sandbox
it = Item("sandbox", "Песочница", "Sandbox", [(0.5, 15.5, 0, 2.5, 0.5, 15.5)], set="yard", sound="wood")
it.B("front", 0.5, 15.5, 0, 2.5, 0.5, 1.5, {"north": "board", "south": "board", "up": "board_top", **LR("wood_end")})
it.B("back", 0.5, 15.5, 0, 2.5, 14.5, 15.5, {"north": "board", "south": "board", "up": "board_top", **LR("wood_end")})
it.B("left", 0.5, 1.5, 0, 2.5, 1.5, 14.5, {**LR("board"), "up": "board_top"})
it.B("right", 14.5, 15.5, 0, 2.5, 1.5, 14.5, {**LR("board"), "up": "board_top"})
it.B("sand", 1.5, 14.5, 0, 1.5, 1.5, 14.5, {"up": "sand"})
it.B("bucket", 10, 12.5, 1.5, 3.5, 9, 11.5, {"up": "bucket_top", **SIDES4("bucket")})
it.B("spade", 3.5, 7, 1.5, 1.75, 4, 5, {"up": "toy", **SIDES4("toy")})
it.paint("board")(M(lambda u, v, w, h, V: painted_wood(V["base"], u, v, w, h, _seed(V, "board"), False)))
it.paint("board_top")(M(lambda u, v, w, h, V: wood(WOOD, u, v, w, h, 24)))
@it.paint("sand")
def _(t, x, y, w, h, V):
    def f(u, v):
        c = sand_mat(u, v, w, h, 51)
        d = math.hypot(u - 8, v - 18)
        if d < 3.4: c = tone(c, 1.05 - 0.08 * (v - 18) / 3.4)                   # small mound, lit from above
        c = tone(c, edge_ao(u, v, w, h, 0.25, 1.2))
        return c
    raster(t, x, y, w, h, f)
def toy(V): return {"red": (70, 130, 200), "blue": (230, 190, 70), "mint": (220, 100, 90), "yellow": (90, 160, 210)}.get(
    next(k for k, vv in SETS["yard"].items() if vv is V), (220, 100, 90))
it.paint("toy")(M(lambda u, v, w, h, V: plastic(toy(V), u, v, w, h, 3)))
it.paint("bucket")(M(lambda u, v, w, h, V: plastic(toy(V), u, v, w, h, 4)))
@it.paint("bucket_top")
def _(t, x, y, w, h, V):
    raster(t, x, y, w, h, lambda u, v: plastic(toy(V), u, v, w, h, 5) if min(u, v, w - u, h - v) < 0.8 else sand_mat(u, v, w, h, 6))

# --------------------------------------------------------------------- 14. seesaw
it = Item("seesaw", "Качели-балансир", "Seesaw", [(0.5, 15.5, 0, 6, 6.5, 9.5)], set="yard", sound="wood")
it.B("pivot", 7, 9, 0, 2.5, 6, 10, {**SIDES4("tin"), "up": "tin"})
ROT = ("z", 22.5, (8, 2.75, 8))
it.B("plank", 0.5, 15.5, 2.5, 3.25, 6.5, 9.5, {"up": "wood", "down": "wood", "north": "wood", "south": "wood", **LR("wood_end")}, rot=ROT)
for side, (u0, u1) in (("l", (1, 4)), ("r", (12, 15))):
    it.B(f"pad_{side}", u0, u1, 3.25, 3.75, 6.75, 9.25, {"up": "cushion", **SIDES4("cushion")}, rot=ROT)
for side, (u0, u1) in (("l", (4.25, 4.75)), ("r", (11.25, 11.75))):
    it.B(f"handle_{side}", u0, u1, 3.25, 5.75, 7.75, 8.25, {**SIDES4("tin_dark"), "up": "tin_dark"}, rot=ROT)
it.paint("cushion")(M(lambda u, v, w, h, V: fabric(tone(V["base"], 0.95), u, v, w, h, 7)))

# --------------------------------------------------------------------- 15. spring rider (little car)
it = Item("spring_rider", "Качалка на пружине", "Spring Rider", [(4, 12, 0, 9, 3, 13)], set="yard")
it.B("plate", 5, 11, 0, 0.5, 5, 11, {"up": "metal", "down": "under", **SIDES4("metal")})
it.B("spring", 7, 9, 0.5, 4, 7, 9, {**SIDES4("coil")})
it.B("car", 4.5, 11.5, 4, 7, 3, 13, {"north": "car_front", "south": "car_back", "up": "car_top", "down": "tin_dark", **LR("car_side")})
it.B("seat", 5.5, 10.5, 7, 7.75, 8.5, 11.5, {"up": "cushion", "north": "cushion", **LR("cushion")})
it.B("post", 7.5, 8.5, 7, 8.5, 5.5, 6.25, {**SIDES4("chrome")})
it.B("bar", 5.5, 10.5, 8.5, 9, 5.5, 6.25, {**SIDES4("rubber"), "up": "rubber", "down": "rubber"})
it.PAINT["cushion"] = ITEMS["seesaw"].PAINT["cushion"]
@it.paint("coil")
def _(t, x, y, w, h, V):
    raster(t, x, y, w, h, lambda u, v: tone(metal((200, 160, 70), u, v, w, h, 3), 0.7 + 0.45 * abs(math.sin((v + u * 0.25) * math.pi / 1.3))))
@it.paint("car_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "carf")
    def f(u, v):
        c = tin(V["base"], u, v, w, h, sd)
        for cx in (2.2, w - 2.2):
            d = circle(u, v, cx, 2.6, 1.1)
            c = over(c, mix((255, 246, 210), (220, 200, 150), max(0, (u - cx + 1) / 2.2)), cov(d))
        if 4.5 < u < w - 4.5 and 3.6 < v < 4.6 and int(u) % 2 == 0: c = metal((190, 192, 196), u, v, w, h, 4)   # grille
        return c
    raster(t, x, y, w, h, f)
@it.paint("car_back")
def _(t, x, y, w, h, V):
    sd = _seed(V, "carb")
    raster(t, x, y, w, h, lambda u, v: over(tin(V["base"], u, v, w, h, sd), (210, 70, 60), cov(min(rrect(u, v, 1.3, 1.6, 3.2, 2.8, 0.3), rrect(u, v, w - 3.2, 1.6, w - 1.3, 2.8, 0.3)))))
@it.paint("car_side")
def _(t, x, y, w, h, V):
    sd = _seed(V, "cars")
    def f(u, v):
        c = tin(V["base"], u, v, w, h, sd)
        for cx in (4.5, w - 4.5):
            d = math.hypot(u - cx, v - (h - 2))
            c = over(c, tone(V["base"], 0.6), cov(d - 2.4))                           # wheel arch shadow
            c = over(c, rubber(u, v, w, h, 5), cov(d - 2.0))
            c = over(c, metal((200, 202, 206), u, v, w, h, 6), cov(d - 0.9))
        return c
    raster(t, x, y, w, h, f)
@it.paint("car_top")
def _(t, x, y, w, h, V):
    sd = _seed(V, "cart")
    def f(u, v):
        c = tin(tone(V["base"], 1.03), u, v, w, h, sd)
        g = rrect(u, v, 1.8, 1.6, w - 1.8, 5.6, 0.8)
        c = over(c, mix((150, 196, 220), (210, 232, 244), max(0, 1 - v / 6)), cov(g))
        return c
    raster(t, x, y, w, h, f)

# --------------------------------------------------------------------- 16. fountain
it = Item("fountain", "Фонтан", "Fountain", [(1, 15, 0, 4, 1, 15), (5, 11, 4, 11, 5, 11)], set="yard", cutout=True, sound="stone")
it.B("wall_f", 1, 15, 0, 4, 1, 2, {"north": "basin", "south": "stone", "up": "rim", **LR("stone")})
it.B("wall_b", 1, 15, 0, 4, 14, 15, {"north": "stone", "south": "basin", "up": "rim", **LR("stone")})
it.B("wall_l", 1, 2, 0, 4, 2, 14, {"east": "basin", "west": "stone", "up": "rim"})
it.B("wall_r", 14, 15, 0, 4, 2, 14, {"west": "basin", "east": "stone", "up": "rim"})
it.B("pool", 2, 14, 0, 3, 2, 14, {"up": "water"})
it.B("column", 7, 9, 3, 8, 7, 9, {**SIDES4("stone")})
it.B("bowl", 5, 11, 8, 8.75, 5, 11, {"down": "stone", **SIDES4("stone")})
it.B("bowl_f", 5, 11, 8.75, 9.75, 5, 5.5, {"north": "rim", "south": "rim", "up": "rim", **LR("rim")})
it.B("bowl_b", 5, 11, 8.75, 9.75, 10.5, 11, {"north": "rim", "south": "rim", "up": "rim", **LR("rim")})
it.B("bowl_l", 5, 5.5, 8.75, 9.75, 5.5, 10.5, {**LR("rim"), "up": "rim"})
it.B("bowl_r", 10.5, 11, 8.75, 9.75, 5.5, 10.5, {**LR("rim"), "up": "rim"})
it.B("bowl_water", 5.5, 10.5, 9.5, 9.5, 5.5, 10.5, {"up": "water"})
it.B("spout", 7.5, 8.5, 9.5, 11, 7.5, 8.5, {**SIDES4("stone"), "up": "stone"})
it.B("fall_f", 6, 10, 3, 8.75, 4.75, 4.75, {"north": "falls", "south": "falls"})
it.B("fall_b", 6, 10, 3, 8.75, 11.25, 11.25, {"north": "falls", "south": "falls"})
@it.paint("basin")
def _(t, x, y, w, h, V):
    def f(u, v):
        c = stone_mat(u, v, w, h, 32)
        if 2.2 < v < 4.2:                                                          # glazed tile band in the colourway
            tile = int(u // 2)
            c = plastic(V["base"] if tile % 2 else (232, 228, 214), u % 2, v - 2.2, 2, 2, 33 + tile, 0.2)
        return c
    raster(t, x, y, w, h, f)
it.paint("rim")(M(lambda u, v, w, h, V: tone(stone_mat(u, v, w, h, 34, 99), 1.08)))
@it.paint("falls")
def _(t, x, y, w, h, V):
    def f(u, v):
        strand = abs(math.sin(u * math.pi / 1.6))
        on = strand > 0.5 and fbm(u * 1.3, v * 0.12, 61) > 0.32
        return mix(WATER, (232, 246, 252), 0.3 + 0.4 * strand) + ((255 if on else 0),)
    raster(t, x, y, w, h, f)

# --------------------------------------------------------------------- 17. birdhouse
it = Item("birdhouse", "Скворечник", "Birdhouse", [(5, 11, 0, 15.5, 5, 10.5)], set="yard", sound="wood")
it.B("foot", 6.5, 9.5, 0, 0.5, 6.5, 9.5, {"up": "wood", "down": "wood_end", **SIDES4("wood_end")})
it.B("pole", 7.5, 8.5, 0.5, 9, 7.5, 8.5, {**SIDES4("wood")})
it.B("house", 5.5, 10.5, 9, 13, 6, 10, {"north": "house_front", "south": "pwood", **LR("pwood"), "down": "pwood_dark"})
it.B("gable", 6.5, 9.5, 13, 14, 6.25, 9.75, {"north": "pwood", "south": "pwood", **LR("pwood")})
it.B("gable_top", 7.5, 8.5, 14, 15, 6.25, 9.75, {"north": "pwood", "south": "pwood", **LR("pwood")})
it.B("roof_l", 3.8, 8, 14.75, 15.5, 5.5, 10.5, {"up": "shingle", "down": "wood", "north": "wood_end", "south": "wood_end", "east": "wood_end"}, rot=("z", -45, (8, 15.5, 8)))
it.B("roof_r", 8, 12.2, 14.75, 15.5, 5.5, 10.5, {"up": "shingle", "down": "wood", "north": "wood_end", "south": "wood_end", "west": "wood_end"}, rot=("z", 45, (8, 15.5, 8)))
it.B("perch", 7.75, 8.25, 10, 10.25, 5, 6, {**LR("wood_end"), "up": "wood_end", "north": "wood_end", "down": "wood_end"})
@it.paint("house_front")
def _(t, x, y, w, h, V):
    sd = _seed(V, "hf")
    raster(t, x, y, w, h, lambda u, v: over(painted_wood(V["base"], u, v, w, h, sd, False, 2), (34, 26, 22), cov(circle(u, v, w / 2, 3.2, 1.25))))
@it.paint("shingle")
def _(t, x, y, w, h, V):
    def f(u, v):
        row = int(v // 1.6); off = (row % 2) * 1.2
        k = 0.92 + 0.1 * (_h(int((u + off) // 2.4), row, 71) - 0.5)
        if (v % 1.6) > 1.3: k *= 0.8
        return tone(wood(WOOD_DARK, u, v, w, h, 72), k)
    raster(t, x, y, w, h, f)

# --------------------------------------------------------------------- 18. hammock
it = Item("hammock", "Гамак", "Hammock", [(0.5, 15.5, 0, 8, 5, 11)], set="yard")
it.B("base", 0.5, 15.5, 0, 1, 7.25, 8.75, {"up": "wood", "down": "under", **SIDES4("wood")})
it.B("post_l", 0.5, 1.5, 1, 8, 7.25, 8.75, {**SIDES4("wood"), "up": "wood_end"})
it.B("post_r", 14.5, 15.5, 1, 8, 7.25, 8.75, {**SIDES4("wood"), "up": "wood_end"})
for side, (u0, u1), ang in (("l", (1.5, 8), 22.5), ("r", (8, 14.5), -22.5)):      # +z angle lifts viewer-left
    it.B(f"cloth_{side}", u0, u1, 4.25, 4.5, 5, 11, {"up": "cloth", "down": "cloth_under", "north": "cloth_under", "south": "cloth_under"},
         rot=("z", ang, (8, 4.5, 8)))
it.B("pillow", 2.5, 5, 4.5, 5.5, 6, 10, {"up": "pillow", **SIDES4("pillow")}, rot=("z", 22.5, (8, 4.5, 8)))
@it.paint("cloth")
def _(t, x, y, w, h, V):
    def f(u, v):
        stripe = int(v // 2) % 3
        c = (V["base"], (236, 230, 214), tone(V["base"], 0.75))[stripe]
        c = fabric(c, u, v, w, h, 8)
        return tone(c, 1.02 - 0.08 * abs(v - h / 2) / (h / 2))
    raster(t, x, y, w, h, f)
it.paint("cloth_under")(M(lambda u, v, w, h, V: fabric(tone(V["base"], 0.75), u, v, w, h, 9)))
it.paint("pillow")(M(lambda u, v, w, h, V: fabric((236, 230, 214), u, v, w, h, 10)))

# --------------------------------------------------------------------- 19. wheelbarrow
it = Item("wheelbarrow", "Тачка", "Wheelbarrow", [(4, 12, 0, 6, 1, 16)], set="yard", cutout=True)
it.B("wheel", 7.5, 8.5, 0, 3, 1, 4, {**LR("wheel"), "north": "rubber", "south": "rubber", "down": "rubber"})
it.B("tray_f", 4, 12, 3, 6, 3, 3.5, {"north": "tin", "south": "tin", "up": "tin", **LR("tin")})
it.B("tray_b", 4, 12, 3, 6, 11.5, 12, {"north": "tin", "south": "tin", "up": "tin", **LR("tin")})
it.B("tray_l", 4, 4.5, 3, 6, 3.5, 11.5, {**LR("tin"), "up": "tin"})
it.B("tray_r", 11.5, 12, 3, 6, 3.5, 11.5, {**LR("tin"), "up": "tin"})
it.B("tray_bottom", 4.5, 11.5, 3, 3.5, 3.5, 11.5, {"down": "tin_dark"})
it.B("soil", 4.5, 11.5, 3.5, 5, 3.5, 11.5, {"up": "soil"})
for side, (u0, u1) in (("l", (4.5, 5)), ("r", (11, 11.5))):
    it.B(f"handle_{side}", u0, u1, 4, 4.5, 12, 16, {**LR("wood"), "up": "wood", "down": "wood", "south": "grip"})
    it.B(f"leg_{side}", u0, u1, 0, 3, 10.5, 11, {**SIDES4("metal"), "down": "metal"})
@it.paint("wheel")
def _(t, x, y, w, h, V):
    cx, cy = w / 2, h / 2
    def f(u, v):
        d = math.hypot(u - cx, v - cy)
        if d > w / 2: return (0, 0, 0, 0)
        if d > w / 2 - 1.3: return rubber(u, v, w, h, 3) + (255,)
        return tin(V["base"], u, v, w, h, 4) if d > 0.8 else metal(METAL, u, v, w, h, 5)
    raster(t, x, y, w, h, f)
it.paint("grip")(M(lambda u, v, w, h, V: rubber(u, v, w, h, 6)))
@it.paint("soil")
def _(t, x, y, w, h, V):
    def f(u, v):
        c = soil_mat(u, v, w, h, 81)
        for (px, py, col) in ((3, 3, (110, 170, 90)), (4, 2.2, (126, 186, 100)), (9.5, 10, (110, 170, 90)), (10.5, 11, (240, 210, 110)), (5, 12, (230, 150, 170))):
            if circle(u, v, px, py, 0.7) < 0: c = col
        return c
    raster(t, x, y, w, h, f)

# --------------------------------------------------------------------- 20. kiddie pool
it = Item("kiddie_pool", "Детский бассейн", "Kiddie Pool", [(1, 15, 0, 3, 1, 15)], set="yard")
it.B("ring_f", 2.5, 13.5, 0, 3, 1, 2.5, {"north": "ring", "south": "ring", "up": "ring_top", **LR("ring")})
it.B("ring_b", 2.5, 13.5, 0, 3, 13.5, 15, {"north": "ring", "south": "ring", "up": "ring_top", **LR("ring")})
it.B("ring_l", 1, 2.5, 0, 3, 2.5, 13.5, {**LR("ring"), "north": "ring", "south": "ring", "up": "ring_top"})
it.B("ring_r", 13.5, 15, 0, 3, 2.5, 13.5, {**LR("ring"), "north": "ring", "south": "ring", "up": "ring_top"})
it.B("water", 2.5, 13.5, 0, 2.25, 2.5, 13.5, {"up": "water"})
it.B("ball", 9, 11, 2.25, 4.25, 5, 7, {**SIDES4("ball"), "up": "ball_top"})
@it.paint("ring")
def _(t, x, y, w, h, V):
    def f(u, v):
        c = V["base"] if int(u // 3) % 2 == 0 else (238, 234, 226)
        k = 1.12 - 0.35 * ((v / max(1, h - 1)) - 0.35) ** 2 * 2.2                  # inflated tube: bright middle-top, darker bottom
        return tone(c, k * edge_ao(u, v, w, h, 0.1, 0.8))
    raster(t, x, y, w, h, f)
@it.paint("ring_top")
def _(t, x, y, w, h, V):
    raster(t, x, y, w, h, lambda u, v: tone(V["base"] if int((u if w > h else v) // 3) % 2 == 0 else (238, 234, 226), 1.12))
@it.paint("ball")
def _(t, x, y, w, h, V):
    raster(t, x, y, w, h, lambda u, v: plastic(((220, 80, 70), (240, 236, 226), (70, 130, 210), (240, 200, 80))[int(u) % 4], u, v, w, h, 3, 0.6))
it.paint("ball_top")(M(lambda u, v, w, h, V: plastic((240, 236, 226), u, v, w, h, 4)))

# ===================================================================== layout & checks
def face_dims(e, f):
    (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
    W, H, Dd = (x1 - x0) * D, (y1 - y0) * D, (z1 - z0) * D
    return {"north": (W, H), "south": (W, H), "east": (Dd, H), "west": (Dd, H), "up": (W, Dd), "down": (W, Dd)}[f]

def layout(item):
    stretch = {**GENERIC_STRETCH, **item.STRETCH}
    slots = set()
    for e in item.G:
        for f, k in e["faces"].items():
            assert k in item.PAINT or k in GENERIC, f"{item.name}: no painter for {k}"
            w, h = face_dims(e, f)
            if k in stretch: w, h = stretch[k]
            slots.add((k, max(1, math.ceil(w - 1e-6)), max(1, math.ceil(h - 1e-6))))
    def pack(order):
        sky, pos = [0] * S, {}
        for (k, w, h) in order:
            best = None
            for x in range(0, S - w + 1):
                y = max(sky[x:x + w])
                if y + h <= S and (best is None or (y, x) < best): best = (y, x)
            if best is None: return None
            y, x = best
            for i in range(x, x + w): sky[i] = y + h
            pos[(k, w, h)] = (x, y)
        return pos, max(sky)
    keys = [lambda s_: (-s_[2], -s_[1], s_[0]), lambda s_: (-s_[1], -s_[2], s_[0]), lambda s_: (-s_[1] * s_[2], s_[0])]
    results = [r for r in (pack(sorted(slots, key=k)) for k in keys) if r]
    assert results, f"{item.name}: faces do not fit one {S}x{S} sheet"
    return min(results, key=lambda r: r[1])[0], stretch

def uv_for(item, pos, stretch, e, f):
    k = item_kind = e["faces"][f]; w, h = face_dims(e, f)
    U = 16 / S
    if k in stretch:
        sw, sh = stretch[k]; x, y = pos[(k, sw, sh)]
        return [x * U, y * U, (x + sw) * U, (y + sh) * U]
    cw, ch = max(1, math.ceil(w - 1e-6)), max(1, math.ceil(h - 1e-6))
    x, y = pos[(k, cw, ch)]
    w, h = max(w, 0.5), max(h, 0.5)
    return [x * U, y * U, (x + w) * U, (y + h) * U]

def check_coplanar(item):
    out = []
    for e in item.G:
        if "rotation" in e: continue
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        for f in e["faces"]:
            if f in ("north", "south"): out.append((e["name"], f, "z", z0 if f == "north" else z1, (x0, x1), (y0, y1)))
            if f in ("east", "west"): out.append((e["name"], f, "x", x1 if f == "east" else x0, (z0, z1), (y0, y1)))
            if f in ("up", "down"): out.append((e["name"], f, "y", y1 if f == "up" else y0, (x0, x1), (z0, z1)))
    bad = []
    for i in range(len(out)):
        for j in range(i + 1, len(out)):
            a, b = out[i], out[j]
            if a[0] == b[0]: continue                       # both faces of a flat plane element
            if a[2] == b[2] and abs(a[3] - b[3]) < 1e-6:
                ov = lambda p, q: min(p[1], q[1]) - max(p[0], q[0]) > 1e-6
                if ov(a[4], b[4]) and ov(a[5], b[5]): bad.append((a[:2], b[:2]))
    assert not bad, f"{item.name}: coplanar overlapping faces {bad}"

# ===================================================================== output
root = sys.argv[1]
A_ = f"{root}/src/main/resources/assets/{MOD}"
# удаляем только свои файлы (буквы и вывески пишет tools/gen_signs.py — их не трогаем)
OWN = tuple(f"{n}_" for n in ITEMS)
for d in ("textures/block", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
    for f_ in os.listdir(f"{A_}/{d}"):
        if f_.startswith(OWN): os.remove(f"{A_}/{d}/{f_}")

blocks = []
for item in ITEMS.values():
    check_coplanar(item)
    for e in item.G:      # floor-resting faces cull against the block below, wall-backed faces against the wall
        if "down" in e["faces"] and e["from"][1] == 0: e.setdefault("cull", {})["down"] = "down"
        if "south" in e["faces"] and e["to"][2] == 16: e.setdefault("cull", {})["south"] = "south"
    pos, stretch = layout(item)
    for var, V in SETS[item.set].items():
        name = f"{item.name}_{var}"
        t = Tex()
        for (k, w, h), (x, y) in sorted(pos.items()):
            (item.PAINT.get(k) or GENERIC[k])(t, x, y, w, h, V)
        # cutout keeps only fully opaque or fully clear texels; solid models get no transparent texels at all
        a = t.img.getchannel("A").point(lambda q: 255 if q >= 128 else 0)
        t.img.putalpha(a)
        if not item.cutout:
            bg = Image.new("RGBA", (S, S), tuple(clamp(c) for c in tone(V["base"], 0.9)) + (255,)); bg.alpha_composite(t.img); t.img = bg
        t.img.save(f"{A_}/textures/block/{name}.png")
        els = []
        for e in item.G:
            fs = {}
            for f in e["faces"]:
                face = {"uv": [round(v, 4) for v in uv_for(item, pos, stretch, e, f)], "texture": "#t"}
                if e.get("cull", {}).get(f): face["cullface"] = e["cull"][f]
                fs[f] = face
            el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": fs}
            if "rotation" in e: el["rotation"] = e["rotation"]
            els.append(el)
        model = {"parent": "minecraft:block/block", "ambientocclusion": False,
                 "render_type": "minecraft:cutout" if item.cutout else "minecraft:solid",
                 "textures": {"t": f"{MOD}:block/{name}", "particle": f"{MOD}:block/{name}"}, "elements": els,
                 "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
                             "fixed": {"rotation": [0, 180, 0], "scale": [0.6, 0.6, 0.6]},
                             "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
                             "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
                             "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]}}}
        json.dump(model, open(f"{A_}/models/block/{name}.json", "w"), indent=1)
        json.dump({"parent": f"{MOD}:block/{name}"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
        v = {}
        for i, f in enumerate(("north", "east", "south", "west")):
            d_ = {"model": f"{MOD}:block/{name}"}
            if i: d_["y"] = 90 * i
            v[f"facing={f}"] = d_
        json.dump({"variants": v}, open(f"{A_}/blockstates/{name}.json", "w"), indent=2)
        blocks.append((item, var, name))

# hitboxes -> Java (model coords for a north-facing block)
J = f"{root}/src/main/java/com/uyut/gen"
os.makedirs(J, exist_ok=True)
with open(f"{J}/DecoShapes.java", "w") as f:
    f.write("// GENERATED by uyut/tools/gen_deco.py — do not edit by hand.\npackage com.uyut.gen;\n\n")
    f.write("import java.util.List;\n\npublic final class DecoShapes {\n    private DecoShapes() {}\n\n")
    f.write("    /** set, name, wall-mounted, sound, colourways, hitbox boxes {x0,y0,z0,x1,y1,z1} for facing=north. */\n")
    f.write("    public record Spec(String set, String name, boolean wall, String sound, List<String> colors, double[][] boxes) {}\n\n")
    f.write("    public static final List<String> SETS = List.of(" + ", ".join(f'"{c}"' for c in SETS) + ");\n")
    f.write("    public static final List<Spec> ITEMS = List.of(\n")
    rows = []
    for item in ITEMS.values():
        bx = ", ".join("{%s}" % ", ".join(str(v) for v in (16 - u1, y0, d0, 16 - u0, y1, d1)) for (u0, u1, y0, y1, d0, d1) in item.hitbox)
        cols = ", ".join(f'"{c}"' for c in SETS[item.set])
        rows.append(f'            new Spec("{item.set}", "{item.name}", {str(item.wall).lower()}, "{item.sound}", List.of({cols}), new double[][] {{{bx}}})')
    f.write(",\n".join(rows) + ");\n}\n")

# language
for lang, idx in (("en_us", 0), ("ru_ru", 1)):
    lp = f"{A_}/lang/{lang}.json"
    d = json.load(open(lp, encoding="utf-8")) if os.path.exists(lp) else {}
    d.update({f"itemGroup.uyut.{k}": v[idx] for k, v in SET_TITLES.items()})
    for item, var, name in blocks:
        cn = NAMES[var][idx]
        d[f"block.{MOD}.{name}"] = f"{item.en} ({cn})" if idx == 0 else f"{item.ru} ({cn})"
    os.makedirs(f"{A_}/lang", exist_ok=True)
    json.dump(d, open(f"{A_}/lang/{lang}.json", "w"), indent=2, ensure_ascii=False)

# loot tables: each block drops itself
L = f"{root}/src/main/resources/data/{MOD}/loot_table/blocks"
os.makedirs(L, exist_ok=True)
for item, var, name in blocks:
    json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}],
               "conditions": [{"condition": "minecraft:survives_explosion"}]}]}, open(f"{L}/{name}.json", "w"), indent=2)
tag = f"{root}/src/main/resources/data/minecraft/tags/block/mineable"
os.makedirs(tag, exist_ok=True)
tp = f"{tag}/pickaxe.json"
vals = json.load(open(tp))["values"] if os.path.exists(tp) else []
vals = [v for v in vals if not v.split(":")[1].startswith(OWN)] + [f"{MOD}:{n}" for _, _, n in blocks]
json.dump({"values": vals}, open(tp, "w"), indent=2)

for item in ITEMS.values():
    print(f"{item.name:8s} elements {len(item.G):2d}  quads {sum(len(e['faces']) for e in item.G):3d}")
print("blocks", len(blocks))
