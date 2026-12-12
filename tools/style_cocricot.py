"""Cute "Cocricot x MiniaTuria" art direction: candy pastels, clean 2-3 tone cel shading,
soft coloured outlines (OUTLINE=True) or soft painterly gradients (OUTLINE=False),
round friendly details and small die-cut stickers. No animals.
Executed by gen_computer.py right before the PAINT table is built."""
OUTLINE = os.environ.get("RT_OUTLINE", "1") == "1"

VARIANTS.update({
    "cream":    dict(VARIANTS["cream"],    base=(242, 230, 208), accent=(226, 128, 112), accent2=(132, 186, 210)),
    "honey":    dict(VARIANTS["honey"],    base=(250, 218, 144), accent=(230, 140, 58),  accent2=(255, 246, 224)),
    "citrus":   dict(VARIANTS["citrus"],   base=(252, 202, 164), accent=(238, 118, 70),  accent2=(255, 232, 150)),
    "cherry":   dict(VARIANTS["cherry"],   base=(246, 188, 190), accent=(218, 68, 90),   accent2=(118, 178, 98)),
    "sakura":   dict(VARIANTS["sakura"],   base=(250, 216, 228), accent=(230, 118, 160), accent2=(255, 248, 250)),
    "lavender": dict(VARIANTS["lavender"], base=(220, 208, 246), accent=(138, 118, 220), accent2=(255, 232, 246)),
    "sky":      dict(VARIANTS["sky"],      base=(192, 216, 242), accent=(78, 118, 200),  accent2=(255, 226, 130)),
    "mint":     dict(VARIANTS["mint"],     base=(198, 236, 216), accent=(68, 168, 128),  accent2=(255, 220, 120)),
    "snow":     dict(VARIANTS["snow"],     base=(244, 246, 252), accent=(118, 166, 226), accent2=(255, 255, 255)),
})
CREAM = (255, 250, 240)
CANDY = [(255, 176, 196), (255, 220, 130), (160, 226, 190), (150, 200, 250), (206, 176, 250)]

def outline_col(base):
    return shade(mix(base, PAL["SH"], 0.25), 0.62)

def _cface(self, x, y, w, h, base, light=0.08, rim=True, **_):
    for j in range(h):
        for i in range(w):
            if OUTLINE:
                c = base                                       # flat cel fill
            else:
                c = shade(base, 1 + 0.07 * (0.5 - j / max(1, h - 1)) + 0.006 * self.n(x + i, y + j))
            self.p(x + i, y + j, c)
    if not rim: return
    if h > 3:
        for i in range(w): self.tint(x + i, y + 1, PAL["LT"], 0.45 if OUTLINE else 0.3)
        for i in range(w): self.tint(x + i, y + h - 2, BLACK, 0.10)
    if OUTLINE and w > 2 and h > 2:
        oc = outline_col(base)
        for i in range(w): self.p(x + i, y, oc); self.p(x + i, y + h - 1, oc)
        for j in range(h): self.p(x, y + j, oc); self.p(x + w - 1, y + j, oc)
    else:
        for i in range(w): self.tint(x + i, y, PAL["LT"], 0.5); self.tint(x + i, y + h - 1, BLACK, 0.16)
        for j in range(h): self.tint(x, y + j, PAL["LT"], 0.2); self.tint(x + w - 1, y + j, BLACK, 0.12)
Tex.face = _cface

def rrect(t, x, y, w, h, c, edge=None):
    """rounded rectangle (corner pixels cut) with optional edge colour"""
    for j in range(h):
        for i in range(w):
            if (i in (0, w - 1)) and (j in (0, h - 1)): continue
            e = edge and (i in (0, w - 1) or j in (0, h - 1))
            t.p(x + i, y + j, edge if e else c)

def circle(t, cx, cy, r, c, edge=None, hi=None):
    for j in range(-int(r) - 1, int(r) + 2):
        for i in range(-int(r) - 1, int(r) + 2):
            d = math.hypot(i, j)
            if d <= r:
                col = edge if (edge and d > r - 1) else c
                if hi and i < 0 and j < 0 and d < r - 1 and d > r * 0.35: col = mix(col, WHITE, 0.4)
                t.p(cx + i, cy + j, col)

HEART = [".#.#.", "#####", "#####", ".###.", "..#.."]
def heart(t, x, y, c):
    for j, row in enumerate(HEART):
        for i, ch in enumerate(row):
            if ch == "#": t.p(x + i, y + j, c)
    t.p(x + 1, y + 1, mix(c, WHITE, .5))

def sparkle(t, x, y, c, a=0.7):
    for (i, j) in ((1, 0), (0, 1), (1, 1), (2, 1), (1, 2)): t.tint(x + i, y + j, c, a if (i, j) == (1, 1) else a * 0.6)

def p_bezel(t, x, y, w, h, V):
    base, acc, acc2 = V["base"], V["accent"], V["accent2"]
    t.face(x, y, w, h, base)
    sx0, sy0, sx1, sy1 = x + 3, y + 3, x + w - 3, y + h - 7
    # soft rounded inner frame
    rrect(t, sx0 - 1, sy0 - 1, sx1 - sx0 + 2, sy1 - sy0 + 2, shade(base, 0.86), outline_col(base) if OUTLINE else shade(base, 0.7))
    gw, gh = sx1 - sx0, sy1 - sy0
    top, bot = mix((46, 40, 74), acc, 0.12), mix((76, 68, 112), acc, 0.18)
    for j in range(gh):
        for i in range(gw):
            if (i in (0, gw - 1)) and (j in (0, gh - 1)): continue
            c = mix(top, bot, j / max(1, gh - 1))
            d = i + j * 1.3
            if 5 <= d <= 7 and j < gh * 0.55: c = mix(c, WHITE, 0.16)          # glossy streak
            if 9 <= d <= 9.5 and j < gh * 0.45: c = mix(c, WHITE, 0.08)
            t.p(sx0 + i, sy0 + j, c)
    sparkle(t, sx1 - 7, sy0 + 2, WHITE, 0.75); t.tint(sx1 - 3, sy0 + 5, WHITE, 0.5)
    # control strip: heart led, candy buttons, name slot
    by = sy1 + 2
    heart(t, x + 3, by - 0, acc)
    t.groove_h(x + 11, by + 2, 10, 0.3)
    for k, c in enumerate((CANDY[0], CANDY[1], CANDY[2])):
        circle(t, x + 26 + k * 4, by + 2, 1.4, c, shade(c, .75) if OUTLINE else None)

def p_tower_front(t, x, y, w, h, V):
    base, acc = V["base"], V["accent"]
    t.face(x, y, w, h, base)
    oc = outline_col(base) if OUTLINE else shade(base, 0.72)
    for r in (3, 11):                                            # drawer-like bays
        rrect(t, x + 2, y + r, w - 4, 6, mix(base, CREAM, 0.45), oc)
        t.trect(x + 4, y + r + 3, w - 8, 1, oc, 0.8)
        circle(t, x + w - 5, y + r + 3, 0.8, acc)
    rrect(t, x + 3, y + 19, w - 6, 4, mix(base, CREAM, 0.3), oc)
    t.trect(x + 4, y + 21, w - 8, 1, (70, 60, 90), 0.9)
    circle(t, x + w // 2, y + 29, 3.2, acc, shade(acc, .72) if OUTLINE else None, hi=True)   # big round power button
    t.p(x + w // 2, y + 28, mix(acc, WHITE, .7)); t.p(x + w // 2, y + 29, mix(acc, WHITE, .7))
    circle(t, x + 3, y + 35, 0.8, CANDY[2]); circle(t, x + 6, y + 35, 0.8, CANDY[0])
    for i in range(x + 9, x + w - 2, 2): t.p(i, y + 35, oc)

def p_tower_side(t, x, y, w, h, V):
    base = V["base"]
    t.face(x, y, w, h, base)
    oc = outline_col(base) if OUTLINE else shade(base, 0.72)
    for r in range(5): t.trect(x + w - 10, y + 6 + r * 3, 6, 1, oc, 0.75)
    emblem(t, x + 8, y + 8, V)                                           # die-cut sticker (white border + shadow)
    diecut(t, x + 22, y + 24, 5, 5, lambda: heart(t, x + 22, y + 24, V["accent"]))
    diecut(t, x + 9, y + 27, 5, 5, lambda: motif5(t, x + 9, y + 27, V["motif"], V, shadow=False))
    t.trect(x + 2, y + h - 4, w - 4, 1, V["accent"], 0.35)

def p_keys(row):
    def f(t, x, y, w, h, V):
        base, acc = V["base"], V["accent"]
        t.rect(x, y, w, h, outline_col(base) if OUTLINE else shade(base, 0.5))
        alpha = CREAM; mod = mix(base, acc, 0.25)
        def k(i0, n, c):
            for i in range(n):
                for j in range(h):
                    cc = mix(c, WHITE, 0.45) if j == 0 else (shade(c, 0.86) if j == h - 1 else c)
                    t.p(x + i0 + i, y + j, cc)
        L = {"0": [(0, 2, acc)] + [(3 + i * 3, 2, CANDY[i % 5]) for i in range(7)] + [(25, 2, mod), (28, 2, mod)],
             "1": [(0, 3, mod)] + [(4 + i * 3, 2, alpha) for i in range(6)] + [(22, 2, mod), (25, 2, alpha), (28, 2, alpha)],
             "2": [(0, 4, mod)] + [(5 + i * 3, 2, alpha) for i in range(5)] + [(20, 4, acc), (25, 2, alpha), (28, 2, alpha)],
             "3": [(0, 3, mod), (4, 14, alpha), (19, 3, mod), (25, 5, CANDY[3])]}
        for (i0, n, c) in L[row]:
            if i0 + n <= w: k(i0, n, c)
    return f

def p_keycap_side(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, (outline_col(V["base"]) if OUTLINE else shade(V["base"], .5)) if i % 3 == 2 else shade(CREAM, 0.86))

def p_mouse_top(t, x, y, w, h, V):
    mb = mix(V["base"], CREAM, .4)
    rrect(t, x, y, w, h, mb, outline_col(V["base"]) if OUTLINE else None)
    for j in range(1, h // 2): t.p(x + w // 2, y + j, V["accent"])
    t.tint(x + 1, y + 1, WHITE, .5)
def p_mouse_side(t, x, y, w, h, V):
    mb = mix(V["base"], CREAM, .4)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(mb, 0.95 - 0.1 * j / max(1, h - 1)))
    if OUTLINE:
        for i in range(w): t.p(x + i, y + h - 1, outline_col(V["base"]))

def p_kb_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"])
    for k, c in enumerate((CANDY[2], CANDY[1], CANDY[0])): t.p(x + w - 8 + k * 2, y + h - 3, c)

def p_mon_side(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"])
    oc = outline_col(V["base"]) if OUTLINE else shade(V["base"], .72)
    for r in range(4): t.trect(x + 4, y + 9 + r * 3, max(2, w - 7), 1, oc, 0.6)
def p_mon_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"])
    oc = outline_col(V["base"]) if OUTLINE else shade(V["base"], .72)
    for k in range(4): t.trect(x + 6 + k * 7, y + h // 2, 4, 1, oc, 0.6)
def p_crt_side(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.97))
def p_crt_top(t, x, y, w, h, V): t.face(x, y, w, h, shade(V["base"], 0.98))
def p_crt_back(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.95))
    oc = outline_col(V["base"]) if OUTLINE else shade(V["base"], .72)
    for r in range(y + 4, y + h - 3, 3): t.trect(x + 4, r, w - 8, 1, oc, 0.55)
def p_crt_rear(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.94))
    heart(t, x + w // 2 - 2, y + 4, V["accent"])
    oc = outline_col(V["base"]) if OUTLINE else shade(V["base"], .72)
    for r in (y + 11, y + 14): t.trect(x + 4, r, w - 8, 1, oc, 0.55)
def p_tower_back(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.95))
    circle(t, x + w // 2, y + 8, 5, shade(V["base"], 0.85), outline_col(V["base"]) if OUTLINE else None)
    for k in range(4): t.p(x + w // 2 - 3 + k * 2, y + 8, outline_col(V["base"]))
    for k, c in enumerate(CANDY[:4]): circle(t, x + 4 + k * 3, y + 18, 0.8, c)
def p_cap_top(t, x, y, w, h, V): t.face(x, y, w, h, V["base"])
def p_stand_top(t, x, y, w, h, V): t.face(x, y, w, h, V["base"])
def p_cable(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, mix(V["base"], (120, 110, 130), 0.55))
