"""Сборка вещей из оболочек и коробочек. Координаты — 1/16 блока от сустава, +z — вперёд, рисунок — 4 точки на единицу."""
import numpy as np

PX = 4


def light(n):
    """Нарисованный свет для вешалки: как у остальных моделей."""
    return int(round(n[0] ** 2 * 186 + n[2] ** 2 * 209 + n[1] ** 2 * (232 if n[1] > 0 else 148)))


class Part:
    def __init__(s, pivot=(0, 0, 0)):
        s.p, s.q = pivot, []                                   # грань: 4 точки, картинка, 4 места на ней

    def quad(s, pts, img, uv=None):
        pts = np.array(pts, float)
        h, w = img.shape[:2]
        s.q.append((pts, img, np.array([(0, h), (w, h), (w, 0), (0, 0)] if uv is None else uv, float)))

    def shell(s, strip, top, low, bottom, high=None, x=0.0, z=0.0, caps=None, turn=None, step=None):
        """Полоса вокруг. top = (высота, полуширина, полуглубина[, глубина спереди]), low = то же снизу. caps — (верх, низ) цвета."""
        def ring(r):
            y, a, b = r[:3]
            f = r[3] if len(r) > 3 else b
            return [(x, y, z - b), (x - a, y, z - b), (x - a, y, z + f), (x + a, y, z + f), (x + a, y, z - b), (x, y, z - b)]
        R = [ring(top)] + [ring(r) for r in (step or [])] + [ring(low)]
        ys = [r[0][1] for r in R]
        cuts = [0, strip.half, strip.half + strip.side, 3 * strip.half + strip.side, 3 * strip.half + 2 * strip.side, strip.w]
        t = lambda p: p if turn is None else turn(np.array(p))
        for k in range(len(R) - 1):
            v0, v1 = [(ys[0] - ys[j]) / (ys[0] - ys[-1]) * strip.h for j in (k, k + 1)]
            for i in range(5):
                a, b = cuts[i], cuts[i + 1]
                s.quad([t(R[k + 1][i]), t(R[k + 1][i + 1]), t(R[k][i + 1]), t(R[k][i])], strip.a, [(a, v1), (b, v1), (b, v0), (a, v0)])
        if caps:
            for c, r, up in ((caps[0], R[0], True), (caps[1], R[-1], False)):
                if c is None:
                    continue
                q = [r[1], r[2], r[3], r[4]]
                s.quad([t(p) for p in (q if up else q[::-1])], flat(c))
        return s

    def box(s, lo, hi, paint, turn=None, skip=''):
        """Коробочка. paint — цвет или {'front': картинка, ...}; недостающее — по 'all'."""
        (x0, y0, z0), (x1, y1, z1) = lo, hi
        F = dict(front=[(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], back=[(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)],
                 left=[(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], right=[(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)],
                 top=[(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)], bottom=[(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)])
        for k, p in F.items():
            if k in skip.split():
                continue
            g = paint.get(k, paint.get('all')) if isinstance(paint, dict) else paint
            s.quad([p_ if turn is None else turn(np.array(p_)) for p_ in p], g if isinstance(g, np.ndarray) and g.ndim == 3 else flat(g))
        return s

    def spike(s, at, n, size, high, c):
        """Шип: четыре треугольника."""
        at, n = np.array(at, float), np.array(n, float) / np.linalg.norm(n)
        u = np.cross(n, (0, 1, 0) if abs(n[1]) < .9 else (1, 0, 0))
        u /= np.linalg.norm(u)
        v = np.cross(n, u)
        b = [at + (u * a + v * d) * size for a, d in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        tip = at + n * high
        for i in range(4):
            s.quad([b[i], b[(i + 1) % 4], tip, tip], flat(c))
        return s

    def mirror(s):
        """Такая же деталь для другой стороны."""
        o = Part((-s.p[0], s.p[1], s.p[2]))
        for p, g, uv in s.q:
            o.q.append(((p * [-1, 1, 1])[[1, 0, 3, 2]], g, uv[[1, 0, 3, 2]]))
        return o

    def done(s):
        pos, nor, sh, uv, img = [], [], [], [], []
        for p, g, t in s.q:
            n = np.cross(p[1] - p[0], p[2] - p[0])
            if np.linalg.norm(n) < 1e-9:
                n = np.cross(p[2] - p[0], p[3] - p[0])
            n = n / np.linalg.norm(n)
            pos.append(p / 16)
            nor.append(n)
            sh.append([light(n)] * 4)
            uv.append(t)
            img.append(g)
        k = len(pos)
        return dict(p=tuple(np.array(s.p, float) / 16), pos=np.array(pos, 'f4'), nor=np.array(nor, 'f4'), shade=np.array(sh, 'u1'), extra=np.zeros((k, 5), 'u1'), uv=np.array(uv, 'f4'), img=img)


_flat = {}


def flat(c):
    """Одноцветный лоскуток: один на цвет."""
    c = tuple(int(round(v)) for v in c)
    if c not in _flat:
        _flat[c] = np.array(np.broadcast_to(np.array(c + (255,), float), (4, 4, 4)))
    return _flat[c]


def rot(axis, deg, about=(0, 0, 0)):
    a, o = np.radians(deg), np.array(about, float)
    c, s = np.cos(a), np.sin(a)
    m = dict(x=[[1, 0, 0], [0, c, -s], [0, s, c]], y=[[c, 0, s], [0, 1, 0], [-s, 0, c]], z=[[c, -s, 0], [s, c, 0], [0, 0, 1]])[axis]
    m = np.array(m)
    return lambda p: m @ (p - o) + o


def both(*f):
    def g(p):
        for h in f:
            p = h(p)
        return p
    return g
