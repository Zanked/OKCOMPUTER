"""Рисование тканей: пиксели 1/4 единицы, ступени тонов, мягкие складки. Всё с зёрнами — повторный запуск даёт то же самое."""
import numpy as np


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)


def shade(c, t):
    """t < 0 — в холодную тень, t > 0 — в тёплый свет."""
    c, t = np.asarray(c, float), np.asarray(t, float)[..., None]
    lum = c.mean(-1, keepdims=True) / 255                       # светлая ткань в тени не чернеет
    dark, light = c * (.26 + .34 * lum) + np.array([14, 9, 22]) * .9, c * .45 + np.array([255, 246, 226]) * .55
    return np.where(t < 0, c + (dark - c) * np.minimum(-t, 1), c + (light - c) * np.minimum(t, 1))


_F = {}


def noise(seed, cell, w, h):
    """Гладкий шум -0.5..0.5, по ширине замкнут в кольцо: на шве рукава рисунок не рвётся."""
    if (seed, cell, w, h) not in _F:
        r = np.random.default_rng(seed * 977 + cell)
        nx, ny = max(1, round(w / cell)), h // cell + 2
        g = r.random((ny, nx))
        x, y = np.arange(w) * nx / w, np.arange(h) / cell
        ix, iy = x.astype(int), y.astype(int)
        fx, fy = x - ix, (y - iy)[:, None]
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        a = lambda j, i: g[j][:, i % nx]
        _F[seed, cell, w, h] = (a(iy, ix) * (1 - fx) + a(iy, ix + 1) * fx) * (1 - fy) + (a(iy + 1, ix) * (1 - fx) + a(iy + 1, ix + 1) * fx) * fy - .5
    return _F[seed, cell, w, h]


def tones(w, h, seed, fold=.5, grain=.16, soft=.3):
    """Свет и тень на ткани: складки сверху вниз, пятна, зерно."""
    t = noise(seed, 9, w, h) * soft + noise(seed + 5, 4, w, h) * soft * .5
    r = np.random.default_rng(seed + 11)
    n = max(2, w // 16)
    x = np.arange(w)
    for k in range(n):
        c, wd, s = (k + r.uniform(.2, .8)) * w / n, r.uniform(1.6, 3.4), r.uniform(.5, 1)
        bend = np.cumsum(r.normal(0, .16, h))
        d = (x[None] - c - bend[:, None] + w / 2) % w - w / 2
        t = t - fold * s * np.exp(-(d / wd) ** 2) * .55 + fold * s * np.exp(-((d + wd * 1.9) / wd) ** 2) * .22
    for _ in range(max(2, w * h // 500)):                        # заломы
        cx, cy, ln = r.integers(0, w), r.integers(h // 5, h), r.integers(3, 8)
        for i in range(ln):
            y = cy + (i * r.integers(0, 2)) // 2
            if y < h:
                t[y, (cx + i) % w] -= .20 * fold
                if y > 0:
                    t[y - 1, (cx + i) % w] += .10 * fold
    t = np.round(t * 9) / 9 + (r.random((h, w)) - .5) * grain * .6
    return t


class Strip:
    """Полоса вокруг тела: зад (правая половина), бок, перед, другой бок, зад (левая половина)."""

    def __init__(s, half, side, h):
        s.half, s.side, s.h, s.w = half, side, h, 4 * half + 2 * side
        s.a = np.zeros((h, s.w, 4))
        s.a[..., 3] = 255

    def span(s, face):
        h, d = s.half, s.side
        return dict(left=np.arange(h, h + d), front=np.arange(h + d, 3 * h + d), right=np.arange(3 * h + d, 3 * h + 2 * d),
                    back=np.r_[np.arange(3 * h + 2 * d, 4 * h + 2 * d), np.arange(h)], all=np.arange(s.w))[face]

    def fill(s, c):
        s.a[..., :3] = c
        return s

    def get(s, face):
        return s.a[:, s.span(face)]

    def put(s, face, x, y, c, k=1.0):
        """Точка или набор точек; всё, что вылезло за край, не рисуется."""
        x, y = np.atleast_1d(x).astype(int), np.atleast_1d(y).astype(int)
        r = s.span(face)
        m = (x >= 0) & (x < len(r)) & (y >= 0) & (y < s.h)
        c = np.broadcast_to(np.asarray(c, float), (len(x), 3))[m]
        p = s.a[y[m], r[x[m]]]
        p[:, :3] = p[:, :3] * (1 - k) + c * k
        p[:, 3] = 255
        s.a[y[m], r[x[m]]] = p

    def rect(s, face, x0, y0, x1, y1, c, k=1.0):
        """x1 и y1 не входят."""
        y, x = np.mgrid[y0:y1, x0:x1]
        s.put(face, x.ravel(), y.ravel(), c, k)

    def tint(s, face, x0, y0, x1, y1, t):
        """Темнее или светлее то, что уже есть."""
        r = s.span(face)
        x0, x1, y0, y1 = max(0, x0), min(len(r), x1), max(0, y0), min(s.h, y1)
        if x1 > x0 and y1 > y0:
            i = np.ix_(np.arange(y0, y1), r[x0:x1])
            q = s.a[i]
            q[..., :3] = shade(q[..., :3], np.full(q.shape[:2], t))
            s.a[i] = q

    def line(s, face, x0, y0, x1, y1, c, k=1.0, step=1, width=1):
        n = int(max(abs(x1 - x0), abs(y1 - y0)))
        for i in range(0, n + 1, step):
            f = i / max(1, n)
            for d in range(width):
                s.put(face, round(x0 + (x1 - x0) * f) + d, round(y0 + (y1 - y0) * f), c, k)

    def art(s, face, x, y, rows, pal, flip=False, shadow=.35):
        """Картинка из букв; '.' — прозрачно."""
        pts = [(x + (len(r) - 1 - i if flip else i), y + j, pal[ch]) for j, r in enumerate(rows) for i, ch in enumerate(r) if ch != '.']
        have = {(a, b) for a, b, _ in pts}
        if shadow:
            for a, b, _ in pts:
                if (a, b + 1) not in have:
                    s.put(face, a, b + 1, (10, 7, 14), shadow)
        for a, b, c in pts:
            s.put(face, a, b, c)

    def cut(s, face, x, y):
        """Дырка: насквозь."""
        x, y = np.atleast_1d(x), np.atleast_1d(y)
        r = s.span(face)
        m = (x >= 0) & (x < len(r)) & (y >= 0) & (y < s.h)
        s.a[y[m], r[x[m]], 3] = 0


def cloth(st, c, seed, weave='cotton', fold=.5, face='all'):
    """Покрыть полосу тканью."""
    h, w = st.h, st.w
    t = tones(w, h, seed, fold)
    y, x = np.mgrid[0:h, 0:w]
    r = np.random.default_rng(seed + 3)
    if weave == 'denim':
        t += np.where((x + y) % 4 == 0, .10, 0) - np.where((x + y) % 4 == 2, .05, 0)
    elif weave == 'knit':
        t += np.where(y % 3 == (x % 4 > 1), .13, 0) - np.where(x % 4 == 3, .17, 0)
    elif weave == 'rib':
        t += np.where(x % 3 == 2, -.28, .05)
    elif weave == 'leather':
        g = noise(seed + 9, 6, w, h)
        t += np.where(g > .2, .22, 0) + np.where(g > .32, .22, 0) - np.where(g < -.28, .14, 0)
    elif weave == 'vinyl':
        g = noise(seed + 9, 7, w, h)
        k = np.abs(np.sin((x + np.sin(y / 5.0 + seed) * 1.6) * np.pi * round(w / 9) / w))    # блики бегут сверху вниз
        t = t * .8 + np.where(k > .93, .75, 0) + np.where((k > .78) & (k <= .93), .28, 0) - np.where(k < .22, .30, 0) + np.where(g > .3, .15, 0)
    elif weave == 'fur':
        t += (r.random((h, w)) - .5) * .5 + np.where((x * 3 + y * 2 + (r.random((h, w)) * 3).astype(int)) % 5 == 0, -.22, .04)
    t += np.linspace(.05, -.10, h)[:, None]
    i = st.span(face)
    c = np.asarray(c, float)
    c = np.broadcast_to(c, (h, w, 3)) if c.ndim == 1 else c
    st.a[:, i, :3] = shade(c, t)[:, i]
    return st


def tartan(w, h, base, bands, size=14):
    """Клетка: bands — (место, ширина, цвет, сила) по обеим осям. Период подогнан под обхват, шва не видно."""
    n = max(1, round(w / size))
    u, v = (np.arange(w) * n * size / w) % size, np.arange(h) % size
    out = np.broadcast_to(np.asarray(base, float), (h, w, 3)).copy()
    for at, wd, c, k in bands:
        mx, my = ((u >= at) & (u < at + wd))[None, :, None], ((v >= at) & (v < at + wd))[:, None, None]
        twill = ((np.add.outer(np.arange(h), np.arange(w)) % 2) == 0)[..., None]
        out = np.where(mx & (twill | (k > .8)), out * (1 - k) + c * k, out)
        out = np.where(my & (~twill | (k > .8)), out * (1 - k) + c * k, out)
        out = np.where(mx & my, out * (1 - k) + c * k, out)
    return out


def leopard(w, h, seed, base, ring, core):
    """Пятна: тёмные рваные кольца с рыжей серединой."""
    r = np.random.default_rng(seed)
    out = np.broadcast_to(np.asarray(base, float), (h, w, 3)).copy()
    at = []
    for _ in range(4000):
        x, y = r.uniform(0, w), r.uniform(-2, h + 2)
        if all(min(abs(x - a), w - abs(x - a)) ** 2 + (y - b) ** 2 > 34 for a, b in at):
            at.append((x, y))
    Y, X = np.mgrid[0:h, 0:w]
    for x, y in at:
        dx = (X - x + w / 2) % w - w / 2
        rx, ry, g = r.uniform(1.7, 2.8), r.uniform(1.6, 2.5), r.uniform(0, 6.28)
        d = np.sqrt((dx / rx) ** 2 + ((Y - y) / ry) ** 2)
        a = np.arctan2(Y - y, dx)
        out[d < .62] = core
        out[(d >= .62) & (d < 1.15) & (np.cos(a * 1.0 - g) < .80)] = ring
    return out
