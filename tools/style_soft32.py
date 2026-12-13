"""Soft 32x art style (Cocricot x MiniaTuria, not cartoony):
- 32px per block (2px per model unit)
- clean, noise-free fills with a gentle top-lit gradient (MiniaTuria softness)
- crisp single-pixel details and same-hue darker edge lines instead of black outlines (Cocricot cleanliness)
- muted warm pastels; shadows drift slightly cool, highlights slightly warm
Executed inside gen_computer.py."""
D = 2

VARIANTS = {
    "cream":  {"base": (236, 228, 210), "accent": (176, 132, 96)},
    "honey":  {"base": (240, 208, 124), "accent": (186, 126, 50)},
    "sky":    {"base": (190, 213, 236), "accent": (92, 128, 176)},
    "sakura": {"base": (240, 214, 216), "accent": (196, 120, 136)},
}
for _v in VARIANTS.values(): _v.setdefault("accent2", (255, 255, 255))

def tone(c, k): return shade(c, k)
def edge(c): return shade(c, 0.80)          # same-hue edge line
def lit(c, a=0.45): return mix(c, PAL["LT"], a)

def soft(t, x, y, w, h, c, top=0.05, bot=-0.05, rim=True):
    """soft vertical gradient, clean (no noise); optional Cocricot rim: lit top, darker bottom/right"""
    for j in range(h):
        k = 1 + top + (bot - top) * (j / max(1, h - 1))
        for i in range(w): t.p(x + i, y + j, tone(c, k))
    if rim and w >= 3 and h >= 3:
        for i in range(w): t.p(x + i, y, lit(t.g(x + i, y), 0.5)); t.p(x + i, y + h - 1, edge(c))
        for j in range(1, h - 1): t.p(x + w - 1, y + j, mix(t.g(x + w - 1, y + j), edge(c), 0.6)); t.p(x, y + j, lit(t.g(x, y + j), 0.2))
        for (cx, cy) in ((x, y), (x + w - 1, y), (x, y + h - 1), (x + w - 1, y + h - 1)): t.p(cx, cy, mix(t.g(cx, cy), edge(c), 0.7))

def vline(t, x, y, h, c, depth=0.74):
    for j in range(h): t.p(x, y + j, tone(c, depth))
def slit(t, x, y, w, c, depth=0.7):
    """1px engraved line with a lit lip under it"""
    for i in range(w):
        t.p(x + i, y, tone(c, depth if 0 < i < w - 1 else (depth + 1) / 2))
        t.p(x + i, y + 1, lit(t.g(x + i, y + 1), 0.35))

# ---------------------------------------------------------------- painters
def p_plain(t, x, y, w, h, V): soft(t, x, y, w, h, V["base"])
def p_dark(t, x, y, w, h, V): soft(t, x, y, w, h, tone(V["base"], 0.84), rim=False)
def p_lip(t, x, y, w, h, V): soft(t, x, y, w, h, tone(V["base"], 1.02), rim=False)
def p_lip_in(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.66))
def p_lip_in_lit(t, x, y, w, h, V): t.rect(x, y, w, h, lit(V["base"], 0.3))
p_case_margin = p_plain
p_case_bottom = p_bezel_bottom = p_crt_bottom = p_kb_bottom = p_dark

def p_case_front(t, x, y, w, h, V):
    """23x6 front panel: louvres on the left, floppy drive right of centre, small badge"""
    b = V["base"]; soft(t, x, y, w, h, b)
    for r in (1, 3): slit(t, x + 2, y + r, 8, b, 0.68)
    t.rect(x + 13, y + 1, 7, 4, tone(b, 0.93))                     # drive bay
    for i in range(7): t.p(x + 13 + i, y + 1, tone(b, 0.82))
    for i in range(5): t.p(x + 14 + i, y + 2, (60, 56, 64))         # floppy slot
    t.p(x + 18, y + 3, tone(b, 0.78))                                # eject button
    t.p(x + 2, y + h - 1, V["accent"])                               # tiny badge dot
def p_knob(t, x, y, w, h, V):
    c = tone(V["base"], 0.9); t.rect(x, y, w, h, c); t.p(x, y, lit(c, 0.5))
    if w > 1 and h > 1: t.p(x + w - 1, y + h - 1, edge(c))
def p_knob_side(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.8))
def p_case_side(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    for r in (2, 4): slit(t, x + w - 8, y + r, 6, b, 0.72)
def p_case_top(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.02, -0.02)
    for i in range(1, w - 1): t.p(x + i, y + 1, tone(b, 0.9))
def p_case_back(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, tone(b, 0.96))
    t.rect(x + 2, y + 2, 5, 2, (150, 150, 154)); t.rect(x + 3, y + 2, 3, 1, (40, 40, 46))
    t.rect(x + 8, y + 2, 3, 2, (150, 150, 154)); t.p(x + 9, y + 2, (40, 40, 46))
    for r in (2, 4): slit(t, x + w - 8, y + r, 6, b, 0.72)

MON_W, MON_H = 22, 18          # monitor front (11 x 9 units)
FRAME = {"fr_top": (0, 0, 22, 2), "fr_bottom": (0, 14, 22, 4), "fr_left": (0, 2, 2, 12), "fr_right": (20, 2, 2, 12)}
def paint_monitor_front(t, x, y, V):
    b = V["base"]; soft(t, x, y, MON_W, MON_H, b)
    for i in range(1, 21): t.p(x + i, y + 1, tone(b, 0.88))          # inner shadow under the top bar
    for j in range(2, 14): t.p(x + 1, y + j, tone(b, 0.92)); t.p(x + 20, y + j, lit(b, 0.3))
    for i in range(1, 21): t.p(x + i, y + 14, lit(b, 0.5))            # lit chin edge
    # chin: badge, two push buttons, led socket
    t.p(x + 2, y + 16, V["accent"]); t.p(x + 3, y + 16, lit(V["accent"], 0.4))
    for i in range(7, 13): t.p(x + i, y + 16, tone(b, 0.84))
    for bx in (14, 16): t.p(x + bx, y + 16, tone(b, 0.78)); t.p(x + bx, y + 15, lit(b, 0.2))
    t.p(x + 19, y + 16, tone(b, 0.7))

def p_glass(t, x, y, w, h, V):
    """dark CRT glass: soft vignette, one clean diagonal glare"""
    for j in range(h):
        for i in range(w):
            nx, ny = (i - (w - 1) / 2) / (w / 2), (j - (h - 1) / 2) / (h / 2)
            v = max(0, 1 - 0.45 * (nx * nx + ny * ny))
            c = mix((22, 26, 30), (50, 58, 64), v)
            d = i + j
            if d in (3, 4) and j < h * 0.6: c = mix(c, (200, 210, 220), 0.12)
            if d == 6 and j < h * 0.45: c = mix(c, (200, 210, 220), 0.06)
            if i == 0 or j == 0: c = mix(c, (10, 12, 14), 0.35)
            t.p(x + i, y + j, c)
def p_bezel_side(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    vline(t, x + 1, y + 1, h - 2, b, 0.92)
    for r in range(3, 13, 2): slit(t, x + 3, y + r, w - 5, b, 0.72)    # side grille
def p_bezel_top(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.02, -0.02)
    for i in range(1, w - 1): t.p(x + i, y + 1, tone(b, 0.9))
    for r in (4, 6):
        for k in range(3, w - 3, 4): t.p(x + k, y + r, tone(b, 0.72)); t.p(x + k + 1, y + r, tone(b, 0.72))
def p_bezel_back(t, x, y, w, h, V): soft(t, x, y, w, h, tone(V["base"], 0.96), rim=False)
def p_crt_side(t, x, y, w, h, V):
    b = tone(V["base"], 0.97); soft(t, x, y, w, h, b, 0.03, -0.06)
    for r in range(3, h - 2, 3): slit(t, x + 1, y + r, w - 2, b, 0.76)
def p_crt_top(t, x, y, w, h, V):
    b = tone(V["base"], 0.98); soft(t, x, y, w, h, b, 0.03, -0.06)
    for k in range(2, w - 2, 4): t.p(x + k, y + h // 2, tone(b, 0.74)); t.p(x + k + 1, y + h // 2, tone(b, 0.74))
p_crt2_side, p_crt2_top = p_crt_side, p_crt_top
def p_crt_back(t, x, y, w, h, V): soft(t, x, y, w, h, tone(V["base"], 0.94), rim=False)
def p_crt_rear(t, x, y, w, h, V):
    b = tone(V["base"], 0.93); soft(t, x, y, w, h, b)
    for r in (2, 4):
        for k in range(2, w - 2, 3): t.p(x + k, y + r, tone(b, 0.72)); t.p(x + k + 1, y + r, tone(b, 0.72))
    t.rect(x + 2, y + h - 4, 5, 3, (244, 242, 236)); t.p(x + 3, y + h - 3, V["accent"])   # rating label
    for i in range(4, 6): t.p(x + i, y + h - 3, (150, 150, 150))
def p_swivel(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.76))
def p_led(t, x, y, w, h, V): t.rect(x, y, w, h, (74, 84, 76))

def p_kb_top(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, 0.0, 0.0)
    for i in range(1, w - 1): t.p(x + i, y + h - 1, tone(b, 0.88))
def p_kb_front(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.9)); [t.p(x + i, y, lit(V["base"], .3)) for i in range(w)]
def p_kb_end(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.88))
def p_kb_ridge_top(t, x, y, w, h, V):
    b = V["base"]; t.rect(x, y, w, h, b)
    for k, c in enumerate(((120, 190, 130), (120, 190, 130))): t.p(x + w - 6 + k * 2, y, c)   # lock lights
def p_kb_ridge_front(t, x, y, w, h, V): t.rect(x, y, w, h, tone(V["base"], 0.86))

KEY = (238, 234, 224); MODK = (186, 182, 176)
def p_keys(row):
    def f(t, x, y, w, h, V):
        alpha = mix(KEY, V["base"], 0.15); mod = mix(MODK, V["base"], 0.2)
        gap = mix(tone(alpha, 0.8), V["base"], 0.3)              # soft seams between keys, not dark holes
        t.rect(x, y, w, h, gap)
        layout = {0: [(0, 2, mod)] + [(3 + i * 2, 1, alpha) for i in range(9)] + [(21, 2, mod)],
                  1: [(0, 2, mod)] + [(3 + i * 2, 1, alpha) for i in range(8)] + [(19, 4, mod)],
                  2: [(0, 3, mod), (4, 12, alpha), (17, 2, mod), (20, 3, mod)]}[row]
        for (i0, n, c) in layout:
            for i in range(n):
                for j in range(h): t.p(x + i0 + i, y + j, lit(c, 0.35) if j == 0 else c)
        for i0 in (24, 26):                                         # numpad
            if i0 < w:
                for j in range(h): t.p(x + i0, y + j, lit(alpha, 0.35) if j == 0 else alpha)
    return f
p_keys0, p_keys1, p_keys2 = p_keys(0), p_keys(1), p_keys(2)
def p_keycap_side(t, x, y, w, h, V):
    c = tone(mix(KEY, V["base"], 0.15), 0.86); gap = tone(c, 0.9)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, gap if i % 2 == 1 else c)
def p_keycap_end(t, x, y, w, h, V): t.rect(x, y, w, h, tone(mix(MODK, V["base"], 0.2), 0.82))

# plain faces that are mostly hidden behind other parts: painted small and stretched (a soft gradient stretches invisibly)
# ---- mouse & pad
def pad_col(V): return mix(tone(V["accent"], 1.0), V["base"], 0.45)
def p_pad_top(t, x, y, w, h, V):
    c = pad_col(V); soft(t, x, y, w, h, c, 0.03, -0.03, rim=False)
    for i in range(w): t.p(x + i, y, tone(c, 0.86)); t.p(x + i, y + h - 1, tone(c, 0.86))     # stitched border
    for j in range(h): t.p(x, y + j, tone(c, 0.86)); t.p(x + w - 1, y + j, tone(c, 0.86))
def p_pad_edge(t, x, y, w, h, V): t.rect(x, y, w, h, tone(pad_col(V), 0.78))
p_pad_bottom = p_pad_edge
def p_mouse_top(t, x, y, w, h, V):
    """2x4: two buttons at the front (row 0 = front), body behind"""
    body = mix(KEY, V["base"], 0.25)
    t.rect(x, y, w, h, body)
    t.p(x, y, lit(body, 0.3)); t.p(x + w - 1, y, tone(body, 0.9))          # left / right button
    for i in range(w): t.p(x + i, y + 1, tone(body, 0.8))                   # button seam
    t.p(x + w - 1, y + h - 1, tone(body, 0.9))
def p_mouse_front(t, x, y, w, h, V):
    body = mix(KEY, V["base"], 0.25); t.rect(x, y, w, h, tone(body, 0.9))
def p_mouse_side(t, x, y, w, h, V):
    body = mix(KEY, V["base"], 0.25)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, tone(body, 0.92 - 0.08 * j))
def p_cable(t, x, y, w, h, V): t.rect(x, y, w, h, (120, 118, 126))

STRETCH = {"case_bottom": (4, 4), "bezel_bottom": (4, 4), "crt_bottom": (4, 4), "kb_bottom": (4, 4), "case_margin": (8, 4),
           "bezel_back": (8, 8), "crt_back": (8, 8), "pad_bottom": (2, 2)}
PAINT = {k[2:]: v for k, v in dict(globals()).items() if k.startswith("p_") and callable(v) and k != "p_keys"}
