"""Разводит поверхности, которые лежат почти в одной плоскости: там текстура мигает, потому что игра не знает, какая ближе.
Внутри вещи накладные детали отодвигаются наружу, рукава становятся чуть толще куртки, ноги — чуть разной толщины.
python3 flicker.py [имена] — поправить модели; дважды одну и ту же не портит."""
import sys, glob, os
import numpy as np
from mesh import read, write, MESHES, BONE

GAP = 0.105                                                   # зазор в 1/16 блока: его хватает на полсотни блоков


def quads(part, bone, f=1.0):
    """[грань][4][3] в осях игрока, 1/16 блока."""
    p = part['pos'] * 16 + np.array(part['p']) * 16
    p = p * [1, 1, f] + np.array(BONE[bone])
    n = part['nor'] / np.maximum(1e-9, np.linalg.norm(part['nor'], axis=1))[:, None]
    return p, n


def overlap(P, Q):
    """Площадь пересечения двух выпуклых четырёхугольников на плоскости."""
    area = lambda R: sum(R[i][0] * R[i - len(R) + 1][1] - R[i - len(R) + 1][0] * R[i][1] for i in range(len(R))) / 2
    out, Q = [tuple(p) for p in P], [tuple(q) for q in Q]
    if area(Q) < 0:
        Q = Q[::-1]
    for i in range(len(Q)):
        a, b = Q[i], Q[(i + 1) % len(Q)]
        inp, out = out, []
        side = lambda p: (b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0])
        for j in range(len(inp)):
            p, q = inp[j], inp[(j + 1) % len(inp)]
            s, t = side(p), side(q)
            if s >= 0:
                out.append(p)
            if (s >= 0) != (t >= 0):
                k = s / (s - t)
                out.append((p[0] + (q[0] - p[0]) * k, p[1] + (q[1] - p[1]) * k))
        if len(out) < 3:
            return 0
    return abs(area(out))


def near(P, n, Q, m, gap=GAP, least=.03):
    """Пары граней, которые лежат ближе gap и смотрят в одну сторону: (i, j, насколько j снаружи i)."""
    out = []
    if not len(P) or not len(Q):
        return out
    c, d = P.mean(1), Q.mean(1)
    r, s = np.linalg.norm(P - c[:, None], axis=2).max(1), np.linalg.norm(Q - d[:, None], axis=2).max(1)
    for i, j in zip(*np.where((n @ m.T > .995) & (np.linalg.norm(c[:, None] - d[None], axis=2) < r[:, None] + s[None]))):
        if P is Q and j <= i:
            continue
        ax = [k for k in range(3) if k != np.argmax(np.abs(n[i]))]
        # самое тесное место: углы одной грани до плоскости другой
        h = float(np.mean((Q[j] - c[i]) @ n[i]))
        if abs(h) < gap - 1e-4 and overlap(P[i][:, ax], Q[j][:, ax]) > least:
            out.append((i, j, h))
    return out


def shells(pos):
    """Грани с общими углами — одна деталь."""
    key = {}
    up = list(range(len(pos)))

    def root(i):
        while up[i] != i:
            i = up[i]
        return i
    for i, q in enumerate(np.round(pos * 16, 2)):
        for v in q:
            k = tuple(v + 0.0)
            if k in key:
                up[root(i)] = root(key[k])
            else:
                key[k] = i
    return np.array([root(i) for i in range(len(pos))])


def inside(part):
    """Накладки на самой вещи."""
    pos = part['pos']
    n = part['nor'] / np.maximum(1e-9, np.linalg.norm(part['nor'], axis=1))[:, None]
    comp = shells(pos)
    moved = 0
    for _ in range(40):
        P = pos * 16
        bad = [(i, j, h) for i, j, h in near(P, n, P, n) if comp[i] != comp[j]]
        if not bad:
            break
        i, j, h = min(bad, key=lambda t: abs(t[2]))
        size = lambda q: np.linalg.norm(np.cross(P[q][1] - P[q][0], P[q][3] - P[q][0]))
        if abs(h) < 1e-3:
            out, h = (j, 0) if size(j) <= size(i) else (i, 0)
        else:
            out, h = (j, h) if h > 0 else (i, -h)
        who = np.where(comp == comp[out])[0]
        for v in pos[out].copy():
            for q in who:
                pos[q][np.linalg.norm(pos[q] - v, axis=1) < 1e-4] += n[out] * (GAP - h) / 16
        moved += 1
    return moved


# толщина слоёв на поясе, от кожи (2.0) наружу
RIGHT, LEFT, WAIST, TOP, SKIRT = 2.11, 2.215, 2.32, 2.43, 2.54


def front(part, who, low, high, inner=False):
    """Насколько вперёд выходят детали на этой высоте."""
    d = [(np.ptp(q[:, 0]) * np.ptp(q[:, 1]), q[:, 2].min()) for q, n, w in zip(part['pos'] * 16, part['nor'], who) if w and n[2] > .7 and q[:, 2].min() > 0 and q[:, 1].min() < high and q[:, 1].max() > low]
    if inner:                                                 # под накладным ремнём или цепью
        return min((z for a, z in d if a > 8), default=None)
    return max(d, default=(0, None))[1]                       # самая большая грань и есть сама вещь, остальное — детали


def deepen(part, who, k):
    p = part['pos'].copy()
    p[who, :, 2] *= k
    part['pos'] = p


def limbs(o):
    """Слои от кожи наружу: правая нога, левая, пояс, верх, рукава. Тогда любой верх дружит с любым низом."""
    f = {}
    every = lambda p: np.ones(len(p['pos']), bool)
    if 'hips' in o:
        f['hips'] = WAIST / front(o['hips'], every(o['hips']), -13, -10, True)
        deepen(o['hips'], every(o['hips']), f['hips'])
        o['hips']['pos'] = o['hips']['pos'] * np.array([1.014, 1, 1], 'f4')
        for leg, want, sole in (('lleg', LEFT, -12.11), ('rleg', RIGHT, -12.22)):
            p = o[leg]
            comp = shells(p['pos'])
            skirt = np.zeros(len(comp), bool)
            for c in set(comp):
                who = comp == c
                y, z = p['pos'][who][:, :, 1] * 16, p['pos'][who][:, :, 2] * 16
                if y.max() > -6.5 and np.ptp(z) > 5:               # юбка, подол и кружево на них: шире книзу
                    skirt |= who
            base = front(p, ~skirt, -1.3, .5)
            if base:
                f[leg] = want / base
                deepen(p, ~skirt, f[leg])
            if skirt.any():
                top = min(q[:, 2].max() for q, n, s in zip(p['pos'] * 16, p['nor'], skirt) if s and n[1] > .9)
                low = max(q[:, 2].max() for q, s in zip(p['pos'] * 16, skirt) if s)
                straight = low - top < .6                  # подол кимоно: прямой, ему нужно место под любым свитером
                deepen(p, skirt, (SKIRT + .3 * straight + .11 * (leg == 'lleg')) / top)
                x = p['pos'][skirt][..., 0]
                p['pos'][skirt, :, 0] = x + np.where(np.abs(x) * 16 > 1.5, np.sign(x) * (np.sign(x) == (1 if leg == 'lleg' else -1)) * (.62 if straight else .13) / 16, 0)
            q = p['pos']
            q[..., 1][q[..., 1] * 16 < -12] = sole / 16
    if 'body' in o:
        d = front(o['body'], every(o['body']), -6, -4)
        if d and d < TOP:
            deepen(o['body'], every(o['body']), TOP / d)
        side = np.abs(o['body']['pos'][:, :, 0]).max() * 16
        if side < 4.45:
            o['body']['pos'] = o['body']['pos'] * np.array([4.45 / side, 1, 1], 'f4')
        for arm in ('larm', 'rarm'):
            for _ in range(12):                                # подолы рукава и куртки на одной высоте
                if not any(o[arm]['nor'][j][1] < -.9 for _, j, _ in clash(o['body'], 1, 'body', o[arm], 1.3, arm)):
                    break
                o[arm]['pos'] = o[arm]['pos'] * np.array([1, 1.006, 1], 'f4')
            f[arm] = next((k for k in np.arange(1, 1.25, .004) if not clash(o['body'], 1, 'body', o[arm], k, arm)), 1.1)
        f['larm'] = f['rarm'] = max(f['larm'], f['rarm'])
        for arm in ('larm', 'rarm'):
            deepen(o[arm], every(o[arm]), f[arm])
    return f


def clash(a, fa, na, b, fb, nb):
    return near(*quads(a, na, fa), *quads(b, nb, fb))


def main():
    for path in sorted(glob.glob(MESHES + '*.bin')):
        name = os.path.basename(path)[:-4]
        if name in ('seller', 'rack', 'mirror', 'counter', 'paper') or len(sys.argv) > 1 and name not in sys.argv[1:]:
            continue
        w, h, o = read(path)
        for p in o.values():
            p['pos'] = p['pos'].copy()
        n = {k: inside(p) for k, p in o.items() if k not in ('in', 'lidin')}
        f = {} if name.startswith('bag') else limbs(o)
        write(path, w, h, o)
        print(name, {k: v for k, v in n.items() if v}, {k: round(float(v), 3) for k, v in f.items()})


if __name__ == '__main__':
    main()
