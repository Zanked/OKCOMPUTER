"""Сами инструменты. Гитары рисуются вдвое крупнее (SCALE): в руках виднее."""
import math
import numpy as np
from mesh import *


def sdf(poly, X, Y):
    """Расстояние до края контура (внутри положительное) и направление к ближайшему краю."""
    d = np.full(X.shape, 1e9)
    nx = np.zeros(X.shape)
    for i in range(len(poly)):
        a, b = poly[i], poly[(i + 1) % len(poly)]
        e = b - a
        t = np.clip(((X - a[0]) * e[0] + (Y - a[1]) * e[1]) / (e @ e), 0, 1)
        q = np.hypot(X - a[0] - t * e[0], Y - a[1] - t * e[1])
        n = np.array([e[1], -e[0]]) / np.linalg.norm(e)
        m = q < d
        d = np.where(m, q, d)
        nx = np.where(m, n[1] * .9 - n[0] * .5, nx)
    return d, nx


def body_paint(poly, mat, burst=None, line=None):
    def f(X, Y):
        h, w = X.shape
        d, li = sdf(poly, X, Y)
        t = 3.8 + .05 * (Y - Y.mean()) + .7 * noise(3, 16, w, h) + .45 * noise(4, 4, w, h)
        t = t + np.where(d < .75, 1.1 * li, 0)
        # блик лака наискосок
        g = (X * .7 + Y) / 2.2
        t = t + .7 * ((np.floor(g) % 7 == 2) & (d > 1.2))
        c = tone(mat, t)
        if burst:
            k = np.clip((2.9 - d) / 2.2, 0, 1)[..., None]
            k = np.round(k * 3) / 3
            c = c * (1 - k) + tone(burst, 2.6 + li * .7 + .4 * noise(5, 4, w, h)) * k
        if line:
            m = (d > .7) & (d < 1.25)
            c[m] = tone(line, np.full(X.shape, 4.2))[m]
        return c
    return f


def flat(mat, base=3.4, grain=.5):
    return lambda X, Y: paint(mat, X.shape[1], X.shape[0], base, edge=False, grain=grain)


P = lambda s: np.array([[float(v) for v in q.split(",")] for q in s.split()])
COMET = P("0,-8.2 3.4,-8 5.9,-6.3 6.7,-3.7 6.1,-1.2 4.9,.7 4.6,2.4 5.3,4.4 5.6,6.6 4.5,7.4 2.9,6.4 1.5,4.4 -1.5,4.4 -2.6,6.6 -4,9 -5.4,9.3 -6,7.6 -5.5,4.6 -4.8,2.2 -5.4,-.3 -6.6,-2.9 -6.6,-5.4 -5.2,-7.4 -3,-8.2")
ARROW = P("0,-5.4 2.2,-8.6 4.9,-11.2 7.3,-11 7.9,-9.2 5.9,-3.6 3.2,3 1.9,4.8 -1.9,4.8 -3.2,3 -5.9,-3.6 -7.9,-9.2 -7.3,-11 -4.9,-11.2 -2.2,-8.6")
WHALE = P("0,-8.6 3.4,-8.6 6,-7 7,-4.4 6.4,-1.8 5,0 4.6,1.8 5.4,3.6 5.4,5.2 4.2,5.8 2.7,4.9 1.5,3.4 -1.5,3.4 -2.4,5.6 -3.4,8.6 -4.8,10.6 -6.2,10.3 -6.3,8 -5.5,4.6 -5,1.6 -5.8,-1.2 -7,-3.8 -7,-6.4 -5.4,-8.2 -3,-8.8")
GUARD_C = P("4.9,-6 5.2,-3.7 4.6,-1.4 3.6,.6 3.4,2.6 4,4.6 3.6,5.4 2.4,4.8 1.9,3.9 1.9,1.6 -2.2,1.6 -2.8,.4 -2.8,-4.6 .8,-5 3.4,-6.6")
GUARD_W = P("5.4,-5.6 5.6,-4 4.8,-1.6 3.6,.4 3.4,2 3.9,3.6 3,3.9 1.9,2.9 1.9,.6 -2.4,.6 -3,-.6 -2.8,-2.8 1.6,-3.6 3.6,-5.8")


def neck(m, nut, y0, w0, w1, frets, wood_mat="maple", board="rosewood", heel=3.0):
    """Гриф: дерево и накладка с ладами и точками. w0 — ширина у корпуса, w1 — у порожка."""
    o = np.array([(w0 / 2, heel), (w1 / 2, nut), (-w1 / 2, nut), (-w0 / 2, heel)])
    side = lambda X, Y: wood(wood_mat, X.shape[1], X.shape[0], 3.4)
    m.slab(o, -.35, 1.1, side, side, wood_mat, 0, "neck", .4)
    L = nut - y0
    pos = [nut - L * .985 * (1 - (1 - k / frets) ** 1.35) for k in range(1, frets)]   # лады гуще к корпусу, но не слипаются
    f = lambda y: w0 / 2 + (w1 - w0) / 2 * (y - heel) / (nut - heel)
    o = np.array([(f(y0) + .08, y0), (f(nut) + .08, nut), (-f(nut) - .08, nut), (-f(y0) - .08, y0)])

    def front(X, Y):
        c = wood(board, X.shape[1], X.shape[0], 2.9)
        Yp = Y[:, 0]
        for k, p in enumerate(pos):
            i = int(np.argmin(abs(Yp - p)))
            c[i] = tone("steel", np.full(X.shape[1], 4.2 - .5 * (np.arange(X.shape[1]) % 2)))
        for k in (3, 5, 7, 9, 11):
            if k <= len(pos):
                i = int(np.argmin(abs(Yp - (pos[k - 1] + pos[k - 2]) / 2)))
                mid = X.shape[1] // 2
                for x in ((mid - 1, mid) ):
                    if 0 <= x < X.shape[1]:
                        c[i, x] = RAMP["head"][5]
        return c
    m.slab(o, 1.1, 1.75, front, flat(board, 2), board, 0, "board")
    m.box((-w1 / 2 - .1, nut, 1.0), (w1 / 2 + .1, nut + .5, 2.0), "head", "nut")
    return pos


def strings(m, n, nut, bridge, w_nut, w_br, r=.07):
    for i in range(n):
        a, b = w_nut * (i / (n - 1) - .5), w_br * (i / (n - 1) - .5)
        k = r * (1.35 - .7 * i / (n - 1))                     # басовые слева, толще
        m.solid("string")
        t = Mesh.rect(m.a.add(tone("steel", np.full((1, 1), 5.0 if i > n // 2 else 4.2)), ("string", i > n // 2)))
        A = [(a - k, nut + .25, 1.95), (a + k, nut + .25, 1.95), (a, nut + .25, 2.05 + k)]
        B = [(b - k, bridge, 2.0), (b + k, bridge, 2.0), (b, bridge, 2.1 + k)]
        for p, q in ((0, 1), (1, 2), (2, 0)):
            m.quad([A[p], B[p], B[q], A[q]], t)
        m.quad([A[0], A[1], A[2]], t[:3])
        m.quad([B[2], B[1], B[0]], t[:3])


def knob(m, x, y, z, r=.65, h=.7, mat="graphite"):
    with m.at(x, y, z, rx=90):
        m.lathe([(r, 0, mat), (r * .88, h, mat)], 8, {"down": flat(mat, 2), "up": lambda X, Y: np.where((abs(X) < .3)[..., None] & (Y < 0)[..., None], RAMP["head"][5], tone(mat, np.full(X.shape, 4.3)))}, "knob")


def pickup(m, y, mat, poles=True, w=3.4, h=1.0):
    def t(side, W, H):
        c = paint(mat, W, H, 4 if side == "front" else 3)
        if side == "front" and poles:
            c[H // 2, ::2] = RAMP["steel"][5]
        return c
    m.box((-w / 2, y - h / 2, 1.05), (w / 2, y + h / 2, 1.75), t, "pickup")


def pegs(m, spots, z=.9, side=-1, mat="steel"):
    for x, y, bx in spots:
        with m.at(x, y, z, rx=90):
            m.lathe([(.36, 0, mat), (.3, .75, mat)], 6, {"down": flat(mat), "up": flat(mat, 5)}, "post")
        lo, hi = min(bx, x), max(bx, x)
        m.box((lo + .0, y - .16, .15), (hi, y + .16, .5), mat, "axle")
        e = bx if bx < x else bx
        s = -1 if bx < x else 1
        m.box((min(e, e + s * 1.0), y - .38, 0), (max(e, e + s * 1.0), y + .38, .65), "head", "peg")


def headstock(m, out, mat, front):
    m.slab(out, -.25, .95, front, flat(mat, 3), mat, .18, "headstock")


def label(poly, mat, art, at, col, burst=None):
    """Краска головы грифа и маленький значок."""
    base = body_paint(poly, mat)

    def f(X, Y):
        c = base(X, Y)
        for j, row in enumerate(art):
            for i, ch in enumerate(row):
                if ch != ".":
                    x, y = at[0] + i / PX, at[1] - j / PX
                    k = (abs(X - x - .25) < .26) & (abs(Y - y + .25) < .26)
                    c[k] = col
        return c
    return f


STAR = [".#.", "###", ".#."]


def comet(a, color):
    """«Комета»: два рога, три датчика, белая накладка."""
    m = Mesh(a)
    mat, burst, guard, board = {"cherry": ("cherry", None, "head", "rosewood"), "mint": ("mint", None, "cream", "rosewood"), "honey": ("honey", "walnut", "graphite", "rosewood")}[color]
    m.slab(COMET, -1.1, 1.1, body_paint(COMET, mat, burst), body_paint(COMET, burst or mat), burst or mat, .35, "body")
    d = GUARD_C

    def g(X, Y):
        k, li = sdf(d, X, Y)
        return tone(guard, 4.2 + .5 * noise(9, 4, X.shape[1], X.shape[0]) + np.where(k < .55, li * .9, 0))
    m.slab(d, 1.1, 1.38, g, flat(guard, 3), guard, 0, "guard")
    neck(m, 23.4, 2.1, 2.5, 1.9, 13)
    pk = "head" if guard != "head" else "graphite"
    for y in (.9, -1.4, -3.6):
        pickup(m, y, pk)
    m.box((-1.9, -6.1, 1.05), (1.9, -4.9, 2.1), "steel", "bridge")
    m.box((-1.6, -5.0, 1.05), (1.6, -4.6, 1.9), "steel", "saddle")
    knob(m, 3.7, -3.3, 1.35, mat=pk)
    knob(m, 4.2, -5.2, 1.35, mat=pk)
    m.box((3.0, -.9, 1.3), (3.35, -.1, 2.2), pk, "switch")
    m.box((6.2, -5.0, -.4), (7.1, -4.4, .2), "steel", "jack")
    h = P("1.05,23.2 1.5,25 1.7,28.6 1.4,30.6 .2,31.6 -1.2,31.3 -1.9,30 -2,26.4 -1.3,24.6 -1.05,23.2")
    headstock(m, h, "maple", label(h, "maple", STAR, (-.35, 30.6), RAMP["cherry" if color != "mint" else "mint"][1]))
    pegs(m, [(-1.0 + .1 * i, 24.9 + i * 1.08, -2.0) for i in range(6)])
    strings(m, 6, 23.4, -5.5, 1.35, 1.9)
    return m


def arrow(a, color):
    """«Стрела»: острая, с белой линией по краю."""
    m = Mesh(a)
    mat, line = {"graphite": ("graphite", "head"), "sakura": ("sakura", "head")}[color]
    m.slab(ARROW, -1.0, 1.1, body_paint(ARROW, mat), body_paint(ARROW, mat), mat, .4, "body", rim=line)
    neck(m, 23.4, 2.4, 2.5, 1.9, 13, "maple" if color == "sakura" else "walnut", heel=2.4)
    for y in (1.2, -1.4):
        pickup(m, y, "steel" if color == "graphite" else "graphite", w=3.6, h=1.5)
    m.box((-1.9, -3.6, 1.05), (1.9, -2.8, 2.05), "brass", "bridge")
    m.box((-1.7, -4.9, 1.05), (1.7, -4.4, 1.7), "brass", "tail")
    for x, y in ((3.0, -4.0), (4.1, -6.1), (5.2, -8.2)):
        knob(m, x, y, 1.05, mat="brass")
    h = P(".95,23.2 1.5,24.6 2.3,29.8 .9,29.2 0,31.8 -.9,29.2 -2.3,29.8 -1.5,24.6 -.95,23.2")
    headstock(m, h, mat, label(h, mat, ["..#", ".##", "##.", "#.."], (-.75, 29.2), RAMP["brass"][5]))
    pegs(m, [(-1.05, 25 + i * 1.35, -1.75 - .25 * i) for i in range(3)] + [(1.05, 25 + i * 1.35, 1.75 + .25 * i) for i in range(3)], mat="brass")
    strings(m, 6, 23.4, -3.2, 1.35, 1.9)
    return m


def whale(a, color):
    """Бас «Кит»: длинный гриф, четыре струны."""
    m = Mesh(a)
    mat, burst, guard = {"sky": ("sky", None, "head"), "walnut": ("honey", "walnut", "graphite")}[color]
    m.slab(WHALE, -1.15, 1.1, body_paint(WHALE, mat, burst), body_paint(WHALE, burst or mat), burst or mat, .35, "body")
    d = GUARD_W

    def g(X, Y):
        k, li = sdf(d, X, Y)
        return tone(guard, 4.2 + .5 * noise(9, 4, X.shape[1], X.shape[0]) + np.where(k < .55, li * .9, 0))
    m.slab(d, 1.1, 1.38, g, flat(guard, 3), guard, 0, "guard")
    neck(m, 27.2, 1.2, 2.5, 1.9, 14, heel=2.2)
    pickup(m, -1.0, "graphite", w=3.0, h=1.6)
    pickup(m, -4.0, "graphite", w=3.4, h=1.1)
    m.box((-1.8, -7.1, 1.05), (1.8, -5.9, 2.15), "steel", "bridge")
    knob(m, 3.6, -3.0, 1.35, .75, mat="steel")
    knob(m, 4.6, -4.9, 1.35, .75, mat="steel")
    h = P("1.05,27 1.7,28.8 1.9,33.2 1.3,35 -.3,35.3 -1.5,34.6 -1.9,32 -1.6,28.8 -1.05,27")
    headstock(m, h, "maple", label(h, "maple", ["..#", "###", ".##"], (-.7, 34.2), RAMP["sky"][1]))
    pegs(m, [(-.75, 29.2, -1.8), (-.75, 32.2, -1.9), (.75, 29.2, 1.8), (.75, 32.2, 1.9)])
    strings(m, 4, 27.2, -6.4, 1.2, 1.8, .1)
    return m


# ================================================================= барабаны (ударник в нуле, лицом к -z)
def front_head(mat):
    """Передняя кожа бочки: цветное кольцо у края, тонкое внутри и отверстие под микрофон."""
    def f(X, Y):
        r = np.hypot(X, Y)
        R = -X.min()
        c = tone("head", 4.7 + .5 * noise(21, 8, X.shape[1], X.shape[0]) + .05 * Y)
        k = (r > R * .66) & (r < R * .84)
        c[k] = tone(mat, 3.6 + .06 * Y)[k]
        q = np.hypot(X - R * .28, Y + R * .26)
        c[q < R * .24] = RAMP["steel"][4]
        c[q < R * .18] = RAMP["graphite"][0]
        return c
    return f


def skin(hit=True):
    """Кожа барабана: к краю темнее, свет слева сверху, в середине натёртое пятно со следами палочек."""
    def f(X, Y):
        r = np.hypot(X, Y)
        R = -X.min()
        t = 5.0 + .45 * noise(22, 4, X.shape[1], X.shape[0]) - .5 * (r > R * .72) - .35 * (X + Y) / R
        if hit:
            t = t - .55 * (r < R * .42) - .5 * (r < R * .24) * (noise(23, 2, X.shape[1], X.shape[0]) > .05)
        return tone("head", t)
    return f


def shell(mat):
    def f(i, w, h):
        Y, X = np.mgrid[0:h, 0:w]
        t = 3.4 + .8 * noise(31, 4, w, h, i * 9) + .6 * noise(32, 2, w, h, i * 5) + .6 * ((i % 6) == 5) - .5 * ((i % 6) == 2)
        return tone(mat, t)
    return f


def side_paint(mat, hoop, n, lugs, rims=True):
    """Грань барабана: обручи, болты со стяжками, их тени и лак — всё рисунком. Строка 0 — верх."""
    def f(i, w, h):
        Y, X = np.mgrid[0:h, 0:w]
        R = (3 if h >= 11 else 2) if rims else 0
        t = 3.3 + .8 * noise(31, 4, w, h, i * 9) + .5 * noise(32, 2, w, h, i * 5)
        t = t + 1.0 * (X == 0) - .9 * (X == w - 1) + .8 * (.5 - (Y + .5) / h)       # ребро блестит слева, уходит в тень справа
        if i % 4 == 1 and w > 3:                                                     # полоса лака
            t = t + 1.3 * (X == 1) + .5 * (X == 2)
        if R:
            t = t - 1.5 * (Y == R) - .7 * (Y == R + 1) + .5 * (Y == h - R - 1)        # тень под верхним обручем, отсвет от нижнего
        c = tone(mat, t)
        if lugs >= 7 or (i % 2 == 0 and lugs):
            x, a, b = (w - 1) // 2, max(R + 1, h // 2 - 3), min(h - R - 1, h // 2 + 3)
            c[R:h - R, x] = tone("steel", np.full(h - 2 * R, 3.0))                    # стяжка от обруча до обруча
            if x + 2 < w:
                c[a + 1:b + 1, x + 2] = tone(mat, np.full(len(range(a + 1, min(b + 1, h))), 1.0))
            c[a:b, x] = tone("steel", 5.7 - .25 * np.arange(b - a))
            if x + 1 < w:
                c[a:b, x + 1] = tone("steel", 3.4 - .25 * np.arange(b - a))
            c[b - 1, x:x + 2] = tone("steel", np.full(len(c[b - 1, x:x + 2]), 1.6))
        if R:
            for k, v in enumerate((5.3, 3.7, 2.2)[:R]): c[k] = tone(hoop, v + .8 * (X[0] == 0) - .6 * (X[0] == w - 1) + .5 * noise(33, 2, w, 1, i * 7)[0])
            for k, v in enumerate((2.0, 3.6, 4.6)[:R]): c[h - 1 - k] = tone(hoop, v + .8 * (X[0] == 0) - .6 * (X[0] == w - 1))
        return c
    return f


def drum(m, r, h, mat, n=8, lugs=6, bottom=None, top=None, hoop="steel"):
    """Угловатый барабан одним телом: обручи и болты нарисованы. Только у малого, он тонкий, обручи объёмные."""
    k = r + .32
    if far():
        n = 12
    g = int(n * .62 + .5) if far() else n                                              # сколько граней выйдет на самом деле

    def ring(q, base):
        def f(X, Y):
            d = np.max([X * math.sin(2 * math.pi * (i + .5) / g) + Y * math.cos(2 * math.pi * (i + .5) / g) for i in range(g)], 0) / math.cos(math.pi / g)
            c = q(X, Y)
            e = (d > r - .85) & (d <= r - .25)                                        # тень от обруча на коже
            c[e] = c[e] * .84
            z = d > r - .25
            c[z] = tone(hoop, base + .5 * noise(5, 2, X.shape[1], X.shape[0]) - .05 * X - .05 * Y)[z]
            return c
        return f
    c = {"up": ring(top or skin(), 4.6), "down": ring(bottom or skin(False), 3.4)}
    if h < 4 and not far():
        m.lathe([(k, 0, hoop), (k - .02, .62, hoop), (r, .7, side_paint(mat, hoop, n, 8, False)), (r, h - .7, hoop), (k - .02, h - .62, hoop), (k, h, hoop)], n, c, "drum")
    else:
        p = side_paint(mat, hoop, n, lugs)
        m.lathe([(k, 0, p), (k, h, p)], n, c, "drum")


def cymbal(m, r, h=.9, n=8, mat="brass"):
    def top(k):
        def f(i, w, hh):
            Y, X = np.mgrid[0:hh, 0:w]
            return tone(mat, 3.5 + k + .75 * (Y % 2) + (1.7 - .5 * X) * (i % 4 == 1) * (X < 4) - .8 * (i % 4 == 3) + .7 * (X == 0) - .5 * (X == w - 1) - .9 * (Y == hh - 1) * (k < .5) + .5 * noise(51, 2, w, hh, i * 3))
        return f
    c = {"down": lambda X, Y: tone(mat, 2.3 + .7 * (np.floor(np.hypot(X, Y) * PX) % 2) - .9 * (np.hypot(X, Y) < r * .28) + .8 * (X + Y < -r * .7)), "up": flat(mat, 5)}
    if far():
        m.lathe([(r, -.05, top(.3)), (r * .2, h * .8, top(1))], 13, c, "cymbal")
    else:                                                     # низ плоский: его видно только снизу, и чашка там не нужна
        m.lathe([(r, -.06, top(0)), (r * .25, h * .45, top(.8)), (r * .14, h, top(1))], n, c, "cymbal")


def leg(m, a, b, r=.25, foot=True):
    """Ножка с резиновой пяткой одним телом."""
    a, b = np.array(a, float), np.array(b, float)
    if far() or not foot:
        m.tube(a, b, r, "steel", 3, "leg")
        return
    d = (b - a) / np.linalg.norm(b - a)
    m.tube(a, b - d * .7, r, "steel", 3, "leg")
    m.foot(b - d, .62, .85, "rubber")


def stand(m, x, z, top, legs=4.2, foot=5.0):
    m.tube((x, 1.2, z), (x, top, z), .32, "steel", 3)
    for i in range(3):
        t = 2 * math.pi * i / 3 + .4
        leg(m, (x, foot, z), (x + math.sin(t) * legs, .2, z + math.cos(t) * legs))


KIT = dict(hat=(-9.5, 13.2, -3.9), crash=(-7.6, 22.5, -12.0), ride=(9.2, 19.6, -10.6), pedal=(0, 0, -3.4), snare=(-4.6, 11.0, -2.6), tom1=(-3.6, 17.4, -9.2), tom2=(3.7, 17.2, -9.0), tom3=(8.0, 10.6, -2.0), kick=(0, 7, -6.6), stool=(0, 9, 5.2))


def rug(a, b):
    def f(side, w, h):
        if side != "up":
            return paint(a, w, h, 2.8)
        Y, X = np.mgrid[0:h, 0:w]
        e = np.minimum(np.minimum(X, w - 1 - X), np.minimum(Y, h - 1 - Y))
        t = 3.1 + .7 * noise(61, 2, w, h) + .5 * noise(62, 8, w, h)
        c = tone(a, t)
        k = (e == 2) | (e == 3) | ((e == 6) & ((X + Y) % 4 < 2))
        c[k] = tone(b, t + .6)[k]
        cx, cy = abs((X - w / 2 + .5)), abs(Y - h / 2 + .5)
        for q, mat, d in ((13, b, .4), (11, a, -.6), (8, b, .6), (5, "honey", 0)):
            z = (cx * .7 + cy) < q
            c[z] = tone(mat, t + d)[z]
        fr = (e == 0) & (X % 2 == 0) & ((Y == 0) | (Y == h - 1))
        c[fr] = tone("cream", t + .5)[fr]
        return c
    return f


def kit_base(a, color):
    m = Mesh(a)
    mat, r1, r2 = {"cherry": ("cherry", "navy", "cream"), "mint": ("mint", "plum", "sakura"), "honey": ("honey", "rug", "cream")}[color]
    m.box((-14, .0, -17), (14, .35, 11), rug(r1, r2), "rug")
    with m.at(y=.35):
        # бочка лежит на боку: ось вдоль z, лицом к залу (-z)
        with m.at(0, 6.9, -6.75, rx=-90):
            drum(m, 6.0, 8.2, mat, 8, 8, bottom=skin(), top=front_head(mat))
        for s in (-1, 1):
            leg(m, (s * 5.4, 4.6, -13.2), (s * 8.2, .2, -14.2), .3)
        # альты на бочке
        m.tube((0, 12.4, -9.6), (0, 17.6, -9.6), .45, "steel", 3)
        for s, r in ((-1, 3.2), (1, 3.4)):
            m.tube((0, 16.4, -9.6), (s * 1.6, 16.0, -9.4), .3, "steel", 3)
            with m.at(s * 4.2, 13.6, -9.4, rx=16, rz=-s * 5):
                drum(m, r, 4.4, mat, 8, 5)
        # малый
        stand(m, -4.6, -2.6, 7.6, 3.2, 4.2)
        with m.at(-4.6, 7.4, -2.6, rx=4):
            drum(m, 3.7, 3.4, "steel" if color != "honey" else "brass", 8, 8)
        # напольный том
        for i in range(3):
            t = 2 * math.pi * i / 3 + .6
            x, z = 8.0 + math.sin(t) * 4.5, -2.0 + math.cos(t) * 4.5
            leg(m, (x, 8.5, z), (x, .2, z), .3)
        with m.at(8.0, 3.6, -2.0):
            drum(m, 4.2, 6.6, mat, 8, 6)
        # стойки тарелок
        stand(m, -9.5, -3.9, 14.6, 3.0, 4.4)
        with m.at(-9.5, 13.0, -3.9, rx=180):
            cymbal(m, 3.7, .8)
        m.box((-10.1, .2, -1.3), (-8.9, .6, 1.9), "steel", "hatpedal")
        stand(m, -7.6, -12.4, 18.0, 3.4, 5.4)
        m.tube((-7.6, 17.8, -12.4), (-7.0, 23.2, -10.8), .28, "steel", 3)
        stand(m, 9.4, -11.4, 16.4, 3.4, 5.4)
        m.tube((9.4, 16.2, -11.4), (8.8, 20.6, -10.2), .28, "steel", 3)
        # педаль бочки
        m.box((-.9, .1, -6.1), (.9, .5, -2.3), "steel", "pedal")
        for s in (-1, 1):
            m.tube((s * 1.3, .3, -5.95), (s * 1.3, 4.6, -5.95), .22, "steel", 3)
        m.tube((-1.3, 4.4, -5.95), (1.3, 4.4, -5.95), .22, "steel", 3)
        # стул
        m.tube((0, 1, 7.0), (0, 7.4, 7.0), .4, "steel", 3)
        for i in range(3):
            t = 2 * math.pi * i / 3
            leg(m, (0, 4.4, 7.0), (math.sin(t) * 3.4, .2, 7.0 + math.cos(t) * 3.4), .28)
        with m.at(0, 7.4, 7.0):
            m.lathe([(3.1, 0, "graphite"), (3.4, 1.3, "graphite"), (2.9, 1.8, "graphite")], 9, {"down": flat("graphite", 2), "up": flat("graphite", 4)}, "seat")
    return m


BIG = dict(hat=(-10.8, 13.2, -2.6), crash=(-9.4, 24.0, -13.0), crash2=(7.4, 24.6, -14.0), ride=(12.6, 19.8, -8.4), china=(16.0, 23.4, -9.6), splash=(-.6, 24.4, -14.6))


def big_base(a, color):
    """Большая установка: две бочки, три подвесных тома и напольный, шесть тарелок."""
    m = Mesh(a)
    mat, r1, r2 = {"cherry": ("cherry", "navy", "cream"), "graphite": ("graphite", "rug", "cream"), "sky": ("sky", "plum", "sakura")}[color]
    m.box((-18, .0, -20), (18, .35, 11.5), rug(r1, r2), "rug")
    hoop = "steel" if color != "graphite" else "brass"
    with m.at(y=.35):
        for s in (-1, 1):
            with m.at(s * 6.8, 6.6, -7.0, rx=-90):
                drum(m, 5.7, 9.0, mat, 8, 8, bottom=skin(), top=front_head(mat), hoop=hoop)
            leg(m, (s * 12.2, 4.4, -14.2), (s * 14.6, .2, -15.2), .3)
            m.tube((s * 3.4, 12.0, -10.8), (s * 3.4, 18.0, -10.8), .45, "steel", 3)
            # педали
            x = s * 5.0
            m.box((x - .9, .1, -6.4), (x + .9, .5, -2.4), "steel", "pedal")
            for q in (-1.3, 1.3):
                m.tube((x + q, .3, -6.2), (x + q, 4.6, -6.2), .22, "steel", 3)
            m.tube((x - 1.3, 4.4, -6.2), (x + 1.3, 4.4, -6.2), .22, "steel", 3)
        m.tube((-3.4, 17.0, -10.8), (3.4, 17.0, -10.8), .32, "steel", 3)
        for x, r, hh, rz, side in ((-7.3, 3.1, 4.2, 6, -1), (0, 3.3, 4.5, 0, 0), (7.9, 3.6, 5.0, -6, 1)):
            if side:
                m.tube((side * 3.4, 16.4, -10.8), (side * 4.4, 16.0, -10.2), .3, "steel", 3)
            with m.at(x, 13.6 if side else 13.3, -9.6, rx=16, rz=rz):
                drum(m, r, hh, mat, 8, 5, hoop=hoop)
        stand(m, -4.6, -2.6, 7.6, 3.0, 4.2)
        with m.at(-4.6, 7.4, -2.6, rx=4):
            drum(m, 3.7, 3.4, "steel" if color != "sky" else "brass", 8, 8)
        for i in range(3):
            t = 2 * math.pi * i / 3 + .6
            x, z = 9.6 + math.sin(t) * 4.7, -1.2 + math.cos(t) * 4.7
            leg(m, (x, 8.5, z), (x, .2, z), .3)
        with m.at(9.6, 3.4, -1.2):
            drum(m, 4.4, 6.8, mat, 8, 6, hoop=hoop)
        hx, hy, hz = BIG["hat"]
        stand(m, hx, hz, 14.6, 3.0, 4.4)
        with m.at(hx, 13.0, hz, rx=180):
            cymbal(m, 3.7, .8)
        m.box((hx - .6, .2, hz + 2.6), (hx + .6, .6, hz + 5.8), "steel", "hatpedal")
        for n, sx, sz, top in (("crash", -10.6, -15.6, 18.6), ("crash2", 1.5, -17.2, 18.8), ("ride", 14.6, -10.4, 15.6), ("china", 16.6, -13.4, 18.4), ("splash", -1.5, -17.2, 19.4)):
            x, y, z = BIG[n]
            stand(m, sx, sz, top, 3.0, 5.4)
            m.tube((sx, top - .2, sz), (x, y, z), .28, "steel", 3)
        m.tube((0, 1, 7.0), (0, 7.4, 7.0), .4, "steel", 3)
        for i in range(3):
            t = 2 * math.pi * i / 3
            leg(m, (0, 4.4, 7.0), (math.sin(t) * 3.4, .2, 7.0 + math.cos(t) * 3.4), .28)
        with m.at(0, 7.4, 7.0):
            m.lathe([(3.1, 0, "graphite"), (3.4, 1.3, "graphite"), (2.9, 1.8, "graphite")], 9, {"down": flat("graphite", 2), "up": flat("graphite", 4)}, "seat")
    return m


def kit_part(a, what):
    """Подвижные части: начало координат — точка, вокруг которой качаются."""
    m = Mesh(a)
    if what == "hat":
        cymbal(m, 3.7, .8)
        if not far():
            m.box((-.3, .7, -.3), (.3, 1.4, .3), "graphite", "felt")
    elif what == "china":                                     # края загнуты вверх, висит чашкой вниз
        t = lambda k: (lambda i, w, h: tone("brass", 3.2 + k + .8 * (np.mgrid[0:h, 0:w][0] % 2) + 1.4 * (i % 7 == 1) - .9 * (i % 7 == 5) + .5 * noise(53, 2, w, h, i * 3)))
        c = {"down": flat("brass", 2.2), "up": flat("brass", 2.4)}
        if far():
            m.lathe([(.9, -.9, t(-.5)), (5.0, .7, t(.2)), (.9, -.6, t(0))], 13, c, "china")
        else:
            m.lathe([(.9, -1.0, t(-.5)), (3.7, -.1, t(-.4)), (5.0, .7, t(.4)), (3.7, .06, t(.2)), (.9, -.6, t(0))], 10, c, "china")
            m.box((-.3, -.8, -.3), (.3, .8, .3), "graphite", "felt")
    elif what in ("crash", "ride", "splash"):
        cymbal(m, {"crash": 5.0, "ride": 5.6, "splash": 2.9}[what], {"crash": 1.1, "ride": 1.1, "splash": .8}[what])
        if not far():
            m.box((-.28, .7, -.28), (.28, 1.9, .28), "graphite", "felt")
    else:                                                     # колотушка бочки
        m.tube((0, 0, 0), (0, 3.6, 0), .2, "steel", 3)
        if not far():
            with m.at(0, 3.7, .5, rx=-90):
                m.lathe([(.9, 0, "head"), (.9, 1.2, "head")], 7, {"down": flat("head", 3), "up": flat("head", 5)}, "beater")
    return m


def stick(a):
    """Палочка: вдоль y, держат за нижний конец."""
    m = Mesh(a)
    m.lathe([(.32, 0, "maple"), (.32, 8.0, "maple"), (.16, 10.6, "maple"), (.3, 11.0, "maple"), (.22, 11.6, "maple")], 6, {"down": flat("maple", 2), "up": flat("maple", 5)}, "stick")
    return m


def sticks(a):
    m = Mesh(a)
    for s in (-1, 1):
        with m.at(0, 0, s * .35, rz=s * 32):
            with m.at(0, -5.8, 0):
                m.lathe([(.42, 0, "maple"), (.42, 8.2, "maple"), (.2, 10.6, "maple"), (.38, 11.0, "maple"), (.3, 11.7, "maple")], 6, {"down": flat("maple", 2), "up": flat("maple", 5)}, "stick")
    return m


def microphone(a):
    """Микрофон: вдоль y, держат за нижнюю часть; головка — сетка."""
    m = Mesh(a)
    grid = lambda i, w, h: tone("steel", np.where((np.add.outer(np.arange(h), np.arange(w)) + i) % 2 == 0, 5.3, 3.0))
    top = lambda X, Y: tone("steel", np.where((np.floor(X * 2) + np.floor(Y * 2)) % 2 == 0, 5.6, 3.6))
    m.lathe([(.44, 0, "graphite"), (.54, .4, "graphite"), (.64, 4.8, "graphite"), (.84, 6.5, "graphite")], 10, {"down": flat("cherry", 4), "up": flat("graphite", 3)}, "handle")
    m.lathe([(1.0, 6.4, "cherry"), (1.0, 6.95, "cherry")], 10, {"down": flat("cherry", 2), "up": flat("cherry", 5)}, "ring")
    m.lathe([(.98, 6.9, grid), (1.32, 7.5, grid), (1.36, 8.3, grid), (1.08, 9.0, grid), (.5, 9.4, grid)], 10, {"down": flat("steel", 2), "up": top}, "head")
    m.box((-.18, 3.0, .45), (.18, 3.9, .78), "lamp", "switch")
    return m


# ================================================================= усилитель
def amp(a, color, on):
    """Комбик во весь блок: фронт на -z ... рисуется лицом к +z, поворот задаёт blockstate."""
    m = Mesh(a)
    skin_, cl, trim, panel = {"cream": ("cream", "cloth", "brass", "walnut"), "graphite": ("graphite", "tweed", "steel", "steel")}[color]

    def tol(side, w, h):
        Y, X = np.mgrid[0:h, 0:w]
        t = 3.4 + 1.1 * noise(71, 2, w, h, w) + .7 * noise(72, 8, w, h) + (.6 if side == "up" else -.7 if side == "down" else 0) + .9 * (Y == 0) - .8 * (Y == h - 1)
        return tone(skin_, t)
    # корпус: рама вокруг утопленной ткани собрана из брусков — без пересечений и щелей
    Z0, Z1 = -4.5, 4.5
    m.box((-8, .8, Z0), (8, 14.6, Z1 - .9), tol, "case")
    m.box((-8, .8, Z1 - .9), (8, 2.2, Z1), tol, "frame")
    m.box((-8, 13.6, Z1 - .9), (8, 14.6, Z1), tol, "frame")
    for s in (-1, 1):
        m.box((min(s * 8, s * 6.8), 2.2, Z1 - .9), (max(s * 8, s * 6.8), 13.6, Z1), tol, "frame")

    def grille(side, w, h):
        Y, X = np.mgrid[0:h, 0:w]
        t = 3.0 + 1.0 * ((X + Y) % 2) - .9 * ((X % 4 == 0) | (Y % 4 == 0)) + .6 * noise(73, 8, w, h)
        cx, cy = X - w / 2 + .5, Y - h / 2 + .5
        t = t - .8 * (np.hypot(cx, cy) < 7.4) - 1.1 * (Y == 0) - .5 * (X == 0)
        c = tone(cl, t)
        return c
    m.box((-6.8, 2.2, Z1 - 1.0), (6.8, 10.0, Z1 - .55), grille, "grille")
    m.box((-6.8, 10.0, Z1 - 1.0), (6.8, 10.5, Z1 - .1), trim, "trim")

    def pan(side, w, h):
        c = paint(panel, w, h, 3.6 if panel == "steel" else 3.0)
        if side == "front":
            for i, x in enumerate((8, 13, 18, 23)):           # риски над ручками
                c[0, max(0, x - 2):x + 2:3] = RAMP["head"][5]
        return c
    m.box((-6.8, 10.5, Z1 - 1.0), (6.8, 13.6, Z1 - .35), pan, "panel")
    # лампа-кнопка
    lm = "lamp"
    with m.at(-5.3, 11.9, Z1 - .35, rx=90):
        m.lathe([(1.0, 0, trim), (1.0, .3, trim)], 8, {"down": flat(trim), "up": flat(trim, 4.5)}, "bezel")
        m.lathe([(.7, .3, (lambda i, w, h: tone(lm, np.full((h, w), 4.5 if on else 1.4)))), (.5, .75, lm)], 8, {"down": flat(lm, 1), "up": lambda X, Y: tone(lm, np.full(X.shape, 6. if on else 1.9))}, "jewel" + ("_lit" if on else ""))
    for x in AMP_KNOBS:
        knob(m, x, 11.8, Z1 - .35, 1.0, .9, "graphite" if color == "cream" else "cream")
    m.box((6.0, 11.3, Z1 - .4), (6.4, 12.3, Z1 + .1), "steel", "jack")
    # уголки, ручка, ножки
    for s in (-1, 1):
        for y in (.6, 13.4):
            for z in (Z0 - .15, Z1 - 1.25):
                m.box((min(s * 6.7, s * 8.15), y, z), (max(s * 6.7, s * 8.15), y + 1.4, z + 1.4), trim, "corner")
        m.box((s * 3.4 - .5, 14.6, -.7), (s * 3.4 + .5, 15.5, .7), trim, "mount")
        for z in (-3.2, 3.0):
            m.box((s * 6 - .7, 0, z - .7), (s * 6 + .7, .8, z + .7), "rubber", "foot")
    m.box((-3.6, 15.2, -.5), (3.6, 15.9, .5), "walnut" if color == "cream" else "rubber", "handle")

    def back(side, w, h):
        c = paint(skin_, w, h, 2.6)
        if side == "back":
            c[2:-2:2, 2:-2] = tone("graphite", np.full((len(range(2, h - 2, 2)), w - 4), 1.4))
        return c
    m.box((-5, 3, Z0 - .15), (5, 9.4, Z0), back, "vent")
    return m


AMP_KNOBS = (-2.6, -.2, 2.2, 4.6)


def rack(a):
    """Стойка для гитары."""
    m = Mesh(a)
    f = "graphite"
    for s in (-1, 1):
        m.tube((s * 1.2, 4.2, 1.0), (s * 4.6, .4, 3.4), .35, f)
        m.box((s * 4.6 - .5, 0, 2.9), (s * 4.6 + .5, .8, 3.9), "rubber", "foot")
        m.tube((s * 1.2, 4.2, 1.0), (s * 2.4, 3.6, 4.0), .35, f)
        m.box((s * 2.4 - .55, 3.1, 3.6), (s * 2.4 + .55, 4.3, 4.9), "honey", "foam")
        m.tube((0, 13.2, -1.0), (s * 1.3, 13.4, 1.4), .28, f)
        m.box((s * 1.3 - .4, 13.0, .9), (s * 1.3 + .4, 13.9, 1.9), "honey", "foam")
    m.tube((0, 4.0, 1.0), (0, 13.6, -1.1), .4, f)
    m.tube((0, 6.0, .6), (0, .4, -4.2), .35, f)
    m.box((-.5, 0, -4.7), (.5, .8, -3.7), "rubber", "foot")
    m.box((-1.7, 3.6, .5), (1.7, 4.7, 1.5), "steel", "hub")
    return m
