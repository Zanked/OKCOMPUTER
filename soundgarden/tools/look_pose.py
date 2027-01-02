"""Примерка: кто как держит инструмент. Числа отсюда же уходят в client/Holds.java — примеряем и играем одно и то же."""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from orch_models import *
from PIL import Image

V = lambda *a: np.array(a, float)
MOUTH = V(0, -1.3, -4.15)
DROP = 4                                                            # на сколько садится тот, кто на стуле: пол у него на y = 24 - DROP
# имя: масштаб, начало, куда +y, куда +z (примерно), левая кисть, правая кисть (единицы инструмента), сидит всегда, где смычок касается струн (y)
HOLD = {
    "violin": (.62, V(4.4, -.1, -5.6), V(.60, .02, -.80), V(-.30, -.95, 0), V(0, 12, -.9), None, 0, -.9),
    "cello": (.74, V(.9, 12.4, -7.8), V(.13, -.95, .28), V(0, -.2, -1), V(.8, 11.5, -.6), None, 1, -.9),
    "contrabass": (1.02, V(2.8, 12.6, -7.4), V(.12, -.97, .16), V(-.25, -.2, -1), V(1.0, 12.4, -.6), None, 0, -.9),
    "flute": (.66, MOUTH + V(0, 0, -.9), V(.95, -.10, .28), V(0, -.55, -.83), V(0, -4.9, -.5), V(0, -12.6, -.5), 0, None),
    "oboe": (.70, MOUTH + V(0, 0, -.1), V(0, -.74, .67), V(0, -.67, -.74), V(.3, -7.0, -.8), V(-.3, -13.2, -.8), 0, None),
    "clarinet": (.72, MOUTH + V(0, 0, -.1), V(0, -.76, .65), V(0, -.65, -.76), V(.3, -7.0, -.8), V(-.3, -13.2, -.8), 0, None),
    "bassoon": (.74, None, V(.36, -.92, .10), V(0, 0, 1), V(.9, -.5, .9), V(.8, -11.5, .9), 1, None),
    "sax": (.74, MOUTH + V(0, .1, -1.0), V(.10, -.98, .16), V(0, 0, 1), V(0, -6.6, -4.6), V(0, -11.5, -5.0), 0, None),
    "trumpet": (.72, MOUTH, V(0, -1, .05), V(0, .05, -1), V(.2, -2.6, 6.4), V(-.6, -1.2, 8.2), 0, None),
    "trombone": (.76, MOUTH, V(.10, -1, .10), V(-.05, .14, -1), V(.4, -1.1, 3.6), V(0, -1.1, 5.6), 0, None),
    "horn": (.86, MOUTH, V(0, -1, .1), V(.10, .12, -1), V(1.6, -3.0, 4.4), V(-5.6, -9.0, 1.6), 1, None),
    "tuba": (.92, MOUTH, V(.04, -1, 0), V(-.42, 0, -.9), V(-3.2, -6.5, 5.6), V(-.3, -4.0, 3.2), 1, None),
}
# глазами игрока: масштаб, начало (доли блока: вправо, вверх, к себе), куда +y, куда +z, наклон рук
OWN = {
    "violin": (.72, V(-.17, -.33, -.62), V(-.22, .16, -.96), V(.12, .96, .2)),
    "cello": (.74, V(-.06, -.40, -.98), V(-.24, .92, -.20), V(.10, .30, .95)),
    "contrabass": (.86, V(-.08, -.42, -1.12), V(-.24, .93, -.18), V(.10, .30, .95)),
    "flute": (.74, V(-.27, -.25, -.68), V(-.97, .08, .20), V(.02, .60, .80)),
    "oboe": (.74, V(.36, -.14, -.70), V(.84, .42, .36), V(-.10, .55, .83)),
    "clarinet": (.74, V(.36, -.14, -.70), V(.84, .42, .36), V(-.10, .55, .83)),
    "bassoon": (.64, V(.04, -.10, -.92), V(.42, .90, .05), V(.05, 0, 1)),
    "sax": (.76, V(.16, -.07, -.66), V(.34, .90, .22), V(.62, -.10, .78)),
    "trumpet": (.84, V(.20, -.27, -.52), V(0, .98, .10), V(-.62, .12, -.78)),
    "trombone": (.72, V(.40, -.24, -.62), V(-.34, .92, .10), V(-.84, -.10, -.50)),
    "horn": (.78, V(.14, -.10, -.52), V(0, .97, .16), V(-.34, .05, -.93)),
    "tuba": (.66, V(.12, -.20, -.50), V(0, .99, .05), V(-.34, .05, -.93)),
}


def frame(y, hint):
    y = y / np.linalg.norm(y)
    z = hint - y * hint.dot(y)
    z /= np.linalg.norm(z)
    return np.array([np.cross(y, z), y, z]).T


def moved(m, R, o, s=1.0):
    out = Mesh(m.a)
    for n, fs in m.parts:
        out.parts.append((n, [(np.array([R @ (np.array(p, float) * s) + o for p in q]), uv) for q, uv in fs]))
    return out


FLIP = np.diag([1., -1, -1])


def put(m, R, o, s=1.0):
    """Оси модели игрока -> оси просмотра: y вверх, лицом к зрителю."""
    return moved(m, FLIP @ R, FLIP @ np.array(o, float) + V(0, 24, 0), s)


def rot(x=0, y=0, z=0):
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


def limb(a, lo, hi, mat):
    m = Mesh(a)
    m.box(lo, hi, mat, "limb")
    return m


def arm(a, t, sx, part=1.0, mat="navy"):
    """Рука ровно до кисти: плечо на месте, длина подгоняется."""
    d = np.array(t, float) - V(sx, 2, 0)
    n = np.linalg.norm(d)
    R = rot(-math.acos(max(-1, min(1, d[1] / n))), math.atan2(-d[0], -d[2]))
    k = max(.62, min(1.12, (n + .6) / 10))
    lo, hi = ((-3, -2, -2), (1, 10, 2)) if sx < 0 else ((-1, -2, -2), (3, 10, 2))
    m = limb(a, (lo[0], lo[1] * k, lo[2]), (hi[0], hi[1] * k, hi[2]), mat)
    return put(m, R, (sx, 2, 0))


def man(a, left, right, sit=False):
    dy = V(0, DROP if sit else 0, 0)
    out = [put(limb(a, (-4, -8, -4), (4, 0, 4), "cream"), np.eye(3), dy), put(limb(a, (-4, 0, -2), (4, 12, 2), "graphite"), np.eye(3), dy)]
    face = Mesh(a)
    for x in (-2, 2):
        face.box((x - .8, -4.2, -4.1), (x + .8, -3.2, -3.9), "graphite", "eye")
    face.box((-1, -1.7, -4.1), (1, -1.0, -3.9), "cherry", "lips")
    out.append(put(face, np.eye(3), dy))
    out += [moved(arm(a, right, -5), np.eye(3), -dy, 1), moved(arm(a, left, 5), np.eye(3), -dy, 1)]
    for sx in (-1.9, 1.9):
        if sit:
            out.append(put(limb(a, (-2, -2, -8), (2, 2, 2), "rug"), rot(0, .22 if sx < 0 else -.22), V(sx, 12, 0) + dy))
            k = rot(0, .22 if sx < 0 else -.22) @ V(0, 0, -6)
            out.append(put(limb(a, (-2, -2, -2.01), (2, 8, 2.01), "rug"), rot(0, .22 if sx < 0 else -.22), V(sx, 12, 0) + k + dy))
        else:
            out.append(put(limb(a, (-2, 0, -2), (2, 12, 2), "rug"), np.eye(3), (sx, 12, 0)))
    if sit:
        m = Mesh(a)
        orch_chair(m)
        out.append(moved(m, np.eye(3), V(0, 0, 0), 1))
    return out


def scene(n, t=.5, own=False):
    a = Atlas(256)
    from gen_hold import MODELS
    s, o, y, h, L, R, sit, touch = HOLD[n]
    if own:
        s, o, y, h = OWN[n]
        o = o * 16
    F = frame(y, h)
    if o is None:
        o = MOUTH - F @ V(-4.9, 5.2, 3.7) * s
    seat = sit or n not in ("sax", "contrabass")
    place = (lambda m, R_, o_, k=1.0: moved(m, R_, o_, k)) if own else (lambda m, R_, o_, k=1.0: put(m, R_, o_ + V(0, DROP if seat else 0, 0), k))
    ms = [place(f(a), F, o, s) for f in MODELS[n]]
    at = lambda p: F @ p * s + o
    left = at(L)
    if touch is not None:
        C = at(V(0, touch, TOP[n]))
        d = F @ V(1, 0, 0)
        d = d if (d[0] > 0) != own else -d                                   # от правой руки к левой
        bs = BOW[n] * s / HOLD[n][0]
        right = C - d * (5 + 12 * t) * bs
        B = np.array([np.cross(d, -F[:, 2]), d, -F[:, 2]]).T
        ms.append(place(bow(a), B, right + F[:, 2] * .8 * bs, bs))
    else:
        right = at(R)
    if own:
        for to, e, sx in ((right, V(.42, -.80, .36), -5), (left, V(-.42, -.80, .36), 5)):
            e = e / np.linalg.norm(e)
            to = to + V(0, -1.0, -.6) * s
            f = frame(-e, V(0, .6, .8))
            k = max(.42, min(.85, -to[2] * .046))
            lo, hi = ((-1.5, 0, -2), (1.5, 12, 2))
            ms.append(moved(limb(a, (lo[0], -11.5, lo[2]), (hi[0], .5, hi[2]), "navy"), f, to, k))
        return ms
    print(n, "левая", round(float(np.linalg.norm(left - V(5, 2, 0))), 1), "правая", round(float(np.linalg.norm(right - V(-5, 2, 0))), 1), "низ", round(float(max(at(V(0, -20 if touch is None else -7.8 - 4.5, 0))[1], 0)), 1))
    return man(a, left, right, seat) + ms


TOP = {"violin": 2.5, "cello": 3.5, "contrabass": 3.8}                 # высота струн у подставки
BOW = {"violin": .62, "cello": .70, "contrabass": .74}


def own(n, size=(480, 270)):
    return render(scene(n, own=True), size, (0, 0, 0), (0, 0, -10), 70)


def java():
    """Те же числа — в игру."""
    f = lambda v: "v(" + ", ".join(f"{float(x):.3f}F" for x in v) + ")"
    rows = []
    for n in ("violin", "cello", "contrabass", "flute", "oboe", "clarinet", "bassoon", "sax", "trumpet", "horn", "trombone", "tuba"):   # порядок как в Hit
        s, o, y, h, L, R, sit, touch = HOLD[n]
        if o is None:
            o = MOUTH - frame(y, h) @ V(-4.9, 5.2, 3.7) * s
        t, p, a, b = OWN[n]
        rows.append(f"        new Hold({s:.3f}F, {f(o)}, {f(y)}, {f(h)}, {f(L)}, {f(R if R is not None else (0, 0, 0))}, {str(bool(sit)).lower()}, {touch if touch is not None else 0:.2f}F, {TOP.get(n, 0)}F, {BOW.get(n, 0)}F,\n            {t:.3f}F, {f(p * 16)}, {f(a)}, {f(b)})")
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/java/com/soundgarden/client/Holds.java")
    src = open(path).read()
    a, b = src.index("    private static final Hold[] ALL = {\n"), src.index("\n    };")
    open(path, "w").write(src[:a] + "    private static final Hold[] ALL = {\n" + ",\n".join(rows) + src[b:])


if __name__ == "__main__":
    if sys.argv[1:] == ["java"]:
        java()
        sys.exit()
    if sys.argv[1:] == ["eyes"]:
        l = [own(n) for n in HOLD]
        Image.fromarray(np.vstack([np.hstack(l[i:i + 3]) for i in range(0, 12, 3)])).save("/home/claude/preview/eyes.png")
        sys.exit()
    rows = []
    for eye in ((16, 26, 46), (-44, 30, 22)):
        rows.append(np.hstack([render(scene(n), (400, 420), eye, (0, 16, 4), 40, ground=2) for n in HOLD]))
    im = np.vstack([rows[0][:, :2400], rows[0][:, 2400:], rows[1][:, :2400], rows[1][:, 2400:]])
    Image.fromarray(im).save("/home/claude/preview/holds.png")
