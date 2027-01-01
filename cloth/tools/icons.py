"""Картинки предметов 64×64: вещь вполоборота, мягкий свет, тёмный контур."""
import os, sys
import numpy as np
from PIL import Image
from mesh import read, MESHES, ATLAS, HOME, BONE

PARTS = dict(head=('head', 'in'), top=('body', 'larm', 'rarm', 'tail'), bottom=('hips', 'lleg', 'rleg'))


def render(o, names, A, size=62, ss=6, yaw=-22, pitch=17):
    a, b = np.radians(yaw), np.radians(pitch)
    R = np.array([[1, 0, 0], [0, np.cos(b), -np.sin(b)], [0, np.sin(b), np.cos(b)]]) @ np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])
    F = []
    for k in names:
        if k in o:
            p = o[k]
            V = (p['pos'] * 16 + np.array(p['p']) * 16 + np.array(BONE[k])) @ R.T
            for i in range(len(V)):
                n = p['nor'][i]
                F.append((V[i], p['uv'][i], .93 + .10 * max(0, n[1]) + .05 * n[2] - .13 * abs(n[0]) - .25 * max(0, -n[1]), (R @ n)[2]))
    P = np.concatenate([f[0] for f in F])
    lo, hi = P.min(0), P.max(0)
    k = (size - 2) * ss / max(hi[0] - lo[0], hi[1] - lo[1])
    W = 64 * ss
    off = np.array([W / 2 - (lo[0] + hi[0]) / 2 * k, W / 2 + (lo[1] + hi[1]) / 2 * k])
    C, Z = np.zeros((W, W, 4)), np.full((W, W), -1e9)
    for V, uv, l, nz in F:
        if nz <= 0:
            continue
        for t in ((0, 1, 2), (0, 2, 3)):
            t = list(t)
            x, y, z = V[t, 0] * k + off[0], -V[t, 1] * k + off[1], V[t, 2]
            x0, x1, y0, y1 = max(0, int(x.min())), min(W - 1, int(x.max()) + 1), max(0, int(y.min())), min(W - 1, int(y.max()) + 1)
            D = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
            if abs(D) < 1e-6 or x1 < x0 or y1 < y0:
                continue
            gy, gx = np.mgrid[y0:y1 + 1, x0:x1 + 1] + .5
            a0 = ((y[1] - y[2]) * (gx - x[2]) + (x[2] - x[1]) * (gy - y[2])) / D
            a1 = ((y[2] - y[0]) * (gx - x[2]) + (x[0] - x[2]) * (gy - y[2])) / D
            a2 = 1 - a0 - a1
            zz = a0 * z[0] + a1 * z[1] + a2 * z[2]
            T = uv[t]
            c = A[np.clip(a0 * T[0, 1] + a1 * T[1, 1] + a2 * T[2, 1], 0, A.shape[0] - 1).astype(int), np.clip(a0 * T[0, 0] + a1 * T[1, 0] + a2 * T[2, 0], 0, A.shape[1] - 1).astype(int)]
            s = np.s_[y0:y1 + 1, x0:x1 + 1]
            m = (a0 >= 0) & (a1 >= 0) & (a2 >= 0) & (zz > Z[s]) & (c[..., 3] > 25)
            Z[s][m] = zz[m]
            C[s][m] = np.concatenate([np.clip(c[m][:, :3] * l * 1.1 + 6, 0, 255), np.full((m.sum(), 1), 255.)], 1)
    q = C.reshape(64, ss, 64, ss, 4).transpose(0, 2, 1, 3, 4).reshape(64, 64, -1, 4)
    al = (q[..., 3] > 0).sum(2)
    rgb = (q[..., :3] * (q[..., 3:] > 0)).sum(2) / np.maximum(al, 1)[..., None]
    full = al >= ss * ss * .4
    out = np.zeros((64, 64, 4))
    out[full] = np.concatenate([rgb[full], np.full((full.sum(), 1), 255.)], 1)
    near = np.zeros_like(full)
    near[1:] |= full[:-1]; near[:-1] |= full[1:]; near[:, 1:] |= full[:, :-1]; near[:, :-1] |= full[:, 1:]
    out[near & ~full] = (46, 32, 40, 255)
    return Image.fromarray(out.round().astype('u1'))


if __name__ == '__main__':
    A = np.asarray(Image.open(ATLAS).convert('RGBA')).astype(float)
    for n in sys.argv[1:]:
        o = read(MESHES + n + '.bin')[2]
        for kind, names in PARTS.items():
            render(o, names, A).save(os.path.join(HOME, 'textures', 'item', f'{n}_{kind}.png'), optimize=True)
