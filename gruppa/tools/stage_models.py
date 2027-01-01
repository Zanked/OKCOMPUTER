"""Сцена 1.5: синтезатор, педали, свет, дым, искры, ферма, портастудия. Лицом к +z: оттуда на них смотрят."""
from models import *

KEYS, KEY_Y = 22, 14.9                                           # белых клавиш — три октавы и до; верх белой клавиши


def solid(mat, t):
    return lambda side, w, h: tone(mat, np.full((h, w), float(t)))


def lit(mat, on):
    """Лампочка: горит или тёмное стекло."""
    return lambda X, Y: tone(mat, np.full(X.shape, 5.4 if on else 1.3))


def lamp(m, x, y, z, r, mat, on, name="lamp", rx=0):
    with m.at(x, y, z, rx=rx):
        m.lathe([(r * 1.45, 0, "steel"), (r * 1.45, .25, "steel")], 8, {"down": flat("steel", 2), "up": flat("steel", 4.6)}, "bezel")
        m.lathe([(r, .25, (lambda i, w, h: tone(mat, np.full((h, w), 4.6 if on else 1.3)))), (r * .7, .7, mat)], 8, {"down": flat(mat, 1), "up": lit(mat, on)}, name + ("_lit" if on else ""))


def synth(a, color):
    """Синтезатор на стойке-иксе. Игрок стоит со стороны +z."""
    m = Mesh(a)
    shell, cheek, panel = {"cherry": ("cherry", "walnut", "graphite"), "mint": ("mint", "maple", "cream")}[color]
    W = KEYS / 2
    for z in (-2.3, 2.1):                                        # стойка
        for s in (-1, 1):
            m.tube((s * 7.6, .7, z), (-s * 7.6, 12.3, z), .42, "graphite")
    for s in (-1, 1):
        m.box((s * 7.6 - .5, 0, -4.4), (s * 7.6 + .5, .9, 4.2), "graphite", "foot")
        m.box((s * 7.6 - .6, 12.0, -3.6), (s * 7.6 + .6, 12.8, 3.4), "graphite", "arm")
        for z in (-4.5, 3.6):
            m.box((s * 7.6 - .65, -.0, z), (s * 7.6 + .65, 1.0, z + .8), "rubber", "tip")
    with m.at(0, 6.5, -2.9, rx=90):
        m.lathe([(.9, 0, "steel"), (.9, 5.6, "steel")], 8, {"down": flat("steel", 2), "up": flat("steel", 4.6)}, "hub")
    m.box((-W, 12.8, -3.8), (W, 14.3, 4.0), shell, "shell")
    for s in (-1, 1):                                             # деревянные щёки
        m.box((min(s * W, s * (W + 1)), 12.6, -4.0), (max(s * W, s * (W + 1)), 15.7, 4.2), lambda side, w, h: wood(cheek, w, h, 3.6, "x"), "cheek")

    def ivory(side, w, h):
        k = 4
        t = np.full((16 if side == "up" else 3, KEYS * k), 5.2)
        t[:, ::k] = 2.6                                           # щели между клавишами
        t[-1:] -= .8
        return tone("head", t) if side in ("up", "front") else tone("head", np.full((h, w), 3.4))
    m.box((-W, 14.3, 0), (W, KEY_Y, 4.1), ivory, "white")
    for o in range(3):
        for i, n in enumerate((0, 1, 3, 4, 5)):
            x = -W + o * 7 + n + 1
            m.box((x - .31, KEY_Y, 0), (x + .31, KEY_Y + .5, 2.5), lambda side, w, h: tone("graphite", np.full((h, w), {"up": 2.6, "front": 3.6}.get(side, 1.2))), "black")

    def pan(side, w, h):
        c = paint(panel, w, h, 3.3)
        if side == "up":
            c[1, 3:-3:1] = RAMP[shell][4]
            c[h - 2, 3:-3:1] = RAMP[shell][4]
        return c
    m.box((-W, 14.3, -3.8), (W, 15.5, 0), pan, "panel")
    for i, x in enumerate((-9.4, -7.9, -6.4, -4.9)):               # ручки, регистры, лампочки
        with m.at(x, 15.5, -1.9):
            m.lathe([(.55, 0, "graphite" if panel != "graphite" else "cream"), (.5, .7, "graphite" if panel != "graphite" else "cream")], 8, {"down": flat("graphite", 1), "up": flat("honey", 4.4)}, "knob")
    for i, t in enumerate((1.9, 2.5, 1.5, 2.1, 1.1, 1.8, .9)):
        x = -1.9 + i * .95
        m.box((x - .33, 15.5, -3.2), (x + .33, 15.75, -3.2 + t), ["walnut", "walnut", "head", "head", "graphite", "head", "head"][i] if panel != "graphite" else ["cherry", "cherry", "head", "head", "honey", "head", "head"][i], "drawbar")
    for x, c in ((6.6, "lamp"), (8.0, "honey"), (9.4, "mint")):
        lamp(m, x, 15.5, -1.9, .36, c, True)
    return m


def pedal(a, kind, on):
    """Педаль под ногу: скошенный корпус, кнопка, лампа, рисунок на крышке. У вау — качающаяся площадка."""
    m = Mesh(a)
    mat = {"echo": "sky", "wah": "cherry", "octave": "honey"}[kind]
    w, d = (3.0, 5.0) if kind == "wah" else (3.3, 4.4)
    lo, hi = (1.5, 1.9) if kind == "wah" else (1.7, 3.0)
    side = np.array([(d, .5), (d, lo), (-d, hi), (-d, .5)])        # вид сбоку: z вперёд — ниже

    ART = {"echo": [".#......#.", "#..#..#..#", "#.#....#.#", "#.#.##.#.#", "#.#....#.#", "#..#..#..#", ".#......#."],
           "octave": [".####.", "#....#", "#....#", ".####.", "#....#", "#....#", ".####."]}

    def top(w_, h_):
        c = paint(mat, w_, h_, 4.0)
        if kind in ART:
            g = ART[kind]
            for y, r in enumerate(g):
                for x, ch in enumerate(r):
                    if ch == "#":
                        c[h_ // 2 - 2 + y, (w_ - len(r)) // 2 + x] = RAMP["cream"][6]
        return c
    m.solid("case")
    L = lambda p, x: (x, p[1], p[0])
    n = 2 * PX
    fa, ta = paint(mat, int(d * n), 6, 3.0), top(int(w * 2 * n), int(2 * d * n))
    dark = paint(mat, 8, 8, 2.2, edge=False)
    r1, r2, r3 = a.add(fa), a.add(ta), a.add(dark)
    sd = lambda x, s: ([L(side[i], x) for i in ((2, 3, 0, 1) if s > 0 else (1, 0, 3, 2))])
    m.quad(sd(w, -1), Mesh.rect(r1)); m.quad(sd(-w, 1), Mesh.rect(r1))
    f, b, c, e = side[0], side[1], side[2], side[3]
    m.quad([L(c, -w), L(b, -w), L(b, w), L(c, w)], Mesh.rect(r2))                # крышка
    m.quad([L(b, -w), L(f, -w), L(f, w), L(b, w)], Mesh.rect(r3))                # перёд
    m.quad([L(c, w), L(e, w), L(e, -w), L(c, -w)], Mesh.rect(r3))                # зад
    m.quad([L(f, -w), L(e, -w), L(e, w), L(f, w)], Mesh.rect(r3))                # дно
    tilt = math.degrees(math.atan2(hi - lo, 2 * d))
    Y = lambda z: lo + (hi - lo) * (d - z) / (2 * d)
    for sx in (-1, 1):
        for z in (-d + .9, d - .9):
            m.box((sx * (w - .8) - .5, 0, z - .5), (sx * (w - .8) + .5, .5, z + .5), "rubber", "foot")
    if kind == "wah":
        def tread(s, w_, h_):
            c = paint("rubber", w_, h_, 3.0)
            if s == "up":
                c[::2] = RAMP["rubber"][5]
            return c
        with m.at(0, 2.6, 0, rx=9):
            m.box((-2.5, -.35, -4.3), (2.5, .45, 4.3), tread, "treadle")
        m.box((-1, 1.4, -.5), (1, 2.5, .5), "steel", "axle")
        lamp(m, w - .7, Y(-d + .6), -d + .6, .32, "lamp", on, rx=tilt)
    else:
        with m.at(0, Y(d - 1.9) - .05, d - 1.9, rx=tilt):
            m.lathe([(1.0, 0, "steel"), (1.0, .3, "steel"), (.7, .35, "steel"), (.62, .95, "steel")], 8, {"down": flat("steel", 2), "up": flat("steel", 5.2)}, "switch")
        for x in (-1.8, 1.8):
            with m.at(x, Y(-d + 1.4) - .05, -d + 1.4, rx=tilt):
                m.lathe([(.8, 0, "graphite"), (.7, .95, "graphite")], 8, {"down": flat("graphite", 1), "up": flat("cream", 4.8)}, "knob")
        lamp(m, 0, Y(-d + 1.4) - .02, -d + 1.4, .38, "lamp", on, rx=tilt)
    for s in (-1, 1):
        m.box((min(s * w, s * (w + .6)), 1.0, -.45), (max(s * w, s * (w + .6)), 1.8, .45), "steel", "jack")
    return m


def spot_base(a):
    """Крепление прожектора: стоит на полу или (перевёрнутым) висит под потолком. Ось головы — y=8."""
    m = Mesh(a)
    m.lathe([(2.6, 0, "graphite"), (2.6, .9, "graphite"), (1.2, 1.5, "graphite"), (1.1, 2.4, "graphite")], 10, {"down": flat("graphite", 1.5), "up": flat("graphite", 4)}, "base")
    return m


def spot_yoke(a):
    """Вилка: крутится вокруг y."""
    m = Mesh(a)
    m.box((-4.3, 2.3, -.8), (4.3, 3.1, .8), "graphite", "bar")
    for s in (-1, 1):
        m.box((min(s * 3.6, s * 4.3), 3.1, -.8), (max(s * 3.6, s * 4.3), 8.8, .8), "graphite", "fork")
        with m.at(s * (4.3 if s > 0 else 4.3), 8, 0, rz=-90 * s):
            m.lathe([(.9, 0, "honey"), (.8, .6, "honey")], 8, {"down": flat("honey", 2), "up": flat("honey", 4.6)}, "grip")
    return m


def spot_head(a):
    """Голова: центр в нуле, светит в +z. Линза белая, цвет ей даёт игра."""
    m = Mesh(a)
    with m.at(0, 0, -4.2, rx=90):
        m.lathe([(1.5, 0, "graphite"), (2.5, .9, "graphite"), (2.7, 4.6, "graphite"), (3.2, 7.2, "graphite"), (3.2, 7.8, "steel")], 10, {"down": flat("steel", 2.6), "up": flat("rubber", 1.4)}, "can")
        for y in (2.0, 3.2):
            m.lathe([(2.95, y, "graphite"), (2.95, y + .5, "graphite")], 10, {"down": flat("graphite", 2), "up": flat("graphite", 5)}, "fin")
    for s in (-1, 1):                                             # шторки
        with m.at(0, s * 3.0, 3.5, rx=-s * 24):
            m.box((-2.6, -.12, 0), (2.6, .12, 2.6), "graphite", "door")
        with m.at(s * 3.0, 0, 3.5, ry=s * 24):
            m.box((-.12, -2.0, 0), (.12, 2.0, 2.4), "graphite", "door")
    return m


def spot_lens(a, on):
    """Стекло отдельной деталью: его красит цвет луча."""
    m = Mesh(a)
    with m.at(0, 0, 3.45, rx=90):
        m.lathe([(2.7, 0, (lambda i, w, h: tone("head", np.full((h, w), 5.5 if on else 1)))), (2.1, .5, (lambda i, w, h: tone("head", np.full((h, w), 6. if on else 1.5)))), (1.0, .8, "head")], 10, {"down": flat("head", 3), "up": lambda X, Y: tone("head", np.full(X.shape, 6. if on else 2.))}, "lens" + ("_lit" if on else ""))
    return m


def fogger(a):
    """Дым-машина: ящик с соплом вперёд (+z)."""
    m = Mesh(a)

    def skin(side, w, h):
        c = paint("graphite", w, h, 3.4)
        if side in ("left", "right"):
            c[3:-3:2, 4:-4] = RAMP["graphite"][1]
        return c
    m.box((-4, .7, -5), (4, 6.4, 4), skin, "case")
    m.box((-4.2, .7, 2.6), (4.2, 6.6, 3.2), "mint", "band")
    with m.at(0, 3.8, 4, rx=90):
        m.lathe([(1.6, 0, "steel"), (1.3, 1.0, "steel"), (1.5, 1.7, "steel")], 10, {"down": flat("steel", 2), "up": flat("rubber", 1)}, "nozzle")
    for s in (-1, 1):
        m.box((s * 3.0 - .4, 6.4, -1.2), (s * 3.0 + .4, 7.7, -.4), "steel", "mount")
        for z in (-4.2, 3.0):
            m.box((s * 3.2 - .6, 0, z - .6), (s * 3.2 + .6, .7, z + .6), "rubber", "foot")
    m.box((-3.4, 7.5, -1.3), (3.4, 8.2, -.3), "rubber", "handle")
    lamp(m, 2.6, 6.4, 1.2, .4, "mint", True)
    with m.at(-2, 6.4, 1.2):
        m.lathe([(.9, 0, "cream"), (.8, .7, "cream")], 8, {"down": flat("cream", 2), "up": flat("cream", 5)}, "cap")
    return m


def sparker(a):
    """Фонтан искр: низкая тумба, сопло вверх."""
    m = Mesh(a)

    def skin(side, w, h):
        c = paint("graphite", w, h, 3.4)
        if side not in ("up", "down"):
            for x in range(w):                                     # жёлто-чёрная полоса
                for y in range(h - 4, h - 1):
                    c[y, x] = RAMP["honey"][5] if (x + y) // 2 % 2 else RAMP["graphite"][1]
        return c
    m.box((-3.8, .6, -3.8), (3.8, 4.6, 3.8), skin, "case")
    m.lathe([(2.4, 4.6, "steel"), (2.2, 5.2, "steel"), (1.3, 5.4, "steel"), (1.2, 6.4, "steel")], 10, {"down": flat("steel", 2), "up": flat("honey", 5)}, "nozzle")
    for s in (-1, 1):
        for z in (-3, 3):
            m.box((s * 3 - .6, 0, z - .6), (s * 3 + .6, .6, z + .6), "rubber", "foot")
        m.box((min(s * 3.8, s * 4.4), 2.6, -1.4), (max(s * 3.8, s * 4.4), 3.4, 1.4), "steel", "grip")
    lamp(m, 2.9, 4.6, 2.9, .34, "honey", True)
    return m


def truss(a):
    """Ферма вдоль y: четыре трубы и раскосы."""
    m = Mesh(a)
    R = 5.2
    for x in (-R, R):
        for z in (-R, R):
            m.tube((x, 0, z), (x, 16, z), .75, "steel", 6, "chord")
    for i, (p, q) in enumerate((((-R, -R), (R, -R)), ((R, -R), (R, R)), ((R, R), (-R, R)), ((-R, R), (-R, -R)))):
        for k in range(2):
            b, c = (p, q) if (i + k) % 2 else (q, p)
            m.tube((b[0], .6 + 8 * k, b[1]), (c[0], 7.4 + 8 * k, c[1]), .42, "steel", 4, "brace")
    for y in (.55, 15.45):
        for p, q in (((-R, -R), (R, -R)), ((R, -R), (R, R)), ((R, R), (-R, R)), ((-R, R), (-R, -R))):
            m.tube((p[0], y, p[1]), (q[0], y, q[1]), .5, "steel", 4, "ring")
    return m


PADS = ((-.4, "cherry"), (1.3, "sky"), (3.0, "honey"), (4.7, "sakura"), (6.4, "mint"))      # гитара, бас, барабаны, голос, клавиши


def studio(a):
    """Портастудия: наклонный пульт, слева кассета, справа пять дорожек и красная кнопка. Верх наклонён к +z."""
    m = Mesh(a)
    m.box((-7.6, .6, -5), (7.6, 2.6, 5), lambda s, w, h: paint("cream", w, h, {"up": 4.2, "down": 2.2}.get(s, 3.5)), "case")
    for s in (-1, 1):
        m.box((min(s * 7.6, s * 8), .4, -5.2), (max(s * 7.6, s * 8), 4.6, 5.2), lambda side, w, h: wood("walnut", w, h, 3.6, "x"), "cheek")
        for z in (-4, 4):
            m.box((s * 6.6 - .6, 0, z - .6), (s * 6.6 + .6, .6, z + .6), "rubber", "foot")
    with m.at(0, 3.05, 0, rx=11):
        def desk(side, w, h):
            c = paint("graphite", w, h, 3.2)
            if side == "up":
                for x0, mat in PADS:                                 # полоски дорожек
                    x = int((x0 + 7.5) * PX)
                    c[3:9, x] = RAMP["graphite"][1]
                    c[2, x - 1:x + 2] = RAMP[mat][4]
            return c
        m.box((-7.55, -.9, -4.8), (7.55, .6, 4.9), desk, "desk")

        def tape(side, w, h):
            c = paint("honey", w, h, 4.4)
            if side == "up":
                c[1:-1, 1:-1] = RAMP["cream"][5]
                c[2, 2:-2] = RAMP["cherry"][3]
                c[h // 2 - 1:h // 2 + 2, 2:-2] = RAMP["graphite"][2]
                for x in (3, w - 5):
                    c[h // 2 - 1:h // 2 + 2, x:x + 2] = RAMP["head"][6]
            return c
        m.box((-6.9, .6, -4.0), (-2.0, 1.0, 1.0), "steel", "deck")
        m.box((-6.4, 1.0, -3.6), (-2.5, 1.4, .4), tape, "tape")
        for i, (x, mat) in enumerate(PADS):
            m.box((x - .62, .6, 1.2), (x + .62, .95, 2.6), lambda s, w, h, mat=mat: tone(mat, np.full((h, w), {"up": 2.4}.get(s, 1.6))), "pad")
            m.box((x - .5, .6, -2.6 + i % 3 * .9), (x + .5, 1.1, -1.9 + i % 3 * .9), "head", "fader")
        with m.at(-4.45, .6, 2.9):
            m.lathe([(1.25, 0, "steel"), (1.25, .3, "steel")], 10, {"down": flat("steel", 2), "up": flat("steel", 4.4)}, "rim")
            m.lathe([(.95, .3, "lamp"), (.9, .8, "lamp")], 10, {"down": flat("lamp", 1), "up": flat("lamp", 3.4)}, "rec")
    return m


def phone(a):
    """Телефон с фонариком — у зрителя в руке, экран к себе (+z), огонёк назад."""
    m = Mesh(a)
    m.box((-.7, 0, -.2), (.7, 2.6, .2), "graphite", "body")
    m.box((-.55, .25, .2), (.55, 2.35, .28), solid("sky", 5.5), "screen_lit")
    m.box((-.3, 1.9, -.3), (.3, 2.4, -.2), solid("head", 6), "torch_lit")
    return m


# ================================================================ версия 2.2: крепления и новые приборы
def spot_wall(a):
    """Кронштейн прожектора сбоку: плита к опоре (-z), рука вперёд, вниз — шарнир вилки."""
    m = Mesh(a)
    m.box((-2.6, 10.4, -8), (2.6, 15.8, -7.1), "graphite", "plate")
    m.box((-.95, 13.9, -7.1), (.95, 15.4, 1.2), "graphite", "arm")
    m.tube((0, 11.2, -7.3), (0, 14.2, -2.6), .5, "graphite", 6, "brace")
    m.lathe([(1.1, 13.55, "graphite"), (1.25, 14.0, "graphite")], 10, {"down": flat("graphite", 2), "up": flat("graphite", 4)}, "pivot")
    for s in (-1, 1):
        with m.at(s * 1.8, 14.9, -7.1, rx=90):
            m.lathe([(.45, 0, "honey"), (.4, .35, "honey")], 6, {"down": flat("honey", 2), "up": flat("honey", 5)}, "bolt")
    return m


def spot_clamp(a):
    """Струбцина: y — к ферме, начало — на грани блока; перекладина вдоль z обнимает две трубы."""
    m = Mesh(a)
    m.lathe([(2.3, -.1, "graphite"), (2.3, .5, "graphite"), (1.5, .55, "graphite"), (1.5, 1.0, "graphite")], 10, {"down": flat("graphite", 2), "up": flat("graphite", 4)}, "hub")
    m.box((-.85, .35, -6.9), (.85, 1.6, 6.9), "graphite", "bar")
    for s in (-1, 1):
        lo, hi = sorted((s * 6.15, s * 6.95))
        m.box((-1.05, 1.0, lo), (1.05, 4.5, hi), "steel", "jaw")
        lo, hi = sorted((s * 4.5, s * 6.95))
        m.box((-1.05, 3.75, lo), (1.05, 4.5, hi), "steel", "lip")
        with m.at(0, 2.8, s * 6.95, rx=90 * s):
            m.lathe([(.35, 0, "honey"), (.35, .6, "honey"), (.8, .65, "honey"), (.75, 1.1, "honey")], 6, {"down": flat("honey", 2), "up": flat("honey", 5)}, "screw")
    return m


def laser(a):
    """Лазер: плоский ящик со светящейся щелью вперёд."""
    m = Mesh(a)
    m.box((-1.6, 0, -1.6), (1.6, 1.0, 1.6), "graphite", "foot")
    m.box((-.7, 1.0, -.7), (.7, 2.2, .7), "steel", "post")

    def skin(side, w, h):
        c = paint("graphite", w, h, 3.4)
        if side == "up":
            c[3:-3:2, 4:-4] = RAMP["graphite"][1]
        return c
    m.box((-4.6, 2.2, -4.2), (4.6, 6.2, 3.6), skin, "case")
    m.box((-4.8, 2.0, 2.6), (4.8, 6.4, 3.2), "sky", "band")
    m.box((-3.4, 3.7, 3.6), (3.4, 4.7, 3.9), lambda s, w, h: tone("mint", np.full((h, w), 5.6)), "slit_lit")
    for s in (-1, 1):
        m.box((s * 4.6 - (.5 if s < 0 else 0), 3.4, -1.2), (s * 4.6 + (.5 if s > 0 else 0), 5.0, .6), "steel", "grip")
    return m


def confetti(a):
    """Пушка конфетти: полосатый ствол на лафете, смотрит вверх-вперёд."""
    m = Mesh(a)
    m.box((-3.8, 0, -4.2), (3.8, 1.2, 4.2), "walnut", "base")
    for s in (-1, 1):
        m.box((min(s * 2.9, s * 3.7), 1.2, -1.8), (max(s * 2.9, s * 3.7), 6.0, 1.8), "walnut", "cheek")
        with m.at(s * 3.7, 5.0, 0, rz=-90 * s):
            m.lathe([(.8, 0, "honey"), (.7, .6, "honey")], 8, {"down": flat("honey", 2), "up": flat("honey", 5)}, "hub")

    def stripe(i, w, h):
        return tone("cherry" if i % 2 else "cream", 3.6 + .8 * noise(5, 4, w, h, i * 5) + .5 * np.linspace(1, -1, h)[:, None])
    with m.at(0, 5.0, 0, rx=28):
        m.lathe([(1.6, -3.0, "honey"), (2.6, -2.4, stripe), (2.5, 6.0, "honey"), (3.0, 6.1, "honey"), (3.0, 7.0, "honey"), (2.4, 7.0, "graphite"), (2.2, 3.5, "graphite")], 12, {"down": flat("honey", 3), "up": flat("rubber", 1)}, "barrel")
    return m


def flamer(a):
    """Огнемёт сцены: низкий ящик, сетка и горелка."""
    m = Mesh(a)

    def skin(side, w, h):
        c = paint("graphite", w, h, 3.4)
        if side not in ("up", "down"):
            for x in range(w):
                for y in range(h - 4, h - 1):
                    c[y, x] = RAMP["lamp"][4] if (x + y) // 2 % 2 else RAMP["graphite"][1]
        return c
    m.box((-4.4, .6, -4.4), (4.4, 5.2, 4.4), skin, "case")
    m.lathe([(3.2, 5.2, "steel"), (3.0, 6.2, "steel"), (2.5, 6.2, "graphite"), (2.3, 5.4, "graphite")], 12, {"down": flat("steel", 2), "up": flat("lamp", 2.2)}, "bowl")
    m.lathe([(.9, 5.3, "brass"), (.6, 7.0, "brass")], 8, {"down": flat("brass", 2), "up": flat("rubber", 1)}, "jet")
    for i in range(3):
        t = i * 2.094
        m.tube((math.sin(t) * 2.7, 6.0, math.cos(t) * 2.7), (math.sin(t) * 1.0, 7.6, math.cos(t) * 1.0), .22, "steel", 4, "guard")
    for s in (-1, 1):
        for z in (-3.4, 3.4):
            m.box((s * 3.4 - .7, 0, z - .7), (s * 3.4 + .7, .6, z + .7), "rubber", "foot")
    lamp(m, 3.4, 5.2, 3.4, .36, "lamp", True)
    return m


def led(a):
    """Светодиодная панель: тонкая, в полный блок, лицом к +z. Огни на ней рисует игра."""
    m = Mesh(a)

    def face(side, w, h):
        c = paint("graphite", w, h, 2.0 if side == "front" else 3.2, edge=side != "front")
        if side == "front":
            c[::4] = c[:, ::4] = RAMP["graphite"][0]
            for y in range(2, h, 4):
                c[y, 2::4] = RAMP["graphite"][3]
        return c
    m.box((-8, 0, -8), (8, 16, -5.5), face, "panel")
    return m


PROGS = ("cherry", "honey", "mint", "sky", "sakura", "plum", "cream", "lamp")


def console(a):
    """Световой пульт: наклонная панель, фейдеры, цветные кнопки, экранчик и лампа на гибкой шейке. Оператор стоит со стороны +z."""
    m = Mesh(a)
    for s in (-1, 1):
        m.tube((s * 5.6, 0, 3.6), (s * 5.2, 8.6, 1.6), .5, "graphite", 6, "leg")
        m.tube((s * 5.6, 0, -4.6), (s * 5.2, 8.6, -2.4), .5, "graphite", 6, "leg")
        m.tube((s * 5.45, 2.2, 3.1), (s * 5.45, 2.2, -4.0), .3, "graphite", 4, "bar")
    with m.at(0, 9.8, 0, rx=16):
        def top(side, w, h):
            c = paint("graphite", w, h, 3.2)
            if side == "up":
                for i in range(8):                                    # прорези фейдеров
                    x = int((1.5 + i * 1.62) * PX)
                    c[3:10, x] = RAMP["graphite"][0]
            return c
        m.box((-7.4, -1.1, -4.8), (7.4, .9, 4.8), top, "desk")
        for s in (-1, 1):
            m.box((min(s * 7.4, s * 8), -1.4, -5.1), (max(s * 7.4, s * 8), 1.5, 5.1), lambda side, w, h: wood("walnut", w, h, 3.5, "x"), "cheek")
        for i in range(8):
            x = -7.4 + 1.75 + i * 1.62 - .25
            m.box((x - .5, .9, -3.0 + (i * 5 % 4) * .8), (x + .5, 1.5, -2.2 + (i * 5 % 4) * .8), "cream", "fader")
            m.box((x - .6, .9, 1.9), (x + .6, 1.35, 3.1), lambda s, w, h, c=PROGS[i]: tone(c, np.full((h, w), {"up": 5.0}.get(s, 3.0))), "pad_lit")
    m.tube((-6.2, 11.4, -4.4), (-6.0, 15.2, -3.4), .22, "steel", 5, "neck")
    m.tube((-6.0, 15.1, -3.5), (-4.6, 15.9, -1.2), .22, "steel", 5, "neck")
    with m.at(-4.4, 15.8, -.9, rx=24):
        m.lathe([(1.0, -.9, "honey"), (.5, .3, "honey")], 8, {"down": flat("lamp", 6), "up": flat("honey", 5)}, "shade_lit")
    return m
