"""Оркестр 2.0: смычковые, духовые, рояль, пианино, арфа, литавры, ударные, пульт дирижёра.
Ручные инструменты: y вдоль, z к зрителю, как у гитар. Большие: музыкант сидит со стороны +z и смотрит в -z."""
from stage_models import *


def pipe(m, pts, r, mat="brass", n=6, name="pipe"):
    """Труба по точкам; концы кусков заходят друг в друга, поэтому щелей на сгибах нет."""
    pts = [np.array(p, float) for p in pts]
    for i, (a, b) in enumerate(zip(pts, pts[1:])):
        d = (b - a) / (np.linalg.norm(b - a) + 1e-9)
        ra = r[i] if isinstance(r, (list, tuple)) else r
        m.tube(a - d * ra * .35 * (i > 0), b + d * ra * .35 * (i < len(pts) - 2), ra, mat, n, name)


def turn(m, prof, mat, n=10, lo=2.0, hi=4.6, name="turn", inner=None):
    m.lathe([(r, y, mat) for r, y in prof], n, {"down": flat(mat, lo), "up": flat(inner or mat, 1.2 if inner else hi)}, name)


def arc(cx, cy, r, a0, a1, n, z=0.0, plane="xy"):
    out = []
    for i in range(n + 1):
        t = math.radians(a0 + (a1 - a0) * i / n)
        u, v = cx + r * math.cos(t), cy + r * math.sin(t)
        out.append((u, v, z) if plane == "xy" else (z, v, u) if plane == "zy" else (u, z, v))
    return out


# ================================================================= смычковые
FID = P("0,-7.2 2.6,-7.1 4.3,-6 4.7,-4 4,-2.2 2.9,-1 2.7,.6 3.3,1.8 3.9,3.2 3.6,5 2.1,6 0,6.2 -2.1,6 -3.6,5 -3.9,3.2 -3.3,1.8 -2.7,.6 -2.9,-1 -4,-2.2 -4.7,-4 -4.3,-6 -2.6,-7.1")


def fiddle(a, mat, dark, thick=1.0, spike=0.0, chin=True):
    """Скрипка, виолончель, контрабас: одна порода, разная толщина; spike — шпиль снизу."""
    m = Mesh(a)

    def front(X, Y):
        h, w = X.shape
        d, li = sdf(FID, X, Y)
        t = 3.7 + .7 * noise(3, 16, w, h) + .5 * noise(4, 4, w, h) + np.where(d < .75, 1.1 * li, 0)
        c = tone(mat, t)
        k = np.round(np.clip((1.9 - d) / 1.5, 0, 1) * 3)[..., None] / 3
        c = c * (1 - k * .75) + tone(dark, 2.8 + li * .6) * k * .75
        line = (d > .62) & (d < .9)
        c[line] = tone(dark, np.full(X.shape, 1.6))[line]
        for s in (-1, 1):                                            # эфы
            f = (abs(X * s - 1.9 - .22 * (Y + 2.3)) < .28) & (abs(Y + 2.2) < 1.7) | (np.hypot(X * s - 1.55, Y + .3) < .42) | (np.hypot(X * s - 2.25, Y + 4.1) < .42)
            c[f] = RAMP["graphite"][1]
        return c
    m.slab(FID, -thick, thick, front, body_paint(FID, mat, dark), dark, .32, "body")
    m.box((-.62, 5.0, thick - .2), (.62, 16.6, thick + .55), lambda s, w, h: wood("maple", w, h, 3.3), "neck")
    m.box((-.74, -.2, thick + .55), (.74, 16.2, thick + 1.0), lambda s, w, h: tone("graphite", np.full((h, w), {"front": 2.5, "up": 3.4}.get(s, 1.5))), "board")
    m.box((-.8, 16.2, thick + .2), (.8, 16.6, thick + 1.2), "head", "nut")
    m.box((-.66, 16.6, thick - .7), (.66, 19.4, thick + .5), lambda s, w, h: wood("maple", w, h, 3.0), "pegbox")
    with m.at(-.85, 19.9, thick - .25, rz=-90):                       # завиток
        turn(m, [(.95, 0), (1.05, .35), (1.05, 1.35), (.95, 1.7)], "maple", 8, name="scroll")
    for i in range(4):
        s = 1 if i % 2 else -1
        m.box((min(0, s * 2.0), 17.1 + i * .55, thick - .25), (max(0, s * 2.0), 17.4 + i * .55, thick + .05), "graphite", "peg")
    m.box((-1.35, -2.4, thick - .05), (1.35, -2.0, thick + 1.15), lambda s, w, h: wood("maple", w, h, 4.2), "bridge")
    m.slab(P("-.55,-6.9 .55,-6.9 1.0,-3.5 -1.0,-3.5"), thick + .25, thick + .75, flat("graphite", 2.4), flat("graphite", 1), "graphite", 0, "tail")
    for i in range(4):
        x0, x1 = (i - 1.5) * .28, (i - 1.5) * .5
        m.tube((x0, 16.3, thick + 1.18), (x1, -2.2, thick + 1.22), .045, "steel", 3, "string")
        m.tube((x1, -2.2, thick + 1.22), (x1 * .7, -3.7, thick + .8), .045, "steel", 3, "string")
    if chin:
        with m.at(-2.0, -6.0, thick):
            m.box((-1.3, -.9, 0), (1.1, .9, .55), "graphite", "chin")
    if spike:
        m.tube((0, -7.0, 0), (0, -7.0 - spike, 0), .22, "steel", 6, "spike")
        turn2 = P("-.7,-7.6 .7,-7.6 .5,-6.9 -.5,-6.9")
        m.slab(turn2, -.5, .5, flat("graphite", 2.5), flat("graphite", 1.5), "graphite", 0, "button")
    return m


def bow(a):
    """Смычок: y вдоль, волос со стороны +z, начало — где его держат."""
    m = Mesh(a)
    m.tube((0, -1.2, 0), (0, 21, .25), .2, "walnut", 4, "stick")
    m.box((-.1, .4, .62), (.1, 20.2, .78), "head", "hair")
    m.box((-.24, -.4, .1), (.24, 1.2, .9), "graphite", "frog")
    m.box((-.2, 20.0, .1), (.2, 20.9, .85), "walnut", "tip")
    m.box((-.26, -1.6, -.24), (.26, -1.1, .24), "steel", "screw")
    return m


# ================================================================= деревянные: начало — мундштук, тело вниз (-y)
def keys_on(m, ys, r, x=0, mat="steel", size=.34):
    for i, y in enumerate(ys):
        with m.at(x + (.18 if i % 3 == 2 else 0), y, r - .05, rx=90):
            m.lathe([(size, 0, mat), (size * .85, .28, mat)], 6, {"down": flat(mat, 2), "up": flat(mat, 5.4)}, "key")


def flute(a):
    """Флейта: y вдоль, начало — у губ; длинный конец в -y."""
    m = Mesh(a)
    turn(m, [(.42, -18.2), (.42, 2.6)], "steel", 8, name="tube")
    for y in (-18.3, -14.2, -3.4, 2.4):
        turn(m, [(.52, y), (.52, y + .5)], "steel", 8, 2.5, 5.2, "ring")
    m.box((-.62, -.75, .18), (.62, .75, .6), "honey", "lip")
    keys_on(m, [-4.6 - i * .95 for i in range(9)], .44)
    m.tube((.5, -14.0, .2), (.5, -4.4, .2), .1, "steel", 4, "rod")
    keys_on(m, (-15.2, -16.2, -17.2), .44)
    return m


def reed(a, kind):
    """Гобой и кларнет: чёрное или красное дерево, серебро, раструб вниз."""
    m = Mesh(a)
    wd = "graphite" if kind == "clarinet" else "rosewood"
    if kind == "clarinet":
        turn(m, [(.55, -2.4), (.5, -.9), (.22, 0)], "rubber", 8, name="mouth")
        prof = [(1.5, -20.4), (1.35, -20.0), (.78, -17.8), (.66, -16.6), (.62, -2.3)]
    else:
        m.tube((0, -2.0, 0), (0, 0, 0), .13, "honey", 4, "reed")
        prof = [(1.05, -18.6), (1.1, -18.0), (.66, -16.6), (.62, -15.6), (.42, -2.0)]
    m.lathe([(r, y, lambda i, w, h: wood(wd, w, h, 3.3)) for r, y in prof], 8, {"down": flat("rubber", 1), "up": flat(wd, 4)}, "body")
    for y in ((-4.2, -10.4, -16.4) if kind == "clarinet" else (-2.3, -9.6, -15.4)):
        turn(m, [(.78, y - .25), (.78, y + .25)], "steel", 8, 2.5, 5.2, "ring")
    keys_on(m, [-5.4 - i * 1.05 for i in range(4)] + [-11.6 - i * 1.05 for i in range(4)], .62)
    m.tube((.62, -15.4, .35), (.62, -4.8, .35), .1, "steel", 4, "rod")
    return m


def bassoon(a):
    """Фагот: два ствола рядом, сверху тонкая загнутая трубка. Начало — у трости."""
    m = Mesh(a)
    for x, lo, hi in ((0, -17, 3.2), (1.5, -17, 9.5)):
        m.lathe([(.86 if x else .78, lo, lambda i, w, h: wood("cherry", w, h, 2.8)), (.72, hi, "cherry")], 8, {"down": flat("rosewood", 1.5), "up": flat("rubber", 1)}, "stem")
    m.box((-1.0, -19.2, -1.0), (2.5, -16.6, 1.0), lambda s, w, h: wood("cherry", w, h, 2.6), "boot")
    m.box((-1.1, -19.6, -1.1), (2.6, -19.0, 1.1), "steel", "cap")
    for x, y in ((0, 3.0), (1.5, 9.3), (1.5, 2.0), (0, -4.5), (1.5, -4.5)):
        with m.at(x, y, 0):
            turn(m, [(.92, -.2), (.92, .35)], "steel", 8, 2.5, 5.2, "ring")
    pipe(m, [(0, 3.2, 0), (-.2, 5.2, .2), (-1.0, 6.6, .9), (-2.6, 6.9, 2.0), (-4.0, 6.0, 3.0)], [.3, .26, .22, .18], "steel", 5)
    m.tube((-4.0, 6.0, 3.0), (-4.9, 5.2, 3.7), .16, "honey", 4, "reed")
    keys_on(m, [1.0 - i * 1.5 for i in range(4)] + [-6.5 - i * 1.5 for i in range(6)], .8)
    keys_on(m, [6.5 - i * 1.8 for i in range(4)] + [-7.3 - i * 2 for i in range(4)], .8, 1.5)
    return m


def sax(a):
    """Саксофон: эска, конус вниз, колено и раструб вверх-вперёд (+z). Начало — мундштук."""
    m = Mesh(a)
    m.tube((0, .2, 1.4), (0, 0, -.9), .34, "rubber", 6, "mouth")
    pipe(m, [(0, 0, -.8), (0, .1, -2.4), (0, -.5, -3.7), (0, -2.0, -4.3)], [.34, .4, .48], "brass")
    body = [(0, -2.0, -4.3), (0, -7, -4.5), (0, -12, -4.9), (0, -15, -5.2)]
    pipe(m, body, [.62, .86, 1.08], "brass", 8)
    pipe(m, [(0, -14.9, -5.2), (0, -17.0, -5.9), (0, -17.9, -7.7), (0, -17.0, -9.5), (0, -15.0, -10.2)], [1.2, 1.3, 1.35, 1.4], "brass", 8, "bend")
    with m.at(0, -15.2, -10.1, rx=-12):
        m.lathe([(1.45, 0, "brass"), (1.7, 3.2, "brass"), (2.4, 5.6, "brass"), (3.1, 6.6, "honey"), (2.7, 6.3, "honey")], 10, {"down": flat("brass", 2), "up": flat("walnut", 1.4)}, "bell")
    for i in range(7):
        y = -4.4 - i * 1.5
        with m.at(0, y, -5.1 + (y + 4) * .06, rx=-90):
            m.lathe([(.5 + i * .03, 0, "honey"), (.45 + i * .03, .4, "head")], 8, {"down": flat("brass", 2), "up": flat("head", 5)}, "key")
    m.tube((.9, -14, -5.1), (.8, -3.4, -4.4), .13, "honey", 4, "rod")
    for y in (-8.5, -12.0):
        with m.at(.9, y, -4.8, rz=-90):
            turn(m, [(.8, 0), (.75, .5)], "brass", 8, name="pad")
    return m


# ================================================================= медные: начало — мундштук, раструб смотрит в +z
def bell(m, x, y, z0, z1, r0, r1, mat="brass", n=12):
    with m.at(x, y, z0, rx=90):
        L = z1 - z0
        m.lathe([(r0, 0, mat), (r0 * 1.15, L * .45, mat), (r0 + (r1 - r0) * .32, L * .74, mat), (r0 + (r1 - r0) * .66, L * .9, mat), (r1, L, "honey"), (r1 * .9, L - .12, "honey"), (r0 * 1.5, L * .72, "walnut")], n,
                {"down": flat(mat, 2), "up": flat("walnut", 1)}, "bell")


def mouth(m, z=0.0, mat="steel", y=0.0):
    with m.at(0, y, z, rx=90):
        turn(m, [(.55, 0), (.5, .35), (.22, .9), (.2, 2.0)], mat, 8, 1.5, 4, "mouth")


def trumpet(a):
    m = Mesh(a)
    mouth(m)
    pipe(m, [(0, 0, 1.6), (0, 0, 11.4), (0, -1.0, 12.4), (0, -2.0, 11.4), (0, -2.0, 3.4), (0, -1.1, 2.4), (.1, -.3, 3.2)], .3, "brass")
    bell(m, 0, .9, 3.0, 17.0, .36, 2.5)
    pipe(m, [(0, -.2, 3.4), (0, .9, 3.2)], .32, "brass")
    for i in range(3):
        with m.at(.0, -2.9, 5.6 + i * 1.15):
            turn(m, [(.5, 0), (.5, 3.0), (.3, 3.05), (.3, 3.5)], "steel" if i % 2 else "brass", 8, name="valve")
            turn(m, [(.16, 3.5), (.16, 4.3)], "steel", 6, name="stem")
            turn(m, [(.36, 4.25), (.34, 4.5)], "head", 8, name="button")
    m.box((-.18, -1.2, 9.0), (.18, .2, 9.35), "brass", "brace")
    return m


def trombone(a, part):
    """Тромбон из двух деталей: сам и кулиса — она ездит вдоль z."""
    m = Mesh(a)
    if part == "body":
        mouth(m)
        pipe(m, [(0, 0, 1.6), (0, 0, 9.2)], .3, "brass")
        pipe(m, [(0, -2.0, 9.2), (0, -2.0, 1.2)], .3, "brass")
        pipe(m, [(0, -2.0, 1.4), (.6, -2.0, -2.6), (1.6, -1.2, -4.6), (2.6, .6, -4.9), (2.9, 1.8, -3.4)], .36, "brass")
        bell(m, 2.9, 1.9, -3.6, 9.6, .46, 3.3)
        for z in (2.6, 5.2):
            pipe(m, [(0, -2.0, z), (0, 0, z)], .2, "honey", 4, "brace")
        pipe(m, [(0, -.6, 1.9), (2.8, 1.6, 1.9)], .2, "honey", 4, "brace")
    else:
        pipe(m, [(0, 0, 4.0), (0, 0, 17.6), (0, -.55, 18.5), (0, -1.45, 18.5), (0, -2.0, 17.6), (0, -2.0, 4.0)], .4, "honey")
        pipe(m, [(0, -2.0, 4.6), (0, 0, 4.6)], .24, "steel", 4, "brace")
    return m


def horn(a):
    """Валторна: кольцо в плоскости xy, раструб назад-вбок (-z), мундштук в начале."""
    m = Mesh(a)
    with m.at(0, 0, 0, rx=0):
        mouth(m)
    pipe(m, [(0, 0, 1.6), (0, -.2, 4.4), (-.3, -1.0, 6.2)], .26, "brass")
    C = (-1.6, -4.6)
    pipe(m, arc(C[0], C[1], 3.9, 80, -265, 12, 6.2), .42, "brass", 6, "ring")
    pipe(m, arc(C[0], C[1], 2.7, 160, -150, 9, 6.0), .34, "honey", 6, "ring")
    with m.at(C[0] - 2.4, C[1] - 1.6, 6.2, rx=-66, ry=-40):
        m.lathe([(.6, 0, "brass"), (.9, 2.6, "brass"), (1.9, 4.6, "brass"), (3.6, 6.0, "honey"), (3.2, 5.9, "honey"), (1.2, 4.0, "walnut")], 12, {"down": flat("brass", 2), "up": flat("walnut", 1)}, "bell")
    for i in range(3):
        with m.at(C[0] + .9 - i * .95, C[1] + .3, 5.0, rx=90):
            turn(m, [(.45, 0), (.45, 1.6), (.3, 1.7)], "steel", 8, name="valve")
    for i in range(3):
        m.box((C[0] + 1.0, C[1] + 1.4 + i * .5, 5.1), (C[0] + 3.4, C[1] + 1.7 + i * .5, 5.35), "steel", "lever")
    return m


def tuba(a):
    """Туба стоит на коленях: раструб вверх, мундштук сбоку. Начало — мундштук, сама — перед игроком (+z)."""
    m = Mesh(a)
    mouth(m)
    pipe(m, [(0, 0, 1.6), (.2, -.3, 3.2), (.6, -1.6, 4.4)], .32, "brass")
    with m.at(1.4, -9.0, 5.4):
        m.lathe([(1.7, 0, "brass"), (1.9, 4.5, "brass"), (2.3, 9.5, "brass"), (3.6, 13.4, "brass"), (5.4, 15.6, "honey"), (4.9, 15.4, "honey"), (2.6, 11.0, "walnut")], 12, {"down": flat("brass", 2), "up": flat("walnut", 1)}, "bell")
    pipe(m, [(1.4, -8.8, 5.4), (1.2, -11.6, 5.2), (-.4, -13.0, 5.0), (-2.2, -12.2, 4.8), (-2.9, -9.6, 4.8), (-2.9, -2.0, 4.8), (-2.2, .6, 4.9), (-.8, .6, 5.0), (-.4, -1.4, 5.0), (-.4, -8.4, 5.0)], [1.6, 1.45, 1.3, 1.15, 1.0, .9, .8, .75, .7], "brass", 8)
    pipe(m, [(.6, -1.6, 4.4), (.7, -6.6, 3.2), (.2, -8.6, 3.2), (-1.1, -8.6, 3.2), (-1.6, -6.6, 3.2), (-1.6, -3.0, 3.2)], .34, "honey")
    for i in range(3):
        with m.at(-1.5 + i * 1.05, -5.6, 3.0):
            turn(m, [(.48, 0), (.48, 3.0), (.2, 3.1), (.2, 3.8)], "steel", 8, name="valve")
            turn(m, [(.4, 3.8), (.38, 4.1)], "head", 8, name="button")
    return m


# ================================================================= мелочи
def rose(a):
    """Роза оперной звезды."""
    m = Mesh(a)
    m.tube((0, -4, 0), (0, 4.6, 0), .2, "mint", 4, "stem")
    for y, s in ((-.6, 1), (1.4, -1)):
        with m.at(0, y, 0, rz=-52 * s):
            m.box((-.5, .1, -.12), (.5, 2.2, .12), "mint", "leaf")
    turn(m, [(.5, 4.2), (1.1, 4.9), (1.35, 5.8), (1.05, 6.6), (.5, 6.9)], "cherry", 8, 1.6, 4.8, "bud")
    for i in range(5):
        with m.at(0, 4.9, 0, ry=72 * i):
            with m.at(0, 0, 1.0, rx=18):
                m.box((-.75, 0, -.16), (.75, 1.7, .16), "cherry", "petal")
    return m


def baton(a):
    m = Mesh(a)
    turn(m, [(.3, -1.2), (.52, -.5), (.42, .5), (.16, 1.0)], "honey", 8, name="grip")
    turn(m, [(.16, 1.0), (.09, 11.5)], "head", 6, name="stick")
    return m


def mallet(a):
    """Колотушка литавриста."""
    m = Mesh(a)
    m.tube((0, -1, 0), (0, 11, 0), .24, "maple", 6, "stick")
    with m.at(0, 11, 0):
        turn(m, [(.4, -.3), (.95, .2), (1.0, .8), (.5, 1.3)], "cream", 8, name="felt")
    return m


# ================================================================= большие инструменты
def legs(m, spots, h, mat="graphite", r=.7, y0=0):
    for x, z in spots:
        with m.at(x, y0, z):
            m.lathe([(r * .75, .6, mat), (r, h * .35, mat), (r * 1.15, h, mat)], 8, {"down": flat(mat, 1.4), "up": flat(mat, 4)}, "leg")
            turn(m, [(r * .9, 0), (r * .8, .6)], "brass", 8, name="wheel")


LIFT = 3.4                                                         # клавиши выше колен сидящего


def stool(m, z, h=9.3, w=4.6, d=3.4, x=0.0, cloth="cherry"):
    m.box((x - w, h - 1.0, z - d), (x + w, h, z + d), cloth, "cushion")
    m.box((x - w, h - 1.7, z - d), (x + w, h - 1.0, z + d), "graphite", "frame")
    for sx in (-1, 1):
        for sz in (-1, 1):
            m.tube((x + sx * (w - .7), 0, z + sz * (d - .6)), (x + sx * (w - .9), h - 1.7, z + sz * (d - .8)), .45, "graphite", 4, "leg")


def ivories(m, w, y, z0, z1, n):
    """Клавиатура: белые одной доской со щелями, чёрные отдельно."""
    W = w / 2
    k = 2

    def tex(side, a, h):
        t = np.full((max(4, int((z1 - z0) * 2)) if side == "up" else 2, n * k), 5.3)
        t[:, ::k] = 3.0
        return tone("head", t) if side in ("up", "front") else tone("head", np.full((h, a), 3.4))
    m.box((-W, y - .6, z0), (W, y, z1), tex, "white")
    s = w / n
    for i in range(n):
        if i % 7 in (0, 1, 3, 4, 5) and i < n - 1:
            x = -W + (i + 1) * s
            m.box((x - s * .3, y, z0), (x + s * .3, y + .45, z0 + (z1 - z0) * .6), lambda side, a, h: tone("graphite", np.full((h, a), {"up": 2.6, "front": 3.6}.get(side, 1.2))), "black")


def grand(a, color="graphite"):
    """Рояль: клавиши к +z, хвост уходит в -z, крышка поднята вправо."""
    m = Mesh(a)
    W = 12.0
    plan = P("-12,3.4 -12,-9 -11,-14 -8.4,-17.4 -5,-18.6 -2,-17.4 .4,-13.6 3.4,-9.4 7.4,-6.4 11,-5 12,-3.4 12,3.4")[::-1]
    lift = m.at(0, LIFT, 0)
    lift.__enter__()
    # корпус: контур лежит на боку — поворачиваем лежачую плиту
    lay = plan * np.array([1, -1])
    if sum(lay[i - 1][0] * lay[i][1] - lay[i][0] * lay[i - 1][1] for i in range(len(lay))) < 0:
        lay = lay[::-1]
    top, side = body_paint(lay, color), color
    with m.at(0, 0, 0, rx=-90):
        m.slab(lay, 8.6, 12.8, lambda X, Y: harpbed(X, Y, lay), flat(color, 1.6), side, .3, "case")
    with m.at(-12, 13.0, 0, rz=33):                                  # крышка
        with m.at(12, 0, 0, rx=-90):
            lid = lay[lay[:, 1] >= -99]
            lid = np.array([p if p[1] > -2.6 else (p[0], -2.6) for p in lid])
            lid = np.array([p for i, p in enumerate(lid) if i == 0 or np.linalg.norm(p - lid[i - 1]) > .2])
            m.slab(lid, 0, .7, top, flat(color, 3.2), side, .2, "lid")
    m.tube((8.6, 12.6, -3.4), (5.7, 24.2, -4.2), .26, "brass", 4, "prop")
    m.box((-W, 8.2, 3.0), (W, 9.9, 9.4), color, "keybed")
    for s in (-1, 1):
        m.box((min(s * W, s * (W - 1.2)), 9.9, 3.0), (max(s * W, s * (W - 1.2)), 12.9, 9.4), color, "cheek")
    ivories(m, 2 * W - 2.4, 11.0, 4.6, 9.2, 28)
    m.box((-W + 1.2, 9.9, 3.0), (W - 1.2, 12.9, 4.6), lambda s, w, h: np.vstack([tone(color, np.full((h - 1, w), 3.0)), tone("honey", np.full((1, w), 4.6))]) if s == "front" else paint(color, w, h, 4), "fall")
    with m.at(0, 12.8, 1.6, rx=-18):
        m.box((-5.4, 0, -.3), (5.4, 5.0, .3), color, "desk")
        m.box((-3.6, .5, .3), (3.6, 4.6, .5), pages, "sheet")
    lift.__exit__()
    legs(m, ((-9.6, 5.6), (9.6, 5.6), (-5.0, -13.4)), 8.6 + LIFT, color)
    m.box((-1.6, 1.4, 4.0), (1.6, 8.3 + LIFT, 4.9), color, "lyre")
    for x in (-1.1, 0, 1.1):
        m.box((x - .35, .8, 4.6), (x + .35, 1.2, 6.4), "brass", "pedal")
    stool(m, 15.2)
    return m


def harpbed(X, Y, lay):
    """Под крышкой рояля: золотая рама и струны."""
    d, li = sdf(lay, X, Y)
    c = tone("graphite", 3.6 + li * .8 * (d < .8))
    m_ = (d > 1.2) & (Y > -2.0)
    c[m_] = tone("honey", 3.2 + .6 * noise(7, 8, X.shape[1], X.shape[0]))[m_]
    s = m_ & (np.floor(X * 2) % 2 == 0) & (Y > 1)
    c[s] = tone("steel", np.full(X.shape, 4.6))[s]
    return c


def pages(side, w, h):
    """Ноты: две страницы со строчками."""
    c = tone("cream", np.full((h, w), {"front": 5.2, "up": 5.6}.get(side, 3.6)))
    if side == "front" and h > 5:
        for y in range(2, h - 1, 3):
            c[y, 1:w // 2 - 1] = RAMP["steel"][4]
            c[y, w // 2 + 1:w - 1] = RAMP["steel"][4]
            for x in range(2, w - 2, 3):
                if x not in (w // 2 - 1, w // 2) and (x * 7 + y * 5) % 4:
                    c[y - (x + y) % 2, x] = RAMP["graphite"][2]
        c[:, w // 2] = RAMP["cream"][3]
    return c


def upright(a):
    """Пианино: клавиши к +z."""
    m = Mesh(a)
    w = lambda s, W, h: wood("walnut", W, h, {"up": 4.3, "front": 3.4}.get(s, 2.8), "x")
    lift = m.at(0, LIFT, 0)
    lift.__enter__()
    m.box((-12, .8 - LIFT, -5.4), (12, 20.4, 1.4), w, "case")
    m.box((-12.5, 20.4, -5.9), (12.5, 21.4, 2.0), w, "lid")
    m.box((-12, 8.0, 1.4), (12, 9.9, 7.4), w, "keybed")
    for s in (-1, 1):
        m.box((min(s * 12, s * 10.9), 9.9, 1.4), (max(s * 12, s * 10.9), 12.6, 7.4), w, "cheek")
        m.box((min(s * 11.6, s * 10.2), -LIFT, 5.2), (max(s * 11.6, s * 10.2), 8.0, 6.8), w, "post")
        m.box((min(s * 12.3, s * 10), -LIFT, -5.8), (max(s * 12.3, s * 10), .8 - LIFT, 7.0), "rosewood", "foot")
    ivories(m, 21.8, 11.0, 2.8, 7.2, 28)
    m.box((-10.9, 9.9, 1.4), (10.9, 12.6, 2.8), w, "fall")
    m.box((-9.4, 13.2, 1.4), (9.4, 19.4, 1.7), lambda s, W, h: paint("rosewood", W, h, 3.2), "panel")
    for s in (-1, 1):
        m.box((s * 7.6 - .5, 15.6, 1.7), (s * 7.6 + .5, 16.2, 3.0), "brass", "sconce")
        with m.at(s * 7.6, 16.2, 2.7):
            turn(m, [(.42, 0), (.4, 1.7)], "cream", 8, name="candle")
            m.box((-.16, 1.7, -.16), (.16, 2.3, .16), lambda s_, W, h: tone("honey", np.full((h, W), 6.)), "flame_lit")
    with m.at(0, 13.0, 2.0, rx=-12):
        m.box((-4.2, 0, 0), (4.2, 5.0, .25), pages, "sheet")
    m.box((-4.4, 12.6, 1.4), (4.4, 13.1, 3.0), w, "ledge")
    for x in (-1.2, 1.2):
        m.box((x - .4, .5 - LIFT, 1.2), (x + .4, .9 - LIFT, 3.4), "brass", "pedal")
    lift.__exit__()
    stool(m, 13.0, cloth="sky")
    return m


def harp(a):
    """Арфа: дека к музыканту (+z), колонна в зал (-z)."""
    m = Mesh(a)
    col, base, top = (0, 2.4, -8.6), (0, 2.0, 3.4), (0, 25.0, 1.6)
    turn2 = [(1.5, 0), (1.7, 1.0), (1.0, 2.2), (.85, 24.6), (1.5, 25.6), (1.7, 27.2), (.9, 28.4)]
    with m.at(0, 1.2, -8.4):
        m.lathe([(r, y, "honey") for r, y in turn2], 10, {"down": flat("honey", 2), "up": flat("honey", 5)}, "column")
    m.box((-3.4, 0, -10.6), (3.4, 1.8, 5.6), lambda s, w, h: wood("walnut", w, h, 3.2, "x"), "base")
    # дека: сужающийся ящик наклонно вверх
    o = P("-2.9,0 2.9,0 1.2,23 -1.2,23")
    with m.at(0, 1.6, 4.4, rx=-9):
        m.slab(o, -1.4, 1.4, lambda X, Y: wood("maple", X.shape[1], X.shape[0], 3.6), lambda X, Y: wood("maple", X.shape[1], X.shape[0], 3.9), "walnut", .3, "sound")
    neck_ = [(0, 28.4, -8.4), (0, 27.4, -5.4), (0, 25.2, -3.0), (0, 24.6, -.6), (0, 25.4, 1.4)]
    pipe(m, neck_, 1.15, "honey", 6, "neck")
    for i in range(15):
        t = i / 14
        z = -7.0 + 7.6 * t
        y1 = np.interp(z, [q[2] for q in neck_], [q[1] for q in neck_]) - .8
        y0 = np.interp(t, [0, 1], [2.0, 19.5])
        m.tube((0, y0, 3.2 - t * 1.6 if t > .0 else 3.0), (0, y1, z), .09, "cherry" if i % 7 == 0 else "graphite" if i % 7 == 3 else "cream", 3, "string")
    stool(m, 12.4, 9.3, 3.6, 3.0, cloth="plum")
    return m


def kettle(m, x, z, r, y):
    """Литавра: медный котёл на ножках, светлая кожа."""
    with m.at(x, 0, z):
        m.lathe([(r * .22, y - r * 1.05, "brass"), (r * .68, y - r * .78, "honey"), (r * .96, y - r * .3, "honey"), (r, y - .5, "honey"), (r * 1.06, y - .5, "steel"), (r * 1.06, y, "steel")], 14,
                {"down": flat("brass", 2), "up": lambda X, Y: np.where((np.hypot(X, Y) > r * .93)[..., None], tone("steel", np.full(X.shape, 4.6)), tone("head", 4.6 + .5 * noise(6, 8, X.shape[1], X.shape[0]) - .9 * (np.hypot(X - r * .2, Y - r * .3) < r * .22)))}, "kettle")
        for i in range(4):
            t = math.pi / 4 + i * math.pi / 2
            m.tube((math.sin(t) * r * .86, 0, math.cos(t) * r * .86), (math.sin(t) * r * .92, y - 1.2, math.cos(t) * r * .92), .3, "steel", 4, "leg")
            with m.at(math.sin(t) * r * 1.1, y - .2, math.cos(t) * r * 1.1):
                turn(m, [(.22, 0), (.22, 1.0)], "steel", 6, name="key")
        m.box((-1.0, .2, r * .7), (1.0, .7, r * .7 + 3.0), "graphite", "pedal")


def timpani(a):
    """Три литавры дугой."""
    m = Mesh(a)
    kettle(m, -10.2, -1.6, 5.4, 12.4)
    kettle(m, 0, -5.6, 4.9, 12.9)
    kettle(m, 9.6, -1.6, 4.4, 13.3)
    return m


def percussion(a):
    """Ударные оркестра: большой барабан боком, малый, тарелка на стойке, треугольник."""
    m = Mesh(a)
    with m.at(-7.2, 11.5, -4.5, ry=68):
        with m.at(0, 0, -3.4, rx=90):
            m.lathe([(7.4, 0, "maple"), (7.7, 0, "maple"), (7.7, .9, "cherry"), (7.4, .9, "cherry"), (7.4, 5.9, "maple"), (7.7, 5.9, "maple"), (7.7, 6.8, "cherry"), (7.4, 6.8, "cherry")][:0] or [(7.6, 0, "maple"), (7.6, 1.0, "cherry"), (7.4, 1.05, "cherry"), (7.4, 5.75, "maple"), (7.6, 5.8, "maple"), (7.6, 6.8, "head")], 16,
                    {"down": flat("head", 4.6), "up": flat("head", 4.9)}, "bass")
        for s in (-1, 1):
            m.tube((s * 7.2, -11.5, 0), (s * 7.6, .4, 0), .45, "steel", 4, "stand")
            m.box((s * 7.2 - .5, -11.5, -4), (s * 7.2 + .5, -10.8, 4), "graphite", "foot")
    with m.at(3.4, 0, -4.2):                                         # малый на треноге
        with m.at(0, 11.2, 0, rx=10):
            drum(m, 3.7, 2.8, "sky", 14, 6)
        for i in range(3):
            t = i * 2.094 + .5
            m.tube((0, 7.6, 0), (math.sin(t) * 3.8, .3, math.cos(t) * 3.8), .3, "steel", 4, "leg")
        m.tube((0, 6.8, 0), (0, 11.4, 0), .35, "steel", 6, "post")
    with m.at(9.8, 0, -2.4):                                         # тарелка
        m.tube((0, 0, 0), (0, 19.6, 0), .32, "steel", 6, "post")
        for i in range(3):
            t = i * 2.094
            m.tube((0, 4.2, 0), (math.sin(t) * 3.4, .2, math.cos(t) * 3.4), .28, "steel", 4, "leg")
        with m.at(0, 19.0, 0, rx=14):
            cymbal(m, 5.0)
    with m.at(7.0, 0, 3.4):                                          # треугольник
        m.tube((0, 0, 0), (0, 17.0, 0), .26, "graphite", 4, "post")
        m.box((-1.8, 0, -1.8), (1.8, .5, 1.8), "graphite", "foot")
        m.tube((0, 16.8, 0), (-3.0, 16.8, 0), .22, "graphite", 4, "arm")
        m.tube((-2.8, 16.8, 0), (-2.8, 15.4, 0), .06, "cream", 3, "thread")
        t = [(-2.8, 15.5, 0), (-4.7, 12.2, 0), (-.9, 12.2, 0)]
        pipe(m, [t[0], t[1]], .17, "steel", 5, "tri")
        pipe(m, [t[1], t[2]], .17, "steel", 5, "tri")
        pipe(m, [t[2], (-2.6, 15.1, 0)], .17, "steel", 5, "tri")
    return m


def pult(a, on):
    """Пульт дирижёра: ноты к дирижёру (+z), лампочка сверху."""
    m = Mesh(a)
    turn(m, [(4.0, 0), (4.0, .6), (1.2, 1.4), (.8, 2.2), (.7, 11.4), (1.1, 12.0)], "walnut", 10, name="post")
    for y in (3.2, 10.0):
        with m.at(0, y, 0):
            turn(m, [(1.0, 0), (1.0, .5)], "brass", 10, name="ring")
    with m.at(0, 13.6, .2, rx=-36):
        m.box((-6.6, -3.9, -.9), (6.6, 4.4, -.2), lambda s, w, h: wood("walnut", w, h, 3.2, "x"), "desk")
        m.box((-6.6, -4.5, -.9), (6.6, -3.9, 1.1), "walnut", "ledge")
        for s in (-1, 1):                                            # две страницы чуть домиком
            with m.at(0, 0, .1, ry=-s * 5):
                m.box((min(0, s * 5.7), -3.6, -.25), (max(0, s * 5.7), 3.8, .25), "cream", "page")
        m.box((-1.2, 4.4, -.9), (1.2, 5.2, .1), "brass", "clamp")
        m.tube((0, 5.0, -.4), (0, 7.0, 1.6), .2, "brass", 4, "neck")
        with m.at(0, 7.0, 2.0, rx=40):
            m.box((-3.0, -.5, -.7), (3.0, .5, .7), "brass", "shade")
            m.box((-2.6, -.75, -.5), (2.6, -.5, .5), lambda s, w, h: tone("lamp" if on else "graphite", np.full((h, w), 6. if on else 2.)), "bulb" + ("_lit" if on else ""))
    return m
