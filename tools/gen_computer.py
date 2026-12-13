"""RetroTech — 80s desktop computer (monitor on a flat system unit + full keyboard + cosy decor).
Own geometry, 64px/block textures (4px per model unit), auto-packed into 64x64 sheets.

usage: python3 tools/gen_computer.py <project-root>
"""
import os, sys, json, math, random
HERE = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(HERE, "v6_lib.py")).read())        # Tex, shade, PAL, motifs, emblems, diecut ...
exec(open(os.path.join(HERE, "style_vintage.py")).read())  # textured plastic, vents, deboss, badge, labels

VARIANTS = {
    "cream":  {"base": (222, 214, 195), "accent": (150, 108, 82),  "accent2": (120, 160, 190), "motif": "dots",    "emblem": "stripes"},
    "honey":  {"base": (232, 196, 96),  "accent": (164, 104, 34),  "accent2": (255, 248, 230), "motif": "daisy",   "emblem": "honeycomb"},
    "mint":   {"base": (194, 210, 190), "accent": (82, 124, 94),   "accent2": (250, 214, 110), "motif": "leaf",    "emblem": "clover"},
    "sakura": {"base": (230, 204, 206), "accent": (178, 104, 122), "accent2": (255, 248, 250), "motif": "blossom", "emblem": "blossom"},
}

# =====================================================================================
# GEOMETRY  (viewer coords: u = left->right seen from the front, d = depth from the front,
#            y = up; model faces north, so x = 16 - u, z = d)
# =====================================================================================
ALL = ("north", "south", "east", "west", "up", "down")
SIDES = ("north", "south", "east", "west")
G = []
def B(name, u0, u1, y0, y1, d0, d1, faces, rot=None):
    """faces: dict face -> paint kind. Faces not listed are not emitted (hidden)."""
    e = {"name": name, "from": [16 - u1, y0, d0], "to": [16 - u0, y1, d1], "faces": faces}
    if rot:
        e["rotation"] = {"angle": rot[1], "axis": rot[0],
                         "origin": [(32 - u0 - u1) / 2, (y0 + y1) / 2, (d0 + d1) / 2]}
    G.append(e)
# viewer-left side of a box is the model's east face, viewer-right is west
def LR(kind): return {"east": kind, "west": kind}

# ---- system unit (flat desktop case) ----
B("case", 2, 14, 0, 3.5, 4, 14,
  {"north": "case_margin", "south": "case_back", "up": "case_top", "down": "case_bottom", **LR("case_side")})
B("case_panel", 2.25, 13.75, 0.25, 3.25, 3.75, 4,          # front panel (south side touches the case: hidden)
  {"north": "case_front", "up": "lip", "down": "lip", **LR("lip")})
B("case_knob", 11.75, 12.75, 1.25, 2.25, 3.5, 3.75,         # round knob next to the floppy drive
  {"north": "knob", "up": "knob_side", "down": "knob_side", **LR("knob_side")})
# ---- monitor ----
B("swivel", 5, 11, 3.5, 4, 5.5, 11, {"north": "swivel", "south": "swivel", **LR("swivel")})
B("bezel", 2.5, 13.5, 4, 13, 5, 9,                          # north face is behind the frame + glass: hidden
  {"south": "bezel_back", "up": "bezel_top", "down": "bezel_bottom", **LR("bezel_side")})
B("frame_top", 2.5, 13.5, 12, 13, 4.5, 5, {"north": "fr_top", "down": "lip_in", "up": "lip", **LR("lip")})
B("frame_bottom", 2.5, 13.5, 4, 6, 4.5, 5, {"north": "fr_bottom", "up": "lip_in_lit", "down": "lip", **LR("lip")})
B("frame_left", 2.5, 3.5, 6, 12, 4.5, 5, {"north": "fr_left", "west": "lip_in", "east": "lip"})
B("frame_right", 12.5, 13.5, 6, 12, 4.5, 5, {"north": "fr_right", "east": "lip_in", "west": "lip"})
B("glass", 3.5, 12.5, 6, 12, 5, 5, {"north": "glass"})
B("crt", 3.5, 12.5, 4.5, 12, 9, 12.5, {"south": "crt_back", "up": "crt_top", "down": "crt_bottom", **LR("crt_side")})
B("crt_neck", 4.5, 11.5, 5.5, 11, 12.5, 14, {"south": "crt_rear", "up": "crt2_top", "down": "crt_bottom", **LR("crt2_side")})
B("power_led", 12.25, 12.75, 4.75, 5.25, 4.25, 4.5, {"north": "led"})
# ---- keyboard: base, raised back ridge, four stepped key rows ----
B("kb_base", 0.75, 15.25, 0, 0.75, 0.25, 3.25, {"north": "kb_front", "south": "kb_front", "up": "kb_top", "down": "kb_bottom", **LR("kb_end")})
B("kb_ridge", 0.75, 15.25, 0.75, 1.5, 2.5, 3.25, {"north": "kb_ridge_front", "south": "kb_front", "up": "kb_ridge_top", **LR("kb_end")})
for i, (d0, top) in enumerate(((1.75, 1.5), (1.0, 1.25), (0.25, 1.0))):   # back -> front, each step lower
    B(f"kb_row_{i}", 1.25, 14.75, 0.75, top, d0, d0 + 0.75, {"north": "keycap_side", "up": f"keys{i}", **LR("keycap_end")})
# ---- decor ----
B("note", 2.75, 4.25, 11, 12.5, 4.45, 4.45, {"north": "note"}, ("z", 22.5))
B("mug", 14.25, 15.75, 0, 1.75, 4.75, 6.25, {"north": "mug_side", "south": "mug_side", **LR("mug_side"), "up": "cocoa", "down": "mug_bottom"})
B("mug_handle", 15.75, 16, 0.5, 1.25, 5.25, 5.75, {"north": "mug_handle", "south": "mug_handle", "west": "mug_handle", "up": "mug_handle", "down": "mug_handle"})
B("robot_feet", 9.75, 11.75, 13, 13.25, 5.75, 7.25, {**{f: "robot_paint_dark" for f in SIDES}, "up": "robot_paint_dark"})
B("robot_body", 10, 11.5, 13.25, 14.25, 6, 7, {"north": "robot_chest", "south": "robot_paint", **LR("robot_paint")})
B("robot_arms", 9.5, 12, 13.5, 14, 6.25, 6.75, {"north": "robot_paint_dark", "south": "robot_paint_dark", "up": "robot_paint_dark", "down": "robot_paint_dark", **LR("robot_paint_dark")})
B("robot_head", 9.75, 11.75, 14.25, 15.5, 5.75, 7.25, {"north": "robot_face", "south": "robot_tin", "up": "robot_tin", "down": "robot_tin_dark", **LR("robot_tin")})
B("robot_antenna", 10.625, 10.875, 15.5, 15.75, 6.375, 6.625, {f: "robot_tin_dark" for f in SIDES})
B("robot_bulb", 10.5, 11, 15.75, 16, 6.25, 6.75, {**{f: "robot_bulb" for f in SIDES}, "up": "robot_bulb"})

# faces resting on the floor get cullface=down
for e in G:
    if "down" in e["faces"] and e["from"][1] == 0: e.setdefault("cull", {})["down"] = "down"

# =====================================================================================
# PAINTERS  kind -> fn(t, x, y, w, h, V)   (w,h in px; north/south: w=width, h=height;
#           east/west: w=depth, h=height; up/down: w=width, h=depth, row 0 = front)
# =====================================================================================
INK = (52, 50, 56)
def p_plain(t, x, y, w, h, V): t.face(x, y, w, h, V["base"], light=0.05)
def p_dark(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.82), light=0.0, rim=False)
def p_lip(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 1.03), light=0.0)
def p_lip_in(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.62 + 0.06 * (j / max(1, h - 1))))
def p_lip_in_lit(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 1.04 - 0.08 * j / max(1, h - 1)))

def p_case_front(t, x, y, w, h, V):
    """46x12: vent louvres left, floppy bay right of centre, busy LED, badge"""
    base = V["base"]
    t.face(x, y, w, h, base, light=0.08)
    for r in range(4): grime_slot(t, x + 3, y + 2 + r * 2, 15, 0.62)          # louvres
    bx = x + 24                                                                # floppy bay
    t.inset(bx, y + 2, 14, 8, 0.26)
    t.rect(bx + 2, y + 5, 9, 1, (40, 38, 44)); t.tint(bx + 2, y + 6, PAL["LT"], 0.4)
    t.raised(bx + 11, y + 6, 2, 1, shade(base, 0.86))
    t.p(bx + 2, y + 8, (78, 86, 80))                                           # drive LED (off)
    badge(t, x + 3, y + h - 3, 8, V)

def p_knob(t, x, y, w, h, V):
    c = shade(V["base"], 0.9)
    t.rect(x, y, w, h, c)
    for (i, j) in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)): t.p(x + i, y + j, shade(c, 0.78))
    t.tint(x + 1, y + 1, PAL["LT"], 0.55); t.tint(x + w - 2, y + h - 2, BLACK, 0.25)
    t.p(x + w // 2, y, shade(c, 0.6))                                           # pointer notch
def p_knob_side(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.84 if i % 2 else 0.78))

def p_case_side(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.08)
    t.groove_h(x + 1, y + 2, w - 2, 0.14)
    for r in range(3): grime_slot(t, x + w - 14, y + 5 + r * 2, 10, 0.55)
def p_case_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.03)
    t.groove_h(x + 1, y + 2, w - 2, 0.16)
def p_case_back(t, x, y, w, h, V):
    base = V["base"]
    t.face(x, y, w, h, shade(base, 0.95), light=0.05)
    t.rect(x + 4, y + 4, 10, 4, (150, 150, 152)); t.trect(x + 5, y + 5, 8, 2, (24, 24, 30), 0.7)   # ports
    t.rect(x + 16, y + 4, 6, 4, (150, 150, 152)); t.trect(x + 17, y + 5, 4, 2, (24, 24, 30), 0.7)
    for k, c in enumerate(((120, 160, 110), (150, 120, 180))): t.p(x + 24 + k * 2, y + 5, c)
    for r in range(3): grime_slot(t, x + w - 16, y + 3 + r * 3, 12, 0.55)
    spec_label(t, x + 30, y + 3, V)

# monitor front = one 44x36 painting; frame pieces sample their own parts of it
MON_W, MON_H = 44, 36           # 11 x 9 units
GL = (4, 4, 40, 28)             # glass opening in px (x0, y0, x1, y1)
def paint_monitor_front(t, x, y, V):
    base = V["base"]
    t.face(x, y, MON_W, MON_H, base, light=0.07)
    x0, y0, x1, y1 = GL
    for i in range(x0 - 1, x1 + 1): t.tint(x + i, y + y0 - 1, BLACK, 0.18); t.tint(x + i, y + y1, PAL["LT"], 0.45)
    for j in range(y0 - 1, y1 + 1): t.tint(x + x0 - 1, y + j, BLACK, 0.14); t.tint(x + x1, y + j, PAL["LT"], 0.3)
    for i in range(16, 28): t.tint(x + i, y + 1, BLACK, 0.12); t.tint(x + i, y + 2, PAL["LT"], 0.25)  # moulded top lip
    # chin (rows 28..35): badge, two push buttons (like the reference), led socket
    cy = y + 30
    badge(t, x + 4, cy + 1, 9, V)
    for bx in (x + 28, x + 33):
        t.inset(bx, cy, 4, 3, 0.25); t.raised(bx + 1, cy + 1, 2, 1, shade(base, 0.92))
    t.trect(x + 38, cy, 3, 3, BLACK, 0.22)
    t.groove_h(x + 15, cy + 2, 10, 0.3)

def p_glass(t, x, y, w, h, V):
    """black CRT glass with a soft window reflection"""
    for j in range(h):
        for i in range(w):
            nx, ny = (i - (w - 1) / 2) / (w / 2), (j - (h - 1) / 2) / (h / 2)
            v = max(0, 1 - 0.42 * (nx * nx + ny * ny))
            c = mix((12, 15, 16), (40, 48, 48), v * 0.85)
            if 2 <= i <= 12 and 1 <= j <= 9 and i != 7 and j != 5: c = mix(c, (170, 182, 186), 0.12 * (1 - (i + j) / 24))
            if j == 0: c = mix(c, (150, 160, 166), 0.10)
            if i == 0 or j == 0: c = mix(c, BLACK, 0.3)
            t.p(x + i, y + j, c)
    for i in range(w - 8, w - 3): t.tint(x + i, y + h - 3, (170, 182, 186), 0.06)

def p_bezel_side(t, x, y, w, h, V):
    """16x36: depth runs along u. Grille slots at the back like the reference, debossed emblem"""
    t.face(x, y, w, h, V["base"], light=0.09)
    t.groove_v(x + 2, y + 1, h - 2, 0.16)
    # grille block towards the top-back (both sides share it; it sits in the middle third of the depth)
    for r in range(8): grime_slot(t, x + 5, y + 4 + r * 3, w - 9, 0.6)
def p_bezel_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.03)
    t.groove_h(x + 1, y + 2, w - 2, 0.16)
    for row in (y + 7, y + 10, y + 13):
        for k in range((w - 6) // 6): grime_slot(t, x + 4 + k * 6, row, 5)
def p_bezel_back(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.95), light=0.05)
def p_crt_side(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.98 - 0.06 * i / max(1, w - 1) + 0.015 * t.n(x + i, y + j)))
    if w >= 14 and h >= 28:
        deboss(t, x, y + 6, 14, 15, lambda: _emblem(t, x + 1, y + 7, V))     # tone-on-tone emblem
        for r in range(3): grime_slot(t, x + 2, y + 23 + r * 2, w - 4, 0.45)
    else:
        for r in range(y + 4, y + h - 3, 3): grime_slot(t, x + 1, r, w - 2, 0.45)
def p_crt_top(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.99 - 0.08 * j / max(1, h - 1) + 0.015 * t.n(x + i, y + j)))
    for k in range((w - 4) // 6): grime_slot(t, x + 3 + k * 6, y + h // 2, 5, 0.5)
def p_crt_back(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.93), light=0.05)
def p_crt_rear(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.92), light=0.05)
    for r in range(4):
        for k in range((w - 6) // 4): grime_slot(t, x + 3 + k * 4, y + 3 + r * 3, 3)
    spec_label(t, x + 3, y + h - 8, V)
def p_swivel(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.74 - 0.06 * j / max(1, h - 1)))

def p_kb_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.03)
    t.inset(x + 1, y + 1, w - 2, h - 2, 0.25)
def p_kb_front(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.95), light=0.0)
def p_kb_ridge_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.0)
    for k, c in enumerate(((98, 160, 108), (98, 160, 108), (110, 120, 112))): t.p(x + w - 12 + k * 3, y + 1, c)   # lock lights
    badge(t, x + 3, y + 0, 8, V) if h >= 2 else None
def p_kb_ridge_front(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.9 - 0.06 * j))
def p_kb_end(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.93), light=0.0, rim=False)

ALPHA = (236, 232, 222); MOD_ = (176, 172, 168)
def p_keys(row):
    def f(t, x, y, w, h, V):
        t.rect(x, y, w, h, shade(V["base"], 0.42))
        alpha = mix(ALPHA, V["base"], 0.2); mod = mix(MOD_, V["base"], 0.25)
        def k(i0, n, c):
            for i in range(n):
                e = i in (0, n - 1)
                for j in range(h):
                    cc = mix(c, PAL["LT"], 0.42 if not e else 0.25) if j == 0 else (shade(c, 0.8 if not e else 0.72) if j == h - 1 else c)
                    t.p(x + i0 + i, y + j, cc)
            t.tint(x + i0, y + 1, (70, 66, 64), 0.16)              # legend speck
        main = 40
        L = {0: [(0, 3, mod)] + [(4 + i * 3, 2, alpha) for i in range(10)] + [(34, 6, mod)],
             1: [(0, 4, mod)] + [(5 + i * 3, 2, alpha) for i in range(9)] + [(32, 8, mod)],
             2: [(0, 5, mod), (6, 22, alpha), (29, 4, mod), (34, 6, mod)]}[row]
        for (i0, n, c) in L: k(i0, n, c)
        for i0 in (main + 2, main + 5, main + 8, main + 11):        # numpad
            if i0 + 2 <= w: k(i0, 2, mod if row == 2 and i0 == main + 2 else alpha)
    return f
def p_keycap_side(t, x, y, w, h, V):
    c = shade(mix(ALPHA, V["base"], 0.2), 0.78)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.45) if i % 3 == 2 else shade(c, 1 - 0.08 * j))
def p_keycap_end(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(mix(MOD_, V["base"], 0.25), 0.8))
def p_led(t, x, y, w, h, V): t.rect(x, y, w, h, (70, 80, 72)); t.p(x, y, (110, 124, 112))

# decor
def p_note(t, x, y, w, h, V):
    pc = (250, 232, 150) if V["motif"] not in ("daisy",) else (250, 204, 214)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(pc, 1.02 - 0.06 * j / max(1, h - 1)))
    for i in range(w): t.p(x + i, y, shade(pc, 0.9))
    for r in range(2, h - 1, 2):
        for i in range(1, w - 1 - (r % 3)): t.tint(x + i, y + r, (70, 70, 110), 0.45)
    t.tint(x + w - 1, y + h - 1, PAL["LT"], 0.6)
def p_mug_side(t, x, y, w, h, V):
    glaze = (246, 242, 234)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(glaze, 1.02 - 0.10 * j / max(1, h - 1)))
    for i in range(w): t.p(x + i, y + 2, V["accent"]); t.p(x + i, y + 3, shade(V["accent"], .85))
    for j in range(h): t.tint(x + 1, y + j, WHITE, 0.35)
    for i in range(w): t.p(x + i, y, shade(glaze, 0.92))
def p_cocoa(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w):
            edge = i in (0, w - 1) or j in (0, h - 1)
            t.p(x + i, y + j, (246, 242, 234) if edge else mix((120, 74, 52), (160, 108, 78), 0.5 * ((i * 7 + j * 3) % 3) / 2))
    t.p(x + 2, y + 2, (252, 250, 246)); t.p(x + 3, y + 3, (250, 236, 240))
def p_mug_handle(t, x, y, w, h, V): t.rect(x, y, w, h, (236, 232, 224)); t.tint(x, y, WHITE, .4)
def p_mug_bottom(t, x, y, w, h, V): t.rect(x, y, w, h, (210, 204, 196))
def p_robot_tin(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, mix((214, 218, 224), (150, 156, 166), j / max(1, h - 1)))
    t.tint(x + 1, y, WHITE, .5)
def p_robot_tin_dark(t, x, y, w, h, V): t.rect(x, y, w, h, (120, 124, 134))
def p_robot_face(t, x, y, w, h, V):
    p_robot_tin(t, x, y, w, h, V)
    for ex in (x + 1, x + w - 3):
        t.rect(ex, y + 1, 2, 2, (40, 44, 56)); t.p(ex, y + 1, (190, 230, 255))
    for i in range(x + 2, x + w - 2): t.p(i, y + h - 1, (88, 92, 104) if i % 2 else (180, 184, 192))
def p_robot_paint(t, x, y, w, h, V):
    c = V["accent"]
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(c, 1.05 - 0.15 * j / max(1, h - 1)))
    t.tint(x, y, WHITE, .35)
def p_robot_paint_dark(t, x, y, w, h, V): t.rect(x, y, w, h, shade(V["accent"], 0.72))
def p_robot_chest(t, x, y, w, h, V):
    p_robot_paint(t, x, y, w, h, V)
    t.rect(x + 1, y + 1, w - 2, 2, (226, 222, 210))
    t.p(x + 2, y + 1, (230, 80, 80)); t.p(x + 3, y + 2, (80, 160, 100)); t.p(x + 4, y + 1, (250, 200, 70))
def p_robot_bulb(t, x, y, w, h, V): t.rect(x, y, w, h, (236, 84, 84)); t.p(x, y, (255, 190, 180))

PAINT = {k[2:]: v for k, v in dict(globals()).items() if k.startswith("p_") and callable(v)}
PAINT.update({"keys0": p_keys(0), "keys1": p_keys(1), "keys2": p_keys(2), "case_margin": p_plain,
              "case_bottom": p_dark, "bezel_bottom": p_dark, "crt_bottom": p_dark, "kb_bottom": p_dark,
              "crt2_side": p_crt_side, "crt2_top": p_crt_top})
# faces that are never (or barely) seen: painted once, small, and stretched
STRETCH = {"case_bottom": (8, 8), "bezel_bottom": (8, 8), "crt_bottom": (8, 8), "kb_bottom": (8, 8),
           "mug_bottom": (4, 4), "case_margin": (16, 8)}
FRAME = {"fr_top": (0, 0, 44, 4), "fr_bottom": (0, 28, 44, 8), "fr_left": (0, 4, 4, 24), "fr_right": (40, 4, 4, 24)}

# =====================================================================================
# LAYOUT: dedupe faces by (kind, w, h) and shelf-pack into 64x64 sheets
# =====================================================================================
def face_dims(e, f):
    (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
    W, H, Dd = (x1 - x0) * D, (y1 - y0) * D, (z1 - z0) * D
    return {"north": (W, H), "south": (W, H), "east": (Dd, H), "west": (Dd, H), "up": (W, Dd), "down": (W, Dd)}[f]

slots = set()
for e in G:
    for f, k in e["faces"].items():
        w, h = face_dims(e, f)
        assert abs(w - round(w)) < 1e-6 and abs(h - round(h)) < 1e-6, (e["name"], f, w, h)
        if k in FRAME: k, w, h = "mon_front", MON_W, MON_H
        if k in STRETCH: w, h = STRETCH[k]
        slots.add((k, max(1, round(w)), max(1, round(h))))
slots = sorted(slots, key=lambda s: (-s[2], -s[1], s[0]))
sheets, pos = [], {}
for (k, w, h) in slots:
    placed = False
    for si, sh in enumerate(sheets):
        for shelf in sh:
            if h <= shelf[1] and shelf[2] + w <= S:
                pos[(k, w, h)] = (si, shelf[2], shelf[0]); shelf[2] += w; placed = True; break
        if placed: break
        top = sum(s_[1] for s_ in sh)
        if top + h <= S:
            sh.append([top, h, w]); pos[(k, w, h)] = (si, 0, top); placed = True; break
    if not placed:
        sheets.append([[0, h, w]]); pos[(k, w, h)] = (len(sheets) - 1, 0, 0)

def uv_for(e, f):
    k = e["faces"][f]; w, h = face_dims(e, f); w, h = max(1, round(w)), max(1, round(h))
    if k in FRAME:
        si, x, y = pos[("mon_front", MON_W, MON_H)]
        fx, fy, fw, fh = FRAME[k]
        assert (fw, fh) == (w, h), (k, w, h)
        return si, [(x + fx) / 4, (y + fy) / 4, (x + fx + fw) / 4, (y + fy + fh) / 4]
    if k in STRETCH: w, h = STRETCH[k]
    si, x, y = pos[(k, w, h)]
    return si, [x / 4, y / 4, (x + w) / 4, (y + h) / 4]

# =====================================================================================
# SANITY CHECKS: no two visible faces may be coplanar and overlapping (z-fighting)
# =====================================================================================
def quads():
    out = []
    for e in G:
        if "rotation" in e: continue
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        for f in e["faces"]:
            if f in ("north", "south"): out.append((e["name"], f, "z", z0 if f == "north" else z1, (x0, x1), (y0, y1)))
            if f in ("east", "west"):   out.append((e["name"], f, "x", x1 if f == "east" else x0, (z0, z1), (y0, y1)))
            if f in ("up", "down"):     out.append((e["name"], f, "y", y1 if f == "up" else y0, (x0, x1), (z0, z1)))
    return out
Q = quads(); bad = []
for i in range(len(Q)):
    for j in range(i + 1, len(Q)):
        a, b = Q[i], Q[j]
        if a[2] == b[2] and abs(a[3] - b[3]) < 1e-6:
            ov = lambda p, q: min(p[1], q[1]) - max(p[0], q[0]) > 1e-6
            if ov(a[4], b[4]) and ov(a[5], b[5]): bad.append((a[:2], b[:2]))
assert not bad, f"coplanar overlapping faces: {bad}"

# =====================================================================================
# OUTPUT
# =====================================================================================
OUTDIR = sys.argv[1]
A_ = f"{OUTDIR}/src/main/resources/assets/{MOD}"
TX = f"{A_}/textures/block"
for d in ("textures/block", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
    for f_ in os.listdir(f"{A_}/{d}"):
        if f_.startswith("computer_"): os.remove(f"{A_}/{d}/{f_}")

for var, V in VARIANTS.items():
    set_theme(V)
    seed = sum(map(ord, var))
    texs = [Tex(seed + i * 13) for i in range(len(sheets))]
    for t_ in texs: t_.rect(0, 0, S, S, shade(V["base"], 0.9))
    for (k, w, h), (si, x, y) in pos.items():
        if k == "mon_front": paint_monitor_front(texs[si], x, y, V)
        else: PAINT[k](texs[si], x, y, w, h, V)
    for si, t_ in enumerate(texs): t_.save(f"{TX}/computer_{var}_{si}.png")

    els = []
    for e in G:
        fs = {}
        for f in e["faces"]:
            si, uv = uv_for(e, f)
            face = {"uv": uv, "texture": f"#s{si}"}
            if e.get("cull", {}).get(f): face["cullface"] = e["cull"][f]
            fs[f] = face
        el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": fs}
        if "rotation" in e: el["rotation"] = e["rotation"]
        els.append(el)
    tex = {"particle": f"{MOD}:block/computer_{var}_0"}
    for si in range(len(sheets)): tex[f"s{si}"] = f"{MOD}:block/computer_{var}_{si}"
    model = {"parent": "minecraft:block/block", "render_type": "minecraft:solid", "ambientocclusion": False,
             "textures": tex, "elements": els,
             "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -0.5, 0], "scale": [0.6, 0.6, 0.6]},
                         "fixed": {"rotation": [0, 180, 0], "scale": [0.6, 0.6, 0.6]},
                         "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
                         "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
                         "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]}}}
    json.dump(model, open(f"{A_}/models/block/computer_{var}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/computer_{var}"}, open(f"{A_}/models/item/computer_{var}.json", "w"), indent=2)
    v = {}
    for i, f in enumerate(("north", "east", "south", "west")):
        d_ = {"model": f"{MOD}:block/computer_{var}"}
        if i: d_["y"] = 90 * i
        v[f"facing={f}"] = d_
    json.dump({"variants": v}, open(f"{A_}/blockstates/computer_{var}.json", "w"), indent=2)

def union(prefixes):
    es = [e for e in G if any(e["name"].startswith(p) for p in prefixes)]
    return [min(e["from"][0] for e in es), min(e["from"][1] for e in es), min(e["from"][2] for e in es),
            max(e["to"][0] for e in es), max(e["to"][1] for e in es), max(e["to"][2] for e in es)]
print("texture area", sum(w * h for (k, w, h) in slots), "px of", 4096, "per sheet")
print("sheets", len(sheets), "elements", len(G), "quads", sum(len(e["faces"]) for e in G))
for n, p in (("unit+monitor", ["case", "swivel", "bezel", "frame", "glass", "crt", "power", "note"]),
             ("robot", ["robot"]), ("keyboard", ["kb"]), ("mug", ["mug"])):
    print(n, union(p))
