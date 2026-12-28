"""Delivery art: the courier cat on a kick scooter and the parcel boxes.

Style: soft 32x (Cocricot x MiniaTuria) like the computer — clean top-lit fills, same-hue edge lines instead of black
outlines, muted warm pastels, crisp single-pixel details. 32 texture pixels per block everywhere:
  * courier: model built in 1/32-block units (the renderer scales by 0.5), one texel per unit
  * parcel: block model 10x9x10 px -> 20x18x20 texels on a 64x64 sheet

Writes into <project-root>:
  textures/entity/courier_<shop>_<fur>.png     2 shops x 4 furs, 128x128
  textures/block/parcel_<shop>.png             64x64
  models/block/parcel_<shop>.json, parcel_open.json, models/item/parcel_<shop>.json, blockstates/parcel_<shop>.json
  data loot tables (box keeps its contents), mineable/axe tag
  java client/gen/CourierMesh.java             the cube layout (texOffs packed here, so texture and mesh always agree)

usage: python3 tools/gen_delivery.py <project-root>
"""
import json, math, os, sys
from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
A = f"{ROOT}/src/main/resources/assets/retrotech"
DATA = f"{ROOT}/src/main/resources/data"
JAVA = f"{ROOT}/src/main/java/com/retrotech/client/gen"
for d in (f"{A}/textures/entity", f"{A}/textures/block", f"{A}/models/block", f"{A}/models/item", f"{A}/blockstates", JAVA,
          f"{DATA}/retrotech/loot_table/blocks", f"{DATA}/minecraft/tags/block/mineable"):
    os.makedirs(d, exist_ok=True)


def clamp(v): return max(0, min(255, int(round(v))))
def mix(a, b, t): return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3))
def tone(c, k): return tuple(clamp(v * k) for v in c[:3])
LT = (255, 251, 238)
def lit(c, a=0.45): return mix(c, LT, a)
def edge(c): return tone(c, 0.80)

SHOPS = {"food": (240, 92, 104), "tools": (38, 150, 138), "games": (128, 98, 226)}   # games — магазин аддона «Игры»
FURS = {   # base, stripe, light (belly, muzzle, socks), eye
    "ginger": ((242, 168, 96), (222, 128, 70), (255, 240, 222), (54, 42, 48)),
    "grey":   ((176, 180, 192), (138, 142, 158), (244, 244, 248), (54, 52, 64)),
    "cream":  ((246, 228, 200), (230, 198, 160), (255, 252, 244), (70, 54, 52)),
    "tuxedo": ((76, 76, 90), (60, 60, 72), (250, 250, 252), (178, 214, 110)),
}
PINK = (246, 158, 170)
KRAFT = (214, 172, 122)


class Tex:
    def __init__(self, w, h):
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0)); self.px = self.img.load()
    def p(self, x, y, c, a=255):
        if 0 <= x < self.img.width and 0 <= y < self.img.height: self.px[x, y] = (*c[:3], a)
    def g(self, x, y): return self.px[x, y][:3]
    def clear(self, x, y): self.px[x, y] = (0, 0, 0, 0)
    def rect(self, x, y, w, h, c):
        for j in range(h):
            for i in range(w): self.p(x + i, y + j, c)

def soft(t, x, y, w, h, c, top=0.06, bot=-0.06, rim=True):
    """clean top-lit gradient + Cocricot rim (lit top edge, same-hue darker bottom/right edge)"""
    for j in range(h):
        k = 1 + top + (bot - top) * (j / max(1, h - 1))
        for i in range(w): t.p(x + i, y + j, tone(c, k))
    if rim and w >= 3 and h >= 3:
        for i in range(w): t.p(x + i, y, lit(t.g(x + i, y), 0.4)); t.p(x + i, y + h - 1, edge(c))
        for j in range(1, h - 1): t.p(x + w - 1, y + j, mix(t.g(x + w - 1, y + j), edge(c), 0.5))


# =====================================================================================================
# COURIER: parts in 1/32-block units, model space (y down, the cat faces -Z, ground at y = 0 of "root")
# =====================================================================================================
# part: (name, parent, (px, py, pz), (xr, yr, zr), [(net, x, y, z, w, h, d), ...])
PARTS = [
    ("scooter", "root", (0, 0, 0), (0, 0, 0), [
        ("deck", -3.5, -5, -7, 7, 2, 14), ("neck", -1.5, -7.5, -7.9, 3, 3, 2), ("crown", -2, -9.5, -13, 4, 2, 7),
        ("fork", 1.25, -7.5, -12.5, 1, 5, 2), ("fork", -2.25, -7.5, -12.5, 1, 5, 2),
        ("stay", 1.25, -4.6, 6, 1, 2, 7), ("stay", -2.25, -4.6, 6, 1, 2, 7),
        ("bracket", -1.5, -8.4, 6.2, 3, 4, 1), ("fender", -1.5, -8.4, 7, 3, 1, 6)]),
    ("wheel_f", "scooter", (0, -3.5, -11.5), (0, 0, 0), []),
    ("wheel_b", "scooter", (0, -3.5, 11.5), (0, 0, 0), []),
    ("stem", "scooter", (0, -9.4, -10), (-0.2, 0, 0), [("stem", -1, -11, -1, 2, 11, 2)]),
    ("bar", "stem", (0, -11, 0), (0.2, 0, 0), [("bar", -5, -1, -1, 10, 2, 2), ("grip", -8, -1.5, -1.5, 3, 3, 3), ("grip", 5, -1.5, -1.5, 3, 3, 3)]),
    ("rider", "root", (0, -5, 2), (0, 0, 0), []),
    ("leg_l", "rider", (2, -6, 0), (0, 0, 0), [("leg", -1.5, 0, -1.5, 3, 6, 3)]),
    ("leg_r", "rider", (-2, -6, 0), (0, 0, 0), [("leg", -1.5, 0, -1.5, 3, 6, 3)]),
    ("body", "rider", (0, -6, 0), (0, 0, 0), [("body", -4.5, -10, -3, 9, 10, 7)]),
    ("head", "body", (0, -10, -0.5), (0, 0, 0), [("head", -6, -10, -5.5, 12, 10, 10), ("snout", -3, -4, -6.5, 6, 3, 1)]),
    ("ear_l", "head", (4.1, -10, -1), (0, 0, 0.2), []),
    ("ear_r", "head", (-4.1, -10, -1), (0, 0, -0.2), []),
    ("cap", "head", (0, -10, 0), (0, 0, 0), [("cap", -3, -2, -4.5, 6, 2, 8), ("brim", -3, -1, -7.5, 6, 1, 3)]),
    ("lids", "head", (0, 0, 0), (0, 0, 0), [("lid", -4, -7, -6.5, 2, 3, 1), ("lid", 2, -7, -6.5, 2, 3, 1)]),
    ("arm_l", "body", (4.5, -9, -1), (0, 0, 0), [("arm", -1, 0, -1.5, 3, 8, 3)]),
    ("arm_r", "body", (-4.5, -9, -1), (0, 0, 0), [("arm", -2, 0, -1.5, 3, 8, 3)]),
    ("bag", "body", (0, -9, 3), (0, 0, 0), [("bag", -4, -1, 0, 8, 7, 5)]),
    ("tail", "body", (0, -1, 3.5), (0.18, 0, 0), [("tail", -1, -1, 0, 2, 2, 7)]),
    ("tail_tip", "tail", (0, 0, 7), (1.1, 0, 0), [("tail_tip", -1, -1, 0, 2, 2, 5)]),
    ("parcel", "rider", (0, -11, -8), (0, 0, 0), [("parcel", -4, -4, -4, 8, 7, 8)]),
]

# Колёса и ушки — не коробки, а настоящие восьмигранники и клинья: место на листе своё, грани считает CourierMesh.
SHAPES = {"wheel": (2, 7, 7), "ear": (5, 5, 2)}
nets = dict(SHAPES)
for _, _, _, _, cubes in PARTS:
    for (n, x, y, z, w, h, d) in cubes: nets[n] = (w, h, d)

def pack(nets, size=128):
    sky = [0] * size; pos = {}
    for n, (w, h, d) in sorted(nets.items(), key=lambda kv: (-(kv[1][2] + kv[1][1]), -(2 * (kv[1][0] + kv[1][2])), kv[0])):
        W, H = 2 * (w + d), d + h; best = None
        for x in range(0, size - W + 1):
            y = max(sky[x:x + W])
            if y + H <= size and (best is None or (y, x) < best): best = (y, x)
        assert best, f"courier texture full at {n}"
        y, x = best
        for i in range(x, x + W): sky[i] = y + H + 1
        pos[n] = (x, y)
    return pos
UV = pack(nets)

def faces(n):
    """vanilla cube net: name -> (x, y, w, h) on the sheet"""
    u, v = UV[n]; w, h, d = nets[n]
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}

def paint_all(t, n, c, **kw):
    for f, (x, y, w, h) in faces(n).items(): soft(t, x, y, w, h, c, **kw)

def stripes(t, x, y, w, h, c, every=3, start=1):
    """soft tabby bands: short, centred, never touching the edges (no brick look)"""
    for j in range(start, h - 1, every):
        n = max(2, w // 2)
        x0 = x + (w - n) // 2 + (1 if (j // every) % 2 else 0)
        for i in range(n): t.p(x0 + i, y + j, mix(t.g(x0 + i, y + j), c, 0.7))

def paint_courier(shop, fur):
    t = Tex(128, 128)
    S = SHOPS[shop]; F, ST, L, EYE = FURS[fur]
    # ---- head
    for f, (x, y, w, h) in faces("head").items():
        soft(t, x, y, w, h, F, 0.08, -0.04)
        if f in ("left", "right", "back"): stripes(t, x, y, w, h, ST, 3, 2)
        if f == "top":
            for (i, j) in ((5, 2), (5, 3), (6, 2), (6, 3), (3, 4), (8, 4), (4, 6), (7, 6)): t.p(x + i, y + j, ST)
    x, y, w, h = faces("head")["front"]
    for (i, j) in ((4, 0), (4, 1), (7, 0), (7, 1), (5, 0), (6, 0)): t.p(x + i, y + j, ST)          # forehead "M"
    if fur == "tuxedo":                                                                             # white blaze + mask
        for j in range(5, 10):
            for i in range(3, 9): t.p(x + i, y + j, mix(L, F, 0.05))
        for j in range(1, 5): t.p(x + 5, y + j, L); t.p(x + 6, y + j, L)
    for ex in (2, 8):                                                                               # big shiny eyes
        for j in range(3, 6):
            for i in range(2): t.p(x + ex + i, y + j, EYE)
        t.p(x + ex, y + 3, (255, 255, 255))
        if fur == "tuxedo": t.p(x + ex + 1, y + 4, (34, 34, 40)); t.p(x + ex + 1, y + 5, (34, 34, 40))
    for (i, j) in ((1, 6), (2, 6), (9, 6), (10, 6)): t.p(x + i, y + j, mix(t.g(x + i, y + j), PINK, 0.65))   # blush
    for j in range(6, 10):
        for i in range(3, 9):
            if j >= 7 or i in (4, 5, 6, 7): t.p(x + i, y + j, mix(t.g(x + i, y + j), L, 0.85))      # chin
    # ---- snout (sits on the face): white muzzle, pink nose, tiny mouth
    for f, (x, y, w, h) in faces("snout").items(): soft(t, x, y, w, h, L, 0.02, -0.04, rim=False)
    x, y, w, h = faces("snout")["front"]
    t.p(x + 2, y, PINK); t.p(x + 3, y, PINK)
    for (i, j) in ((2, 1), (3, 1), (1, 2), (4, 2)): t.p(x + i, y + j, mix(L, EYE, 0.55))
    # ---- ears: triangles with pink inside (transparent corners)
    for f, (x, y, w, h) in faces("ear").items():
        soft(t, x, y, w, h, F, 0.08, -0.02, rim=False)
        if f == "front":
            for (i, j) in ((2, 1), (3, 1), (2, 2), (3, 2), (1, 3), (2, 3), (3, 3)): t.p(x + i, y + j, PINK)
            for i in (1, 2, 3): t.p(x + i, y + 4, mix(PINK, F, 0.35))
    # ---- eyelids (only shown while blinking): fur with a closed-eye line
    for f, (x, y, w, h) in faces("lid").items():
        soft(t, x, y, w, h, F, 0.04, -0.04, rim=False)
        if f == "front":
            for i in range(w): t.p(x + i, y + h - 1, EYE)
    # ---- cap: shop colour, white button, darker brim
    paint_all(t, "cap", S, top=0.1, bot=-0.08)
    x, y, w, h = faces("cap")["top"]
    t.p(x + 2, y + 3, (255, 255, 255)); t.p(x + 3, y + 3, (255, 255, 255))
    x, y, w, h = faces("cap")["front"]
    paint_all(t, "brim", tone(S, 0.86), rim=False)
    # ---- body: fur, cream belly, shop-coloured neckerchief
    for f, (x, y, w, h) in faces("body").items():
        soft(t, x, y, w, h, F, 0.06, -0.06)
        if f in ("left", "right", "back"): stripes(t, x, y, w, h, ST, 3, 3)
        if f != "bottom" and f != "top":
            for i in range(w): t.p(x + i, y, S); t.p(x + i, y + 1, tone(S, 0.88))
    x, y, w, h = faces("body")["front"]
    for j in range(3, 10):
        for i in range(2, 7):
            if not ((j == 3 or j == 9) and i in (2, 6)): t.p(x + i, y + j, mix(L, F, 0.08 + 0.02 * (j - 3)))
    t.p(x + 4, y + 2, (255, 255, 255)); t.p(x + 4, y + 3, mix(S, (255, 255, 255), 0.5))            # knot
    # ---- legs and arms: fur with white socks / mittens, pink beans underneath
    for n in ("leg", "arm"):
        for f, (x, y, w, h) in faces(n).items():
            soft(t, x, y, w, h, F, 0.05, -0.08, rim=False)
            if f not in ("top", "bottom"):
                for j in range(h - 2, h):
                    for i in range(w): t.p(x + i, y + j, mix(L, F, 0.05 if j == h - 1 else 0.15))
            if f == "bottom":
                for j in range(h):
                    for i in range(w): t.p(x + i, y + j, L)
                t.p(x + 1, y + 1, PINK)
    # ---- tail: rings
    for n, tip in (("tail", False), ("tail_tip", True)):
        for f, (x, y, w, h) in faces(n).items():
            soft(t, x, y, w, h, F, 0.06, -0.06, rim=False)
            if f in ("top", "bottom", "left", "right"):
                horizontal = f in ("left", "right")
                L_ = w if horizontal else h
                for k in range(1, L_, 3):
                    for o in range(h if horizontal else w):
                        if horizontal: t.p(x + k, y + o, ST)
                        else: t.p(x + o, y + k, ST)
            if tip and f == "back":
                for j in range(h):
                    for i in range(w): t.p(x + i, y + j, L)
    # ---- thermo bag: shop colour, white band, paw-print label on the back
    for f, (x, y, w, h) in faces("bag").items():
        soft(t, x, y, w, h, S, 0.08, -0.08)
        if f not in ("top", "bottom"):
            for i in range(w): t.p(x + i, y + 2, (250, 248, 244)); t.p(x + i, y + 3, (232, 228, 224))
        if f == "top":
            for i in range(w): t.p(x + i, y + 1, tone(S, 0.8))
    x, y, w, h = faces("bag")["back"]
    for (i, j) in ((3, 4), (4, 4), (2, 5), (5, 5), (3, 6), (4, 6)): t.p(x + i, y + j, (255, 255, 255))
    # ---- scooter: deck with grip tape, shop-colour body, silver stem and bar, rubber grips, round wheels
    for f, (x, y, w, h) in faces("deck").items():
        soft(t, x, y, w, h, S, 0.08, -0.1)
        if f == "top":
            for j in range(1, h - 1):
                for i in range(1, w - 1): t.p(x + i, y + j, (70, 70, 80) if (i * 7 + j * 3) % 11 else (98, 98, 110))
    for n in ("fender", "bracket"): paint_all(t, n, tone(S, 0.92), rim=False)
    paint_all(t, "neck", S, top=0.04, bot=-0.1, rim=False); paint_all(t, "crown", S, top=0.1, bot=-0.06, rim=False)
    x, y, w, h = faces("crown")["front"]                                                            # headlight
    for j in range(h):
        for i in (1, 2): t.p(x + i, y + j, (255, 240, 170) if j == 0 else (246, 206, 110))
    for n in ("stem", "bar", "fork", "stay"): paint_all(t, n, (206, 210, 220), top=0.08, bot=-0.12, rim=False)
    paint_all(t, "grip", (64, 64, 74), top=0.1, bot=-0.1, rim=False)
    for f, (x, y, w, h) in faces("wheel").items():
        if f in ("left", "right"):                                                                 # tyre, rim, spokes, hub
            for j in range(7):
                for i in range(7):
                    a, b = abs(i - 3), abs(j - 3)
                    c = (60, 60, 68) if max(a, b) == 3 or a + b >= 4 else (226, 228, 236) if a == 0 or b == 0 else (168, 172, 184)
                    t.p(x + i, y + j, c)
            t.p(x + 3, y + 3, S); t.p(x + 2, y, (92, 92, 104)); t.p(x + 3, y, (92, 92, 104))
        else:
            for j in range(h):
                for i in range(w): t.p(x + i, y + j, (70, 70, 80) if (i + j) % 3 == 0 else (56, 56, 64))
    # ---- held parcel (same kraft box as the block, shop-coloured tape)
    for f, (x, y, w, h) in faces("parcel").items():
        soft(t, x, y, w, h, KRAFT, 0.08, -0.08)
        mid = w // 2
        if f in ("top", "front", "back"):
            for j in range(h): t.p(x + mid - 1, y + j, S); t.p(x + mid, y + j, tone(S, 0.9))
    x, y, w, h = faces("parcel")["front"]
    t.rect(x + 1, y + 2, 2, 2, (252, 250, 246))
    return t.img

for shop in SHOPS:
    for fur in FURS:
        paint_courier(shop, fur).save(f"{A}/textures/entity/courier_{shop}_{fur}.png")

def jf(v): return f"{v}F" if v != int(v) else f"{int(v)}F"
lines = ["// GENERATED by tools/gen_delivery.py — do not edit by hand. Units: 1/32 block (the renderer scales by 0.5).",
         "package com.retrotech.client.gen;", "",
         "import net.minecraft.client.model.geom.PartPose;", "import net.minecraft.client.model.geom.builders.*;", "",
         "public final class CourierMesh {", "    private CourierMesh() {}", "",
         "    public static LayerDefinition create() {",
         "        MeshDefinition mesh = new MeshDefinition();",
         "        PartDefinition root = mesh.getRoot().addOrReplaceChild(\"root\", CubeListBuilder.create(), PartPose.offset(0F, 24F, 0F));"]
for (name, parent, (px, py, pz), (xr, yr, zr), cubes) in PARTS:
    cb = "CubeListBuilder.create()" + "".join(
        f".texOffs({UV[n][0]}, {UV[n][1]}).addBox({jf(x)}, {jf(y)}, {jf(z)}, {jf(w)}, {jf(h)}, {jf(d)})" for (n, x, y, z, w, h, d) in cubes)
    pose = f"PartPose.offsetAndRotation({jf(px)}, {jf(py)}, {jf(pz)}, {jf(xr)}, {jf(yr)}, {jf(zr)})"
    lines.append(f"        PartDefinition {name} = {parent}.addOrReplaceChild(\"{name}\", {cb}, {pose});")
lines += ["        return LayerDefinition.create(mesh, 128, 128);", "    }"]

# ---- wheels and ears: quads of 4 x (x, y, z, u, v) in units / texels, counter-clockwise from outside
def wheel_quads():
    k = 3.5 * math.tan(math.pi / 8); o = [(-k, -3.5), (k, -3.5), (3.5, -k), (3.5, k), (k, 3.5), (-k, 3.5), (-3.5, k), (-3.5, -k)]   # (z, y)
    q = []
    for face_, X, s_ in (("left", 1, 1), ("right", -1, -1)):
        u, v, w, h = faces("wheel")[face_]
        P = [(X, y, z, u + 3.5 + z * s_, v + 3.5 + y) for (z, y) in o]
        for (a, b, c, d) in ((0, 1, 2, 3), (0, 3, 4, 7), (4, 5, 6, 7)): q.append([P[a], P[b], P[c], P[d]])
    u, v, w, h = faces("wheel")["front"]
    for i in range(8):
        (z0, y0), (z1, y1) = o[i], o[(i + 1) % 8]; a, b = v + (i % 2) * 3, v + (i % 2) * 3 + 3
        q.append([(-1, y0, z0, u, a), (1, y0, z0, u + 2, a), (1, y1, z1, u + 2, b), (-1, y1, z1, u, b)])
    return q, (0, 0, 0)
def ear_quads(m):
    o = [(-2.2, 0.4), (2.3, 0.4), (1.5, -4.6), (0.4, -4.6)]; o = [(x * m, y) for x, y in o]
    fu, fv, fw, fh = faces("ear")["front"]; bu, bv, _, _ = faces("ear")["back"]; su, sv, _, _ = faces("ear")["left"]; tu, tv, _, _ = faces("ear")["top"]
    U = lambda x: 2.5 + x * m; V_ = lambda y: max(0.0, min(5.0, 4.8 + y))
    q = [[(x, y, -1, fu + U(x), fv + V_(y)) for x, y in o], [(x, y, 1, bu + U(x), bv + V_(y)) for x, y in o]]
    for i in (1, 2, 3):
        (x0, y0), (x1, y1) = o[i], o[(i + 1) % 4]; top = i == 2; a, b = (tu, tv) if top else (su, sv)
        q.append([(x0, y0, -1, a, b + (0 if top else V_(y0))), (x0, y0, 1, a + 2, b + (0 if top else V_(y0))), (x1, y1, 1, a + 2, b + (1 if top else V_(y1))), (x1, y1, -1, a, b + (1 if top else V_(y1)))])
    return q, (0.6 * m, -2, 0)
def outward(q, c):
    """порядок вершин — против часовой, если смотреть снаружи"""
    for p in q:
        e1 = [p[1][k] - p[0][k] for k in range(3)]; e2 = [p[2][k] - p[0][k] for k in range(3)]
        n = (e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0])
        m = [sum(v[k] for v in p) / 4 - c[k] for k in range(3)]
        yield p if sum(a * b for a, b in zip(n, m)) > 0 else p[::-1]
POLY = {"WHEEL": list(outward(*wheel_quads())), "EAR_L": list(outward(*ear_quads(1))), "EAR_R": list(outward(*ear_quads(-1)))}
lines += ["", "    /** Колесо и ушки: по 4 вершины на грань, вершина — x, y, z и место на листе в точках. */"]
for n, q in POLY.items():
    lines.append(f"    public static final float[] {n} = {{" + ", ".join(f"{round(c, 3):g}F" for p in q for v in p for c in v) + "};")
lines += ["}", ""]
open(f"{JAVA}/CourierMesh.java", "w").write("\n".join(lines))


# =====================================================================================================
# PARCEL: kraft box 10x9x10 px (block units), 32 px per block -> faces 20x18 / 20x20 on a 64x64 sheet
# =====================================================================================================
LAYOUT = {"top": (0, 0, 20, 20), "bottom": (20, 0, 20, 20), "inner": (40, 0, 20, 20),
          "front": (0, 20, 20, 18), "back": (20, 20, 20, 18), "side": (40, 20, 20, 18), "wall": (0, 38, 20, 18)}

def heart(t, x, y, c):
    for (i, j) in ((1, 0), (3, 0), (0, 1), (1, 1), (2, 1), (3, 1), (4, 1), (1, 2), (2, 2), (3, 2), (2, 3)): t.p(x + i, y + j, c)
def star(t, x, y, c):
    for (i, j) in ((2, 0), (0, 1), (1, 1), (2, 1), (3, 1), (4, 1), (1, 2), (2, 2), (3, 2), (1, 3), (3, 3)): t.p(x + i, y + j, c)

def pad(t, x, y, c):
    """геймпад"""
    for (i, j) in ((1, 0), (2, 0), (3, 0), (0, 1), (1, 1), (2, 1), (3, 1), (4, 1), (0, 2), (1, 2), (2, 2), (3, 2), (4, 2), (0, 3), (4, 3)): t.p(x + i, y + j, c)
    t.p(x + 1, y + 1, (252, 250, 246)); t.p(x + 3, y + 1, (252, 250, 246))

def paint_parcel(shop):
    t = Tex(64, 64); S = SHOPS[shop]
    for k, (x, y, w, h) in LAYOUT.items():
        if k in ("inner", "wall"):
            soft(t, x, y, w, h, tone(KRAFT, 0.78 if k == "wall" else 0.86), 0.0, -0.06, rim=False)
            if k == "wall":
                for i in range(w): t.p(x + i, y, tone(KRAFT, 0.62))
            continue
        soft(t, x, y, w, h, tone(KRAFT, 0.92 if k == "bottom" else 1.0), 0.05, -0.07)
        for j in range(1, h - 1, 4):                                    # faint corrugation, single pixels
            for i in range(2, w - 2, 7): t.p(x + i + (j // 4) % 3, y + j, tone(t.g(x + i, y + j), 0.96))
    x, y, w, h = LAYOUT["top"]                                          # two flaps meet in the middle under the tape
    for j in range(h):
        t.p(x + 8, y + j, S); t.p(x + 9, y + j, lit(S, 0.2)); t.p(x + 10, y + j, S); t.p(x + 11, y + j, tone(S, 0.86))
    for j in range(h):
        for i in (7, 12): t.p(x + i, y + j, tone(t.g(x + i, y + j), 0.9))
    for k in ("front", "back"):                                         # tape runs down the front and back
        x, y, w, h = LAYOUT[k]
        for j in range(0, 7):
            t.p(x + 8, y + j, S); t.p(x + 9, y + j, lit(S, 0.2)); t.p(x + 10, y + j, S); t.p(x + 11, y + j, tone(S, 0.86))
        t.p(x + 8, y + 7, tone(S, 0.9)); t.p(x + 11, y + 7, tone(S, 0.9))
    x, y, w, h = LAYOUT["front"]                                        # rounded sticker with heart / star
    lx, ly = x + 6, y + 9
    for j in range(7):
        for i in range(8):
            if (i, j) in ((0, 0), (7, 0), (0, 6), (7, 6)): continue
            t.p(lx + i, ly + j, (252, 250, 246) if j < 6 else (232, 226, 218))
    {"food": heart, "tools": star, "games": pad}[shop](t, lx + 1 + (1 if shop == "food" else 1), ly + 1, S)
    x, y, w, h = LAYOUT["side"]                                         # "this side up" arrows
    for (i, j) in ((3, 4), (2, 5), (3, 5), (4, 5), (3, 6), (3, 7), (6, 4), (5, 5), (6, 5), (7, 5), (6, 6), (6, 7)):
        t.p(x + i, y + j, tone(KRAFT, 0.7))
    return t.img

U = 16 / 64
def uv(k):
    x, y, w, h = LAYOUT[k]; return [x * U, y * U, (x + w) * U, (y + h) * U]

for shop in SHOPS:
    paint_parcel(shop).save(f"{A}/textures/block/parcel_{shop}.png")
    tex = f"retrotech:block/parcel_{shop}"
    model = {"parent": "minecraft:block/block", "textures": {"box": tex, "particle": tex},
             "elements": [{"from": [3, 0, 3], "to": [13, 9, 13], "faces": {
                 "north": {"uv": uv("front"), "texture": "#box"}, "south": {"uv": uv("back"), "texture": "#box"},
                 "east": {"uv": uv("side"), "texture": "#box"}, "west": {"uv": uv("side"), "texture": "#box"},
                 "up": {"uv": uv("top"), "texture": "#box"}, "down": {"uv": uv("bottom"), "texture": "#box", "cullface": "down"}}}]}
    json.dump(model, open(f"{A}/models/block/parcel_{shop}.json", "w"), indent=2)
    json.dump({"parent": "minecraft:block/block", "textures": {"particle": tex}}, open(f"{A}/models/block/parcel_{shop}_open.json", "w"), indent=2)
    json.dump({"parent": f"retrotech:block/parcel_{shop}"}, open(f"{A}/models/item/parcel_{shop}.json", "w"), indent=2)
    variants = {}
    for facing, rot in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for open_ in ("false", "true"):
            m = {"model": f"retrotech:block/parcel_{shop}" + ("_open" if open_ == "true" else "")}
            if rot: m["y"] = rot
            variants[f"facing={facing},open={open_}"] = m
    json.dump({"variants": variants}, open(f"{A}/blockstates/parcel_{shop}.json", "w"), indent=2)
    json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"retrotech:parcel_{shop}",
               "functions": [{"function": "minecraft:copy_components", "source": "block_entity",
                              "include": ["minecraft:container", "minecraft:custom_data"]}]}]}]},
              open(f"{DATA}/retrotech/loot_table/blocks/parcel_{shop}.json", "w"), indent=2)
json.dump({"values": ["retrotech:parcel_food", "retrotech:parcel_tools", "retrotech:parcel_games"]}, open(f"{DATA}/minecraft/tags/block/mineable/axe.json", "w"), indent=2)

# ---- lang (non-OS keys; OS strings live in os_strings.py)
LANG = {
    "entity.retrotech.courier": ("Котик-курьер", "Cat courier"),
    "block.retrotech.parcel_food": ("Посылка с едой", "Food parcel"),
    "block.retrotech.parcel_tools": ("Посылка с инструментами", "Tools parcel"),
    "item.retrotech.parcel_food": ("Посылка с едой", "Food parcel"),
    "item.retrotech.parcel_tools": ("Посылка с инструментами", "Tools parcel"),
    "block.retrotech.parcel_games": ("Посылка с играми", "Games parcel"),
    "item.retrotech.parcel_games": ("Посылка с играми", "Games parcel"),
    "tooltip.retrotech.parcel.for": ("Для: %s", "For: %s"),
    "tooltip.retrotech.parcel.more": ("…и ещё %s", "…and %s more"),
    "tooltip.retrotech.parcel.hint": ("Поставь и нажми ПКМ, чтобы открыть", "Place it and right-click to open"),
    "msg.retrotech.courier.out": ("%s выехал к тебе на самокате!", "%s is scooting over to you!"),
    "msg.retrotech.courier.here": ("%s приехал! Нажми ПКМ на котика, чтобы забрать коробку", "%s is here! Right-click the cat to take your box"),
    "msg.retrotech.courier.left": ("%s не смог доехать и оставил коробку у компьютера", "%s could not reach you and left the box by your computer"),
    "msg.retrotech.courier.notyou": ("Это заказ для %s", "This order is for %s"),
    "msg.retrotech.courier.bye": ("Мяу! Хорошего дня!", "Meow! Have a nice day!"),
    "msg.retrotech.courier.thanks": ("Мур! Спасибо за чаевые!", "Purr! Thanks for the tip!"),
    "msg.retrotech.parcel.notyou": ("Это посылка для %s", "This parcel is for %s"),
    "msg.retrotech.chat.arrived": ("Ты на месте: %s", "You've arrived: %s"),
    "msg.retrotech.chat.otherdim": ("в другом измерении", "in another dimension"),
    "msg.retrotech.chat.dist": ("%s м", "%s m"),
    "msg.retrotech.courier.gift": ("%s везёт тебе посылку от %s!", "%s is bringing you a parcel from %s!"),
    "msg.retrotech.gift.busy": ("Уже 3 посылки в пути — подожди, пока их довезут", "3 parcels are already on the way \u2014 wait a bit"),
    "tooltip.retrotech.parcel.from": ("От: %s", "From: %s"),
}
for k, (ru, en) in enumerate((("Барсик", "Whiskers"), ("Мурзик", "Mittens"), ("Пушок", "Biscuit"), ("Персик", "Peach"),
                               ("Симба", "Simba"), ("Кекс", "Muffin"), ("Тыковка", "Pumpkin"), ("Маркиз", "Marquis"))):
    LANG[f"courier.retrotech.name.{k}"] = (ru, en)
for lang, idx in (("ru_ru", 0), ("en_us", 1)):
    p = f"{A}/lang/{lang}.json"
    d = json.load(open(p, encoding="utf-8"))
    for k, v in LANG.items(): d[k] = v[idx]
    open(p, "w", encoding="utf-8").write(json.dumps(d, indent=2, ensure_ascii=False) + "\n")

print("courier textures", len(SHOPS) * len(FURS), "| nets", len(nets), "| parcel boxes", len(SHOPS))
