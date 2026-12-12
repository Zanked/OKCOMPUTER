"""MiniaTuria-like art direction for the computer: believable materials, muted vintage palette,
soft light, tone-on-tone debossed emblems and small realistic details instead of cartoon stickers.
Executed by gen_computer.py right before the PAINT table is built, so it overrides the painters there."""

# ---- muted vintage palette (accent = small badges, LEDs, emblem tint) ----
VARIANTS.update({
    "cream":    dict(VARIANTS["cream"],    base=(221, 213, 194), accent=(148, 108, 84)),
    "honey":    dict(VARIANTS["honey"],    base=(229, 204, 152), accent=(186, 128, 54)),
    "citrus":   dict(VARIANTS["citrus"],   base=(230, 190, 156), accent=(196, 108, 64)),
    "cherry":   dict(VARIANTS["cherry"],   base=(212, 162, 158), accent=(150, 54, 64)),
    "sakura":   dict(VARIANTS["sakura"],   base=(228, 204, 204), accent=(182, 110, 126)),
    "lavender": dict(VARIANTS["lavender"], base=(202, 195, 216), accent=(108, 98, 160)),
    "sky":      dict(VARIANTS["sky"],      base=(176, 190, 206), accent=(70, 94, 134)),
    "mint":     dict(VARIANTS["mint"],     base=(194, 208, 190), accent=(84, 124, 94)),
    "snow":     dict(VARIANTS["snow"],     base=(229, 231, 232), accent=(106, 134, 162)),
})
AGE = (206, 178, 120)        # warm yellowing of old plastic
GRIME = (92, 78, 64)

def _h(x, y, s=0):
    """cheap deterministic hash -> [0,1)"""
    n = (x * 374761393 + y * 668265263 + s * 2147483647) & 0xffffffff
    n = (n ^ (n >> 13)) * 1274126177 & 0xffffffff
    return (n ^ (n >> 16)) / 4294967296

def _mface(self, x, y, w, h, base, light=0.08, rim=True, **_):
    """textured plastic: soft top light, fine stipple, gentle yellowing, rounded edge falloff, worn rim"""
    for j in range(h):
        for i in range(w):
            tv = j / max(1, h - 1)
            k = 1 + light * (0.5 - tv) + 0.012 * self.n(x + i, y + j)
            k += (_h(x + i, y + j) - 0.5) * 0.024                      # fine moulded texture
            if rim and w > 4 and h > 4:
                d = min(i, j, w - 1 - i, h - 1 - j)
                if d == 1: k -= 0.025
            c = shade(base, k)
            c = mix(c, AGE, 0.05 * tv)                                 # bottoms yellow a little
            self.p(x + i, y + j, c)
    if rim:
        for i in range(w):
            self.tint(x + i, y, PAL["LT"], 0.45)
            if _h(x + i, y, 3) < 0.10: self.tint(x + i, y + 1, PAL["LT"], 0.35)   # edge wear
            self.tint(x + i, y + h - 1, BLACK, 0.16)
        for j in range(h):
            self.tint(x, y + j, PAL["LT"], 0.20); self.tint(x + w - 1, y + j, BLACK, 0.12)
        for (cx, cy) in ((x, y), (x + w - 1, y), (x, y + h - 1), (x + w - 1, y + h - 1)): self.tint(cx, cy, BLACK, 0.25)
Tex.face = _mface

def grime_slot(t, x, y, w, depth=0.6):
    """vent slot with a bit of dust collected on the lower lip"""
    t.slot(x, y, w, 1, depth)
    for i in range(1, w - 1):
        if _h(x + i, y, 9) < 0.35: t.tint(x + i, y + 1, GRIME, 0.10)

def deboss(t, x, y, w, h, draw):
    """press a shape into the plastic: tone-on-tone with inner shadow (top-left) and lit lip (bottom-right)"""
    before = {(i, j): t.g(x + i, y + j) for i in range(w) for j in range(h)}
    draw()
    mask = {k for k in before if t.g(x + k[0], y + k[1]) != before[k]}
    for k, c in before.items(): t.p(x + k[0], y + k[1], c)
    for (i, j) in mask:
        t.tint(x + i, y + j, BLACK, 0.10)
        if (i - 1, j) not in mask or (i, j - 1) not in mask: t.tint(x + i, y + j, BLACK, 0.22)
        if (i + 1, j) not in mask or (i, j + 1) not in mask: t.tint(x + i, y + j, PAL["LT"], 0.30)
    for (i, j) in mask:
        if (i, j + 1) not in mask and (i, j + 1) in before: t.tint(x + i, y + j + 1, PAL["LT"], 0.25)

def badge(t, x, y, w, V):
    """tiny brushed-metal name plate with an enamel accent"""
    for i in range(w):
        c = mix((214, 212, 206), (150, 148, 144), abs(i - w / 2) / (w / 2) * 0.6)
        t.p(x + i, y, mix(c, WHITE, .35)); t.p(x + i, y + 1, c)
    t.p(x + 1, y + 1, V["accent"]); t.p(x + 2, y + 1, mix(V["accent"], WHITE, .3))
    for i in range(4, w - 1, 2): t.p(x + i, y + 1, (96, 94, 92))

def spec_label(t, x, y, V):
    """small white rating label with barcode"""
    t.rect(x, y, 10, 6, (232, 230, 220))
    for i in range(10): t.tint(x + i, y + 6, BLACK, .15)
    t.p(x + 1, y + 1, V["accent"]); t.p(x + 2, y + 1, mix(V["accent"], WHITE, .3))
    for i in range(4, 9): t.p(x + i, y + 1, (168, 166, 158))
    for i in range(1, 9):
        if i % 2 == 1 or i in (4,): t.p(x + i, y + 3, (92, 92, 98)); t.p(x + i, y + 4, (110, 110, 116))
    t.tint(x, y, WHITE, .4)

def dial(t, x, y, base):
    """2x2 knurled knob"""
    t.p(x, y, mix(base, WHITE, .4)); t.p(x + 1, y, shade(base, .85)); t.p(x, y + 1, shade(base, .8)); t.p(x + 1, y + 1, shade(base, .65))

# ---------------- painters ----------------
def p_bezel(t, x, y, w, h, V):
    base, acc = V["base"], V["accent"]
    t.face(x, y, w, h, base, light=0.07)
    sx0, sy0, sx1, sy1 = x + 3, y + 3, x + w - 3, y + h - 7
    # deep moulded recess around the tube
    for i in range(sx0 - 2, sx1 + 2): t.tint(i, sy0 - 2, BLACK, 0.10)
    for i in range(sx0 - 1, sx1 + 1): t.tint(i, sy0 - 1, BLACK, 0.36); t.tint(i, sy1, PAL["LT"], 0.5); t.tint(i, sy1 + 1, BLACK, 0.06)
    for j in range(sy0 - 1, sy1 + 1): t.tint(sx0 - 1, j, BLACK, 0.26); t.tint(sx1, j, PAL["LT"], 0.32)
    gw, gh = sx1 - sx0, sy1 - sy0
    for j in range(gh):
        for i in range(gw):
            nx, ny = (i - (gw - 1) / 2) / (gw / 2), (j - (gh - 1) / 2) / (gh / 2)
            v = max(0, 1 - 0.42 * (nx * nx + ny * ny))
            c = mix((12, 15, 16), (40, 48, 48), v * 0.85)                 # dark phosphor glass, faintly green
            # reflection of a window (soft panes with a cross bar), top-left
            if 2 <= i <= 12 and 1 <= j <= 8 and i not in (7,) and j != 4:
                c = mix(c, (170, 182, 186), 0.12 * (1 - (i + j) / 22))
            if j == 0: c = mix(c, (150, 160, 166), 0.10)                    # rim light on the curved glass
            if i == gw - 1 or j == gh - 1: c = mix(c, BLACK, 0.25)
            t.p(sx0 + i, sy0 + j, c)
    for i in range(gw - 6, gw - 2): t.tint(sx0 + i, sy0 + gh - 3, (170, 182, 186), 0.06)
    # control strip: badge, two knobs, power button + led
    by = sy1 + 2
    badge(t, x + 3, by + 1, 8, V)
    t.groove_h(x + 14, by + 2, 8, 0.38)
    dial(t, x + 25, by + 1, base); dial(t, x + 28, by + 1, base)
    t.inset(x + 31, by, 4, 4, 0.25); t.raised(x + 32, by + 1, 2, 2, mix(base, WHITE, .3))
    t.p(x + 36, by + 2, (64, 72, 66))
    t.trect(x + 15, y + 1, 10, 1, BLACK, 0.10); t.trect(x + 15, y + 2, 10, 1, PAL["LT"], 0.25)   # moulded top lip

def p_mon_side(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.10)
    t.groove_v(x + 2, y + 1, h - 2, 0.16)
    for r in range(5): grime_slot(t, x + 5, y + 7 + r * 3, max(2, w - 8))
def p_mon_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.03)
    t.groove_h(x + 1, y + 2, w - 2, 0.16)
    for row in range(y + 5, y + h - 2, 3):
        for k in range((w - 6) // 5): grime_slot(t, x + 4 + k * 5, row, 4)

def p_tower_front(t, x, y, w, h, V):
    base, acc = V["base"], V["accent"]
    t.face(x, y, w, h, base, light=0.08)
    dark = (58, 56, 60)
    # 5.25" CD-ROM: tray with a disc logo line, eject + busy led
    t.inset(x + 1, y + 2, w - 2, 7, 0.30)
    t.rect(x + 2, y + 3, w - 4, 5, shade(base, 0.96))
    t.groove_h(x + 3, y + 5, w - 9, 0.45)
    t.p(x + 3, y + 4, (150, 150, 156)); t.p(x + 4, y + 4, (150, 150, 156))
    t.raised(x + w - 5, y + 6, 2, 1, shade(base, .9)); t.p(x + w - 6, y + 6, (70, 74, 70))
    # blank bay cover with moulded ribs
    t.inset(x + 1, y + 10, w - 2, 7, 0.22)
    for r in (12, 14): t.groove_h(x + 3, y + r, w - 6, 0.18)
    # 3.5" floppy: shutter flap + button
    t.inset(x + 3, y + 19, w - 6, 4, 0.22)
    t.rect(x + 4, y + 20, w - 10, 1, dark); t.tint(x + 4, y + 21, PAL["LT"], .35)
    t.raised(x + w - 5, y + 21, 2, 1, shade(base, .86))
    # key lock + power button + leds
    t.p(x + 3, y + 26, (170, 168, 160)); t.p(x + 3, y + 27, (120, 118, 112))
    t.inset(x + 5, y + 25, 6, 6, 0.30); t.raised(x + 6, y + 26, 4, 4, mix(base, WHITE, .25))
    t.p(x + 7, y + 27, shade(base, .72)); t.p(x + 8, y + 27, shade(base, .72))
    t.p(x + 12, y + 26, (64, 74, 66)); t.p(x + 12, y + 28, (74, 68, 60))
    # perforated intake grille
    for j in range(y + 33, y + h - 2, 2):
        for i in range(x + 2 + (j // 2) % 2, x + w - 2, 2): t.tint(i, j, BLACK, 0.45)
    badge(t, x + 4, y + 23 - 0, 0, V) if False else None

def p_tower_side(t, x, y, w, h, V):
    base = V["base"]
    t.face(x, y, w, h, base, light=0.09)
    t.groove_v(x + 3, y, h, 0.24)
    t.inset(x + 6, y + 3, w - 9, h - 6, 0.12)
    for (sx, sy) in ((x + 8, y + 5), (x + w - 5, y + 5), (x + 8, y + h - 6), (x + w - 5, y + h - 6)): t.screw(sx, sy, base)
    for r in range(7): grime_slot(t, x + w - 12, y + 8 + r * 3, 7)
    deboss(t, x + 10, y + 9, 14, 15, lambda: _emblem(t, x + 10, y + 9, V))
    spec_label(t, x + 11, y + h - 13, V)

def p_tower_back(t, x, y, w, h, V):
    base = V["base"]
    t.face(x, y, w, h, shade(base, 0.95), light=0.06)
    cx, cy, r = x + w / 2 - 0.5, y + 7, 5.2
    for j in range(-6, 7):
        for i in range(-6, 7):
            d = math.hypot(i, j)
            if d <= r: t.tint(int(cx + i), int(cy + j), BLACK, 0.5 if (round(d) % 2 == 0) else 0.18)
    t.tint(int(cx), int(cy), PAL["LT"], .4)
    t.rect(x + 3, y + 15, w - 6, 3, (150, 150, 152)); t.trect(x + 4, y + 16, w - 8, 1, (24, 24, 30), .7)
    for k in range(4): t.p(x + 4 + k * 2, y + 20, [(120, 160, 110), (150, 120, 180), (110, 150, 190), (190, 170, 110)][k])
    for r in range(4): grime_slot(t, x + 3, y + 24 + r * 3, w - 6)
    spec_label(t, x + 3, y + h - 9, V)

def p_kb_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.04)
    t.inset(x + 1, y + 1, w - 2, h - 2, 0.32)
    for k in range(3): t.p(x + w - 7 + k * 2, y + h - 2, (98, 160, 108) if k < 2 else (110, 120, 112))

def p_keys(row):
    def f(t, x, y, w, h, V):
        base = V["base"]
        t.rect(x, y, w, h, shade(base, 0.42))
        alpha = mix((236, 232, 222), base, 0.25)          # light alpha keys
        mod = shade(mix((200, 196, 188), base, 0.3), 0.9)  # darker modifiers
        acc = mix(V["accent"], (200, 196, 188), 0.35)
        def k(i0, n, c):
            for i in range(n):
                e = i in (0, n - 1)
                for j in range(h):
                    if j == 0: cc = mix(c, PAL["LT"], 0.42 if not e else 0.25)
                    elif j == h - 1: cc = shade(c, 0.8 if not e else 0.72)
                    else: cc = c
                    t.p(x + i0 + i, y + j, cc)
            if h >= 3 and n >= 2: t.tint(x + i0, y + 1, (70, 66, 64), 0.18)          # legend speck
        L = {"0": [(0, 2, acc)] + [(3 + i * 3, 2, mod) for i in range(4)] + [(16 + i * 3, 2, mod) for i in range(3)] + [(26, 2, mod), (29, 2, mod)],
             "1": [(0, 3, mod)] + [(4 + i * 3, 2, alpha) for i in range(6)] + [(22, 2, mod), (25, 2, alpha), (28, 2, alpha)],
             "2": [(0, 4, mod)] + [(5 + i * 3, 2, alpha) for i in range(5)] + [(20, 4, acc), (25, 2, alpha), (28, 2, alpha)],
             "3": [(0, 3, mod), (4, 14, alpha), (19, 3, mod), (25, 5, alpha)]}
        for (i0, n, c) in L[row]:
            if i0 + n <= w: k(i0, n, c)
    return f

def p_keycap_side(t, x, y, w, h, V):
    c = shade(mix((236, 232, 222), V["base"], 0.25), 0.78)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(V["base"], 0.45) if i % 3 == 2 else shade(c, 1 - 0.08 * j))

def p_mouse_top(t, x, y, w, h, V):
    mb = mix(V["base"], (236, 232, 222), .3)
    t.rect(x, y, w, h, mb)
    for (i, j) in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)): t.p(x + i, y + j, shade(mb, .8))
    mid = w // 2
    for j in range(h // 2): t.p(x + mid, y + j, shade(mb, .7))
    for i in range(w): t.tint(x + i, y + h // 2, BLACK, .14)
    t.tint(x + 1, y + 1, PAL["LT"], .45); t.tint(x + w - 2, y + h - 2, BLACK, .1)
def p_mouse_side(t, x, y, w, h, V):
    mb = mix(V["base"], (236, 232, 222), .3)
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, shade(mb, 0.92 - 0.12 * j / max(1, h - 1)))

def p_cap_top(t, x, y, w, h, V):
    t.face(x, y, w, h, V["base"], light=0.03)
    t.groove_h(x + 1, y + 3, w - 2, 0.2)
    for r in range(5): grime_slot(t, x + 3, y + h - 16 + r * 3, w - 6)
def p_crt_rear(t, x, y, w, h, V):
    t.face(x, y, w, h, shade(V["base"], 0.93), light=0.05)
    for r in range(3):
        for k in range((w - 6) // 4): grime_slot(t, x + 3 + k * 4, y + 3 + r * 3, 3)
    spec_label(t, x + 3, y + h - 8, V)
    t.rect(x + w - 8, y + h - 6, 5, 3, (150, 150, 152)); t.trect(x + w - 7, y + h - 5, 3, 1, (24, 24, 30), .7)
