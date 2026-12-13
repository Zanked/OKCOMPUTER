"""Uyut — modern home tech, decor blocks. Own geometry, 32px per block (2px per model unit).
Every item gets its own 64x64 texture sheet per colourway; faces are deduplicated and skyline-packed.
Writes models, blockstates, item models, textures and DecoShapes.java (hitboxes).

usage: python3 uyut/tools/gen_deco.py uyut
"""
import json, math, os, sys
from PIL import Image

MOD = "uyut"
D, S = 2, 64          # px per model unit, sheet size

# ===================================================================== colour helpers
def clamp(v): return max(0, min(255, int(round(v))))
def mix(a, b, t): return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3))
SHADOW, LIGHT = (52, 50, 84), (255, 252, 242)
def tone(c, k):
    """darker tones drift to a cool shadow, lighter ones to warm light (no muddy greys)"""
    return mix(c, SHADOW, min(1, (1 - k) * 1.35)) if k < 1 else mix(c, LIGHT, min(1, (k - 1) * 1.6))
def edge(c): return tone(c, 0.80)
def lit(c, a=0.45): return mix(c, LIGHT, a)

VARIANTS = {
    "snow":     {"base": (236, 236, 230), "accent": (110, 170, 205)},
    "graphite": {"base": (96, 100, 110), "accent": (140, 200, 230)},
    "sky":      {"base": (190, 213, 236), "accent": (84, 124, 180)},
    "sakura":   {"base": (240, 214, 216), "accent": (198, 116, 136)},
}
NAMES = {"snow": ("Snow", "снежный"), "graphite": ("Graphite", "графит"), "sky": ("Sky", "голубой"), "sakura": ("Sakura", "сакура")}
GLASS = (30, 34, 44)
METAL = (178, 182, 188)

class Tex:
    def __init__(self): self.img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    def p(self, x, y, c, a=255):
        if 0 <= x < S and 0 <= y < S: self.img.putpixel((int(x), int(y)), tuple(c[:3]) + (a,))
    def g(self, x, y): return self.img.getpixel((int(x), int(y)))[:3]
    def rect(self, x, y, w, h, c, a=255):
        for j in range(h):
            for i in range(w): self.p(x + i, y + j, c, a)

# ===================================================================== painting primitives
def soft(t, x, y, w, h, c, top=0.05, bot=-0.05, rim=True):
    for j in range(h):
        k = 1 + top + (bot - top) * (j / max(1, h - 1))
        for i in range(w): t.p(x + i, y + j, tone(c, k))
    if rim and w >= 3 and h >= 3:
        for i in range(w): t.p(x + i, y, lit(t.g(x + i, y), 0.45)); t.p(x + i, y + h - 1, edge(c))
        for j in range(1, h - 1):
            t.p(x + w - 1, y + j, mix(t.g(x + w - 1, y + j), edge(c), 0.6)); t.p(x, y + j, lit(t.g(x, y + j), 0.2))
        for (cx, cy) in ((x, y), (x + w - 1, y), (x, y + h - 1), (x + w - 1, y + h - 1)): t.p(cx, cy, mix(t.g(cx, cy), edge(c), 0.7))
def slit(t, x, y, w, c, depth=0.7):
    for i in range(w):
        t.p(x + i, y, tone(c, depth if 0 < i < w - 1 else (depth + 1) / 2))
        t.p(x + i, y + 1, lit(t.g(x + i, y + 1), 0.3))
def glass(t, x, y, w, h, tint=(0, 0, 0)):
    """dark screen glass: soft vignette, one clean diagonal glare"""
    for j in range(h):
        for i in range(w):
            nx, ny = (i - (w - 1) / 2) / max(1, w / 2), (j - (h - 1) / 2) / max(1, h / 2)
            v = max(0, 1 - 0.45 * (nx * nx + ny * ny))
            c = mix(GLASS, mix((58, 66, 82), tint, 0.25) if tint != (0, 0, 0) else (58, 66, 82), v)
            if (i + j) in (3, 4) and j < h * 0.6: c = mix(c, (210, 220, 235), 0.12)
            if (i + j) == 7 and j < h * 0.45: c = mix(c, (210, 220, 235), 0.06)
            t.p(x + i, y + j, c)
def disc(t, cx, cy, r, fn):
    """calls fn(px, py, d) for every pixel centre within radius r of (cx, cy)"""
    for py in range(int(cy - r - 1), int(cy + r + 2)):
        for px in range(int(cx - r - 1), int(cx + r + 2)):
            d = math.hypot(px + 0.5 - cx, py + 0.5 - cy)
            if d <= r: fn(px, py, d)

# ===================================================================== geometry
ITEMS = {}
class Item:
    def __init__(self, name, ru, en, hitbox, wall=False, cutout=False, sound="metal"):
        self.name, self.ru, self.en, self.hitbox, self.wall, self.cutout, self.sound = name, ru, en, hitbox, wall, cutout, sound
        self.G, self.PAINT, self.STRETCH = [], {}, {}
        ITEMS[name] = self
    def B(self, name, u0, u1, y0, y1, d0, d1, faces, rot=None):
        """viewer coords: u left->right seen from the front, d depth from the front (model faces north: x = 16-u, z = d)"""
        e = {"name": name, "from": [16 - u1, y0, d0], "to": [16 - u0, y1, d1], "faces": dict(faces)}
        if rot:   # rot = (axis, angle, (u, y, d) origin)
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

# generic painters every item can use
GENERIC = {
    "body": lambda t, x, y, w, h, V: soft(t, x, y, w, h, V["base"]),
    "body_top": lambda t, x, y, w, h, V: soft(t, x, y, w, h, tone(V["base"], 1.03), 0.02, -0.02),
    "side": lambda t, x, y, w, h, V: soft(t, x, y, w, h, tone(V["base"], 0.95)),
    "under": lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(V["base"], 0.72)),
    "trim": lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(V["base"], 0.86)),
    "back": lambda t, x, y, w, h, V: soft(t, x, y, w, h, tone(V["base"], 0.93), rim=False),
    "accent": lambda t, x, y, w, h, V: soft(t, x, y, w, h, V["accent"], rim=w > 2 and h > 2),
    "metal": lambda t, x, y, w, h, V: soft(t, x, y, w, h, METAL, rim=False),
    "dark": lambda t, x, y, w, h, V: t.rect(x, y, w, h, (44, 46, 54)),
}
GENERIC_STRETCH = {"under": (4, 4), "back": (8, 8)}

# --------------------------------------------------------------------- 1. TV on a stand
it = Item("tv", "Телевизор", "TV", [(0.5, 15.5, 0, 11.5, 5, 10.5)])
it.B("panel", 0.5, 15.5, 3, 11.5, 7, 8, {"north": "tv_front", "south": "tv_back", "up": "trim", "down": "trim", **LR("trim")})
it.B("neck", 7, 9, 0.5, 3, 7.25, 8.25, {**SIDES4("metal")})
it.B("foot", 4, 12, 0, 0.5, 5, 10.5, {"up": "foot_top", "down": "under", **SIDES4("metal")})
@it.paint("tv_front")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, rim=False)
    glass(t, x + 1, y + 1, w - 2, h - 3)
    for i in range(w): t.p(x + i, y, lit(b, 0.4))
    t.p(x + w // 2, y + h - 1, tone(V["accent"], 1.1))           # logo dot on the chin
    t.p(x + w - 3, y + h - 1, (130, 210, 150))                   # standby LED
@it.paint("tv_back")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, tone(b, 0.95))
    t.rect(x + w // 2 - 5, y + 3, 10, 8, tone(b, 0.9))          # rear bulge
    for r in (4, 6, 8): slit(t, x + w // 2 - 4, y + r, 8, tone(b, 0.9), 0.72)
@it.paint("foot_top")
def _(t, x, y, w, h, V):
    soft(t, x, y, w, h, METAL, 0.06, -0.04)
    for i in range(1, w - 1): t.p(x + i, y + 1, lit(METAL, 0.5))

# --------------------------------------------------------------------- 2. wall TV
it = Item("tv_wall", "Телевизор на стену", "Wall TV", [(0.5, 15.5, 3.5, 12, 14.5, 16)], wall=True)
it.B("panel", 0.5, 15.5, 3.5, 12, 14.5, 16, {"north": "tv_front", "up": "trim", "down": "trim", **LR("trim")})
it.PAINT["tv_front"] = ITEMS["tv"].PAINT["tv_front"]

# --------------------------------------------------------------------- 3. laptop (lid open, tilted back 22.5°)
it = Item("laptop", "Ноутбук", "Laptop", [(3, 13, 0, 7, 3.5, 12)])
it.B("base", 3, 13, 0, 0.5, 3.5, 10.5, {"up": "keyboard", "down": "under", "north": "trim", **LR("trim"), "south": "trim"})
it.B("lid", 3, 13, 0.5, 7.5, 10, 10.5, {"north": "screen", "south": "lid_back", "up": "trim", **LR("trim")},
     rot=("x", 22.5, (8, 0.5, 10.5)))
@it.paint("keyboard")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.02, -0.02)
    key = mix(b, (250, 250, 248) if sum(b) < 400 else (60, 62, 70), 0.25)
    # up-face texture: top row = front edge. Touchpad at the front, space bar, then key rows towards the hinge
    t.rect(x + w // 2 - 3, y + 1, 6, 4, tone(b, 0.93))
    for i in range(6): t.p(x + w // 2 - 3 + i, y + 4, tone(b, 0.86))
    for i in range(5, w - 5): t.p(x + i, y + 6, key)
    for r in range(3):
        for i in range(2, w - 2, 2): t.p(x + i, y + 8 + r * 2, key); t.p(x + i + 1, y + 8 + r * 2, tone(key, 1.08))
@it.paint("screen")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, rim=False)
    sx, sy, sw, sh = x + 1, y + 1, w - 2, h - 3
    for j in range(sh):                                       # pastel desktop: sky gradient, hill, dock
        for i in range(sw):
            c = mix((120, 180, 236), (200, 230, 250), j / sh)
            if j > sh - 4 - math.sin(i / 3) : c = mix((120, 196, 140), (90, 160, 110), (j - sh + 4) / 4)
            t.p(sx + i, sy + j, c)
    for i in range(sw // 2 - 3, sw // 2 + 3): t.p(sx + i, sy + sh - 1, (236, 244, 250))
    t.p(sx + 2, sy + 2, (250, 250, 250)); t.p(sx + 3, sy + 2, (250, 250, 250))       # cloud
    t.p(x + w // 2, y + h - 1, tone(b, 0.8))                  # webcam-free chin, logo seam
@it.paint("lid_back")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    disc(t, x + w / 2, y + h / 2, 1.6, lambda px, py, d: t.p(px, py, lit(V["accent"], 0.3)))

# --------------------------------------------------------------------- 4. game console + controller
it = Item("console", "Приставка", "Game Console", [(3.5, 12.5, 0, 1.5, 6, 12), (5.5, 10.5, 0, 0.75, 0.75, 4)])
it.B("body", 3.5, 12.5, 0, 1.5, 6, 12, {"north": "console_front", "south": "back", "up": "console_top", "down": "under", **LR("side")})
it.B("pad", 5.5, 10.5, 0, 0.75, 1.5, 4, {"up": "pad_top", "north": "pad_edge", "south": "pad_edge", **LR("pad_edge"), "down": "under"})
it.B("grip_l", 5.5, 6.75, 0, 0.75, 0.75, 1.5, {"up": "pad_edge", "north": "pad_edge", **LR("pad_edge"), "down": "under"})
it.B("grip_r", 9.25, 10.5, 0, 0.75, 0.75, 1.5, {"up": "pad_edge", "north": "pad_edge", **LR("pad_edge"), "down": "under"})
@it.paint("console_front")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    for i in range(3, 10): t.p(x + i, y + 1, tone(b, 0.62))      # disc slot
    t.p(x + w - 3, y + 1, (120, 200, 255))                       # power light
@it.paint("console_top")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.03, -0.03)
    for r in range(3, h - 2, 2): slit(t, x + w - 7, y + r, 5, b, 0.74)
    for i in range(1, w - 1): t.p(x + i, y + 1, tone(b, 0.9))
def pad_col(V): return mix(V["base"], (250, 250, 250) if sum(V["base"]) < 400 else V["accent"], 0.35)
@it.paint("pad_top")
def _(t, x, y, w, h, V):
    c = pad_col(V); soft(t, x, y, w, h, c, rim=False)
    t.p(x + 2, y + 2, tone(c, 0.6)); t.p(x + 7, y + 3, tone(c, 0.6))                  # sticks
    for (dx, dy, col) in ((7, 1, (120, 200, 140)), (8, 2, (230, 120, 120)), (6, 2, (120, 160, 230))): t.p(x + dx, y + dy, col)
    t.p(x + 1, y + 3, tone(c, 0.8)); t.p(x + 3, y + 3, tone(c, 0.8)); t.p(x + 2, y + 4, tone(c, 0.8))   # d-pad
@it.paint("pad_edge")
def _(t, x, y, w, h, V): t.rect(x, y, w, h, tone(pad_col(V), 0.85))

# --------------------------------------------------------------------- 5. floor speaker
it = Item("speaker", "Колонка", "Speaker", [(4.5, 11.5, 0, 13, 5, 11.5)], sound="wood")
it.B("box", 4.5, 11.5, 0, 13, 5, 11.5, {"north": "speaker_front", "south": "back", "up": "body_top", "down": "under", **LR("side")})
@it.paint("speaker_front")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    cone = (58, 60, 70) if sum(b) > 300 else (36, 38, 44)
    def driver(cx, cy, r):
        disc(t, cx, cy, r + 0.9, lambda px, py, d: t.p(px, py, mix(tone(b, 0.82), METAL, 0.35)))
        disc(t, cx, cy, r, lambda px, py, d: t.p(px, py, mix(cone, lit(cone, 0.25), max(0, 1 - d / r) * 0.6)))
        disc(t, cx, cy, max(0.8, r * 0.28), lambda px, py, d: t.p(px, py, lit(cone, 0.35)))
    driver(x + w / 2, y + 5.5, 2.4)
    driver(x + w / 2, y + 16, 4.6)
    t.p(x + w // 2, y + h - 3, lit(V["accent"], 0.2))

# --------------------------------------------------------------------- 6. desk fan (cutout guard + blades)
it = Item("fan", "Вентилятор", "Desk Fan", [(4, 12, 0, 1, 5, 11), (3, 13, 2.5, 12.5, 6.75, 11)], cutout=True)
it.B("base", 5, 11, 0, 1, 5, 11, {"up": "fan_base", "down": "under", **SIDES4("trim")})
it.B("pole", 7.5, 8.5, 1, 6, 8.25, 9.25, {**SIDES4("trim")})
it.B("motor", 6.5, 9.5, 6, 9, 8.5, 11, {"south": "motor_back", "up": "side", "down": "side", **LR("side")})
it.B("guard_front", 3, 13, 2.5, 12.5, 7, 7, {"north": "guard", "south": "guard"})
it.B("blades", 3.5, 12.5, 3, 12, 7.6, 7.6, {"north": "blades", "south": "blades"})
it.B("hub", 7.25, 8.75, 6.75, 8.25, 6.75, 7, {"north": "hub", **LR("trim"), "up": "trim", "down": "trim"})
@it.paint("guard")
def _(t, x, y, w, h, V):
    c = V["base"]; cx, cy, R = x + w / 2, y + h / 2, w / 2
    def f(px, py, d):
        ring = d > R - 1.7
        spoke = (px == int(cx) or py == int(cy)) and d > 2
        mid = abs(d - R * 0.6) < 0.75
        if ring: t.p(px, py, tone(c, 1.05 if py < cy else 0.86))
        elif mid: t.p(px, py, tone(c, 0.96))
        elif spoke: t.p(px, py, tone(c, 0.9))
    disc(t, cx, cy, R - 0.1, f)
@it.paint("blades")
def _(t, x, y, w, h, V):
    c = lit(V["accent"], 0.25); cx, cy = x + w / 2, y + h / 2
    def f(px, py, d):
        a = math.atan2(py + 0.5 - cy, px + 0.5 - cx)
        lobe = math.cos(3 * (a - 0.25 * d / (w / 2)))
        if d > 1.5 and lobe > 0.35: t.p(px, py, tone(c, 1.06 - 0.025 * d))
    disc(t, cx, cy, w / 2 - 1, f)
@it.paint("hub")
def _(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 1.04)); t.p(x + 1, y + 1, lit(V["accent"], 0.2))
@it.paint("fan_base")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.03, -0.03)
    for k, col in enumerate(((150, 210, 170), tone(b, 0.75), tone(b, 0.75))): t.p(x + 3 + k * 2, y + 2, col)   # speed buttons
@it.paint("motor_back")
def _(t, x, y, w, h, V):
    b = tone(V["base"], 0.95); soft(t, x, y, w, h, b)
    for r in (1, 3): slit(t, x + 1, y + r, w - 2, b, 0.7)

# --------------------------------------------------------------------- 7. air conditioner (wall split unit)
it = Item("aircon", "Кондиционер", "Air Conditioner", [(1, 15, 10.5, 14.5, 12.5, 16)], wall=True)
it.B("unit", 1, 15, 10.5, 14.5, 12.5, 16, {"north": "ac_front", "down": "ac_bottom", "up": "body_top", **LR("side")})
@it.paint("ac_front")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.04, -0.06)
    for i in range(2, w - 2): t.p(x + i, y + 2, tone(b, 0.94))           # panel seam
    t.p(x + w - 4, y + 4, (120, 200, 255)); t.p(x + w - 3, y + 4, tone(b, 0.85))
@it.paint("ac_bottom")
def _(t, x, y, w, h, V):
    b = V["base"]; t.rect(x, y, w, h, tone(b, 0.85))
    for j in range(1, 4):
        for i in range(1, w - 1): t.p(x + i, y + j, tone(b, 0.55 if j % 2 else 0.75))   # louvre opening

# --------------------------------------------------------------------- 8. washing machine
it = Item("washer", "Стиральная машина", "Washing Machine", [(1, 15, 0, 15, 1, 15.5)])
it.B("body", 1, 15, 0, 15, 1.5, 15.5, {"north": "washer_front", "south": "back", "up": "washer_top", "down": "under", **LR("side")})
it.B("knob", 11, 12.5, 12.5, 14, 1, 1.5, {"north": "knob", **LR("trim"), "up": "trim", "down": "trim"})
@it.paint("washer_front")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    for i in range(1, w - 1): t.p(x + i, y + 6, tone(b, 0.86)); t.p(x + i, y + 7, lit(b, 0.3))     # control strip seam
    t.rect(x + 2, y + 2, 6, 3, tone(b, 0.9)); [t.p(x + 2 + i, y + 2, tone(b, 0.8)) for i in range(6)]  # drawer
    t.rect(x + 12, y + 2, 7, 3, (40, 50, 48)); t.p(x + 13, y + 3, (120, 220, 160)); t.p(x + 15, y + 3, (120, 220, 160))
    cx, cy = x + w / 2, y + 18.5
    disc(t, cx, cy, 9.2, lambda px, py, d: t.p(px, py, tone(b, 0.84) if d > 8.8 else (lit(METAL, 0.2) if py < cy else METAL)))
    def door(px, py, d):
        c = mix((52, 66, 84), (112, 140, 168), max(0, 1 - d / 7))
        if d > 5.4 and py > cy: c = mix(c, lit(V["accent"], 0.3), 0.35)      # laundry inside
        if 4.2 < d < 5.4 and px < cx and py < cy: c = mix(c, (230, 240, 250), 0.3)     # curved glare
        t.p(px, py, c)
    disc(t, cx, cy, 7, door)
    t.p(int(cx + 8), int(cy), tone(b, 0.7))                   # handle notch
@it.paint("washer_top")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.03, -0.03)
    for i in range(1, w - 1): t.p(x + i, y + 1, tone(b, 0.92))
@it.paint("knob")
def _(t, x, y, w, h, V): t.rect(x, y, w, h, METAL); t.p(x + 1, y, (60, 64, 72))

# --------------------------------------------------------------------- 9. robot vacuum (octagon)
it = Item("vacuum", "Робот-пылесос", "Robot Vacuum", [(3, 13, 0, 1.25, 3, 13)])
it.B("main", 4, 12, 0, 1, 3, 13, {"up": "vac_top", "north": "vac_bumper", "south": "vac_side", "down": "under"})
it.B("side_l", 3, 4, 0, 1, 4, 12, {"up": "vac_rim", "west": "vac_side", "north": "vac_side", "south": "vac_side", "down": "under"})
it.B("side_r", 12, 13, 0, 1, 4, 12, {"up": "vac_rim", "east": "vac_side", "north": "vac_side", "south": "vac_side", "down": "under"})
it.B("button", 7, 9, 1, 1.25, 7, 9, {"up": "vac_button", **SIDES4("trim")})
# viewer-left side strip: x is high (east), so its outer face is east; flip names accordingly
for e in it.G:
    if e["name"] == "side_l": e["faces"] = {"up": "vac_rim", "east": "vac_side", "north": "vac_side", "south": "vac_side", "down": "under"}
    if e["name"] == "side_r": e["faces"] = {"up": "vac_rim", "west": "vac_side", "north": "vac_side", "south": "vac_side", "down": "under"}
@it.paint("vac_top")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.04, -0.04, rim=False)
    for i in range(w): t.p(x + i, y + 4, tone(b, 0.84))                   # bumper seam (front at row 0)
    t.rect(x + w // 2 - 2, y + 1, 4, 2, (50, 54, 62))                     # sensor window
    for i in range(w): t.p(x + i, y + h - 1, tone(b, 0.88))
@it.paint("vac_rim")
def _(t, x, y, w, h, V): soft(t, x, y, w, h, tone(V["base"], 0.96), rim=False)
@it.paint("vac_side")
def _(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.8)); [t.p(x + i, y, tone(V["base"], 0.95)) for i in range(w)]
@it.paint("vac_bumper")
def _(t, x, y, w, h, V): t.rect(x, y, w, h, (64, 68, 78)); [t.p(x + i, y, (90, 96, 108)) for i in range(w)]
@it.paint("vac_button")
def _(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.9)); t.p(x + 1, y + 1, (120, 210, 255)); t.p(x + 2, y + 2, (120, 210, 255))

# --------------------------------------------------------------------- 10. wi-fi router
it = Item("router", "Роутер", "Router", [(4.5, 11.5, 0, 5.5, 6.5, 10.5)])
it.B("body", 4.5, 11.5, 0, 1.5, 6.5, 10.5, {"north": "router_front", "south": "back", "up": "router_top", "down": "under", **LR("side")})
it.B("ant_l", 5, 5.5, 1.5, 5.5, 9.5, 10, {**SIDES4("antenna"), "up": "antenna"})
it.B("ant_r", 10.5, 11, 1.5, 5.5, 9.5, 10, {**SIDES4("antenna"), "up": "antenna"})
@it.paint("router_front")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    for k in range(4): t.p(x + 3 + k * 2, y + 1, (120, 220, 150) if k != 2 else (250, 200, 90))
@it.paint("router_top")
def _(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.03, -0.03)
    for r in range(2, h - 1, 2):
        for i in range(3, w - 3, 2): t.p(x + i, y + r, tone(b, 0.8))
@it.paint("antenna")
def _(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.78))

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
for d in ("textures/block", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
    for f_ in os.listdir(f"{A_}/{d}"): os.remove(f"{A_}/{d}/{f_}")

blocks = []
for item in ITEMS.values():
    check_coplanar(item)
    for e in item.G:      # floor-resting faces cull against the block below, wall-backed faces against the wall
        if "down" in e["faces"] and e["from"][1] == 0: e.setdefault("cull", {})["down"] = "down"
        if "south" in e["faces"] and e["to"][2] == 16: e.setdefault("cull", {})["south"] = "south"
    pos, stretch = layout(item)
    for var, V in VARIANTS.items():
        name = f"{item.name}_{var}"
        t = Tex()
        for (k, w, h), (x, y) in sorted(pos.items()):
            (item.PAINT.get(k) or GENERIC[k])(t, x, y, w, h, V)
        if not item.cutout:     # solid models: no transparent texels anywhere
            bg = Image.new("RGBA", (S, S), tone(V["base"], 0.9) + (255,)); bg.alpha_composite(t.img); t.img = bg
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
    f.write("    /** name, wall-mounted, sound, hitbox boxes {x0,y0,z0,x1,y1,z1} for facing=north. */\n")
    f.write("    public record Spec(String name, boolean wall, String sound, double[][] boxes) {}\n\n")
    f.write("    public static final List<String> COLORS = List.of(" + ", ".join(f'"{c}"' for c in VARIANTS) + ");\n")
    f.write("    public static final List<Spec> ITEMS = List.of(\n")
    rows = []
    for item in ITEMS.values():
        bx = ", ".join("{%s}" % ", ".join(str(v) for v in (16 - u1, y0, d0, 16 - u0, y1, d1)) for (u0, u1, y0, y1, d0, d1) in item.hitbox)
        rows.append(f'            new Spec("{item.name}", {str(item.wall).lower()}, "{item.sound}", new double[][] {{{bx}}})')
    f.write(",\n".join(rows) + ");\n}\n")

# language
for lang, idx in (("en_us", 0), ("ru_ru", 1)):
    d = {"itemGroup.uyut": "Uyut · Modern Home" if idx == 0 else "Уют · Современный дом"}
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
json.dump({"values": [f"{MOD}:{n}" for _, _, n in blocks]}, open(f"{tag}/pickaxe.json", "w"), indent=2)

for item in ITEMS.values():
    print(f"{item.name:8s} elements {len(item.G):2d}  quads {sum(len(e['faces']) for e in item.G):3d}")
print("blocks", len(blocks))
