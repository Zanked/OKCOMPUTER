"""Колонки: большая, сабвуфер и полочная. Лицом к +z. Корпус — одно тело со скошенными углами, кантом и утопленной доской; мелочи нарисованы.
Диффузор — ещё и отдельная деталь: под музыку он ходит вперёд."""
from stage_models import *

# вид: ширина, высота, глубина корпуса; басовик (x, y, радиус)
SPEAKER = {"speaker": (11.6, 16, 11), "subwoofer": (15.6, 16, 13), "speaker_small": (8.4, 12.4, 7.6)}
WOOFER = {"speaker": (0, 5.9, 3.95), "subwoofer": (0, 8.0, 5.8), "speaker_small": (0, 4.95, 2.35)}
SINK = .55                                                               # доска утоплена: её z = глубина / 2 - SINK
#          корпус     перед       кант     диффузор  пуговка
STYLE = {"cream": ("cream", "cloth", "brass", "ivory", "brass"), "graphite": ("graphite", "ebony", "steel", "graphite", "silver"), "walnut": ("walnut", "ivory", "brass", "graphite", "gold"),
         "cherry": ("cherry", "ivory", "gold", "graphite", "gold"), "mint": ("mint", "ivory", "gold", "graphite", "gold")}


def skin_(mat, trim, metal):
    """Бока: обивка в крупинку или дерево. metal — на скошенных углах, у самых концов, нарисованы металлические накладки."""
    def f(i, w, h, lift):
        Y, X = np.mgrid[0:h, 0:w]                                        # строка 0 — у передней кромки
        if mat == "walnut":
            c = wood("walnut", w, h, 3.3 + .9 * lift, "x" if i % 4 == 0 else "y", i % 3)
        else:
            c = tone(mat, 3.3 + .8 * lift + .8 * noise(71, 2, w, h, w + i * 7) + .7 * noise(72, 8, w, h, i * 5))
        if metal and i % 2 == 1 and h > 9:
            k = (Y < 4) | (Y >= h - 4)
            c[k] = tone(trim, 4.0 + .8 * lift + .8 * (Y % 4 == 0) - .9 * ((Y == 3) | (Y == h - 4)) + 0 * X)[k]
        if metal and i in (2, 6) and h > 14 and w > 14:                  # утопленная ручка: тёмный карман под скобой
            k = (abs(Y - h / 2 + .5) < 5) & (abs(X - w / 2 + .5) < 3.2)
            c[k] = tone("rubber", 1.4 + .8 * (abs(X - w / 2 + .5) > 2.4) + 0 * Y)[k]
        return c
    return f


def board_(kind, mat, trim, y0):
    """Доска под динамиками: ткань ёлочкой или шпон, мягкие тени вокруг динамиков, винты."""
    cx, cy, r = WOOFER[kind]
    spots = [(cx, cy, r + .8)] + ([(0, 9.6, 1.6)] if kind == "speaker_small" else [])

    def f(X, Y):
        h, w = X.shape
        i, j = np.mgrid[0:h, 0:w]
        t = 3.3 + .5 * noise(75, 8, w, h)
        if mat in ("cloth", "ebony"):
            t = t + .75 * ((j + i // 2) % 4 < 2) - .55 * (i % 2)
        else:
            t = t + .5 * noise(76, 2, w, h)
        for x, y, q in spots:
            d = np.hypot(X - x, Y - y + .35) - q
            t = t - 1.5 * (d < .55) - .7 * ((d >= .55) & (d < 1.1))
        c = tone(mat, t)
        if kind == "subwoofer":                                          # решётка-жалюзи внизу
            for yy in (.95,):
                k = (abs(Y - y0 - yy - .25) < .5) & (abs(X) < 4.4)
                c[k] = RAMP["rubber"][0]
        for sx in (-1, 1) if kind != "speaker_small" else ():             # винты по углам доски
            for yy in (Y.min() + 1.45, Y.max() - 1.45):
                k = (abs(X - sx * (X.max() - 1.45)) < .3) & (abs(Y - yy) < .3)
                c[k] = RAMP[trim][5]
        return c
    return f


def rear_(mat, h0):
    """Сзади: пластина с клеммами."""
    def f(X, Y):
        h, w = X.shape
        c = tone(mat, 2.7 + .8 * noise(71, 2, w, h) + .5 * noise(72, 8, w, h)) if mat != "walnut" else wood("walnut", w, h, 2.6)
        k = (abs(X) < 2.2) & (abs(Y - h0) < 1.8)
        c[k] = tone("rubber", 2.2 + .8 * (Y > h0 + 1.2))[k]
        for s, q in ((-1, "cherry"), (1, "steel")):
            d = np.hypot(X - s * .95, Y - h0)
            c[d < .75] = RAMP[q][3]
            c[d < .36] = RAMP[q][5]
        return c
    return f


def woofer(m, x, y, z, r, rim, mat, cap, n=12):
    """Динамик одним телом: кольцо, резиновый подвес, воронка и пуговка."""
    with m.at(x, y, z, rx=90):
        m.lathe([(r + .85, -.15, rim), (r + .7, .62, rim), (r + .25, .72, "rubber"), (r - .5, .5, paper(mat)), (r * .36, .06, cap), (r * .22, .5, cap)], n, {"down": flat("rubber", 1), "up": flat(cap, 5.2)}, "woofer")


def paper(mat):
    def f(i, w, h):
        Y, X = np.mgrid[0:h, 0:w]
        return tone(mat, (4.0 if mat == "graphite" else 4.3) - 1.7 * (1 - (Y + .5) / h) * (1 if mat != "graphite" else -.35) + .3 * (i % 2) - .45 * (Y % 3 == 1))
    return f


def horn(m, x, y, z, w, h, mat, rim):
    """Рупор пищалки: широкий раструб с кантом, в глубине темно."""
    with m.at(x, y, z, rx=90):
        m.m = m.m @ np.diag([w / h, 1, 1, 1])
        s = h / 2 * math.sqrt(2)
        m.lathe([(s + .5, -.15, rim), (s + .35, .85, rim), (s - .05, .9, mat), (s * .45, .12, mat)], 4, {"down": flat(mat, 1), "up": flat("rubber", .6)}, "horn", .5)


def dot(m, x, y, z, r, mat, on):
    """Огонёк."""
    with m.at(x, y, z, rx=90):
        m.lathe([(r * 1.2, -.05, (lambda i, w, h: tone(mat, np.full((h, w), 4.6 if on else 1.3)))), (r * .8, .4, mat)], 5, {"down": flat(mat, 1), "up": lit(mat, on)}, "lamp" + ("_lit" if on else ""))


def cabinet(m, kind, style, feet=True):
    W, H, D = SPEAKER[kind]
    body, front, trim, _, _ = STYLE[style]
    w, z0, z1 = W / 2, -D / 2, D / 2 + .25
    y0, y1 = .8 if feet else 0, H if kind != "speaker_small" else H - .4
    c = 1.3 if kind != "speaker_small" else 1.0
    out = [(w - c, y0), (w, y0 + c), (w, y1 - c), (w - c, y1), (c - w, y1), (-w, y1 - c), (-w, y0 + c), (c - w, y0)]
    out = np.array(out[-1:] + out[:-1], float)                           # сторона 0 — низ, 1, 3, 5, 7 — скосы, 2 и 6 — бока
    metal = kind != "speaker_small"
    b = D / 2 - SINK
    m.tiers(out, [(.45, z0, body), (0, z0 + .45, skin_(body, trim, metal)), (0, z1 - .35, body), (.3, z1, body), (.62, z1, trim), (.95, z1 - .05, trim), (1.0, b, body)], board_(kind, front, trim, y0), rear_(body, 4.4), "cabinet")
    if feet:                                                             # полозья
        for s in (-1, 1):
            m.box((s * (w - 2.0) - .8, 0, z0 + .9), (s * (w - 2.0) + .8, .8, D / 2 - .9), "rubber" if body != "walnut" else "rosewood", "foot")
    return w, y0, y1, z0, b


def speaker(a, kind, style, on, wall=False, hung=False):
    """Колонка. wall — висит на стене (она за спиной, z=-8): корпус придвинут к ней на кронштейне."""
    m = Mesh(a)
    W, H, D = SPEAKER[kind]
    body, front, trim, mat, cap = STYLE[style]
    dz, dy = (-8 + 1.1 + D / 2, 1.6 if kind == "speaker_small" else 0) if wall else (0, 0)
    with m.at(0, dy, dz):
        w, y0, y1, z0, f = cabinet(m, kind, style, not wall and not hung)
        x, y, r = WOOFER[kind]
        y -= .35 if wall else 0
        woofer(m, x, y, f, r, trim, mat, cap)
        if kind != "speaker_small":                                      # скобы ручек
            for s in (-1, 1):
                m.box((min(s * (w - .1), s * (w + .55)), (y0 + y1) / 2 - .4, -2.3), (max(s * (w - .1), s * (w + .55)), (y0 + y1) / 2 + .4, 2.3), trim, "grip")
        if kind == "speaker":
            horn(m, 0, 13.0 - (.3 if wall else 0), f, 6.4, 2.5, body if style != "cream" else "walnut", trim)
            dot(m, 4.1, 10.9, f, .32, "mint", on)
        elif kind == "subwoofer":
            dot(m, 5.9, y0 + 1.6, f, .32, "mint", on)
        else:
            with m.at(0, 9.6 - (.35 if wall else 0), f, rx=90):         # шёлковый купол
                m.lathe([(1.55, -.15, trim), (1.42, .5, trim), (1.0, .42, cap), (.55, .95, cap)], 9, {"down": flat("rubber", 1), "up": flat(cap, 5.4)}, "dome")
            dot(m, 2.6, 1.95 + (.35 if not wall and not hung else -.1), f, .26, "mint", on)
    if wall:
        yy = dy + H / 2 + 1.5
        m.box((-2.2, yy - 2.2, -8), (2.2, yy + 2.2, -7.5), "graphite", "plate")
        m.box((-.9, yy - .9, -7.5), (.9, yy + .9, -8 + 1.1), "graphite", "arm")
    return m


def moving(a, kind, style):
    """Ходячая часть: та же воронка, начало — в центре динамика на доске, z — вперёд."""
    m = Mesh(a)
    r, mat, cap = WOOFER[kind][2], STYLE[style][3], STYLE[style][4]
    with m.at(0, 0, 0, rx=90):
        m.lathe([(r - .42, .42, paper(mat)), (r * .36, .04, cap), (r * .22, .5, cap)], 12, {"down": flat(mat, 1), "up": flat(cap, 5.2)}, "cone")
    return m
