"""Живописные пиксельные значки 32x32 для вывесок.

Как устроен стиль: у каждого материала своя лесенка из 7 тонов (тень уходит в тёплый тёмный, свет — в сливочный),
объём кладётся ступенями, поверх — мазки: группы пикселей на тон светлее или темнее. Обводки нет, край темнеет только
с теневой стороны; предмет сверху бросает тень на то, что под ним.
"""
import math
import numpy as np
from PIL import Image, ImageDraw

R = {k: [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) for h in v.split()] for k, v in dict(
    walnut="2A1810 43261A 5F3722 7C4B2E 97623D B37E52 CDA071", oak="3B2413 5C3A1E 7E552D 9D7041 B88B58 CFA878 E3C79C",
    rust="2E0F12 4F1618 741F1E 97302A B5453A CC6250 DE8A74", wine="2B0F18 4A1724 6B2233 862F41 9E4152 B65C68 CC8488",
    cream="6E5B4C 93806C B5A28C D1C1AA E4D8C4 F1E8D8 FBF6EB", crust="4A2411 74401B 9C5C28 BF7D3B D69C54 E7BB79 F4DAA5",
    ochre="553510 82551A AB7825 CC9A38 E1B856 EFD182 F9E7B2", forest="0F2218 1A3A26 295233 3D6D40 56894F 76A565 A0C287",
    olive="26330F 3F5218 5C7526 7C9638 9DB453 BDCB7C D8DFA8", navy="0C1622 15293A 1F3E55 2D5873 447591 6896AC 98B9C6",
    steel="2C2A2C 47464A 66676B 878A8C A8ACAC C6CAC8 E4E7E3", pink="5A2438 84374F AB5069 CB7089 E094A5 EFB7C0 F8DADB",
    mint="23423C 386258 528474 72A48F 96BFA9 B9D6C2 DAEAD8", slate="17131C 26202C 383040 4D4456 675D70 887E8F AFA7B2",
    amber="4C240A 77400E A55F14 C98022 E09F38 EFBF63 F9DD9A", tomato="4A110E 731A14 9E281C C03B28 D75A3E E68266 F2AE92",
    violet="2A1F45 41326A 5B4A92 7867B4 978ACD B6ADDF D6D0EE", choco="1C0F0C 321B15 4A2A20 633B2D 7D503D 986A54 B58B74").items()}

BAYER = np.array([[0, 2], [3, 1]]) / 4 - .375

class Art:
    SS = 8
    def __init__(s, seed, k=1.0, dx=0.0, dy=0.0):
        s.ix = np.zeros((32, 32)); s.ramp = np.full((32, 32), "", object); s.on = np.zeros((32, 32), bool)
        s.rng = np.random.default_rng(seed); s.at(k, dx, dy)
        a = s.rng.random((34, 34)); s.noise = (a[:32, :32] * .5 + a[:32, 1:33] * .3 + a[1:33, :32] * .2 - .5) * 2     # мазки: соседи похожи
    def at(s, k=1.0, dx=0.0, dy=0.0): s.k, s.dx, s.dy = k, dx, dy; return s
    def P(s, x, y): return ((x * s.k + s.dx) * s.SS, (y * s.k + s.dy) * s.SS)
    def _m(s, fn, thr=.5):
        im = Image.new("L", (32 * s.SS,) * 2, 0); fn(ImageDraw.Draw(im))
        return np.asarray(im, float).reshape(32, s.SS, 32, s.SS).mean((1, 3)) / 255 >= thr

    # ---- заливка: материал, вид объёма, общий сдвиг тона, сила мазков
    def fill(s, m, mat, form="ball", tone=0.0, rough=.8, cast=1.6, clip=None):
        if clip is not None: m = m & clip
        if not m.any(): return m
        ys, xs = np.nonzero(m); x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
        Y, X = np.mgrid[0:32, 0:32] + .5
        u, v = (X - x0) / max(1, x1 - x0), (Y - y0) / max(1, y1 - y0)
        if form == "ball":                                     # округлый: свет сверху-слева
            a, b = (u - .5) * 2, (v - .5) * 2
            t = 3.5 - 1.75 * (a * .62 + b * .9) - .9 * np.clip(a * a + b * b - .5, 0, 1)
            t = t + 1.3 * (((a + .42) ** 2 + (b + .5) ** 2) < .07)
        elif form == "can":                                    # стоячий цилиндр: вертикальные полосы, блик слева, отсвет справа
            t = np.interp(u, [0, .1, .24, .36, .55, .78, .92, 1], [2, 3.4, 5.4, 4.2, 3.3, 1.9, 1.1, 2.0]) - .5 * (v > .85) + .3 * (v < .12)
        elif form == "roll":                                   # лежачий цилиндр
            t = np.interp(v, [0, .15, .32, .55, .8, 1], [3.6, 5.3, 4.6, 3.4, 2.0, .9])
        elif form == "slab": t = 4.1 - 1.5 * v - .5 * u         # плоский, свет сверху
        elif form == "wood":
            t = 3.7 - 1.1 * v + .9 * np.sin(Y * 2.1 + np.sin(X * .35) * 1.2)
        else: t = np.full((32, 32), 3.0)
        # теневой край: снизу и справа, один пиксель, не обводка
        p = np.pad(m, 1)
        t = t - 1.25 * (m & ~p[2:, 1:-1]) - .75 * (m & ~p[1:-1, 2:]) + .55 * (m & ~p[:-2, 1:-1])
        t = t + tone + s.noise * rough + np.tile(BAYER, (16, 16)) * .35
        if cast:                                               # тень на нижележащем: вправо-вниз
            q = np.pad(m, 2); sh = (q[1:-3, 1:-3] | q[1:-3, 2:-2]) & ~m & s.on
            s.ix[sh] -= cast
        s.ix[m] = t[m]; s.ramp[m] = mat; s.on |= m
        return m
    def poly(s, pts, mat, form="slab", **k): return s.fill(s._m(lambda d: d.polygon([s.P(*p) for p in pts], fill=255)), mat, form, **k)
    def oval(s, x0, y0, x1, y1, mat, form="ball", **k): return s.fill(s._m(lambda d: d.ellipse([*s.P(x0, y0), *s.P(x1, y1)], fill=255)), mat, form, **k)
    def rect(s, x0, y0, x1, y1, r, mat, form="slab", **k): return s.fill(s._m(lambda d: d.rounded_rectangle([*s.P(x0, y0), *s.P(x1, y1)], r * s.k * s.SS, fill=255)), mat, form, **k)
    def line(s, pts, w, mat, form="flat", thr=.42, **k):
        ww = max(1.0, w * s.k) * s.SS
        def fn(d):
            q = [s.P(*p) for p in pts]; d.line(q, fill=255, width=int(ww), joint="curve")
            for x, y in q: d.ellipse([x - ww / 2, y - ww / 2, x + ww / 2, y + ww / 2], fill=255)
        return s.fill(s._m(fn, thr), mat, form, **k)
    def ring(s, x0, y0, x1, y1, w, mat, a0=0, a1=360, form="ball", **k):
        return s.fill(s._m(lambda d: d.arc([*s.P(x0, y0), *s.P(x1, y1)], a0, a1, fill=255, width=int(max(1.2, w * s.k) * s.SS)), .4), mat, form, **k)
    def dot(s, x, y, mat, t=4.0, d=False):
        """Один пиксель (в координатах холста, не предмета)."""
        x, y = int(round(x)), int(round(y))
        if 0 <= x < 32 and 0 <= y < 32: s.ix[y, x] = t; s.ramp[y, x] = mat; s.on[y, x] = True
    def shade(s, m, d): s.ix[m & s.on] += d
    def done(s):
        out = np.zeros((32, 32, 4), np.uint8)
        for y, x in zip(*np.nonzero(s.on)): out[y, x] = (*R[s.ramp[y, x]][int(np.clip(round(s.ix[y, x]), 0, 6))], 255)
        return out

# ===================================================================== убранство
def leaf(a, x, y, ang, mat="forest", n=4, t=3.2):
    """Плотный листок: светлая верхняя половина, тёмная нижняя."""
    c, q = math.cos(ang), math.sin(ang)
    for i in range(n):
        px, py = x + c * i, y + q * i
        if 0 < i < n - 1 or n == 2:
            side = 1 if c >= 0 else -1
            a.dot(px - q * side, py + c * side, mat, t - 1.7 + a.rng.uniform(-.4, .4))
        a.dot(px, py, mat, t + (1.3 if i == 1 else .5 if i == 2 else -.6) + a.rng.uniform(-.4, .4))
def wreath(a, cx, cy, rx, ry, mat="forest", a0=0, a1=360, step=17, bloom=None, every=3, up=True):
    """Веточка по дуге: стебель, листья парами наружу и внутрь, на стебле цветы или ягоды."""
    for g in np.arange(a0, a1, 3):
        t = math.radians(g); a.dot(cx + rx * math.cos(t), cy + ry * math.sin(t), mat, 1.6)
    for k, g in enumerate(np.arange(a0, a1, step)):
        t = math.radians(g); x, y = cx + rx * math.cos(t), cy + ry * math.sin(t)
        tan = t + math.pi / 2 if math.cos(t) < 0 else t - math.pi / 2          # растёт снизу вверх с обеих сторон
        leaf(a, x, y, tan + (.85 if k % 2 else -.85), mat, 3, 3.6 - .7 * math.sin(t))
    if bloom:
        for g in np.arange(a0 + step, a1, step * every):
            t = math.radians(g); x, y = round(cx + rx * math.cos(t)), round(cy + ry * math.sin(t))
            for dx, dy, tt in ((-1, 0, 4.6), (1, 0, 3.4), (0, -1, 5.4), (0, 1, 2.6)): a.dot(x + dx, y + dy, bloom, tt)
            a.dot(x, y, "ochre", 5)
def ribbon(a, y, mat, trim="ochre", x0=3, x1=29, h=6.4, sag=1.4, seed=1):
    """Лента: загнутые хвосты темнее, середина провисает, кант и «надпись» из отдельных пикселей."""
    a.at()
    for sx, ex, d in ((x0 - 2.2, x0 + 4.6, -1), (x1 + 2.2, x1 - 4.6, 1)):
        n = sx - d * 1.9
        a.poly([(sx, y - 1.2), (ex, y - .2), (ex, y + h - .4), (sx, y + h - 1.4), (n, y + h / 2 - 1.2)], mat, tone=-1.5)
        a.poly([(ex, y + .5), (ex, y + h + .8), (ex + d * 2.2, y + h - .6)], mat, tone=-3, cast=0)
    xs = np.linspace(x0 + 2, x1 - 2, 15); arc = lambda x: sag * (1 - ((x - 16) / ((x1 - x0) / 2 - 2)) ** 2)
    m = a.poly([(x, y + arc(x)) for x in xs] + [(x, y + h + arc(x)) for x in xs[::-1]], mat, tone=.6, cast=2)
    X = np.tile(np.arange(32), (32, 1)); a.shade(m & ((X < x0 + 4) | (X > x1 - 5)), -1.1); a.shade(m & (abs(X - 13) < 3), .5)
    if trim:
        p = np.pad(m, 1); low = m & ~p[2:, 1:-1]
        a.ramp[low] = trim; a.ix[low] = 2.6 + a.noise[low]
    r = np.random.default_rng(seed); x = x0 + 6
    while x < x1 - 6:                                          # «надпись»: столбики в 1–2 пикселя, до канта не достаёт
        top = round(y + arc(x) + 1.6)
        for dy in ((0, 1), (1,), (0, 1), (0,), (0, 1))[r.integers(5)]: a.dot(x, top + dy, trim or "cream", 4.6 + r.uniform(-.7, .7))
        x += 2 if r.random() < .5 else 1

# ===================================================================== предметы (поле 32x32)
def cup(a, body="cream", band="rust"):
    a.oval(2.5, 23.5, 27.5, 30, "cream", "slab", tone=-1); a.oval(6.5, 24.4, 23.5, 28, "cream", "slab", tone=-2.4, cast=0)
    a.ring(19.5, 12, 30, 23, 2.6, body, tone=-.4)
    a.poly([(5, 11), (25, 11), (24, 19), (21.6, 23.6), (19, 26.4), (11, 26.4), (8.4, 23.6), (6, 19)], body, "can", tone=.7)
    a.poly([(5.6, 16), (24.4, 16), (23.8, 19.6), (6.2, 19.6)], band, "can", cast=0)
    a.oval(5, 8.4, 25, 13.4, body, "slab", tone=.8, cast=0); a.oval(6.8, 9.6, 23.2, 12.8, "choco", "slab", tone=-.6, cast=0)
    a.line([(9.5, 11.6), (13, 12)], .9, "crust", tone=.4, cast=0)
def steam(a):
    for x in (11, 17):
        for i, dx in enumerate((0, 1, 1, 0, -1, 0)): a.dot(*(np.array(a.P(x + dx, 6.6 - i * 1.15)) / a.SS - .5), "cream", 5.2 - i * .35)
def loaf(a):
    a.poly([(1.6, 19), (3, 14.6), (7, 11.4), (13, 9.8), (21, 9.8), (26, 11.8), (29.6, 15.2), (30.4, 19.4), (28.4, 23.6), (24, 26), (8, 26), (3.4, 23.6)], "crust", "roll", tone=.1, rough=1.0)
    for x in (6.4, 13, 19.6):
        a.poly([(x + 4.6, 11), (x + 7, 12.2), (x + 3, 20.6), (x + .2, 19)], "crust", "slab", tone=1.9, cast=0, rough=.6)
        a.line([(x + 7.2, 12.6), (x + 3.4, 20.8)], 1, "crust", tone=-1.9, cast=0)
def burger(a):
    a.poly([(3.5, 23), (28.5, 23), (28, 27), (25, 29.6), (7, 29.6), (4, 27)], "crust", "roll", tone=-.2)
    a.rect(2.6, 19.4, 29.4, 24, 1.8, "choco", "roll", tone=.7, rough=1.2)
    a.poly([(3.4, 17.6), (28.6, 17.6), (27, 20.4), (24, 19.6), (21, 22.6), (17, 19.6), (9, 19.8), (6, 21.4)], "ochre", "slab", tone=.7)
    a.rect(4, 14.8, 28, 18.2, 1, "tomato", "roll", tone=.2)
    a.poly([(1.8, 14), (30.2, 14), (29.4, 16.4), (26, 15.4), (23, 17.4), (19, 15.6), (15, 17.4), (11, 15.6), (7, 17.2), (3, 16)], "olive", "slab", tone=.6, rough=1.3)
    a.poly([(3, 14.4), (3.6, 10), (6.6, 6), (11, 3.6), (16, 3), (21, 3.6), (25.4, 6), (28.4, 10), (29, 14.4)], "crust", "ball", tone=.4)
    for x, y in ((9, 8), (14, 5.4), (19, 7), (23.6, 9.4), (13, 10), (18.4, 11)): a.line([(x, y), (x + .9, y)], 1, "cream", tone=2, cast=1)
def pizza(a):
    a.poly([(4, 8), (28, 8), (16.4, 30.4)], "ochre", "slab", tone=.7, rough=1.4)
    a.poly([(4.6, 8.6), (7, 8.6), (16.4, 27), (16.4, 30.4)], "crust", "slab", tone=-.4, cast=0)
    a.poly([(1.6, 6.4), (4, 3.4), (11, 2.2), (21, 2.2), (28, 3.4), (30.4, 6.4), (28, 9.4), (4, 9.4)], "crust", "roll", tone=0, rough=1.2)
    for x, y in ((11, 13.2), (20.8, 12.6), (16.2, 20.4)): a.oval(x - 2.7, y - 2.5, x + 2.7, y + 2.5, "rust", tone=.6)
    for x, y in ((15.6, 11.4), (19.2, 17.4), (13, 17), (24.4, 11), (16.4, 25)): a.dot(*(np.array(a.P(x, y)) / a.SS), "olive", 2.6); a.dot(*(np.array(a.P(x + 1, y)) / a.SS), "olive", 4)
def cone(a):
    m = a.poly([(8, 16.4), (24, 16.4), (16, 31.4)], "crust", "can", tone=.2)
    Y, X = np.mgrid[0:32, 0:32]; a.shade(m & (((X + Y) % 4 == 0) | ((X - Y) % 4 == 0)), -1.5)
    a.oval(4.4, 8.6, 17.4, 19.6, "pink", tone=.4); a.oval(14.6, 8.6, 27.6, 19.6, "mint", tone=.2); a.oval(9, 2.8, 23, 14.8, "cream", tone=.4)
    for x, y in ((12.4, 13.4), (17.6, 14), (15, 15.6)): a.line([(x, y), (x, y + 1.6)], 1.2, "cream", tone=.6, cast=0)
    a.oval(14, .4, 18.6, 5, "tomato", tone=.4)
def mug(a):
    a.ring(18.6, 12, 30.4, 26, 2.8, "steel", tone=.6)
    m = a.poly([(5, 10), (23, 10), (24, 29.6), (4, 29.6)], "amber", "can", tone=.4)
    X = np.tile(np.arange(32), (32, 1)); a.poly([(4.2, 27), (23.8, 27), (24, 29.8), (4, 29.8)], "steel", "can", tone=.7, cast=0)
    for x in (9.4, 14.4, 19.4): a.line([(x, 14), (x, 25.4)], 1, "amber", tone=-1.9, cast=0)
    for x, y in ((11.6, 18), (17, 22), (12, 23.6), (16.6, 16)): a.dot(*(np.array(a.P(x, y)) / a.SS), "amber", 6)
    for q in ((2.8, 6, 12, 14), (8.6, 2.6, 19.4, 13), (16, 5.4, 25.2, 13.6), (6, 8, 11, 18)): a.oval(*q, "cream", tone=.3, rough=1.1)
def fish(a):
    a.poly([(21.4, 15.6), (30.4, 8), (28.4, 15.8), (30.4, 24)], "navy", "slab", tone=.4); a.poly([(9.6, 11), (13.4, 5), (20.6, 10.8)], "navy", "slab", tone=.1); a.poly([(12, 22), (17.6, 22), (13.6, 27)], "navy", "slab", tone=-.2)
    m = a.poly([(1.4, 16.4), (4.6, 12), (10, 9), (16, 9), (21.6, 12.6), (24, 15.8), (21.4, 19.6), (15.6, 23.4), (9.6, 23.4), (4, 20.4)], "navy", "roll", tone=.6)
    Y, X = np.mgrid[0:32, 0:32]; line = 17.4 * a.k + a.dy + a.noise * .9
    belly = m & (Y > line + 1.2); mid = m & (Y > line - .8) & ~belly
    a.ix[mid] = 5.6; a.ramp[belly] = "cream"; a.ix[belly] = np.clip(5.6 - (Y - line)[belly] * .55 + a.noise[belly] * .5, 1.4, 6)
    back = m & (Y < line - 1.6) & (X > 10 * a.k + a.dx); a.shade(back & ((X + (Y % 2) * 2) % 4 == 0), -1.3); a.shade(back & ((X + (Y % 2) * 2) % 4 == 1), .7)
    a.line([(10.4, 11), (11.8, 15), (10.6, 20.4)], 1, "navy", tone=-2.2, cast=0)
    e = np.array(a.P(6.4, 14.4)) / a.SS; x, y = int(e[0]), int(e[1]); a.dot(x, y, "slate", 0); a.dot(x - 1, y, "cream", 6); a.dot(x, y - 1, "cream", 5.4); a.dot(x + 1, y, "cream", 4)
def tulips(a):
    for x0, x1, y in ((16, 7.4, 12), (16, 24.6, 12), (16, 16, 9)): a.line([(x0, 28), (x1, y)], 1.3, "forest", tone=.3)
    a.poly([(15, 28), (6, 21.4), (3.6, 15.6), (9, 18.6)], "forest", "slab", tone=.3); a.poly([(17, 28), (26, 21.4), (28.4, 15.6), (23, 18.6)], "forest", "slab", tone=-.4)
    for x, y, m in ((7.4, 8.4, "pink"), (24.6, 8.4, "ochre"), (16, 5.4, "tomato")):
        a.poly([(x - 4, y - 3), (x - 1.7, y - .8), (x, y - 4.8), (x + 1.7, y - .8), (x + 4, y - 3), (x + 3.7, y + 2.6), (x + 1.4, y + 4.8), (x - 1.4, y + 4.8), (x - 3.7, y + 2.6)], m, "ball", tone=.5)
    a.poly([(11, 21.6), (21, 21.6), (23.6, 31), (8.4, 31)], "cream", "can", tone=.2); a.rect(11, 22.6, 21, 25, .6, "wine", "roll", tone=.8)
def book(a):
    a.poly([(1.4, 8), (16, 11), (30.6, 8), (30.6, 27), (16, 30), (1.4, 27)], "wine", "slab", tone=-.6)
    a.poly([(3, 6), (9, 4.8), (16, 8), (16, 28), (9, 25), (3, 25.6)], "cream", "slab", tone=1.1); a.poly([(29, 6), (23, 4.8), (16, 8), (16, 28), (23, 25), (29, 25.6)], "cream", "slab", tone=.4, cast=0)
    a.line([(16, 8), (16, 27.6)], 1.3, "cream", tone=-2.6, cast=0)
    r = np.random.default_rng(4)
    for y in (9.6, 12.4, 15.2, 18, 20.8):
        for x in np.arange(5.4, 13.6, 1):
            if r.random() < .74: a.dot(*(np.array(a.P(x, y + abs(x - 9) * .16)) / a.SS), "cream", 1.8 + r.uniform(-.5, .9))
        for x in np.arange(19, 27, 1):
            if r.random() < .74: a.dot(*(np.array(a.P(x, y + abs(x - 23) * .16)) / a.SS), "cream", 1.5 + r.uniform(-.5, .9))
    a.poly([(22.6, 3.4), (25, 3.4), (25, 13), (23.8, 11.4), (22.6, 13)], "rust", "slab", tone=.6)
def mortar(a):
    a.poly([(20, 1.4), (23.6, 3), (17, 15), (13.6, 13.4)], "oak", "can", tone=.6)
    for x, y, g in ((8, 10, -2.2), (11, 7.6, -1.8), (6, 12, -2.6), (13.4, 10, -1.4)): leaf(a, *(np.array(a.P(x, y)) / a.SS), g, "olive", 4, 3.8)
    a.poly([(4, 12), (28, 12), (26, 21), (21, 25.4), (11, 25.4), (6, 21)], "mint", "can", tone=.4); a.poly([(9, 25), (23, 25), (25, 29.6), (7, 29.6)], "mint", "can", tone=-.4)
    a.rect(3, 11, 29, 14.4, 1.2, "mint", "roll", tone=1.2)
    c = np.array(a.P(16, 19.6)) / a.SS
    for dx, dy in ((0, -2), (0, -1), (0, 0), (0, 1), (0, 2), (-2, 0), (-1, 0), (1, 0), (2, 0)): a.dot(c[0] + dx, c[1] + dy, "cream", 5.6 - .4 * (dx > 0) - .4 * (dy > 0))
def key(a):
    a.line([(16, 13), (16, 29.4)], 3, "ochre", "can", tone=.4); a.rect(16.8, 20.6, 22.4, 23.2, .3, "ochre", tone=-.4); a.rect(16.8, 25.4, 24, 28.4, .3, "ochre", tone=-.4)
    for q in ((6.4, 5.6, 16, 14.4), (16, 5.6, 25.6, 14.4), (11.2, .8, 20.8, 9.6)): a.ring(*q, 2.9, "ochre", tone=.5)
    a.rect(13, 12.4, 19, 15, .6, "ochre", "roll", tone=.9)
def scissors(a):
    a.poly([(21, .8), (23.6, 3), (15.2, 19.6), (12.4, 18)], "steel", "slab", tone=-.6); a.poly([(11, .8), (8.4, 3), (16.8, 19.6), (19.6, 18)], "steel", "can", tone=1.2)
    a.ring(3.6, 17.6, 15, 30.6, 3.1, "wine", tone=.7); a.ring(17, 17.6, 28.4, 30.6, 3.1, "wine", tone=.3); a.oval(14.4, 13.4, 17.8, 16.8, "ochre", tone=.6)
def violin(a):
    a.line([(16, 2.4), (16, 13)], 2.8, "choco", "can", tone=.6); a.poly([(13.6, .4), (18.4, .4), (18.8, 4), (13.2, 4)], "walnut", tone=.6)
    a.oval(8.8, 9, 23.2, 19.4, "crust", tone=-.2); a.oval(6.4, 17, 25.6, 31.4, "crust", tone=.1); a.poly([(11, 13.6), (21, 13.6), (20.4, 24), (11.6, 24)], "crust", "slab", tone=.1, cast=0)
    a.rect(14, 8.6, 18, 20.4, .4, "choco", "can", tone=0, cast=1); a.rect(13.2, 26, 18.8, 29, .8, "choco", tone=0); a.rect(12.4, 22.6, 19.6, 24, .3, "choco", tone=.8)
    for x in (10.8, 21.2): a.line([(x, 19), (x + (.8 if x < 16 else -.8), 24)], 1, "choco", tone=-2.4, cast=0)
def clapper(a):
    a.rect(3, 12.6, 29, 29.6, 1, "slate", tone=-.2); a.poly([(2.6, 8), (28.4, 2.4), (29.4, 6.6), (3.6, 12.4)], "slate", tone=.3); clip = a.on.copy()
    for k in range(4): x = 5.2 + k * 6.6; y = -k * 1.42; a.poly([(x, 7.2 + y), (x + 3, 6.6 + y), (x + 5, 10.6 + y), (x + 2, 11.4 + y)], "cream", tone=.4, clip=clip, cast=0)
    for y in (17.4, 21.4): a.line([(6, y), (26, y)], .9, "slate", tone=1.6, cast=0)
    for x, y in ((8, 15), (9, 15), (11, 15), (12, 15), (7, 19), (8, 19), (10, 19), (18, 19), (19, 19), (21, 19), (7, 25), (9, 25), (10, 25), (12, 25)): a.dot(*(np.array(a.P(x, y)) / a.SS), "cream", 4.4)
    a.oval(19, 22.6, 25, 28.4, "ochre", tone=.5)
def dress(a):
    for x0, x1 in ((12, 11.4), (20, 20.6)): a.line([(x0, 1.4), (x1, 6)], 1.5, "wine", tone=.8)
    a.poly([(9.6, 5.4), (13, 6), (16, 7.8), (19, 6), (22.4, 5.4), (20.6, 14.4), (28.8, 28.6), (22.6, 30.6), (9.4, 30.6), (3.2, 28.6), (11.4, 14.4)], "wine", "can", tone=.6)
    for x0, x1 in ((13.4, 8.4), (16, 15.6), (18.6, 23.6)): a.line([(x0, 17), (x1, 28.6)], .9, "wine", tone=-1.7, cast=0)
    a.rect(11, 13, 21, 15.8, .4, "ochre", "roll", tone=.4)
    for x in np.arange(4.6, 28, 1.02): a.dot(*(np.array(a.P(x, 28.2 + (int(x) % 2) * .9)) / a.SS), "cream", 5.2 - (int(x) % 2) * 1.6)
def apple(a):
    a.oval(3, 9, 18.4, 29, "tomato", tone=.4, cast=0); a.oval(13.6, 9, 29, 29, "tomato", tone=-.1, cast=0); a.oval(7, 10, 25, 30, "tomato", tone=.2, cast=0)
    a.oval(12.4, 8.8, 19.6, 13, "rust", "slab", tone=-1.8, cast=0); a.line([(16, 11.6), (17, 4)], 1.6, "walnut", tone=-.6); a.poly([(17.4, 7.6), (21, 3), (27, 3), (24, 7.6)], "olive", tone=.6)
def lamp(a):
    a.ring(12.6, -.6, 19.4, 5.6, 1.5, "slate", tone=.6); a.poly([(13.4, 4.4), (18.6, 4.4), (21, 7), (26.4, 11.4), (5.6, 11.4), (11, 7)], "slate", "slab", tone=.9)
    a.poly([(7.4, 11), (24.6, 11), (22, 26), (10, 26)], "ochre", "ball", tone=1.4); a.oval(12.4, 13.6, 19.6, 24.4, "cream", "ball", tone=1.4, cast=0); a.oval(14.2, 16, 17.8, 23.4, "ochre", "flat", tone=1.6, cast=0); a.oval(15, 19, 17.2, 23.6, "amber", "flat", tone=.6, cast=0)
    for q in (((8, 11), (10.6, 26)), ((24, 11), (21.4, 26))): a.line(q, 1.5, "slate", tone=.2, cast=0)
    a.rect(5.4, 10, 26.6, 12.2, .4, "slate", "roll", tone=.4); a.rect(8.4, 25, 23.6, 28.2, .6, "slate", "roll", tone=.6); a.poly([(12.6, 28), (19.4, 28), (16, 31.4)], "slate", tone=.4)
# ===================================================================== эмблемы: предмет + убранство
def e_cafe(a):
    wreath(a, 16, 13, 13, 11.2, "forest", 125, 262, 17); wreath(a, 16, 13, 13, 11.2, "forest", 278, 415, 17)
    for g in (150, 185, 220, 250, 290, 320, 355, 390):
        t = math.radians(g); x, y = round(16 + 12.4 * math.cos(t)), round(13 + 10.8 * math.sin(t)); a.dot(x, y, "tomato", 5); a.dot(x + 1, y, "tomato", 3); a.dot(x, y + 1, "rust", 2.4)
    a.at(.66, 5.8, 2.8); steam(a); cup(a, band="navy"); ribbon(a, 22.4, "walnut", "ochre", seed=3)
def e_books(a):
    a.at(); a.oval(2, .4, 30, 25.4, "forest", tone=-1.4); a.ring(2, .4, 30, 25.4, 2.2, "ochre", tone=-.4, cast=0)
    a.at(.7, 4.8, 3); book(a); ribbon(a, 22.4, "wine", "ochre", seed=7)
def e_flowers(a):
    a.at(); a.ring(3.6, 1, 28.4, 25.4, 2.4, "oak", tone=.2)
    wreath(a, 16, 13.2, 12.2, 11.8, "olive", 110, 230, 16, "pink", 2); wreath(a, 16, 13.2, 12.2, 11.8, "olive", 310, 430, 16, "violet", 2)
    a.at(.74, 4.2, .2); tulips(a); ribbon(a, 22.6, "pink", "cream", seed=2)
def e_bakery(a):
    a.at(); a.oval(1.6, 1.6, 30.4, 25, "walnut", "wood", tone=-.2); a.ring(1.6, 1.6, 30.4, 25, 2.2, "oak", tone=-.2, cast=0)
    a.at(.78, 3.6, -.2); loaf(a); a.at()
    for d in (-1, 1):
        for i in range(4): x, y = 16 + d * (3 + i * 2), 6.4 - i * .1 + i * i * .22; a.dot(x, y, "ochre", 5); a.dot(x + d, y - 1, "ochre", 3.6); a.dot(x + d, y + 1, "ochre", 2.4)
    ribbon(a, 22.4, "rust", "cream", seed=5)
def e_fish(a):
    a.at(); a.oval(1.6, .6, 30.4, 25.6, "oak", "wood", tone=.6); a.ring(1.6, .6, 30.4, 25.6, 2.2, "navy", tone=.2, cast=0)
    a.at(.84, 2.4, 0); fish(a); a.at(); ribbon(a, 22.4, "navy", "cream", seed=9)
def e_pharmacy(a):
    wreath(a, 16, 13.6, 13, 11.8, "olive", 122, 262, 16); wreath(a, 16, 13.6, 13, 11.8, "olive", 278, 418, 16); a.at(.72, 4.5, 2.2); mortar(a); ribbon(a, 22.6, "forest", "cream", seed=6)
def e_barber(a):
    a.at(); m = a.rect(3, .6, 29, 25.4, 7, "cream", "slab", tone=.3)
    p = np.pad(m, 2); inner = m & p[4:, 2:-2] & p[:-4, 2:-2] & p[2:-2, 4:] & p[2:-2, :-4]; edge = m & ~inner
    Y, X = np.mgrid[0:32, 0:32]; c = (X + Y) // 3 % 4                      # косые полосы, как на столбике у входа
    a.ramp[edge & (c == 0)] = "tomato"; a.ramp[edge & (c == 2)] = "navy"; a.ix[edge & (c % 2 == 0)] -= .6
    a.at(.62, 6.1, 2.4); scissors(a); ribbon(a, 22.4, "slate", "cream", seed=8)
def e_music(a):
    a.at(); a.oval(2.4, .6, 29.6, 25.4, "forest", tone=-1.8); a.ring(2.4, .6, 29.6, 25.4, 2.2, "ochre", tone=-.4, cast=0)
    a.at(.68, 5.1, 1.2); violin(a); ribbon(a, 22.4, "wine", "ochre", seed=11)

ICONS = {"cafe": e_cafe, "bakery": e_bakery, "books": e_books, "florist": e_flowers, "fishmarket": e_fish, "pharmacy": e_pharmacy, "barber": e_barber, "music": e_music,
         "cup": lambda a: (steam(a), cup(a)), "bread": loaf, "burger": burger, "pizza": pizza, "icecream": cone, "beer": mug, "fish": fish, "tulips": tulips,
         "book": book, "mortar": mortar, "key": key, "scissors": scissors, "violin": violin, "film": clapper, "dress": dress, "apple": apple, "lantern": lamp}

def draw(name):
    a = Art(sum(map(ord, name)) * 7 + 3); ICONS[name](a); return a.done()

if __name__ == "__main__":
    import sys
    n = list(ICONS); W = 8; H = (len(n) + W - 1) // W; S = 6
    im = Image.new("RGBA", (W * 36 * S, H * 36 * S), (214, 206, 192, 255))
    for i, k in enumerate(n):
        t = Image.fromarray(draw(k)).resize((32 * S, 32 * S), 0); im.alpha_composite(t, ((i % W * 36 + 2) * S, (i // W * 36 + 2) * S))
    im.save(sys.argv[1])
