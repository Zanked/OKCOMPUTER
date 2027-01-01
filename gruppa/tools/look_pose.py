"""Примерка: кто как держит инструмент. Числа отсюда же уходят в client/Holds.java — примеряем и играем одно и то же."""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from orch_models import *
from PIL import Image

V = lambda *a: np.array(a, float)
MOUTH = V(0, -1.3, -4.2)
# имя: масштаб, начало, куда +y, куда +z (примерно), левая кисть, правая кисть (единицы инструмента), сидит, где смычок касается струн (y)
HOLD = {
    "violin": (.62, V(4.6, -.2, -5.8), V(.60, .02, -.80), V(-.30, -.95, 0), V(0, 12, -2.6), None, 0, 1.5),
    "cello": (.74, V(1.4, 13.2, -7.6), V(.17, -.95, .24), V(0, -.2, -1), V(1.6, 11.5, -1.6), None, 1, -.3),
    "contrabass": (1.05, V(4.2, 11.9, -7.0), V(.10, -.97, .20), V(-.25, -.2, -1), V(1.8, 13, -1.6), None, 0, -.3),
    "flute": (.70, MOUTH + V(0, -.5, -1.0), V(.94, -.20, .26), V(0, -.7, -.7), V(0, -4.5, -3.4), V(0, -11.5, -3.0), 0, None),
    "oboe": (.72, MOUTH + V(0, 0, -.3), V(0, -.78, .62), V(0, -.62, -.78), V(1.2, -8.5, -2.6), V(-1.0, -14.5, -2.2), 0, None),
    "clarinet": (.74, MOUTH + V(0, 0, -.3), V(0, -.82, .57), V(0, -.57, -.82), V(1.2, -8.5, -2.6), V(-1.0, -14.5, -2.2), 0, None),
    "bassoon": (.8, None, V(.34, -.94, .05), V(0, 0, 1), V(-1.6, 0, 1.8), V(.8, -9.5, 2.4), 1, None),
    "sax": (.80, MOUTH + V(0, .1, -1.2), V(.12, -.98, .12), V(0, 0, 1), V(-.6, -8, -2.2), V(.6, -13, -2.6), 0, None),
    "trumpet": (.72, MOUTH + V(0, 0, -.2), V(0, -1, .05), V(0, .05, -1), V(1.6, -4.2, 6.6), V(-2.4, -3.4, 6.6), 0, None),
    "trombone": (.80, MOUTH + V(0, 0, -.2), V(0, -1, .08), V(0, .08, -1), V(1.4, -4.0, 2.6), V(-1.6, -3.6, 6.6), 0, None),
    "horn": (.92, MOUTH + V(0, 0, -.2), V(0, -1, .1), V(.12, .1, -1), V(3.4, -5.0, 4.0), V(-5.4, -8.4, 3.6), 1, None),
    "tuba": (.95, MOUTH + V(0, 0, -.2), V(.05, -1, 0), V(-.75, 0, -.66), V(-3.8, -8, 5.6), V(-.4, -4.4, 2.4), 1, None),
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


# глазами игрока: наклон взгляда и поворот (градусы), глаза относительно настоящих (пиксели: влево, вниз, назад)
EYES = {"violin": (6, -14, V(0, -2.5, 1)), "cello": (25, 0, V(0, 0, 3)), "contrabass": (15, -8, V(0, 0, 3)), "flute": (8, 10, V(0, -3, 4)), "oboe": (29, 0, V(0, -1, 3)), "clarinet": (29, 0, V(0, -1, 3)), "bassoon": (20, 14, V(0, 0, 4)),
        "sax": (31, 0, V(0, 0, 3)), "trumpet": (8, 0, V(0, -3, 5)), "trombone": (8, 4, V(-1, -3.5, 5)), "horn": (20, 4, V(0, -1, 4)), "tuba": (11, 20, V(2, -1, 6))}


def man(a, left, right, sit=False, head=(0, 0), only=False):
    if only:
        sit, skip = False, True
    out = [put(limb(a, (-4, -8, -4), (4, 0, 4), "cream"), rot(*head), (0, 0, 0)), put(limb(a, (-4, 0, -2), (4, 12, 2), "graphite"), np.eye(3), (0, 0, 0))]
    for t, sx, lo, hi in ((right, -5, (-3, -2, -2), (1, 10, 2)), (left, 5, (-1, -2, -2), (3, 10, 2))):
        d = np.array(t, float) - V(sx, 2, 0)
        n = np.linalg.norm(d)
        R = rot(-math.acos(max(-1, min(1, d[1] / n))), math.atan2(-d[0], -d[2]))
        out.append(put(limb(a, lo, hi, "navy"), R, (sx, 2, 0)))
    if only:
        return out[2:]
    for sx in (-1.9, 1.9):
        out.append(put(limb(a, (-2, 0, -2), (2, 12, 2), "rug"), rot(-1.45 if sit else 0, (.42 if sx < 0 else -.42) if sit else 0), (sx, 12, 0)))
    if sit:
        m = Mesh(a)
        stool(m, 0, 9.3, 3.8, 3.2)
        out.append(moved(m, np.eye(3), V(0, 0, -1), 1 / .9375))
    return out


def scene(n, t=.5, only=False):
    a = Atlas(128)
    from gen_hold import MODELS
    s, o, y, h, L, R, sit, touch = HOLD[n]
    F = frame(y, h)
    if n == "bassoon":
        o = MOUTH - F @ V(-4.9, 5.2, 3.7) * s
    ms = [put(f(a), F, o, s) for f in MODELS[n]]
    at = lambda p: F @ p * s + o
    left = at(L)
    if touch is not None:
        C = at(V(0, touch, {"violin": 2.2, "cello": 3.2, "contrabass": 3.5}[n]))
        d = F @ V(1, 0, 0)
        d = d if d[0] > 0 else -d                                            # от правой руки к левой
        bs = .62 if n == "violin" else .72
        right = C - d * (5 + 12 * t) * bs
        B = np.array([np.cross(d, -F[:, 2]), d, -F[:, 2]]).T
        ms.append(put(bow(a), B, right, bs))
    else:
        right = at(R)
    print(n, "левая", round(float(np.linalg.norm(left - V(5, 2, 0))), 1), "правая", round(float(np.linalg.norm(right - V(-5, 2, 0))), 1), "конец", np.round(at(V(0, 19 if touch is not None else -18, 0)), 1))
    return man(a, left, right, sit, only=only) + ms


def own(n, size=(400, 225)):
    look, turn_, off = EYES[n]
    e = V(0, -3.6, 0) + off
    eye = FLIP @ e + V(0, 24, 0)
    l, t = math.radians(look), math.radians(turn_)                           # поворот вправо — к правой руке (в просмотре -x)
    d = V(-math.sin(t) * math.cos(l), -math.sin(l), math.cos(t) * math.cos(l))
    return render(scene(n, only=True), size, tuple(eye), tuple(eye + d * 10), 70)


def java():
    """Те же числа — в игру."""
    f = lambda v: ", ".join(f"{float(x):.3f}F" for x in v)
    rows = []
    for n, (s, o, y, h, L, R, sit, touch) in HOLD.items():
        if o is None:
            o = MOUTH - frame(y, h) @ V(-4.9, 5.2, 3.7) * s
        look, turn_, off = EYES[n]
        rows.append(f"        new Hold({s:.3f}F, v({f(o)}), v({f(y)}), v({f(h)}), v({f(L)}), v({f(R if R is not None else (0, 0, 0))}), {str(bool(sit)).lower()}, {touch if touch is not None else 0:.2f}F, { {'violin': 2.2, 'cello': 3.2, 'contrabass': 3.5}.get(n, 0) }F, { {'violin': .62, 'cello': .72, 'contrabass': .72}.get(n, 0) }F, {look}, {turn_}, v({f(off)}))")
    src = """package com.gruppa.client;

import com.gruppa.music.Hit;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Как держат инструменты оркестра. Числа примерены в tools/look_pose.py и записаны оттуда: править там. Оси модели игрока, пиксели. */
final class Holds {
    /** scale — размер; o — начало инструмента; y, z — куда смотрят его оси; left, right — где на нём руки; touch, top — где смычок касается струн; bow — размер смычка; остальное — взгляд от первого лица. */
    record Hold(float scale, float[] o, float[] y, float[] z, float[] left, float[] right, boolean sits, float touch, float top, float bow, float look, float turn, float[] eye) {
        Vector3f at() { return new Vector3f(o); }
        Matrix3f frame() { return axes(new Vector3f(y), new Vector3f(z)); }
        Vector3f point(Matrix3f f, float[] p, float dy) { return f.transform(new Vector3f(p[0], p[1] + dy, p[2]).mul(scale)).add(o[0], o[1], o[2]); }
    }

    static Matrix3f axes(Vector3f y, Vector3f hint) {
        y.normalize();
        Vector3f z = new Vector3f(hint).sub(new Vector3f(y).mul(hint.dot(y))).normalize();
        return new Matrix3f(new Vector3f(y).cross(z), y, z);
    }

    private static float[] v(float... x) { return x; }

    private static final Hold[] ALL = {
""" + ",\n".join(rows) + """
    };

    /** Инструмент, который держат в руках (от скрипки до тубы), или null. */
    static Hold of(int inst) { return inst >= Hit.VIOLIN && inst <= Hit.TUBA ? ALL[inst - Hit.VIOLIN] : null; }

    private Holds() {}
}
"""
    open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/java/com/gruppa/client/Holds.java"), "w").write(src)


if __name__ == "__main__":
    java()
    if sys.argv[1:] == ["eyes"]:
        l = [own(n) for n in HOLD]
        Image.fromarray(np.vstack([np.hstack(l[i:i + 3]) for i in range(0, 12, 3)])).save("/home/claude/preview/eyes.png")
        sys.exit()
    rows = []
    for eye in ((16, 26, 46), (-44, 30, 22)):
        rows.append(np.hstack([render(scene(n), (300, 380), eye, (0, 17, 4), 40, ground=2) for n in HOLD]))
    im = np.vstack([np.hstack([r[:, :1800] for r in rows[:1]]), rows[0][:, 1800:], rows[1][:, :1800], rows[1][:, 1800:]])
    Image.fromarray(im).save("/home/claude/preview/holds.png")
