"""Лёгкие модели «Группы»: выдавленные контуры, цилиндры, тарелки, трубки. Каждая деталь — замкнутое тело (проверяется), фактуры — 2 px на единицу.
Оси: x — вправо, y — вверх, z — на зрителя. Единица — 1/16 блока (у гитар свой масштаб, ставится в json)."""
import math, zlib
import numpy as np

PX = 2
FAR = [False]                                                 # рисуем упрощённую копию для дальних


def far():
    return FAR[0]


def hx(s):
    return np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in s.split()], float)


# семь тонов от тёплой тени к сливочному свету
RAMP = {k: hx(v) for k, v in dict(
    cherry="4A141C 6E1C24 93262C B53636 CC4A44 DD6A5C EC9480", mint="2F5B53 45796D 5E9788 7AB3A2 97C9B8 B5DBCC D4ECE0",
    honey="6A3A12 8E521A B26F24 D08E34 E3AA50 F0C678 F9E0A8", sky="2C4A6C 3F658C 5583AB 71A1C6 92BCDA B4D3E8 D6E8F3",
    sakura="7C3F50 9F5668 BF7484 D89AA4 E8B5BA F3CECF FBE5E2", graphite="17161B 222128 2F2E37 3E3D48 52515E 6C6B79 908F9C",
    cream="8A7C68 A89A82 C4B69C D9CDB4 E7DDC8 F1EADA FAF6EC", walnut="24140E 3A2116 53301F 6E432B 8A5A3B A67650 C4966E",
    maple="7A4E24 9B6933 BB8747 D3A360 E3BC80 EFD3A2 F8E8C8", steel="35363C 505259 6D7078 8D9199 AEB2B9 CCD0D5 EAEDF0",
    brass="5A3A0E 7C5415 A07420 C2952F DCB44C EED07A FBEBB0", rubber="0F0F12 18181C 222227 2E2E34 3C3C43 4E4E56 666670",
    head="9A948A B2ADA2 C8C4B9 D9D6CC E6E4DC F0EFE9 F9F8F5", tweed="5E4524 7A5C32 967544 B08E5A C6A673 D8BD91 E8D5B2",
    cloth="3A2C26 4C3A31 604A3E 775D4D 8D7160 A68A77 C0A793", plum="33182A 4B2239 65304A 82425E 9E5974 B97890 D3A0B2",
    rug="4C1A1E 6A262A 873638 A34A48 B9625C CC8074 DEA494", navy="141E30 1E2C44 2B3E5C 3B5376 506C92 6F8BAE 97AFCA",
    rosewood="1E110D 2E1A13 40261B 543426 684434 7E5744 987060", lamp="7A1410 A82018 D43A26 F0603A FA8C58 FFB888 FFE0C4",
    gold="6E4012 9C621C C88C2E E3AE48 F3CC6E FBE39C FFF4CC", silver="4C505C 707682 969DA8 B8BEC7 D4D9DF EAEDF0 FAFBFC", ebony="1C1B23 282731 373643 4A4957 626171 84838F ABAAB4",
    mahogany="3C1613 57201A 763024 954533 B36047 CE8465 E6AE8F", amber="5C2E12 86461C AF642A CD843C E4A65A F3C888 FBE5BC", ivory="A99C86 C4B8A2 DCD2BF ECE4D5 F5F0E5 FAF7F0 FEFDFA").items()}
_F = {}


def _field(seed, cell, n=256):
    if (seed, cell) not in _F:
        r = np.random.default_rng(seed * 31 + cell)
        g = n // cell
        a = r.random((g, g))
        y, x = np.mgrid[0:n, 0:n] / cell
        iy, ix = y.astype(int), x.astype(int)
        fy, fx = y - iy, x - ix
        fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
        G = lambda j, i: a[j % g, i % g]
        _F[seed, cell] = (G(iy, ix) * (1 - fx) + G(iy, ix + 1) * fx) * (1 - fy) + (G(iy + 1, ix) * (1 - fx) + G(iy + 1, ix + 1) * fx) * fy - .5
    return _F[seed, cell]


def noise(seed, cell, w, h, ox=0, oy=0):
    f = _field(seed, cell)
    return np.take(np.take(f, (np.arange(h) + int(oy)) % 256, 0), (np.arange(w) + int(ox)) % 256, 1)


def tone(mat, t):
    """Тон 0..6 -> цвет, с шагом в половину тона: ступени, а не гладкая заливка."""
    r = RAMP[mat]
    t = np.clip(np.round(np.asarray(t) * 2) / 2, 0, 6)
    i = np.minimum(t.astype(int), 5)
    f = (t - i)[..., None]
    return r[i] * (1 - f) + r[i + 1] * f


def paint(mat, w, h, base=3.4, edge=True, grain=0.5, seed=0, flow="v"):
    """Ровная краска: широкие мягкие пятна, светлая верхняя кромка, тёмная нижняя."""
    sd = zlib.crc32(mat.encode()) % 97 + seed
    Y, X = np.mgrid[0:h, 0:w]
    t = base + grain * (1.5 * noise(sd, 16, w, h, seed * 37) + 0.9 * noise(sd + 1, 4, w, h, seed * 17))
    if flow == "v" and h > 3:
        t = t + 0.8 * (0.5 - (Y + .5) / h)
    if edge:
        t = t + 0.9 * (Y == 0) - 0.9 * (Y == h - 1) * (h > 1)
    return tone(mat, t)


def wood(mat, w, h, base=3.3, along="y", seed=0):
    Y, X = np.mgrid[0:h, 0:w]
    a, b = (Y, X) if along == "y" else (X, Y)
    f = _field(41 + seed, 2)
    line = f[(b * 2 + 11) % 256, (a // 6 + 5) % 256]
    return tone(mat, base + 2.0 * line + 0.8 * noise(43 + seed, 8, w, h))


# ================================================================= атлас
class Atlas:
    def __init__(s, size):
        s.size, s.img = size, np.zeros((size, size, 4))
        s.free = [(0, 0, size, size)]
        s.cache = {}

    def add(s, c, key=None):
        """Картинка h x w x 3 (или 4) -> прямоугольник в атласе, с каймой в 1 px, чтобы края не подсвечивали соседей."""
        if key is not None and key in s.cache:
            return s.cache[key]
        c = np.asarray(c, float)
        h, w = c.shape[:2]
        if key is None:                                       # одинаковые картинки кладём один раз
            key = (w, h, zlib.crc32(c.tobytes()), zlib.adler32(c.tobytes()))
            if key in s.cache:
                return s.cache[key]
        if c.shape[2] == 3:
            c = np.dstack([c, np.full((h, w), 255.)])
        p = np.pad(c, ((1, 1), (1, 1), (0, 0)), mode="edge")
        W, H = w + 2, h + 2
        best = min(((min(q[2] - W, q[3] - H), q[1], q) for q in s.free if q[2] >= W and q[3] >= H), default=None)
        if best is None:
            raise SystemExit("атлас %d мал: %d x %d" % (s.size, w, h))
        x, y, fw, fh = q = best[2]
        s.free.remove(q)
        if fw - W < fh - H:                                   # режем остаток вдоль длинной стороны
            s.free += [(x + W, y, fw - W, H), (x, y + H, fw, fh - H)]
        else:
            s.free += [(x + W, y, fw - W, fh), (x, y + H, W, fh - H)]
        s.free = [q for q in s.free if q[2] > 2 and q[3] > 2]
        s.img[y:y + H, x:x + W] = p
        r = (x + 1, y + 1, w, h)
        if key is not None:
            s.cache[key] = r
        return r


# ================================================================= сетка
class Mesh:
    def __init__(s, atlas):
        s.a = atlas
        s.parts = []                                          # (имя, [(точки 3-4 x 3, uv в пикселях атласа)])
        s.f = None
        s.m = np.eye(4)

    def solid(s, name):
        s.f = []
        s.parts.append((name, s.f))

    def quad(s, p, uv):
        p = np.asarray(p, float)
        p = (np.c_[p, np.ones(len(p))] @ s.m.T)[:, :3]
        s.f.append((p, np.asarray(uv, float)))

    # --------------------------------------------------------------- преобразования
    def at(s, x=0, y=0, z=0, rx=0, ry=0, rz=0):
        a, b, c = map(math.radians, (rx, ry, rz))
        X = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
        Y = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
        Z = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
        m = np.eye(4)
        m[:3, :3] = Y @ X @ Z
        m[:3, 3] = x, y, z
        old = s.m
        s.m = old @ m
        mesh = s

        class Back:
            def __enter__(self): return mesh
            def __exit__(self, *e): mesh.m = old
        return Back()

    @staticmethod
    def rect(r, u0=0, v0=0, u1=1, v1=1):
        x, y, w, h = r
        return [(x + u0 * w, y + v0 * h), (x + u0 * w, y + v1 * h), (x + u1 * w, y + v1 * h), (x + u1 * w, y + v0 * h)]

    # --------------------------------------------------------------- тела
    def box(s, lo, hi, tex, name="box"):
        """tex: функция(сторона, w, h) -> картинка, или имя материала."""
        s.solid(name)
        x0, y0, z0 = lo
        x1, y1, z1 = hi
        n = lambda v: max(1, int(round(v * PX)))
        W, H, L = n(x1 - x0), n(y1 - y0), n(z1 - z0)
        if isinstance(tex, str):
            mat = tex
            tex = lambda side, w, h: paint(mat, w, h, {"up": 4.2, "down": 2.4}.get(side, 3.4), edge=side not in ("up", "down"))
            key = lambda side, w, h: (mat, side in ("up", "down") and side, w, h)
        else:
            key = lambda side, w, h: None
        def r(side, w, h): return Mesh.rect(s.a.add(tex(side, w, h), key(side, w, h)))
        s.quad([(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)], r("front", W, H))
        s.quad([(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)], r("back", W, H))
        s.quad([(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)], r("right", L, H))
        s.quad([(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)], r("left", L, H))
        s.quad([(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], r("up", W, L))
        s.quad([(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)], r("down", W, L))

    def slab(s, out, z0, z1, front, back, side, bevel=0.0, name="slab", backbevel=None, rim=None):
        """Контур out (против часовой, если смотреть спереди), выдавленный от z0 до z1, со скошенной кромкой.
        rim — другой цвет скоса спереди (кант); front, back — функции(x, y массивы) -> цвет; side — материал."""
        s.solid(name)
        out = np.asarray(out, float)
        n = len(out)
        bb = bevel if backbevel is None else backbevel
        fi, bi = inset(out, bevel), inset(out, bb)
        lo, hi = out.min(0), out.max(0)
        w, h = int(math.ceil((hi[0] - lo[0]) * PX)), int(math.ceil((hi[1] - lo[1]) * PX))
        X, Y = np.meshgrid(lo[0] + (np.arange(w) + .5) / PX, hi[1] - (np.arange(h) + .5) / PX)
        rf, rb = s.a.add(front(X, Y)), s.a.add(back(X, Y))
        uv = lambda r, p: [(r[0] + min(r[2], max(0, (q[0] - lo[0]) * PX)), r[1] + min(r[3], max(0, (hi[1] - q[1]) * PX))) for q in p]
        for t in triangles(fi):
            p = fi[list(t)]
            s.quad([(x, y, z1) for x, y in p], uv(rf, p))
        for t in triangles(bi):
            p = bi[list(t)][::-1]
            s.quad([(x, y, z0) for x, y in p], uv(rb, p))
        per, d = [0.0], 0.0
        for i in range(n):
            d += np.linalg.norm(out[(i + 1) % n] - out[i])
            per.append(d)
        th = z1 - z0 - bevel - bb
        for i in range(n):
            j = (i + 1) % n
            ln = max(1, int(round((per[i + 1] - per[i]) * PX)))
            e = out[j] - out[i]
            nx, ny = e[1] / (np.linalg.norm(e) + 1e-9), -e[0] / (np.linalg.norm(e) + 1e-9)
            lift = 0.9 * ny - 0.5 * nx                        # свет сверху слева — как на рисунках
            rs = s.a.add(paint(side, ln, max(1, int(round(th * PX))), 3.0 + 0.7 * lift, edge=False, seed=i % 5), (side, "s", ln, round(lift * 2), round(th * PX)))
            q = Mesh.rect(rs)
            a, b = out[i], out[j]
            s.quad([(*a, z1 - bevel), (*a, z0 + bb), (*b, z0 + bb), (*b, z1 - bevel)], q)
            if bevel:
                r = Mesh.rect(s.a.add(paint(rim or side, ln, 1, 4.6 + 0.9 * lift, edge=False, grain=.3), (rim or side, "b", ln, round(lift * 2))))
                s.quad([(*fi[i], z1), (*a, z1 - bevel), (*b, z1 - bevel), (*fi[j], z1)], r)
            if bb:
                r = Mesh.rect(s.a.add(paint(side, ln, 1, 2.2 + 0.6 * lift, edge=False, grain=.3), (side, "bb", ln, round(lift * 2))))
                s.quad([(*a, z0 + bb), (*bi[i], z0), (*bi[j], z0), (*b, z0 + bb)], r)

    def tiers(s, out, steps, front, back, name="tiers"):
        """Плита со ступенями одним телом: steps — [(отступ от контура, z, материал полосы до следующей ступени)] сзади вперёд. Скрытых крышек внутри нет."""
        s.solid(name)
        out = np.asarray(out, float)
        n = len(out)
        R = [inset(out, d) for d, _, _ in steps]
        lo, hi = out.min(0), out.max(0)
        w, h = int(math.ceil((hi[0] - lo[0]) * PX)), int(math.ceil((hi[1] - lo[1]) * PX))
        X, Y = np.meshgrid(lo[0] + (np.arange(w) + .5) / PX, hi[1] - (np.arange(h) + .5) / PX)
        for p, z, f, turn in ((R[-1], steps[-1][1], front, 1), (R[0], steps[0][1], back, -1)):
            r = s.a.add(f(X, Y))
            for t in triangles(p):
                q = p[list(t)][::turn]
                s.quad([(x, y, z) for x, y in q], [(r[0] + min(r[2], max(0, (v[0] - lo[0]) * PX)), r[1] + min(r[3], max(0, (hi[1] - v[1]) * PX))) for v in q])
        for k in range(len(steps) - 1):
            a, b, z0, z1, paint_ = R[k], R[k + 1], steps[k][1], steps[k + 1][1], steps[k][2]
            flatness = abs(steps[k + 1][0] - steps[k][0]) / (abs(z1 - z0) + abs(steps[k + 1][0] - steps[k][0]) + 1e-9)
            for i in range(n):
                j = (i + 1) % n
                e = out[j] - out[i]
                L = np.linalg.norm(e)
                lift = 0.9 * -e[0] / L - 0.5 * e[1] / L
                ln, th = max(1, int(round(L * PX))), max(1, int(round(math.hypot(z1 - z0, steps[k + 1][0] - steps[k][0]) * PX)))
                if callable(paint_):                          # свой рисунок полосы: (номер стороны, ширина, высота, свет)
                    rs = s.a.add(paint_(i, ln, th, lift), (paint_, i, ln, th))
                    s.quad([(*b[i], z1), (*a[i], z0), (*a[j], z0), (*b[j], z1)], Mesh.rect(rs))
                    continue
                mt, base = paint_ if isinstance(paint_, tuple) else (paint_, 3.0 + 1.5 * flatness)
                t = base + (.7 + .2 * flatness) * lift
                rs = s.a.add(paint(mt, ln, th, t, edge=False, grain=.3 if flatness else .5, seed=i % 5), (mt, "ti", ln, th, round(t * 2)))
                s.quad([(*b[i], z1), (*a[i], z0), (*a[j], z0), (*b[j], z1)], Mesh.rect(rs))

    def lathe(s, prof, n, tex, name="lathe", turn=0.0):
        """Тело вращения вокруг y. prof — [(радиус, высота, материал-или-картинка полосы до следующей точки)] снизу вверх по наружной стороне;
        первая и последняя точки закрываются крышками (tex: 'down', 'up' — функция(X, Y в единицах) -> цвет)."""
        s.solid(name)
        if far():
            n = max(min(n, 5), int(n * .62 + .5))
        ang = [2 * math.pi * (i + turn) / n for i in range(n)]
        ring = lambda r, y: [(r * math.sin(t), y, r * math.cos(t)) for t in ang]
        for (r0, y0, m), (r1, y1, _) in zip(prof, prof[1:]):
            L = math.hypot(r1 - r0, y1 - y0)
            a, b = ring(r0, y0), ring(r1, y1)
            h = max(1, int(round(L * PX)))
            w = max(1, int(round(2 * max(r0, r1) * math.sin(math.pi / n) * PX)))
            for i in range(n):
                j = (i + 1) % n
                img, key = (m(i, w, h), None) if callable(m) else (paint(m, w, h, 3.5 + (0.5 if y1 < y0 or abs(y1 - y0) < abs(r1 - r0) else 0), edge=h > 2, seed=i % 3), (m, "l", w, h, i % 3, abs(y1 - y0) < abs(r1 - r0)))
                q = Mesh.rect(s.a.add(img, key))
                if r0 < 1e-6:
                    s.quad([b[i], a[i], b[j]], [q[0], ((q[1][0] + q[2][0]) / 2, q[1][1]), q[3]])
                elif r1 < 1e-6:
                    s.quad([b[i], a[i], a[j]], [((q[0][0] + q[3][0]) / 2, q[0][1]), q[1], q[2]])
                else:
                    s.quad([b[i], a[i], a[j], b[j]], q)
        for side, (r, y) in (("down", prof[0][:2]), ("up", prof[-1][:2])):
            if r < 1e-6:
                continue
            w = max(2, int(math.ceil(2 * r * PX)))
            t = (np.arange(w) + .5) / PX - r
            X, Y = np.meshgrid(t, t)
            rc = s.a.add(tex[side](X, Y))
            p = np.array(ring(r, y))
            uv = np.c_[rc[0] + np.clip((p[:, 0] + r) * PX, 0, w), rc[1] + np.clip((p[:, 2] + r) * PX, 0, w)]
            idx = list(range(n)) if side == "up" else list(range(n))[::-1]
            for t in fan(idx):
                s.quad(p[list(t)], uv[list(t)])

    def tube(s, a, b, r, mat="steel", n=4, name="tube"):
        """Трубка от точки к точке."""
        n = 3 if far() else n
        a, b = np.asarray(a, float), np.asarray(b, float)
        d = b - a
        L = np.linalg.norm(d)
        d /= L
        up = np.array([0, 1, 0]) if abs(d[1]) < .9 else np.array([0, 0, 1.0])
        u = np.cross(up, d)
        u /= np.linalg.norm(u)
        v = np.cross(d, u)
        s.solid(name)
        off = [math.cos(2 * math.pi * (i + .5) / n) * u * r + math.sin(2 * math.pi * (i + .5) / n) * v * r for i in range(n)]
        w, h = max(1, int(round(2 * r * PX))), max(1, int(round(L * PX)))
        for i in range(n):
            o, q = off[i], off[(i + 1) % n]
            lift = (o + q)[1] / (2 * r)
            t = Mesh.rect(s.a.add(paint(mat, min(w, 3), min(h, 40), 3.7 + 1.5 * lift, edge=False), (mat, "t", min(w, 3), min(h, 40), round(lift * 2))))
            s.quad([b + o, a + o, a + q, b + q], t)
        c = Mesh.rect(s.a.add(paint(mat, 1, 1, 4, edge=False), (mat, "cap")))
        for t in fan(list(range(n))):
            s.quad([b + off[i] for i in t], c[:len(t)])
            s.quad([a + off[i] for i in t][::-1], c[:len(t)])

    def foot(s, p, r, h, mat):
        """Пятка-пирамидка на полу: p — примерно где, низ всегда на нуле."""
        with s.at(p[0], 0, p[2]):
            s.lathe([(r * 1.1, 0, mat), (r * .55, h, mat)], 3, {"down": lambda X, Y: paint(mat, X.shape[1], X.shape[0], 2, edge=False), "up": lambda X, Y: paint(mat, X.shape[1], X.shape[0], 4.4, edge=False)}, "foot")

    # --------------------------------------------------------------- проверка и запись
    def check(s):
        """У замкнутого тела каждое ребро встречается дважды и в разные стороны — значит, дыр нет."""
        bad = []
        for name, fs in s.parts:
            e = {}
            K = lambda p: tuple(np.round(p, 4))
            for p, _ in fs:
                for i in range(len(p)):
                    a, b = K(p[i]), K(p[(i + 1) % len(p)])
                    if a != b:
                        e[a, b] = e.get((a, b), 0) + 1
            for (a, b), c in e.items():
                if e.get((b, a), 0) != c:
                    bad.append(name)
                    break
        return bad

    def count(s):
        return sum(len(f) for _, f in s.parts)

    def faces(s):
        for _, fs in s.parts:
            yield from fs


def fan(idx):
    """Многоугольник -> четырёхугольники (и один треугольник)."""
    out, i = [], 1
    while i < len(idx) - 1:
        out.append((idx[0], idx[i], idx[i + 1]) if i + 2 >= len(idx) else (idx[0], idx[i], idx[i + 1], idx[i + 2]))
        i += 1 if i + 2 >= len(idx) else 2
    return out


def inset(p, d):
    if not d:
        return np.array(p, float)
    n = len(p)
    r = []
    for i in range(n):
        a, b, c = p[i - 1], p[i], p[(i + 1) % n]
        e, f = b - a, c - b
        e, f = e / np.linalg.norm(e), f / np.linalg.norm(f)
        m = np.array([-e[1] - f[1], e[0] + f[0]])
        k = max(0.6, np.dot(m, [-e[1], e[0]]))
        r.append(b + m * min(d / k, d * 1.8))
    return np.array(r)


def triangles(p):
    """Нарезка любого контура (против часовой) на треугольники, соседние склеиваются в выпуклые четырёхугольники."""
    idx, out = list(range(len(p))), []
    cross = lambda a, b, c: (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
    while len(idx) > 3:
        best = None
        for k in range(len(idx)):
            i, j, l = idx[k - 1], idx[k], idx[(k + 1) % len(idx)]
            ar = cross(p[i], p[j], p[l])
            if ar <= 1e-9:
                continue
            if any(cross(p[i], p[j], p[q]) >= -1e-9 and cross(p[j], p[l], p[q]) >= -1e-9 and cross(p[l], p[i], p[q]) >= -1e-9 for q in idx if q not in (i, j, l)):
                continue
            e = [np.linalg.norm(p[i] - p[j]), np.linalg.norm(p[j] - p[l]), np.linalg.norm(p[l] - p[i])]
            sc = ar / max(e) ** 2
            if best is None or sc > best[0]:
                best = (sc, k)
        if best is None:
            raise SystemExit("контур самопересекается")
        k = best[1]
        out.append((idx[k - 1], idx[k], idx[(k + 1) % len(idx)]))
        idx.pop(k)
    out.append(tuple(idx))
    # склейка пар
    used, res = set(), []
    for a in range(len(out)):
        if a in used:
            continue
        for b in range(a + 1, len(out)):
            if b in used:
                continue
            sh = set(out[a]) & set(out[b])
            if len(sh) != 2:
                continue
            o1, o2 = (set(out[a]) - sh).pop(), (set(out[b]) - sh).pop()
            i = out[a].index(o1)
            q = (o1, out[a][(i + 1) % 3], o2, out[a][(i + 2) % 3])
            if all(cross(p[q[k]], p[q[(k + 1) % 4]], p[q[(k + 2) % 4]]) > 1e-6 for k in range(4)):
                res.append(q)
                used |= {a, b}
                break
        else:
            res.append(out[a])
            used.add(a)
    return res


def spline(pts, per=2):
    """Плавный контур через точки (Катмулл — Ром)."""
    p = np.asarray(pts, float)
    n, out = len(p), []
    for i in range(n):
        a, b, c, d = p[i - 1], p[i], p[(i + 1) % n], p[(i + 2) % n]
        for k in range(per):
            t = k / per
            out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return np.array(out)


# ================================================================= картинка модели (z-буфер)
def render(meshes, size=(900, 620), eye=(30, 22, 40), look=(0, 8, 0), fov=34, bg=(150, 176, 214), ground=None, ss=2):
    W, H = size[0] * ss, size[1] * ss
    eye, look = np.array(eye, float), np.array(look, float)
    f = look - eye
    f /= np.linalg.norm(f)
    r = np.cross(f, [0, 1, 0])
    r /= np.linalg.norm(r)
    u = np.cross(r, f)
    k = H / 2 / math.tan(math.radians(fov / 2))
    img = np.empty((H, W, 3))
    img[:] = bg
    zb = np.full((H, W), 1e9)
    l1, l2 = np.array([.2, 1, .7]) / np.linalg.norm([.2, 1, .7]), np.array([-.2, 1, -.7]) / np.linalg.norm([.2, 1, .7])
    items = [(m, m.a.img) for m in meshes]
    if ground:
        g = Atlas(64)
        gm = Mesh(g)
        gm.solid("g")
        t = wood("walnut", 32, 32, 3.6, "x")
        t[::8] *= .72
        rr = g.add(t)
        n = ground
        for i in range(-n, n):
            for j in range(-n, n):
                gm.quad([(i * 16, 0, j * 16), (i * 16, 0, j * 16 + 16), (i * 16 + 16, 0, j * 16 + 16), (i * 16 + 16, 0, j * 16)], Mesh.rect(rr))
        items.append((gm, g.img))
    for m, tex in items:
        for p, uv in m.faces():
            nrm = np.cross(p[1] - p[0], p[2] - p[0])
            ln = np.linalg.norm(nrm)
            if ln < 1e-9:
                continue
            nrm /= ln
            if np.dot(nrm, p[0] - eye) >= 0:
                continue
            sh = min(1, .4 + .6 * (max(0, nrm @ l1) + max(0, nrm @ l2)))
            q = p - eye
            c = np.c_[q @ r, q @ u, q @ f]
            if (c[:, 2] < .5).any():
                continue
            sx, sy, iz = W / 2 + c[:, 0] / c[:, 2] * k, H / 2 - c[:, 1] / c[:, 2] * k, 1 / c[:, 2]
            for a in range(1, len(p) - 1):
                t = [0, a, a + 1]
                X, Y, Z, U, V = sx[t], sy[t], iz[t], uv[t, 0] * iz[t], uv[t, 1] * iz[t]
                d = (Y[1] - Y[2]) * (X[0] - X[2]) + (X[2] - X[1]) * (Y[0] - Y[2])
                if abs(d) < 1e-9:
                    continue
                x0, x1, y0, y1 = max(0, int(X.min())), min(W, int(X.max()) + 2), max(0, int(Y.min())), min(H, int(Y.max()) + 2)
                if x0 >= x1 or y0 >= y1:
                    continue
                gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5)
                b0 = ((Y[1] - Y[2]) * (gx - X[2]) + (X[2] - X[1]) * (gy - Y[2])) / d
                b1 = ((Y[2] - Y[0]) * (gx - X[2]) + (X[0] - X[2]) * (gy - Y[2])) / d
                b2 = 1 - b0 - b1
                w = b0 * Z[0] + b1 * Z[1] + b2 * Z[2]
                ok = (b0 >= -1e-6) & (b1 >= -1e-6) & (b2 >= -1e-6)
                z = np.where(ok, 1 / np.maximum(w, 1e-9), 1e9)
                ok &= z < zb[y0:y1, x0:x1] - 1e-6
                if not ok.any():
                    continue
                tu, tv = ((b0 * U[0] + b1 * U[1] + b2 * U[2]) / np.maximum(w, 1e-9)), ((b0 * V[0] + b1 * V[1] + b2 * V[2]) / np.maximum(w, 1e-9))
                tx = tex[np.clip(tv.astype(int), 0, tex.shape[0] - 1), np.clip(tu.astype(int), 0, tex.shape[1] - 1)]
                img[y0:y1, x0:x1][ok] = tx[ok][:, :3] * sh
                zb[y0:y1, x0:x1][ok] = z[ok]
    return img.reshape(size[1], ss, size[0], ss, 3).mean((1, 3)).clip(0, 255).astype(np.uint8)
