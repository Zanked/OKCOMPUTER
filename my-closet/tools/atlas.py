"""Общая картинка всех вещей. Каждый лоскут лежит отдельно, с каймой своего же цвета: издалека соседи не подтекают друг в друга по швам."""
import glob, os
import numpy as np
from PIL import Image
from mesh import read, write, MESHES, ATLAS

STEP, EDGE = 4, 4                                              # лоскуты начинаются на ровных клетках, вокруг — кайма


def islands(meshes, old):
    """Что где нарисовано: [картинка, [(модель, часть, грань)], начало]. Грани одной выкройки держатся вместе."""
    Q = [(m, k, i, p['uv'][i]) for m, o in meshes.items() for k, p in o.items() if 'img' not in p for i in range(len(p['uv']))]
    B = np.array([(t[:, 0].min(), t[:, 1].min(), t[:, 0].max(), t[:, 1].max()) for *_, t in Q])
    up = list(range(len(Q)))

    def root(i):
        while up[i] != i:
            up[i] = up[up[i]]
            i = up[i]
        return i
    # наложились друг на друга — один лоскут
    for i in range(len(Q)):
        w = np.minimum(B[i, 2], B[i + 1:, 2]) - np.maximum(B[i, 0], B[i + 1:, 0])
        h = np.minimum(B[i, 3], B[i + 1:, 3]) - np.maximum(B[i, 1], B[i + 1:, 1])
        tiny = min(B[i, 2] - B[i, 0], B[i, 3] - B[i, 1])
        for j in np.where((w > min(1, tiny / 2)) & (h > min(1, tiny / 2)))[0] + i + 1:
            up[root(j)] = root(i)
    # соседние грани одной выкройки: общий край и на картинке, и на модели
    at = 0
    for i, (m, k, q, t) in enumerate(Q):
        for j in range(i + 1, min(len(Q), i + 8)):
            if Q[j][:2] != (m, k):
                break
            a, b = meshes[m][k]['pos'][q], meshes[m][k]['pos'][Q[j][2]]
            shared = sum(any(np.abs(v - w).max() < 1e-4 and np.abs(t[x] - Q[j][3][y]).max() < .02 for y, w in enumerate(b)) for x, v in enumerate(a))
            if shared >= 2:
                up[root(j)] = root(i)
    G = {}
    for i in range(len(Q)):
        G.setdefault(root(i), []).append(i)
    out = []
    for g in G.values():
        x0, y0 = np.floor(B[g][:, :2].min(0) + 1e-3).astype(int)
        x1, y1 = np.ceil(B[g][:, 2:].max(0) - 1e-3).astype(int)
        out.append([old[y0:max(y1, y0 + 1), x0:max(x1, x0 + 1)], [Q[i][:3] for i in g], (x0, y0)])
    new = {}
    for m, o in meshes.items():
        for k, p in o.items():
            for i, im in enumerate(p.get('img', ())):
                new.setdefault(id(im), [im, [], (0, 0)])[1].append((m, k, i))
    same = {}
    for im, who, _ in new.values():
        same.setdefault((im.shape, np.round(im).astype('u1').tobytes()), [im, [], (0, 0)])[1].extend(who)
    return out + list(same.values())


def pack(meshes, old, width=1024):
    I = islands(meshes, old)
    cell = lambda n: (n + 2 * EDGE - 1) // STEP * STEP + STEP
    I.sort(key=lambda t: (-t[0].shape[0], -t[0].shape[1]))
    rows = []                                                  # полки: [верх, высота, занято]
    spot = []
    for im, *_ in I:
        h, w = cell(im.shape[0]), cell(im.shape[1])
        best = min((r for r in rows if r[1] >= h and r[2] + w <= width), key=lambda r: r[1] - h, default=None)
        if best is None:
            best = [rows[-1][0] + rows[-1][1] if rows else 0, h, 0]
            rows.append(best)
        spot.append((best[2] + EDGE, best[0] + EDGE))
        best[2] += w
    high = -(-(rows[-1][0] + rows[-1][1]) // 64) * 64
    A = np.zeros((high, width, 4))
    for (im, who, (ox, oy)), (x, y) in zip(I, spot):
        h, w = im.shape[:2]
        H, W = cell(h), cell(w)
        A[y - EDGE:y - EDGE + H, x - EDGE:x - EDGE + W] = np.pad(im, ((EDGE, H - EDGE - h), (EDGE, W - EDGE - w), (0, 0)), 'edge')
        for m, k, i in who:
            meshes[m][k]['uv'][i] = meshes[m][k]['uv'][i] + np.array([x - ox, y - oy], 'f4')
    print('лоскутов', len(I), 'картинка', width, 'x', high, 'занято %.0f%%' % (100 * sum(cell(i[0].shape[0]) * cell(i[0].shape[1]) for i in I) / (width * high)))
    return A


def load():
    meshes = {}
    for f in sorted(glob.glob(MESHES + '*.bin')):
        w, h, o = read(f)
        for p in o.values():
            p['uv'] = p['uv'].copy()
        meshes[os.path.basename(f)[:-4]] = o
    return meshes, np.asarray(Image.open(ATLAS).convert('RGBA')).astype(float)


def save(meshes, A):
    Image.fromarray(np.clip(np.round(A), 0, 255).astype('u1')).save(ATLAS, optimize=True)
    for m, o in meshes.items():
        write(MESHES + m + '.bin', A.shape[1], A.shape[0], o)


if __name__ == '__main__':
    m, a = load()
    save(m, pack(m, a))
