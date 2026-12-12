"""RetroTech computer v6.
Geometry: adapted from "Cute Computers" by czandcraft (MIT License) — rotated to face north.
Textures: all new, drawn procedurally here at 64px/block (4px per model unit). No animals.
Screen: off (black glass) for now."""
import os, sys, json, math, random
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "v6_lib.py")).read())  # shared painting helpers

REF_MODEL = sys.argv[2] if len(sys.argv) > 2 else None   # path to source geometry json (only needed to refresh geometry.json)
HERE = os.path.dirname(os.path.abspath(__file__))
GEOM = os.path.join(HERE, "computer_geometry.json")

VARIANTS = {
    "cream":    {"base": (232, 222, 199), "accent": (205, 120, 92),  "accent2": (120, 160, 190), "motif": "dots",     "emblem": "stripes"},
    "honey":    {"base": (238, 202, 128), "accent": (226, 132, 36),  "accent2": (255, 248, 230), "motif": "daisy",    "emblem": "honeycomb"},
    "citrus":   {"base": (246, 196, 150), "accent": (236, 112, 40),  "accent2": (255, 236, 150), "motif": "citrus",   "emblem": "citrus"},
    "cherry":   {"base": (240, 178, 176), "accent": (204, 44, 66),   "accent2": (104, 168, 88),  "motif": "cherry",   "emblem": "cherry"},
    "sakura":   {"base": (242, 210, 218), "accent": (222, 106, 148), "accent2": (255, 250, 250), "motif": "blossom",  "emblem": "blossom"},
    "lavender": {"base": (214, 203, 234), "accent": (128, 118, 210), "accent2": (255, 236, 250), "motif": "sparkle",  "emblem": "sparkle"},
    "sky":      {"base": (182, 200, 224), "accent": (64, 98, 168),   "accent2": (255, 222, 120), "motif": "star",     "emblem": "star"},
    "mint":     {"base": (207, 228, 214), "accent": (76, 156, 120),  "accent2": (250, 214, 110), "motif": "leaf",     "emblem": "clover"},
    "snow":     {"base": (236, 239, 246), "accent": (112, 160, 214), "accent2": (255, 255, 255), "motif": "snow",     "emblem": "snowflake"},
}
MOTIF5.update({
    "citrus": [".OOO.", "OPWPO", "OWPWO", "OPWPO", ".OOO."],
    "cherry": ["...G.", "..G.G", ".G..G", "RR.RR", "RR.RR"],
    "snow":   ["S.S.S", ".SSS.", "SSWSS", ".SSS.", "S.S.S"],
})
_motif5_old = motif5
def motif5(t, x, y, kind, V, shadow=True):
    a, b = V["accent"], V["accent2"]
    if kind == "citrus":
        col = {"O": a, "P": (255, 214, 120), "W": (255, 246, 220)}
    elif kind == "cherry":
        col = {"R": a, "G": b}
    elif kind == "snow":
        col = {"S": a, "W": mix(a, WHITE, .6)}
    else:
        return _motif5_old(t, x, y, kind, V, shadow)
    rows = MOTIF5[kind]
    if shadow:
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != "." and (i + 1 >= 5 or rows[j][i + 1] == "."): t.tint(x + i + 1, y + j, BLACK, 0.10)
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != ".": t.p(x + i, y + j, col[ch])
    if kind == "cherry": t.p(x, y + 3, mix(a, WHITE, .5)); t.p(x + 3, y + 3, mix(a, WHITE, .5))

_emblem_old = _emblem
def _emblem(t, x, y, V):
    kind = V["emblem"]; a, b = V["accent"], V["accent2"]
    if kind == "citrus":
        def f(X, Y): return math.hypot(X - 6.5, Y - 6.5) <= 6.2
        t.shape(x, y, 13, 13, f, (255, 214, 120), a, (255, 240, 190))
        for k in range(6):
            ang = k * math.pi / 3
            for r in range(1, 5): t.p(x + 6 + round(math.cos(ang) * r), y + 6 + round(math.sin(ang) * r), (255, 246, 220))
        t.p(x + 6, y + 6, (255, 250, 236)); return
    if kind == "cherry":
        for (cx, cy) in ((3.8, 9), (9.2, 9.6)):
            t.shape(x + int(cx - 3), y + int(cy - 3), 7, 7, lambda X, Y: math.hypot(X - 3.5, Y - 3.5) <= 3.2, a, mul(a, .7), (255, 160, 170))
        for j in range(1, 7): t.p(x + 4 + j // 3, y + 6 - j, mul(b, .7)); t.p(x + 9 - j // 4, y + 7 - j, mul(b, .7))
        t.shape(x + 7, y, 5, 3, lambda X, Y: ((X - 2.5) / 2.5) ** 2 + ((Y - 1.5) / 1.5) ** 2 <= 1, b, mul(b, .7)); return
    if kind == "snowflake":
        for k in range(6):
            ang = k * math.pi / 3
            for r in range(0, 7):
                t.p(x + 6 + round(math.cos(ang) * r), y + 6 + round(math.sin(ang) * r), a)
            for s_ in (-1, 1):
                t.p(x + 6 + round(math.cos(ang) * 4 + math.cos(ang + s_ * 1.0) * 1.6), y + 6 + round(math.sin(ang) * 4 + math.sin(ang + s_ * 1.0) * 1.6), a)
        t.p(x + 6, y + 6, mix(a, WHITE, .6)); return
    return _emblem_old(t, x, y, V)

# ---------------- geometry (from source model, rotated 180° to face north) ----------------
if REF_MODEL:
    src = json.load(open(REF_MODEL))
    flip = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "up", "down": "down"}
    els = []
    for e in src["elements"]:
        f, t = e["from"], e["to"]
        els.append({"name": e["name"], "from": [16 - t[0], f[1], 16 - t[2]], "to": [16 - f[0], t[1], 16 - f[2]],
                    "faces": sorted(flip[k] for k in e["faces"])})
    json.dump({"credit": "Geometry adapted from 'Cute Computers' by czandcraft (MIT License)", "elements": els}, open(GEOM, "w"), indent=1)
G = json.load(open(GEOM))["elements"]

# ---- cosy decor (RetroTech additions, north-facing coords) ----
def _el(name, f, t, faces, rot=None):
    e = {"name": name, "from": f, "to": t, "faces": faces}
    if rot: e["rotation"] = {"angle": rot[1], "axis": rot[0], "origin": [(f[0] + t[0]) / 2, (f[1] + t[1]) / 2, (f[2] + t[2]) / 2]}
    return e
ALL6 = ["north", "south", "east", "west", "up", "down"]
EXTRA = [
    # sticky notes on the bezel (thin paper planes, tilted)
    _el("note_a", [13.5, 8.5, 4.95], [15.0, 10.0, 4.95], ["north"], ("z", -22.5)),
    _el("note_b", [5.75, 3.25, 4.95], [7.0, 4.5, 4.95], ["north"], ("z", 22.5)),
    # mug of cocoa next to the mouse
    _el("mug", [0.5, 0, 0.75], [2.0, 1.75, 2.25], ALL6),
    _el("mug_handle", [0.0, 0.5, 1.25], [0.5, 1.25, 1.75], ["north", "south", "west", "up", "down"]),
    # tin toy robot on top of the tower
    _el("robot_feet", [2.0, 10.75, 6.25], [4.0, 11.0, 7.75], ["north", "south", "east", "west", "up"]),
    _el("robot_body", [2.25, 11.0, 6.5], [3.75, 12.25, 7.5], ["north", "south", "east", "west"]),
    _el("robot_arm_l", [3.75, 11.25, 6.75], [4.25, 12.0, 7.25], ["north", "south", "east", "up", "down"]),
    _el("robot_arm_r", [1.75, 11.25, 6.75], [2.25, 12.0, 7.25], ["north", "south", "west", "up", "down"]),
    _el("robot_head", [2.0, 12.25, 6.25], [4.0, 13.75, 7.75], ["north", "south", "east", "west", "up", "down"]),
    _el("robot_antenna", [2.875, 13.75, 6.875], [3.125, 14.5, 7.125], ["north", "south", "east", "west"]),
    _el("robot_bulb", [2.75, 14.5, 6.75], [3.25, 15.0, 7.25], ["north", "south", "east", "west", "up"]),
]
G = G + EXTRA

# which faces are hidden (dropped) / resting on the floor (culled)
HIDDEN = {("crt_mid", "north"), ("crt_back", "north"), ("stand_neck", "up"), ("stand_neck", "down"),
          ("kb_row_1", "south"), ("kb_row_2", "south"), ("kb_row_3", "south"),
          ("kb_row_0", "down"), ("kb_row_1", "down"), ("kb_row_2", "down"), ("kb_row_3", "down"),
          ("mouse_hump", "down"), ("tower_top_cap", "down"), ("crt_front_lip", "down"),
          ("cable_kb", "down"), ("cable_mouse", "down"), ("cable_mon", "down"), ("tower", "down"),
          ("crt_mid", "down"), ("crt_back", "down"), ("robot_head", "down")}

def kind_of(name, face):
    """paint kind for every face"""
    if name == "crt_front":
        return {"north": "bezel", "up": "mon_top", "down": "plain_dark", "south": "mon_back"}.get(face, "mon_side")
    if name == "crt_mid":  return {"up": "crt_top", "south": "crt_back"}.get(face, "crt_side")
    if name == "crt_back": return {"up": "crt_top", "south": "crt_rear"}.get(face, "crt_side")
    if name == "crt_front_lip": return "lip"
    if name.startswith("stand"): return "stand_top" if face == "up" else "plain"
    if name == "tower":
        return {"north": "tower_front", "south": "tower_back", "up": "plain"}.get(face, "tower_side")
    if name == "tower_top_cap": return "cap_top" if face == "up" else "lip"
    if name.startswith("tower_foot"): return "rubber"
    if name == "kb_base": return {"up": "kb_top", "down": "plain_dark"}.get(face, "kb_edge")
    if name.startswith("kb_row"):
        return f"keys{name[-1]}" if face == "up" else "keycap_side"
    if name == "mouse_body": return {"up": "mouse_body_top", "down": "plain_dark"}.get(face, "mouse_side")
    if name == "mouse_hump": return "mouse_top" if face == "up" else "mouse_side"
    if name.startswith("cable"): return "cable"
    if name == "note_a": return "note_yellow"
    if name == "note_b": return "note_tint"
    if name == "mug": return {"up": "cocoa", "down": "plain_dark"}.get(face, "mug_side")
    if name == "mug_handle": return "mug_handle"
    if name == "robot_head": return {"north": "robot_face", "up": "robot_tin", "down": "robot_tin_dark"}.get(face, "robot_tin")
    if name == "robot_body": return "robot_chest" if face == "north" else "robot_paint"
    if name.startswith("robot_arm") or name == "robot_feet": return "robot_paint_dark"
    if name == "robot_antenna": return "robot_tin_dark"
    if name == "robot_bulb": return "robot_bulb"
    return "plain"

def face_dims(e, face):
    (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
    W, H, Dd = (x1 - x0) * D, (y1 - y0) * D, (z1 - z0) * D
    return {"north": (W, H), "south": (W, H), "east": (Dd, H), "west": (Dd, H), "up": (W, Dd), "down": (W, Dd)}[face]

# ---------------- painters: kind -> fn(t, x, y, w, h, V) ----------------
def p_plain(t, x, y, w, h, V): t.face(x, y, w, h, V["base"], light=0.05, sheen=False)
def p_plain_dark(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.8), light=0.0, rim=False, sheen=False)
def p_lip(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 1.04), light=0.0, sheen=False)
def p_rubber(t, x, y, w, h, V): t.rect(x, y, w, h, shade(mix(V["base"], (70, 64, 76), .8), 1.0))
def p_cable(t, x, y, w, h, V):
    c = mix((86, 82, 92), V["base"], 0.25)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, mix(c, PAL["LT"], 0.25) if j == 0 and h > 1 else c)

def p_bezel(t, x, y, w, h, V):
    """40x30 front of the CRT: thick bezel, inset black glass, bottom control strip"""
    base, acc, acc2 = V["base"], V["accent"], V["accent2"]
    t.face(x, y, w, h, base, light=0.07)
    sx0, sy0, sx1, sy1 = x + 3, y + 3, x + w - 3, y + h - 7          # screen opening
    colorblock(t, x, sy1 + 1, w, h - (sy1 - y) - 1, V, 0.16)
    # inset ring around glass
    for i in range(sx0 - 1, sx1 + 1): t.tint(i, sy0 - 1, BLACK, 0.32); t.tint(i, sy1, WHITE, 0.45)
    for j in range(sy0 - 1, sy1 + 1): t.tint(sx0 - 1, j, BLACK, 0.24); t.tint(sx1, j, WHITE, 0.30)
    # black glass with curvature, vignette and soft reflections
    gw, gh = sx1 - sx0, sy1 - sy0
    for j in range(gh):
        for i in range(gw):
            nx, ny = (i - (gw - 1) / 2) / (gw / 2), (j - (gh - 1) / 2) / (gh / 2)
            v = 1 - 0.35 * (nx * nx + ny * ny)
            c = mix((14, 14, 22), (40, 42, 56), max(0, v) * 0.9)
            c = mix(c, mix(acc, (30, 30, 40), 0.75), 0.18)            # faint tint of the theme in the glass
            d = i + j * 1.2
            if 7 <= d <= 9 and j < gh * 0.6: c = mix(c, (190, 196, 214), 0.16)
            if 11 <= d <= 11.5 and j < gh * 0.5: c = mix(c, (190, 196, 214), 0.08)
            if i <= 3 and j <= 2 and i + j <= 3: c = mix(c, (200, 206, 224), 0.12)
            t.p(sx0 + i, sy0 + j, c)
    for i in range(gw): t.p(sx0 + i, sy0, mix(t.g(sx0 + i, sy0), BLACK, .35))
    # control strip
    by = sy1 + 2
    motif5(t, x + 3, by, V["motif"], V); motif5(t, x + 9, by, V["motif"], V)
    t.groove_h(x + 16, by + 2, 9, 0.45)
    for bx in (x + 28, x + 31):
        t.raised(bx, by + 1, 2, 2, shade(base, 0.92))
    t.rect(x + 34, by + 1, 2, 2, (70, 76, 72)); t.p(x + 34, by + 1, (96, 104, 98))   # power led (off)
    t.trect(x + 16, y + 1, 8, 1, BLACK, 0.12); t.trect(x + 16, y + 2, 8, 1, WHITE, 0.2)  # logo bar

def p_mon_side(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.10)
    colorblock(t, x, y + h - 6, w, 6, V, 0.16)
    t.groove_v(x + 2, y + 1, h - 2, 0.18)
    for r in range(4): t.slot(x + 5, y + 8 + r * 3, max(2, w - 8), 1, 0.45)
def p_mon_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.04)
    t.groove_h(x + 1, y + 2, w - 2, 0.18)
    for row in range(y + 5, y + h - 2, 3):
        for k in range((w - 6) // 5): t.slot(x + 4 + k * 5, row, 4, 1, 0.5)
def p_mon_back(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.96), light=0.05)
def p_crt_side(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.98 - 0.08 * i / max(1, w - 1) + 0.015 * t.n(x + i, y + j)))
    for r in range(y + 4, y + h - 3, 3): t.slot(x + 2, r, max(2, w - 4), 1, 0.42)
def p_crt_top(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.99 - 0.08 * j / max(1, h - 1) + 0.015 * t.n(x + i, y + j)))
    for k in range((w - 4) // 5): t.slot(x + 3 + k * 5, y + h // 2 - 1, 4, 1, 0.45)
def p_crt_back(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.94), light=0.05)
    for r in range(y + 3, y + h - 3, 3):
        for k in range((w - 6) // 4): t.slot(x + 3 + k * 4, r, 3, 1, 0.45)
def p_crt_rear(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.92), light=0.05)
    for r in range(3):
        for k in range((w - 6) // 4): t.slot(x + 3 + k * 4, y + 3 + r * 3, 3, 1, 0.5)
    t.raised(x + 3, y + h - 6, 9, 4, (246, 245, 240)); t.p(x + 4, y + h - 5, V["accent"]); t.p(x + 5, y + h - 5, V["accent"]); t.trect(x + 4, y + h - 4, 6, 1, BLACK, .2)
    t.rect(x + w - 9, y + h - 6, 6, 3, shade(V["base"], 0.45)); t.trect(x + w - 8, y + h - 5, 4, 1, (30, 30, 34), .6)
def p_stand_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.04, sheen=False)
    for j in range(h):
        for i in range(w):
            d = math.hypot((i - (w - 1) / 2) / (w / 2), (j - (h - 1) / 2) / (h / 2))
            if d > 0.9: t.tint(x + i, y + j, BLACK, 0.12)
def p_tower_front(t, x, y, w, h, V):
    """16x40: two 5.25 bays, floppy, power button, accent strip, grille"""
    base, acc = V["base"], V["accent"]
    t.face(x, y, w, h, base, light=0.08)
    colorblock(t, x, y + 26, w, h - 26, V, 0.18)
    def bay(r):
        t.inset(x + 2, r, w - 4, 7, 0.28); t.trect(x + 3, r + 1, w - 6, 5, WHITE, 0.08)
        t.groove_h(x + 3, r + 3, w - 9, 0.5); t.raised(x + w - 5, r + 4, 2, 1, shade(base, 0.9))
    bay(2); bay(10)
    t.inset(x + 2, 18, w - 4, 5, 0.22)
    t.rect(x + 3, 20, w - 8, 1, (44, 40, 48)); t.tint(x + 3, 21, WHITE, .3) if False else None
    for i in range(w - 8): t.tint(x + 3 + i, y + 21, WHITE, .3)
    t.rect(x + 3, y + 20, w - 8, 1, (44, 40, 48)); t.raised(x + w - 4, y + 21, 2, 1, shade(base, .85))
    # power button + led
    t.inset(x + 2, y + 28, 6, 6, 0.30); t.raised(x + 3, y + 29, 4, 4, mix(base, WHITE, .35)); t.p(x + 4, y + 30, shade(base, .7)); t.p(x + 5, y + 30, shade(base, .7))
    t.rect(x + 10, y + 30, 2, 2, (70, 76, 72))
    for k in range(3): t.slot(x + 3, y + 35 + k * 0, w - 6, 1, 0.35) if k == 0 else None
    for j in range(2, h - 2): t.tint(x + w - 1, y + j, acc, 0.45)
    t.p(x + w - 4, y + 19, acc)
def p_tower_side(t, x, y, w, h, V):
    base, acc = V["base"], V["accent"]
    t.face(x, y, w, h, base, light=0.09)
    colorblock(t, x, y + 26, w, h - 26, V, 0.18)
    t.groove_v(x + 3, y, h, 0.28)
    t.inset(x + 6, y + 3, w - 9, h - 6, 0.14)
    for (sx, sy) in ((x + 8, y + 5), (x + w - 5, y + 5), (x + 8, y + h - 6), (x + w - 5, y + h - 6)): t.screw(sx, sy, base)
    for r in range(6): t.slot(x + w - 12, y + 8 + r * 3, 7, 1, 0.5)
    for r in range(2): t.slot(x + w - 12, y + 31 + r * 3, 7, 1, 0.5)
    for i in range(w): t.tint(x + i, y + 28, acc, 0.40)
    emblem(t, x + 10, y + 8, V)
    motif5(t, x + 13, y + 31, V["motif"], V)
def p_tower_back(t, x, y, w, h, V):
    base = V["base"]
    t.face(x, y, w, h, shade(base, 0.95), light=0.06)
    # PSU fan grille
    cx, cy, r = x + w / 2 - 0.5, y + 7, 5.2
    for j in range(-6, 7):
        for i in range(-6, 7):
            d = math.hypot(i, j)
            if d <= r:
                t.tint(int(cx + i), int(cy + j), BLACK, 0.45 if (int(d) % 2 == 0 or (i + j) % 3 == 0) else 0.2)
    t.tint(int(cx), int(cy), WHITE, .3)
    t.rect(x + 3, y + 15, w - 6, 3, shade(base, 0.55)); t.trect(x + 4, y + 16, w - 8, 1, (24, 24, 30), .6)   # ports
    for k in range(4): t.p(x + 4 + k * 2, y + 20, (90, 160, 220) if k % 2 else (240, 140, 160))
    for r in range(4): t.slot(x + 3, y + 24 + r * 3, w - 6, 1, 0.5)
def p_cap_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.04)
    t.groove_h(x + 1, y + 3, w - 2, 0.22)
    for r in range(5): t.slot(x + 3, y + h - 16 + r * 3, w - 6, 1, 0.45)
def p_kb_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.05, sheen=False)
    t.inset(x + 1, y + 1, w - 2, h - 2, 0.3)
    for k, c in enumerate(((120, 220, 140), (120, 220, 140), (90, 120, 100))): t.p(x + w - 7 + k * 2, y + h - 2, c)
def p_kb_edge(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.94), light=0.0, sheen=False)
    if w > 20: motif5(t, x + 2, y, V["motif"], V) if h >= 5 else [t.p(x + 2 + i, y + h // 2, V["accent"]) for i in range(3)]
def p_keys(row):
    def f(t, x, y, w, h, V):
        base, A1, A2 = V["base"], V["accent"], V["accent2"]
        t.rect(x, y, w, h, shade(base, 0.45))
        cap = mix(base, WHITE, 0.45); cap_d = shade(base, 0.88)
        acc = A1; acc2 = mix(A1, A2, 0.5) if A2 not in ((255, 255, 255),) else mix(A1, WHITE, .4)
        def k(i0, n, c=cap):
            for i in range(n):
                e = i in (0, n - 1)
                for j in range(h):
                    cc = mix(c, PAL["LT"], 0.40 if not e else 0.24) if j == 0 else shade(c, (0.82 if not e else 0.75) if j == h - 1 else 1.0)
                    t.p(x + i0 + i, y + j, cc)
        layouts = {
            "0": [(0, 2, acc2), (3, 2, cap_d), (6, 2, cap_d), (9, 2, cap_d), (12, 2, cap_d), (15, 2, cap_d), (18, 2, cap_d), (21, 2, cap_d), (25, 2, cap_d), (28, 2, cap_d)],
            "1": [(0, 3, cap_d)] + [(4 + i * 3, 2, cap) for i in range(6)] + [(22, 2, acc), (25, 2, cap_d), (28, 2, cap_d)],
            "2": [(0, 4, cap_d)] + [(5 + i * 3, 2, cap) for i in range(5)] + [(20, 4, acc), (25, 2, cap_d), (28, 2, cap_d)],
            "3": [(0, 3, cap_d), (4, 14, cap), (19, 3, cap_d), (25, 5, cap_d)],
        }
        for (i0, n, c) in layouts[row]:
            if i0 + n <= w: k(i0, n, c)
    return f
def p_keycap_side(t, x, y, w, h, V):
    c = shade(mix(V["base"], WHITE, 0.45), 0.8)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.5) if i % 3 == 2 else shade(c, 1 - 0.1 * j))
def p_mouse_body_top(t, x, y, w, h, V):
    mb = mix(V["base"], WHITE, .3)
    t.rect(x, y, w, h, mb)
    for (i, j) in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)): t.p(x + i, y + j, shade(mb, .8))
    for i in range(w): t.tint(x + i, y, WHITE, .3); t.tint(x + i, y + h - 1, BLACK, .12)
def p_mouse_top(t, x, y, w, h, V):
    mb = mix(V["base"], WHITE, .38)
    t.rect(x, y, w, h, mb)
    for (i, j) in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)): t.p(x + i, y + j, shade(mb, .82))
    mid = w // 2
    for j in range(h // 2): t.p(x + mid, y + j, shade(mb, .72))
    t.p(x + mid, y + 1, V["accent"]); t.p(x + mid, y + 2, shade(V["accent"], .8))
    for i in range(w): t.tint(x + i, y + h // 2, BLACK, .12)
    t.tint(x + 1, y + 1, WHITE, .4)
    motif5_small = V["motif"]
def p_mouse_side(t, x, y, w, h, V):
    mb = mix(V["base"], WHITE, .3)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(mb, 0.92 - 0.1 * j / max(1, h - 1)))
    if w >= 6 and h >= 2: t.p(x + w // 2, y + h - 1, (130, 200, 255))

def p_note(paper):
    def f(t, x, y, w, h, V):
        pc = paper(V)
        for j in range(h):
            for i in range(w): t.p(x + i, y + j, shade(pc, 1.02 - 0.06 * j / max(1, h - 1)))
        for i in range(w): t.p(x + i, y, shade(pc, 0.9))                       # glue strip
        for r in range(2, h - 1, 2):
            for i in range(1, w - 1 - (r % 3)): t.tint(x + i, y + r, (70, 70, 110), 0.45)   # scribbles
        t.tint(x + w - 1, y + h - 1, PAL["LT"], 0.6); t.tint(x + w - 2, y + h - 1, BLACK, 0.12)   # curled corner
    return f
def p_mug_side(t, x, y, w, h, V):
    glaze = (246, 242, 234)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(glaze, 1.02 - 0.10 * j / max(1, h - 1) - (0.04 if i == w - 1 else 0)))
    for i in range(w): t.p(x + i, y + 2, V["accent"]); t.p(x + i, y + 3, shade(V["accent"], .85))   # glaze band
    for j in range(h): t.tint(x + 1, y + j, WHITE, 0.35)                        # glossy streak
    for i in range(w): t.p(x + i, y, shade(glaze, 0.92))
def p_cocoa(t, x, y, w, h, V):
    glaze = (246, 242, 234)
    for j in range(h):
        for i in range(w):
            edge = i in (0, w - 1) or j in (0, h - 1)
            t.p(x + i, y + j, glaze if edge else mix((120, 74, 52), (168, 116, 84), 0.3 + 0.2 * ((i + j) % 2)))
    t.p(x + 2, y + 2, (252, 250, 246)); t.p(x + 3, y + 3, (250, 236, 240))       # marshmallows
def p_mug_handle(t, x, y, w, h, V):
    t.rect(x, y, w, h, (236, 232, 224)); t.tint(x, y, WHITE, .4)
def p_robot_tin(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, mix((214, 218, 224), (150, 156, 166), j / max(1, h - 1)))
    t.tint(x + 1, y, WHITE, .5)
def p_robot_tin_dark(t, x, y, w, h, V):
    t.rect(x, y, w, h, (120, 124, 134))
def p_robot_face(t, x, y, w, h, V):
    p_robot_tin(t, x, y, w, h, V)
    for ex in (x + 1, x + w - 3):                                                 # round glass eyes
        t.rect(ex, y + 2, 2, 2, (40, 44, 56)); t.p(ex, y + 2, (190, 230, 255))
    for i in range(x + 2, x + w - 2): t.p(i, y + h - 2, (88, 92, 104) if i % 2 else (180, 184, 192))   # grille mouth
def p_robot_paint(t, x, y, w, h, V):
    c = V["accent"]
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(c, 1.05 - 0.15 * j / max(1, h - 1)))
    t.tint(x, y, WHITE, .35)
def p_robot_paint_dark(t, x, y, w, h, V):
    t.rect(x, y, w, h, shade(V["accent"], 0.72))
def p_robot_chest(t, x, y, w, h, V):
    p_robot_paint(t, x, y, w, h, V)
    t.rect(x + 1, y + 1, w - 2, 2, (226, 222, 210))                               # dial panel
    t.p(x + 2, y + 1, (230, 80, 80)); t.p(x + 4, y + 1, (250, 200, 70))
    t.p(x + 3, y + 2, (80, 160, 100))
def p_robot_bulb(t, x, y, w, h, V):
    t.rect(x, y, w, h, (236, 84, 84)); t.p(x, y, (255, 190, 180))

exec(open(os.path.join(HERE, os.environ.get("RT_STYLE", "style_miniature") + ".py")).read())   # art direction overrides

PAINT = {"plain": p_plain, "plain_dark": p_plain_dark, "lip": p_lip, "rubber": p_rubber, "cable": p_cable,
         "bezel": p_bezel, "mon_side": p_mon_side, "mon_top": p_mon_top, "mon_back": p_mon_back,
         "crt_side": p_crt_side, "crt_top": p_crt_top, "crt_back": p_crt_back, "crt_rear": p_crt_rear,
         "stand_top": p_stand_top, "tower_front": p_tower_front, "tower_side": p_tower_side, "tower_back": p_tower_back,
         "cap_top": p_cap_top, "kb_top": p_kb_top, "kb_edge": p_kb_edge, "keycap_side": p_keycap_side,
         "keys0": p_keys("0"), "keys1": p_keys("1"), "keys2": p_keys("2"), "keys3": p_keys("3"),
         "mouse_body_top": p_mouse_body_top, "mouse_top": p_mouse_top, "mouse_side": p_mouse_side,
         "note_yellow": p_note(lambda V: (250, 232, 150)), "note_tint": p_note(lambda V: (198, 232, 208) if V["motif"] in ("blossom", "cherry") else (250, 204, 214)),
         "mug_side": p_mug_side, "cocoa": p_cocoa, "mug_handle": p_mug_handle,
         "robot_tin": p_robot_tin, "robot_tin_dark": p_robot_tin_dark, "robot_face": p_robot_face,
         "robot_paint": p_robot_paint, "robot_paint_dark": p_robot_paint_dark, "robot_chest": p_robot_chest, "robot_bulb": p_robot_bulb}

def colorblock(t, x, y, w, h, V, k=0.20):
    tone = mix(V["base"], V["accent"], 0.55)
    t.trect(x, y, w, h, tone, k)
    t.groove_h(x, y, w, 0.22)

# ---------------- layout: dedupe faces by (kind, w, h) and shelf-pack into 64x64 sheets ----------------
faces = []
for e in G:
    for f in e["faces"]:
        if (e["name"], f) in HIDDEN: continue
        w, h = face_dims(e, f)
        w, h = max(1, round(w)), max(1, round(h))
        faces.append((e["name"], f, kind_of(e["name"], f), w, h))
slots = sorted({(k, w, h) for (_, _, k, w, h) in faces}, key=lambda s: (-s[2], -s[1], s[0]))
sheets, pos = [], {}
cur = None
for (k, w, h) in slots:
    placed = False
    for si, sh in enumerate(sheets):
        for shelf in sh:   # [y, height, x_used]
            if h <= shelf[1] and shelf[2] + w <= S:
                pos[(k, w, h)] = (si, shelf[2], shelf[0]); shelf[2] += w; placed = True; break
        if placed: break
        top = sum(s_[1] for s_ in sh)
        if top + h <= S:
            sh.append([top, h, w]); pos[(k, w, h)] = (si, 0, top); placed = True; break
    if not placed:
        sheets.append([[0, h, w]]); pos[(k, w, h)] = (len(sheets) - 1, 0, 0)
print("sheets", len(sheets), "unique faces", len(slots), "faces", len(faces))

TX = f"{A_}/textures/block"
for f_ in os.listdir(TX): os.remove(f"{TX}/{f_}")
for d in ("models/block", "models/item", "blockstates"):
    for f_ in os.listdir(f"{A_}/{d}"): os.remove(f"{A_}/{d}/{f_}")

for var, V in VARIANTS.items():
    set_theme(V)
    seed = sum(map(ord, var))
    texs = [Tex(seed + i * 13) for i in range(len(sheets))]
    for t_ in texs: t_.rect(0, 0, S, S, shade(V["base"], 0.9))
    for (k, w, h), (si, x, y) in pos.items():
        PAINT[k](texs[si], x, y, w, h, V)
    for si, t_ in enumerate(texs): t_.save(f"{TX}/computer_{var}_{si}.png")

def model(var):
    els = []
    for e in G:
        fs = {}
        for f in e["faces"]:
            if (e["name"], f) in HIDDEN: continue
            w, h = face_dims(e, f); w, h = max(1, round(w)), max(1, round(h))
            k = kind_of(e["name"], f); si, x, y = pos[(k, w, h)]
            face = {"uv": [x / 4, y / 4, (x + w) / 4, (y + h) / 4], "texture": f"#s{si}"}
            if f == "down" and e["from"][1] == 0: face["cullface"] = "down"
            fs[f] = face
        el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": fs}
        if "rotation" in e: el["rotation"] = e["rotation"]
        els.append(el)
    tex = {"particle": f"{MOD}:block/computer_{var}_0"}
    for si in range(len(sheets)): tex[f"s{si}"] = f"{MOD}:block/computer_{var}_{si}"
    return {"credit": "Geometry adapted from 'Cute Computers' by czandcraft (MIT). Textures: RetroTech.",
            "parent": "minecraft:block/block", "render_type": "minecraft:solid", "ambientocclusion": False,
            "textures": tex, "elements": els,
            "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -0.5, 0], "scale": [0.62, 0.62, 0.62]},
                        "fixed": {"rotation": [0, 180, 0], "scale": [0.6, 0.6, 0.6]},
                        "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
                        "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
                        "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]}}}

for var in VARIANTS:
    json.dump(model(var), open(f"{A_}/models/block/computer_{var}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/computer_{var}"}, open(f"{A_}/models/item/computer_{var}.json", "w"), indent=2)
    v = {}
    for i, f in enumerate(("north", "east", "south", "west")):
        d = {"model": f"{MOD}:block/computer_{var}"}
        if i: d["y"] = 90 * i
        v[f"facing={f}"] = d
    json.dump({"variants": v}, open(f"{A_}/blockstates/computer_{var}.json", "w"), indent=2)

# hitbox (north-facing) for Java
def union(names):
    es = [e for e in G if any(e["name"].startswith(n) for n in names)]
    return [min(e["from"][0] for e in es), min(e["from"][1] for e in es), min(e["from"][2] for e in es),
            max(e["to"][0] for e in es), max(e["to"][1] for e in es), max(e["to"][2] for e in es)]
for n, parts in (("monitor", ["crt", "stand", "note"]), ("tower", ["tower", "robot"]), ("desk", ["kb", "mouse", "mug"])):
    print(n, union(parts))
print("elements", len(G), "quads", sum(len(e["faces"]) - sum(1 for f in e["faces"] if (e["name"], f) in HIDDEN) for e in G))
