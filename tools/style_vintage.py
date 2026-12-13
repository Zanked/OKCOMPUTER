"""Vintage plastic art helpers (MiniaTuria-like): textured plastic face, dusty vents, deboss, badge, labels."""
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

