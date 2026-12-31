"""Фактуры вывесок 32x32, бесшовные. Почти серые: цвет накладывает игра, но свет чуть теплее, тень чуть холоднее."""
import math
import numpy as np

def noise(seed, sx, sy):
    """Бесшовный шум с пятнами sx на sy пикселей."""
    r = np.random.default_rng(seed); gw, gh = max(1, 32 // sx), max(1, 32 // sy); g = r.random((gh, gw))
    y, x = np.mgrid[0:32, 0:32]; fy, fx = y / 32 * gh, x / 32 * gw; iy, ix = fy.astype(int), fx.astype(int); ty, tx = fy - iy, fx - ix
    a = g[iy % gh, ix % gw] * (1 - tx) + g[iy % gh, (ix + 1) % gw] * tx; b = g[(iy + 1) % gh, ix % gw] * (1 - tx) + g[(iy + 1) % gh, (ix + 1) % gw] * tx
    return a * (1 - ty) + b * ty - .5

def tone(v, steps=9, lo=.62, hi=1.0):
    v = np.clip(v, lo, hi); v = lo + np.round((v - lo) / (hi - lo) * (steps - 1)) / (steps - 1) * (hi - lo)     # ступени, как у значков
    t = (v - lo) / (hi - lo)
    rgb = np.dstack([v * (.985 + .015 * t), v * (.965 + .035 * t), v * (.955 + .035 * t)])
    return np.dstack([np.clip(np.round(rgb * 255), 0, 255), np.full((32, 32), 255)]).astype(np.uint8)

def wood():
    y, x = np.mgrid[0:32, 0:32]; plank = y // 16; r = y % 16
    v = .87 + .15 * noise(1, 16, 2) + .11 * noise(2, 8, 1) + .05 * noise(3, 1, 1)
    v += np.where(plank == 0, .02, -.02)
    wavy = np.sin((r + 1.3 * np.sin(x / 32 * math.tau + plank * 2)) * 1.25)
    v -= .075 * (wavy > .72)                                   # длинные волокна
    v += .045 * (wavy < -.8)
    for cx, cy in ((9, 6), (24, 24)):                          # сучки
        d = np.hypot((x - cx) / 2.0, y - cy); v -= .15 * (d < .9); v -= .06 * ((d > 1.4) & (d < 2.2))
    v[r == 0] += .06; v[r == 15] -= .24; v[r == 14] -= .05
    return tone(v)

def paint():
    v = .94 + .075 * noise(11, 8, 4) + .05 * noise(12, 2, 1) + .025 * noise(13, 1, 1)
    r = np.random.default_rng(14)
    for _ in range(7): y, x = r.integers(0, 32, 2); v[y, x] -= .07; v[y, (x + 1) % 32] -= .04              # редкие потёртости
    return tone(v, 8, .8)

def metal():
    y, x = np.mgrid[0:32, 0:32]
    v = .9 + .07 * noise(21, 2, 16) + .04 * noise(22, 1, 1) + .04 * np.sin(x / 32 * math.tau * 2)
    return tone(v, 7, .74)

def gold():
    v = .88 + .16 * noise(31, 4, 4) + .09 * noise(32, 2, 2) + .05 * noise(33, 1, 1)
    return tone(v, 7, .7)

def tube(): return np.full((32, 32, 4), 255, np.uint8)

TEXTURES = {"paint": paint, "wood": wood, "metal": metal, "gold": gold, "tube": tube}
