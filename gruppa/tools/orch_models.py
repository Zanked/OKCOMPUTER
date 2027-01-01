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


# ================================================================= трубы одним куском
def sweep(m, rings, mat="gold", n=8, name="pipe", up=(0, 1, 0), caps=(None, None)):
    """Труба вдоль точек одним телом: кольца на сгибах общие, поэтому ни щелей, ни нахлёстов. rings — (точка, радиус[, краска до следующего кольца[, ось кольца]])."""
    if far():
        n = 8 if n >= 10 else max(min(n, 4), int(n * .55 + .5))
        rings = thin(rings)
    R = [(np.array(r[0], float), float(r[1]), (r[2] if len(r) > 2 and r[2] else mat), (np.array(r[3], float) if len(r) > 3 else None)) for r in rings]
    k = len(R)
    T = []
    for i, r in enumerate(R):
        if r[3] is not None:
            t = r[3]
        else:
            a = R[i][0] - R[i - 1][0] if i else None
            b = R[i + 1][0] - R[i][0] if i < k - 1 and R[i + 1][3] is None else None
            a = a / np.linalg.norm(a) if a is not None else b / np.linalg.norm(b)
            b = b / np.linalg.norm(b) if b is not None else a
            t = a + b
        T.append(t / np.linalg.norm(t))
    u = np.array(up, float)
    if abs(u @ T[0]) > .9:
        u = np.array((1., 0, 0))
    m.solid(name)
    pts = []
    for (c, r, _, _), t in zip(R, T):                                     # рамка едет вдоль трубы, не закручиваясь
        u = u - t * (u @ t)
        u /= np.linalg.norm(u)
        v = np.cross(t, u)
        pts.append([c + (math.cos(2 * math.pi * (i + .5) / n) * u + math.sin(2 * math.pi * (i + .5) / n) * v) * r for i in range(n)])
    for i in range(k - 1):
        a, b, mt = pts[i], pts[i + 1], R[i][2]
        L = np.linalg.norm(R[i + 1][0] - R[i][0]) + abs(R[i + 1][1] - R[i][1])
        h, w = max(1, min(24, int(round(L * PX)))), max(1, min(4, int(round(2 * max(R[i][1], R[i + 1][1]) * math.sin(math.pi / n) * PX))))
        for j in range(n):
            l = (j + 1) % n
            nr = np.cross(a[l] - a[j], b[j] - a[j])
            if np.linalg.norm(nr) < 1e-9:
                nr = np.cross(b[l] - a[l], b[j] - a[l])
            nr = nr / (np.linalg.norm(nr) + 1e-9)
            lift = nr[1] * .8 - nr[0] * .25 + nr[2] * .25
            t = 3.3 + 1.6 * lift + (.9 if lift > .72 else 0)
            m.quad([b[j], a[j], a[l], b[l]], Mesh.rect(m.a.add(paint(mt, w, h, t, edge=False, grain=.35), (mt, "sw", w, h, round(t * 2)))))
    for e, ring, mt in ((0, pts[0][::-1], caps[0]), (1, pts[-1], caps[1])):
        c = Mesh.rect(m.a.add(paint(mt or mat, 2, 2, 1.0 if mt == "ebony" else 3.4, edge=False), (mt or mat, "swc")))
        for t in fan(list(range(n))):
            m.quad([ring[i] for i in t], c[:len(t)])


def thin(rings):
    """Дальняя копия: убираем кольца, без которых труба почти не меняется (поворот и толщина малы)."""
    R = list(rings)
    k = 1
    while k < len(R) - 1:
        p, q, s = (np.array(R[i][0], float) for i in (k - 1, k, k + 1))
        plain = len(R[k]) < 4 and len(R[k - 1]) < 4 and len(R[k + 1]) < 4 and R[k][2:3] == R[k - 1][2:3]
        a, b = q - p, s - q
        off = np.linalg.norm(np.cross(a, s - p)) / (np.linalg.norm(s - p) + 1e-9)
        t = np.linalg.norm(a) / (np.linalg.norm(a) + np.linalg.norm(b) + 1e-9)
        dr = abs(R[k][1] - (R[k - 1][1] * (1 - t) + R[k + 1][1] * t))
        if plain and off < .45 and dr < .3 and a @ b > 0:
            R.pop(k)
            k += 1
        else:
            k += 1
    return R


def horned(path, r, flare, lip="gold", inner="ebony", mat="gold"):
    """Кольца трубы, которая кончается раструбом: снаружи раскрывается, внутри видно дно. flare — [(сколько вдоль оси, радиус)]."""
    rings = [(p, x, mat) for p, x in zip(path, r)]
    a, b = np.array(path[-2], float), np.array(path[-1], float)
    d = (b - a) / np.linalg.norm(b - a)
    for l, x in flare:
        rings.append((b + d * l, x, mat, d))
    L, X = flare[-1]
    rings[-1] = (b + d * L, X, lip, d)
    rings += [] if far() else [(b + d * (L - .05), X * .88, mat, d)]
    rings.append((b + d * (L * .5), X * .34, lip, d))
    return rings


def cyl(m, at, r, h, mat, n=6, name="part", rx=0, ry=0, rz=0, hi=4.8, lo=2.0, r2=None):
    with m.at(*at, rx=rx, ry=ry, rz=rz):
        m.lathe([(r, 0, mat), (r2 or r, h, mat)], n, {"down": flat(mat, lo), "up": flat(mat, hi)}, name)


# ================================================================= смычковые
_half = [(2.3, -7.1), (4.2, -6.1), (4.8, -4.5), (3.5, -2.2), (3.95, -1.5), (2.7, -.5), (2.65, 1.2), (3.6, 1.95), (3.05, 2.7), (3.45, 4.2), (2.9, 5.5), (1.9, 6.2)]
FID = np.array([(0, -7.3)] + _half + [(-x, y) for x, y in _half[::-1]], float)
EF = [(1.3, -.45), (1.7, -.25), (1.95, -.7), (2.55, -3.1), (2.85, -3.5), (2.4, -3.9), (2.12, -3.35), (1.62, -.95)]


def grain(mat, base=3.6, glow=.9):
    """Лак: тонкое дерево вдоль, к середине светлее."""
    def f(X, Y):
        h, w = X.shape
        t = base + .7 * noise(43, 8, w, h) + .9 * _stripe(w, h) + glow * (1 - np.clip(np.hypot(X / 4.2, Y / 7.5), 0, 1))
        return tone(mat, t)
    return f


def _stripe(w, h):
    f = noise(41, 2, w, 8)[3]
    return np.repeat(f[None, :], h, 0)


def fiddle(a, mat, dark, thick=1.0, spike=0.0, chin=True):
    """Скрипка, виолончель, контрабас: одна порода, разная толщина; spike — шпиль снизу."""
    m = Mesh(a)
    T = thick
    top = T + .42
    out = np.array([(x * s, y) for s in (1, -1) for x, y in ([(1.5, -7.2), (4.6, -5.6), (4.5, -3.5), (2.7, -.5), (2.7, 1.3), (3.5, 3.4), (1.9, 6.2)] if s > 0 else [(1.9, 6.2), (3.5, 3.4), (2.7, 1.3), (2.7, -.5), (4.5, -3.5), (4.6, -5.6), (1.5, -7.2)])], float) if far() else FID
    m.tiers(out, [(0, -T, mat), (0, T - .3, mat), (.42, T, (dark, 2.3)), (.8, T + .03, (mat, 4.8)), (1.15, top, mat)] if not far() else [(0, -T, mat), (0, T - .2, (dark, 3.0)), (.75, T + .1, (mat, 4.4)), (1.15, top, mat)], grain(mat, 4.0), flat(dark, 3.2), "body")
    for s in (-1, 1):                                                 # эфы: тонкие вставки, а не пиксели
        o = np.array(EF if not far() else [(1.5, -.4), (1.95, -.4), (2.6, -3.7), (2.1, -3.7)]) * (s, 1)
        m.slab(o[::-1] if s > 0 else o, top - .05, top + .05, flat("ebony", 1), flat("ebony", 1), "ebony", 0, "hole")
    m.slab(P("-.62,5.6 .62,5.6 .5,19.3 -.5,19.3"), T - .5, T + .55, flat("maple", 3.6), flat("maple", 3.3), "maple", 0, "neck", 0 if far() else .25)
    m.slab(P("-.92,-.1 .92,-.1 .62,16.3 -.62,16.3"), T + .55, T + 1.1, flat("ebony", 3.2), flat("ebony", 1), "ebony", 0 if far() else .18, "board", backbevel=0)
    for r, w in ((1.05, .55),) if far() else ((1.05, .55), (.55, .95)):  # завиток: диски, как улитка
        cyl(m, (-w, 19.75, T - .2), r, 2 * w, "maple", 9 if r > 1 else 7, "scroll", rz=-90, hi=4.4, lo=4.0)
    if far():
        for y in (17.2, 18.5):
            m.box((-1.9, y - .2, T - .3), (1.9, y + .2, T + .05), "ebony", "peg")
    else:
        m.box((-.7, 16.3, T + .4), (.7, 16.65, T + 1.25), "ivory", "nut")
        for i in range(4):
            s, y = 1 if i % 2 else -1, 17.05 + i * .58
            m.tube((s * .3, y, T - .15), (s * 1.5, y, T - .15), .19, "ebony", 3, "peg")
            m.box((min(s * 1.4, s * 2.1), y - .2, T - .5), (max(s * 1.4, s * 2.1), y + .2, T + .2), "ebony", "knob")
    with m.at(0, -2.15, top, rx=90):
        m.slab(P("-1.45,-.95 1.45,-.95 1.15,0 -1.15,0"), -.17, .17, flat("maple", 4.8), flat("maple", 4.4), "maple", 0, "bridge")
    m.slab(P("-.5,-7.0 .5,-7.0 1.05,-3.5 -1.05,-3.5"), top + .1, top + .55, flat("ebony", 3.4), flat("ebony", 1), "ebony", .15 if not far() else 0, "tail", backbevel=0)
    if not far():
        for i in range(4):
            x0, x1 = (i - 1.5) * .28, (i - 1.5) * .55
            m.tube((x0, 16.4, T + 1.3), (x1, -2.15, top + .98), .05, "silver", 3, "string")
            m.tube((x1, -2.15, top + .98), (x1 * .8, -3.5, top + .5), .05, "silver", 3, "string")
    if chin:
        m.slab(P("-3.9,-6.9 -1.0,-7.4 -.9,-5.9 -1.6,-5.0 -3.2,-4.8 -4.2,-5.6"), top - .3, top + .5, flat("ebony", 3.4), flat("ebony", 1), "ebony", 0 if far() else .25, "chin", backbevel=0)
    if spike:
        cyl(m, (0, -7.9, 0), .55, 1.0, "ebony", 6, "button")
        cyl(m, (0, -7.8 - spike, 0), .1, spike, "silver", 4, "spike", r2=.24)
    return m


def bow(a):
    """Смычок: y вдоль, волос со стороны +z, начало — где его держат."""
    m = Mesh(a)
    sweep(m, [((0, -1.3, 0), .2), ((0, 7, -.28), .19), ((0, 14, -.28), .17), ((0, 20.6, .15), .15)], "mahogany", 6, "stick")
    m.box((-.14, .9, .74), (.14, 20.3, .84), "ivory", "hair")
    m.box((-.26, -.5, .12), (.26, 1.3, .95), "ebony", "frog")
    cyl(m, (-.3, .35, .55), .2, .6, "silver", 8, "eye", rz=-90)
    m.box((-.16, 20.1, .05), (.16, 20.8, .95), "ivory", "tip")
    cyl(m, (0, -1.95, 0), .26, .7, "silver", 8, "screw")
    return m


# ================================================================= деревянные: начало — мундштук, тело вниз (-y)
def cup(m, y, z, x=0, r=.42, mat="silver"):
    """Клапан: чашечка. Издали — просто бугорок."""
    if far():
        m.tube((x, y, z - .1), (x, y, z + .34), r, mat, 3, "key")
        return
    with m.at(x, y, z, rx=90):
        m.lathe([(r, -.1, mat), (r * .84, .34, mat)], 6, {"down": flat(mat, 2), "up": flat(mat, 5.2)}, "key")


def rod(m, x, z, y0, y1, r=.12, mat="silver"):
    if not far():
        m.tube((x, y0 - .15, z), (x, y1 + .15, z), r, mat, 3, "rod")


def tubebody(m, prof, mat, n=10, name="body", inner=True):
    """Точёное дерево: сторона, обращённая к свету, блестит."""
    def side(i, w, h):
        k = (i + .5) / n * 2 * math.pi
        l = max(0, math.cos(k - .5))
        return paint(mat, w, h, 2.7 + 1.5 * l + (1.2 if l > .93 else 0), edge=False, grain=.3, seed=i % 3)
    m.lathe([(r, y, side) for r, y in prof], n, {"down": flat("ebony", .8) if inner else flat(mat, 2), "up": flat(mat, 4)}, name)


def flute(a):
    """Флейта: y вдоль, начало — у губ; длинный конец в -y."""
    m = Mesh(a)
    tubebody(m, [(.46, -18.2), (.5, 2.2)], "silver", 8, "tube")
    for y, r in ((-18.35, .58), (-14.4, .6), (-3.3, .64), (2.1, .6)):
        if not far() or y in (-3.3, 2.1):
            cyl(m, (0, y, 0), r, .5, "gold" if y in (-3.3, 2.1) else "silver", 8, "ring")
    if not far():
        cyl(m, (0, 2.5, 0), .44, .5, "silver", 7, "crown", r2=.22)

    def lip(X, Y):
        c = flat("gold", 4.6)(X, Y)
        c[np.hypot(X, Y) < .32] = RAMP["ebony"][0]
        return c
    m.slab(P("0,-1.15 .8,-.6 .8,.6 0,1.15 -.8,.6 -.8,-.6"), .28, .72, lip, flat("gold", 2), "gold", 0, "lip")
    for i in range(9):
        cup(m, -4.9 - i * 1.02, .42, 0, .44 if i not in (2, 6) else .34)
    for y in (-15.3, -16.4, -17.4):
        cup(m, y, .42, 0, .42)
    rod(m, .5, .28, -13.9, -4.4)
    rod(m, .5, .28, -17.9, -14.9)
    if not far():
        m.box((-.85, -6.1, .3), (-.5, -4.9, .55), "silver", "lever")
    return m


def reed(a, kind):
    """Гобой и кларнет: чёрное или красное дерево, серебро, раструб вниз."""
    m = Mesh(a)
    if kind == "clarinet":
        wd = "ebony"
        tubebody(m, [(.58, -2.5), (.52, -1.1), (.16, .1)], "ebony", 7, "mouth", False)
        cyl(m, (0, -1.75, 0), .64, .55, "silver", 7, "ligature")
        prof = [(1.75, -20.8), (1.1, -18.9), (.74, -16.6), (.64, -4.3), (.74, -4.0), (.7, -2.4)]
        rings = ((-20.75, 1.84), (-16.5, .88), (-10.5, .82), (-2.6, .8))
    else:
        wd = "mahogany"
        m.slab(P("-.1,-1.9 .1,-1.9 .24,.1 -.24,.1"), -.07, .07, flat("honey", 5), flat("honey", 4.4), "honey", 0, "reed")
        cyl(m, (0, -2.5, 0), .2, .9, "gold", 6, "staple", r2=.13)
        prof = [(1.0, -19.2), (1.22, -18.5), (.72, -16.3), (.46, -3.0), (.56, -2.6), (.4, -2.2)]
        rings = ((-19.15, 1.08), (-16.0, .84), (-9.6, .76), (-2.95, .64))
    tubebody(m, prof, wd, 8)
    for y, r in rings:
        if not far() or y < -18 or y > -3:
            cyl(m, (0, y, 0), r, .4, "silver", 8, "ring")
    f = .58 if kind == "clarinet" else .5
    for i in range(3):
        cup(m, -6.0 - i * 1.35, f)
        cup(m, -11.9 - i * 1.35, f + .05)
    cup(m, -15.6, f + .1, .1, .5)
    cup(m, -17.3, f + .2, .1, .52)
    rod(m, .62, .32, -15.0, -5.2)
    rod(m, -.62, .32, -9.6, -5.6)
    if far():
        return m
    m.box((-1.15, -10.0, .05), (-.55, -9.1, .35), "silver", "lever")
    m.box((.55, -15.6, .05), (1.25, -14.9, .35), "silver", "lever")
    m.box((.55, -7.4, .05), (1.1, -6.7, .35), "silver", "lever")
    return m


def bassoon(a):
    """Фагот: два ствола рядом, сверху тонкая загнутая трубка. Начало — у трости."""
    m = Mesh(a)
    tubebody(m, [(.74, -17.2), (.66, 3.4)], "mahogany", 8, "wing")
    with m.at(1.55, 0, 0):
        tubebody(m, [(.9, -17.2), (.78, 9.6), (.95, 10.0), (.95, 11.4)], "mahogany", 8, "long")
        cyl(m, (0, 11.2, 0), 1.06, .8, "ivory", 8, "crown", hi=.9)
    m.slab(P("-1.05,-19.6 2.6,-19.6 2.9,-18.9 2.9,-16.4 2.6,-15.8 -1.05,-15.8 -1.35,-16.4 -1.35,-18.9"), -1.15, 1.15, grain("mahogany", 3.0, 0), grain("mahogany", 3.0, 0), "mahogany", 0, "boot")
    m.box((-1.1, -20.0, -.95), (2.65, -19.5, .95), "silver", "cap")
    for x, y, r in ((0, 3.1, .84), (1.55, 4.6, .98), (0, -6.2, .88), (1.55, -6.2, 1.02)):
        cyl(m, (x, y, 0), r, .4, "silver", 8, "ring")
    sweep(m, [((0, 3.3, 0), .32), ((-.4, 6.3, .5), .26), ((-1.9, 7.1, 1.6), .22), ((-4.1, 5.9, 3.15), .16)], "silver", 5, "bocal")
    sweep(m, [((-4.0, 5.95, 3.1), .2), ((-4.9, 5.2, 3.7), .14)], "honey", 4, "reed")
    for i in range(3):
        cup(m, .8 - i * 1.5, .66, 0, .46)
        cup(m, -8.2 - i * 1.5, .7, 0, .46)
    for y in (7.4, 1.2, -9.6, -12.6):
        cup(m, y, .8, 1.55, .6)
    rod(m, .78, .75, -14.6, 8.4)
    rod(m, -.7, .45, -14.2, -7.0)
    return m


def sax(a):
    """Саксофон: эска, конус вниз, колено и раструб вверх. Начало — мундштук."""
    m = Mesh(a)
    sweep(m, [((0, .25, 1.5), .2), ((0, .12, .6), .42), ((0, 0, -1.2), .42)], "ebony", 6, "mouth")
    cyl(m, (0, .05, -.35), .5, .4, "gold", 6, "ligature", rx=-90)
    pts = [((0, 0, -1.0), .3), ((0, .1, -2.6), .37), ((0, -.5, -3.9), .44), ((0, -1.9, -4.5), .53), ((0, -15.2, -5.35), 1.28), ((0, -16.9, -6.1), 1.36), ((0, -17.6, -7.5), 1.42), ((0, -16.7, -9.2), 1.46), ((0, -13.0, -10.35), 1.62)]
    sweep(m, horned([p for p, _ in pts], [r for _, r in pts], [(2.3, 2.1), (3.6, 2.95), (4.1, 3.7)]), "gold", 10, "body", up=(1, 0, 0), caps=("ebony", "ebony"))
    for y, r in ((-2.9, .72), (-14.2, 1.4)):
        cyl(m, (0, y, -4.58 if y > -5 else -5.3), r, .4, "gold", 9, "ring", hi=5.2)
    for i in range(6):                                                # чашечки спереди, крупнее к низу
        y = -4.6 - i * 1.55
        r = .46 + i * .035
        z = -4.62 - (-y - 2) * .035 - (.56 + (-y - 2) * .055)
        with m.at(0, y, z + .1, rx=-90):
            m.lathe([(r, 0, "ivory"), (r * .85, .4, "ivory")], 8, {"down": flat("gold", 2), "up": flat("ivory", 5.4)}, "key")
    for y, z, r in ((-8.8, -4.9, .8), (-12.0, -5.1, .95)):              # большие клапаны сбоку
        cyl(m, (.9, y, z), r, .55, "gold", 8, "pad", rz=-90, hi=5.2)
    for y, r in ((-13.6, 1.0), (-15.9, 1.05)):
        cyl(m, (1.25, y + .6, -9.9), r, .6, "gold", 8, "pad", rz=-90, hi=5.2)
    m.tube((.95, -14.2, -5.0), (.72, -3.2, -4.3), .13, "silver", 3, "rod")
    m.tube((-.95, -13.0, -4.9), (-.72, -4.0, -4.3), .13, "silver", 3, "rod")
    m.tube((0, -11.6, -6.0), (0, -11.9, -8.9), .2, "gold", 3, "brace")
    return m


# ================================================================= медные: начало — мундштук, раструб смотрит в +z
def mouth(m, mat="silver"):
    """Чашка мундштука: начало у губ, дальше трубка по +z."""
    with m.at(0, 0, 0, rx=90):
        m.lathe([(.6, -.12, mat), (.56, .45, mat), (.24, 1.15, mat), (.24, 2.3, mat)], 7, {"down": flat("ebony", 1.5), "up": flat(mat, 4)}, "mouth")


def valve(m, x, y, z, h=3.2, r=.52):
    with m.at(x, y, z):
        if far():
            m.lathe([(r, 0, "silver"), (r, h, "silver")], 8, {"down": flat("gold", 2), "up": flat("gold", 4)}, "valve")
            m.tube((0, h, 0), (0, h + .9, 0), .3, "ivory", 3, "button")
            return
        m.lathe([(r * 1.12, 0, "gold"), (r, .5, "silver"), (r, h - .5, "gold"), (r * 1.12, h, "gold")], 8, {"down": flat("gold", 2), "up": flat("gold", 4.6)}, "valve")
        m.lathe([(.15, h - .02, "silver"), (.38, h + .7, "ivory"), (.36, h + .95, "ivory")], 6, {"down": flat("silver", 2), "up": flat("ivory", 5.6)}, "button")


def bend(c, r, a0, a1, n, x, plane="zy"):
    """Дуга в плоскости z-y на заданном x."""
    return [(x, c[1] + r * math.sin(math.radians(a0 + (a1 - a0) * i / n)), c[0] + r * math.cos(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def trumpet(a):
    m = Mesh(a)
    mouth(m)
    sweep(m, [(p, .3) for p in [(0, 0, 1.9)] + bend((11.6, -1.15), 1.15, 90, -90, 4, 0) + [(0, -2.3, 8.0)]], "gold", 6, "lead")
    for y in (0, -2.3):
        cyl(m, (0, y, 9.4), .42, 1.1, "silver", 6, "sleeve", rx=90)
    sweep(m, [(p, .31) for p in [(0, -2.3, 5.2)] + [(-.35, y, z) for _, y, z in bend((3.6, -1.15), 1.15, -90, -240, 3, 0)] + [(-.8, 0, 4.2), (-.8, 0, 9.0)]], "gold", 6, "tail", up=(1, 0, 0))
    sweep(m, horned([(-.8, 0, 8.6), (-.8, 0, 11.0)], [.34, .44], [(2.0, .66), (4.1, 1.15), (5.1, 1.85), (5.7, 2.75)]), "gold", 12, "bell", up=(1, 0, 0), caps=(None, "ebony"))
    for i in range(3):
        valve(m, 0, -3.5, 5.3 + i * 1.25, 3.4, .55)
    if not far():
        m.tube((-.8, 0, 9.2), (0, 0, 9.2), .15, "gold", 3, "brace")
        m.tube((-.8, 0, 4.4), (0, 0, 4.4), .15, "gold", 3, "brace")
        sweep(m, [((0, -2.9, 8.0), .22), ((0, -2.9, 9.6), .22), ((0, -3.25, 9.95), .22), ((0, -3.6, 9.6), .22), ((0, -3.6, 8.0), .22)], "gold", 4, "slide")
    return m


def trombone(a, part):
    """Тромбон из двух деталей: сам и кулиса — она ездит вдоль z."""
    m = Mesh(a)
    if part == "body":
        mouth(m)
        sweep(m, [((0, 0, 1.9), .28), ((0, 0, 9.6), .28)], "silver", 6, "inner")
        sweep(m, [((0, -2.2, 1.6), .28), ((0, -2.2, 9.6), .28)], "silver", 6, "inner")
        path = [(0, -2.2, 2.4), (.5, -2.3, 1.3), (1.7, -1.75, .65), (2.9, -.3, .75), (3.5, 1.0, 1.9), (3.5, 1.2, 3.4)]
        sweep(m, [(p, r) for p, r in zip(path, (.3, .32, .36, .4, .44, .5))], "gold", 7, "tail")
        sweep(m, horned([(3.5, 1.2, 3.2), (3.5, 1.2, 6.4)], [.5, .66], [(2.2, .95), (4.1, 1.6), (5.2, 2.5), (5.8, 3.6)]), "gold", 12, "bell", caps=(None, "ebony"))
        for z in (3.2, 4.3):
            m.tube((0, -2.2, z), (0, 0, z), .17, "gold", 3, "brace")
        m.tube((0, -.2, 3.2), (3.4, 1.0, 3.2), .17, "gold", 3, "brace")
        for y in (0, -2.2):
            cyl(m, (0, y, 2.9), .42, 1.7, "gold", 6, "sleeve", rx=90)
    else:
        sweep(m, [((0, 0, 5.0), .4), ((0, 0, 17.4), .4), ((0, -.35, 18.3), .4), ((0, -1.1, 18.75), .4), ((0, -1.85, 18.3), .4), ((0, -2.2, 17.4), .4), ((0, -2.2, 5.0), .4)], "gold", 6, "slide", up=(1, 0, 0))
        m.tube((0, -2.2, 5.6), (0, 0, 5.6), .2, "silver", 3, "brace")
        for y in (0, -2.2):
            cyl(m, (0, y, 4.8), .52, .7, "silver", 6, "sleeve", rx=90)
    return m


def horn(a):
    """Валторна: два кольца перед грудью, раструб вправо и чуть назад, мундштук в начале."""
    m = Mesh(a)
    mouth(m)
    cx, cy, z = -.6, -5.4, 5.6
    sweep(m, [((0, 0, 1.9), .26), ((0, -.2, 3.6), .28), ((.5, -1.1, 5.2), .31)] + [((cx + 3.9 * math.cos(math.radians(t)), cy + 3.9 * math.sin(math.radians(t)), z), .34 + (62 - t) * .0011) for t in range(58, -267, -36)], "gold", 6, "ring", up=(0, 0, 1))
    k = 10
    for R, dz, r, mat, n_ in ((3.05, -.35, .3, "gold", "coil"), (2.3, .1, .28, "silver", "coil")):
        pts = [((cx + R * math.cos(2 * math.pi * i / k), cy + R * math.sin(2 * math.pi * i / k), z + dz), r) for i in range(k + 1)]
        pts[-1] = ((pts[0][0][0] + .05, pts[0][0][1] - .15, pts[0][0][2] + .06), r)
        sweep(m, pts, mat, 5 if R > 3 else 4, n_, up=(0, 0, 1))
    path = [(cx - .4, cy + 3.5, z - .1), (cx - 2.7, cy + 2.6, z - .5), (cx - 3.9, cy + .1, z - 1.3), (cx - 4.3, cy - 2.2, z - 2.7)]
    sweep(m, horned(path, [.42, .54, .74, 1.05], [(1.3, 1.6), (2.5, 2.75), (3.1, 4.0)]), "gold", 11, "bell", up=(0, 0, 1), caps=(None, "ebony"))
    for i in range(3):
        cyl(m, (cx + .2 + i * 1.05, cy + 1.25 - i * .45, z - .9), .48, 1.5, "silver", 8, "valve", rx=90)
        if far():
            continue
        cyl(m, (cx + .2 + i * 1.05, cy + 1.25 - i * .45, z + .58), .36, .2, "gold", 6, "cap", rx=90, hi=5.2)
        m.tube((cx + .2 + i * 1.05, cy + 1.25 - i * .45, z - .8), (cx + 1.9 + i * .75, cy + 3.3 - i * .6, z - 1.1), .12, "silver", 3, "lever")
        cyl(m, (cx + 1.9 + i * .75, cy + 3.3 - i * .6, z - 1.3), .38, .25, "silver", 6, "pad", rx=90)
    return m


def tuba(a):
    """Туба стоит на коленях: раструб вверх, мундштук сбоку. Начало — мундштук, сама — перед игроком (+z)."""
    m = Mesh(a)
    mouth(m)
    sweep(m, [((0, 0, 1.9), .3), ((.1, -.6, 3.5), .33), ((.1, -3.0, 4.0), .36)], "gold", 6, "lead")
    path = [(-.2, -3.0, 5.3), (-.6, -.2, 5.3), (-1.6, 1.05, 5.3), (-2.8, .5, 5.3), (-3.2, -1.6, 5.3), (-3.1, -9.6, 5.4), (-2.4, -11.9, 5.5), (-.6, -13.0, 5.6), (1.2, -12.2, 5.7), (1.9, -9.6, 5.8), (1.9, -2.0, 5.8)]
    sweep(m, horned(path, [.55, .62, .7, .78, .86, 1.15, 1.27, 1.42, 1.55, 1.72, 2.2], [(3.0, 2.8), (5.1, 4.1), (6.1, 5.7)]), "gold", 11, "body", up=(0, 0, 1), caps=(None, "ebony"))
    sweep(m, [((-.2, -3.2, 5.3), .5), ((-.2, -9.0, 4.6), .46), ((-.9, -10.0, 4.5), .44), ((-1.7, -9.0, 4.5), .42), ((-1.7, -4.0, 4.4), .4)], "gold", 6, "coil", up=(0, 0, 1))
    for i in range(3):
        valve(m, -1.5 + i * 1.15, -7.4, 3.4, 3.6, .56)
    for y in (-3.6, -9.4):
        m.tube((-3.1, y, 5.4), (1.8, y, 5.8), .22, "gold", 3, "brace")
    cyl(m, (1.9, -4.4, 5.8), 2.34, .45, "gold", 11, "ring", hi=5.2)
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


def orch_chair(m):
    """Стул оркестранта: бархатное сиденье и гнутая спинка. Музыкант сидит лицом в +z, сиденье на высоте 8 - 2."""
    with m.at(0, 4.9, 0, rx=-90):
        m.slab(P("-3.3,-3.8 3.3,-3.8 4.2,-2.9 4.0,3.4 -4.0,3.4 -4.2,-2.9"), 0, 1.1, flat("cherry", 4.2), flat("walnut", 2), "cherry", .3, "cushion", backbevel=0)
        m.slab(P("-3.5,-4.0 3.5,-4.0 4.4,-3.0 4.2,3.6 -4.2,3.6 -4.4,-3.0"), -.7, 0, flat("walnut", 3), flat("walnut", 2), "walnut", 0, "frame")
    for s in (-1, 1):
        m.tube((s * 3.6, 0, 3.4), (s * 3.5, 4.3, 3.0), .42, "walnut", 6, "leg")
        sweep(m, [((s * 3.8, 0, -4.2), .42), ((s * 3.6, 4.6, -3.3), .46), ((s * 3.5, 9.0, -3.7), .42), ((s * 3.3, 13.4, -4.7), .38)], "walnut", 6, "post")
    with m.at(0, 12.3, -4.5, rx=-12):
        m.slab(P("-3.6,-1.0 3.6,-1.0 3.7,.8 0,1.5 -3.7,.8"), -.35, .35, flat("walnut", 4), flat("walnut", 3), "walnut", .15, "top")
    with m.at(0, 8.9, -3.75, rx=-6):
        m.box((-3.4, -.5, -.25), (3.4, .5, .25), "walnut", "rail")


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
