"""Колонки 2.3: большая, сабвуфер и полочная. Лицом к +z. Диффузор — отдельная деталь: под музыку он ходит вперёд."""
from stage_models import *

# вид: ширина, высота, глубина корпуса; басовик (x, y, радиус)
SPEAKER = {"speaker": (11.6, 16, 11), "subwoofer": (15.6, 16, 13), "speaker_small": (8.4, 12.4, 7.6)}
WOOFER = {"speaker": (0, 5.9, 4.3), "subwoofer": (0, 7.9, 6.0), "speaker_small": (0, 4.75, 2.75)}
#          корпус     перед       кант     диффузор  пуговка
STYLE = {"cream": ("cream", "cloth", "brass", "ivory", "brass"), "graphite": ("graphite", "ebony", "steel", "graphite", "silver"), "walnut": ("walnut", "ivory", "brass", "graphite", "gold"),
         "cherry": ("cherry", "ivory", "gold", "graphite", "gold"), "mint": ("mint", "ivory", "gold", "graphite", "gold")}


def shell_tex(mat):
    """Обивка в крупинку, а у орехового корпуса — дерево."""
    def f(side, w, h):
        if mat == "walnut":
            return wood("walnut", w, h, {"up": 4.0, "down": 2.4}.get(side, 3.4), "x" if side in ("up", "down") else "y")
        Y, X = np.mgrid[0:h, 0:w]
        t = 3.4 + .8 * noise(71, 2, w, h, w) + .8 * noise(72, 8, w, h) + {"up": .7, "down": -.8}.get(side, 0)
        if side not in ("up", "down"):
            t = t + .9 * (Y == 0) - .8 * (Y == h - 1)
        return tone(mat, t)
    return f


def face_z(kind):
    return SPEAKER[kind][2] / 2


def driver(m, x, y, z, r, rim, n=14):
    """Корзина и резиновый подвес динамика: кольцо с впадиной, в ней живёт диффузор."""
    with m.at(x, y, z, rx=90):
        m.lathe([(r + .95, -.35, rim), (r + .95, .3, rim), (r + .55, .5, rim), (r + .3, .5, "rubber"), (r + .05, .75, "rubber"), (r - .35, .55, "rubber"), (r - .6, .1, "rubber")], n,
                {"down": flat("rubber", 1), "up": flat("rubber", 1)}, "basket")


def cone(m, r, mat, cap, n=14):
    """Диффузор с пуговкой: y — вперёд, 0 — на уровне передней стенки."""
    def paper(i, w, h):
        Y, X = np.mgrid[0:h, 0:w]
        return tone(mat, 3.6 - 1.5 * (Y + .5) / h * (1 if mat != "graphite" else -.5) + .25 * (i % 2) - .5 * (Y % 3 == 1))
    c = r * .36
    m.lathe([(r - .45, -.1, mat), (r - .45, .42, paper), (c, -.0 + .12, cap), (c * .9, .55, cap), (c * .5, .85, cap)], n, {"down": flat(mat, 1), "up": flat(cap, 5)}, "cone")


def horn(m, x, y, z, w, h, mat, rim):
    """Рупор пищалки: прямоугольный раструб, внутри темно."""
    with m.at(x, y, z, rx=90):
        k = w / h
        m.m = m.m @ np.diag([k, 1, 1, 1])
        s = h / 2 * math.sqrt(2)
        m.lathe([(s + .75, -.3, rim), (s + .75, .75, rim), (s + .2, .95, mat), (s * .66, .3, mat), (s * .42, .06, mat)], 4, {"down": flat(mat, 1), "up": flat("rubber", .8)}, "horn", .5)


def note_badge(m, x, y, z, mat):
    """Латунная табличка с ноткой."""
    ART = ["..##", "..##", "..#.", "..#.", "###.", "##.."]

    def f(side, w, h):
        c = paint(mat, w, h, 4.4, edge=False)
        return c
    m.box((x - 1.1, y - .55, z), (x + 1.1, y + .55, z + .22), f, "badge")


def cabinet(m, kind, style, feet=True):
    """Корпус: рама вокруг утопленной лицевой доски, собрана из брусков без щелей и пересечений."""
    W, H, D = SPEAKER[kind]
    body, front, trim, _, _ = STYLE[style]
    t = shell_tex(body)
    w, z0, z1 = W / 2, -D / 2, D / 2
    b = .8 if kind != "speaker_small" else .7                            # толщина рамы
    y0 = .7 if feet else 0
    y1 = H if kind != "speaker_small" else H - .4
    m.box((-w, y0, z0), (w, y1, z1 - .8), t, "case")
    m.box((-w, y0, z1 - .8), (w, y0 + b, z1 + .25), t, "frame")
    m.box((-w, y1 - b, z1 - .8), (w, y1, z1 + .25), t, "frame")
    for s in (-1, 1):
        m.box((min(s * w, s * (w - b)), y0 + b, z1 - .8), (max(s * w, s * (w - b)), y1 - b, z1 + .25), t, "frame")

    def board(side, W_, H_):
        Y, X = np.mgrid[0:H_, 0:W_]
        q = 3.2 + .6 * noise(75, 8, W_, H_) - 1.2 * (Y == 0) - .5 * (X == 0)
        if front == "cloth":
            q = q + .8 * ((X + Y) % 2) - .4
        return tone(front, q)
    m.box((-w + b, y0 + b, z1 - .85), (w - b, y1 - b, z1 - .25), board, "board")
    if feet:
        for s in (-1, 1):
            for z in (z0 + 1.3, z1 - 1.5):
                m.box((s * (w - 1.3) - .7, 0, z - .7), (s * (w - 1.3) + .7, .7, z + .7), "rubber", "foot")
    return w, y0, y1, z0, z1, b


def corners(m, w, y0, y1, z0, z1, trim, s0=1.5):
    for s in (-1, 1):
        for y in (y0 - .12, y1 - s0 + .12):
            for z in (z0 - .12, z1 + .37 - s0):
                m.box((min(s * (w - s0 + .12), s * (w + .12)), y, z), (max(s * (w - s0 + .12), s * (w + .12)), y + s0, z + s0), trim, "corner")


def speaker(a, kind, style, on, wall=False, hung=False):
    """Колонка. wall — висит на стене (она за спиной, z=-8): корпус придвинут к ней на кронштейне."""
    m = Mesh(a)
    W, H, D = SPEAKER[kind]
    body, front, trim, paper, cap = STYLE[style]
    dz, dy = (-8 + 1.1 + D / 2, 1.6 if kind == "speaker_small" else 0) if wall else (0, 0)
    with m.at(0, dy, dz):
        w, y0, y1, z0, z1, b = cabinet(m, kind, style, not wall and not hung)
        f = z1 - .25
        x, y, r = WOOFER[kind]
        y += 0 if not wall else -.35
        driver(m, x, y, f, r, trim)
        with m.at(x, y, f, rx=90):
            cone(m, r, paper, cap)
        if kind == "speaker":
            corners(m, w, y0, y1, z0, z1, trim)
            horn(m, 0, 13.0 + (0 if not wall else -.3), f, 6.6, 2.5, body if style != "cream" else "walnut", trim)
            lamp(m, 4.0, 15.15 - 4.2, f, .26, "mint", on, rx=90)
            for s in (-1, 1):                                            # ручки по бокам
                m.box((min(s * w, s * (w + .25)), 8.2, -1.9), (max(s * w, s * (w + .25)), 10.6, 1.9), "rubber", "cup")
                m.box((min(s * (w + .25), s * (w + .7)), 9.1, -1.5), (max(s * (w + .25), s * (w + .7)), 9.8, 1.5), trim, "grip")
        elif kind == "subwoofer":
            corners(m, w, y0, y1, z0, z1, trim, 1.9)
            for s in (-1, 1):                                            # фазоинверторы
                for yy in (2.65, 13.2):
                    with m.at(s * 5.95, yy, f, rx=90):
                        m.lathe([(1.0, -.2, trim), (1.0, .5, trim), (.72, .5, "rubber"), (.6, .05, "rubber")], 8, {"down": flat("rubber", 1), "up": flat("rubber", .4)}, "port")
                m.box((min(s * w, s * (w + .22)), 6.6, -2.2), (max(s * w, s * (w + .22)), 9.6, 2.2), "rubber", "cup")
                m.box((min(s * (w + .22), s * (w + .6)), 7.7, -1.8), (max(s * (w + .22), s * (w + .6)), 8.5, 1.8), trim, "grip")
            lamp(m, 0, .7 + b / 2, z1 + .2, .22, "mint", on, rx=90)
        else:
            with m.at(0, 9.55 + (0 if not wall else -.35), f, rx=90):    # шёлковый купол
                m.lathe([(1.75, -.3, trim), (1.75, .25, trim), (1.35, .4, "rubber"), (1.0, .3, cap), (.85, .75, cap), (.45, 1.0, cap)], 12, {"down": flat("rubber", 1), "up": flat(cap, 5.4)}, "dome")
            lamp(m, 2.75, 1.95 - (0 if not wall else .5), f, .22, "mint", on, rx=90)
        # сзади: клеммы
        m.box((-1.6, 3, z0 - .2), (1.6, 5.4, z0), "rubber", "terminal")
        for s, c in ((-1, "cherry"), (1, "graphite")):
            m.box((s * .7 - .3, 3.9, z0 - .55), (s * .7 + .3, 4.5, z0 - .2), c, "plug")
    if wall:
        back = -8 + 1.1
        yy = dy + H / 2 + 1.5
        m.box((-2.2, yy - 2.2, -8), (2.2, yy + 2.2, -7.5), "graphite", "plate")
        m.box((-.9, yy - .9, -7.5), (.9, yy + .9, back), "graphite", "arm")
    return m


def moving(a, kind, style):
    """Ходячая часть: та же воронка, что и в корпусе, начало — в центре динамика на лицевой доске, z — вперёд."""
    m = Mesh(a)
    with m.at(0, 0, 0, rx=90):
        cone(m, WOOFER[kind][2], STYLE[style][3], STYLE[style][4])
    return m
