"""Токийский панк и рок: музыканты и зрители. Всё рисуется здесь же, по пикселю, 128 x 128; объём дают тени, складки и второй слой скина.
Запуск: gen_punks.py <папка npc> (оттуда — только тело и глаза). Персонажи свои, ни с кого не срисованы."""
import math, os, sys
import numpy as np
from PIL import Image
import gen_skins as S
from gen_skins import ramp, rgb, eyes, put, OUT

BOX = {"head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4), "coat": (16, 32, 8, 12, 4), "armR": (40, 16, 4, 12, 4), "cuffR": (40, 32, 4, 12, 4),
       "armL": (32, 48, 4, 12, 4), "cuffL": (48, 48, 4, 12, 4), "legR": (0, 16, 4, 12, 4), "bootR": (0, 32, 4, 12, 4), "legL": (16, 48, 4, 12, 4), "bootL": (0, 48, 4, 12, 4)}
INK, BONE, STEEL, GOLD = 0x2E2A34, 0xF4EEE2, 0xB9BEC9, 0xDDB05A
RNG = np.random.default_rng(7)
FIELD = RNG.random((256, 256))


class Part:
    """Развёртка коробки лентой: правый бок, перед, левый бок, спина; верх и низ отдельно. Пиксели — половинки единицы."""
    def __init__(s, o, name):
        u, v, w, h, d = (k * 2 for k in BOX[name])
        s.w, s.h, s.d, s.name = w, h, d, name
        s.a = o[v + d:v + d + h, u:u + 2 * (w + d)]
        s.top, s.low = o[v:v + d, u + d:u + d + w], o[v:v + d, u + d + w:u + d + 2 * w]
        s.W = 2 * (w + d)
        s.F, s.L, s.B, s.R = (d, d + w), (d + w, 2 * d + w), (2 * d + w, s.W), (0, d)

    def dot(s, x, y, c, v=None):
        x = int(x) % s.W
        c = c(x, int(y)) if callable(c) else c
        if 0 <= y < s.h:
            s.a[int(y), x] = [*(ramp(c, v) if v is not None else rgb(c) if isinstance(c, int) else c), 255]

    def cloth(s, c, y0=0, y1=None, x0=0, x1=None, k=1.0, gloss=0, fold=(), seed=0, cap=True):
        """Ткань: мягкие вертикальные нитки, свет сверху, тень к краям граней и внизу; fold — строки, где ткань собирается; gloss — блеск кожи."""
        y1, x1 = s.h if y1 is None else y1, s.W if x1 is None else x1
        for y in range(y0, y1):
            for x in range(x0, x1):
                s.a[y, x] = [*ramp(c(x, y) if callable(c) else c, s.light(x, y, k, gloss, fold, seed)), 255]
        if cap and y0 == 0:
            s.top[:] = [*ramp(c(s.d, 0) if callable(c) else c, 168), 255]
        if cap and y1 == s.h:
            s.low[:] = [*ramp(c(s.d, s.h - 1) if callable(c) else c, 70), 255]

    def light(s, x, y, k=1.0, gloss=0, fold=(), seed=0):
        e = (x - s.d) % (s.w + s.d)
        e, n = (e, s.w) if e < s.w else (e - s.w, s.d)                     # место на грани и её ширина
        side = abs((e + .5) / n - .5) * 2
        v = 134 + 16 * (1 - y / s.h) - 20 * side ** 3 + 20 * (FIELD[(x * 3 + seed * 17) % 256, (y // 3 + seed * 5) % 256] - .5) + 9 * (FIELD[(x + 90 + seed) % 256, (y + seed * 31) % 256] - .5)
        for f in fold:
            q = y - f - 1.2 * math.sin(x * .9 + f)
            v += -26 * (abs(q) < .8) + 17 * (1 <= q < 2.1)
        if gloss:
            q = (x * .55 + y + seed * 3) % 11
            v += gloss * (34 * (q < 1.1) + 14 * (1.1 <= q < 2.2)) - gloss * 10
        return max(18, min(238, 128 + (v - 128) * k))

    def band(s, y, c, v=120, x0=0, x1=None):
        for x in range(x0, s.W if x1 is None else x1): s.dot(x, y, c, v + 8 * ((x + y) % 2))


def limbs(o, kind): return [(Part(o, kind + "R"), 1), (Part(o, kind + "L"), -1)]


def outer(p, side, i):
    """Колонка i на наружной грани руки или ноги: 0 — у переда."""
    return p.R[1] - 1 - i if side > 0 else p.L[0] + i


def tartan(a, b, c, n=8):
    """Клетка: широкая тёмная полоса, внутри неё светлая нитка, на пересечениях плотнее."""
    A, B_, C = rgb(a), rgb(b), rgb(c)
    def f(x, y):
        i, j = x % n, y % n
        u, w = i < 3, j < 3
        q = A * .0 + A
        if u and w: q = B_
        elif u or w: q = A * .45 + B_ * .55
        if i == 5 or j == 5: q = q * .35 + C * .65
        return np.clip(q, 0, 255)
    return f


# ================================================================= волосы
def hair(o, c, front, side, back, tips=None, root=None, split=None, over=True, lock=3, shade=0, back_body=0, front_body=0, part_x=0, shaved=None, spikes=0):
    """front — длина чёлки по колонкам (16 чисел), side, back — длины сбоку и сзади (0-16). Пряди в lock пикселей, на них блик-ободок, кончики темнее."""
    def col(x, y, deep=0):
        q = c
        if split is not None and 24 <= x < 56: q = split
        if root and y + deep < 3: q = root
        if tips and y + deep > tips[1] + 2 * ((x // lock) % 2): q = tips[0]
        return q

    def val(x, y, L, up=0):
        i = x % lock
        v = 128 + 22 * (i == lock // 2) - 30 * (i == 0) + 26 * (FIELD[x % 256, 40] - .5) + up
        v += 40 * (3.2 + .8 * math.sin(x * .7) <= y <= 4.6 + .8 * math.sin(x * .7)) - 26 * max(0, (y - L + 3.5) / 3.5)
        return max(20, min(235, v + shade))

    def size(x):
        if 16 <= x < 32: L = front[x - 16]
        elif x < 16: L = side if not callable(side) else side(x, 1)
        elif x < 48: L = side if not callable(side) else side(47 - x, -1)
        else: L = back
        return L
    for name, add in (("head", 0), ("hat", 1)) if over else (("head", 0),):
        p = Part(o, name)
        for x in range(64):
            L = size(x)
            if shaved and not (16 <= x < 32) and shaved(x):
                if not add:
                    for y in range(0, 7): p.dot(x, y, shaved(x), 96 + 26 * ((x + y) % 2))
                continue
            if L <= 0: continue
            jag = (x % lock == 0) * 1.6 + (x % lock == lock - 1) * .6 + 1.3 * FIELD[x % 256, 3]
            n = int(round(L - jag + (1.2 if add and L > 6 else 0)))
            for y in range(0, min(16, max(1, n))):
                if add and 16 <= x < 32 and y > L - 1: continue
                if add and (x // lock) % 2 and y > n - 2: continue        # второй слой — прядями, сквозь него виден нижний
                p.dot(x, y, col(x, y), val(x, y, n, 12 * add))
        for y in range(16):                                                # макушка: пряди расходятся от пробора
            for x in range(16):
                if shaved and shaved(0) and abs(x - 7.5) > 3.2:
                    if not add: p.top[y, x] = [*ramp(shaved(0), 100 + 24 * ((x + y) % 2)), 255]
                    continue
                q = abs(x - 7.5 - part_x)
                base = split if split is not None and x > 7 + part_x else root or c
                p.top[y, x] = [*ramp(base, 132 + 26 * ((y + x // 5) % 3 == 1) - 40 * (q < .8) * (not spikes) - 18 * ((y + x // 5) % 3 == 0) + 10 * add), 255]
    if back_body or front_body:
        p = Part(o, "coat")
        for x in range(p.W):
            if p.B[0] <= x < p.B[1] and back_body: L = back_body
            elif front_body and (p.F[0] <= x < p.F[0] + 3 or p.F[1] - 3 <= x < p.F[1]): L = front_body
            elif front_body and (x in (p.R[1] - 1, p.L[0])): L = front_body - 1
            else: continue
            n = int(round(L - 2.2 * (x % lock == 0) - 2 * FIELD[x, 9]))
            hx = {0: 20, 1: 28}[int(x >= 16)] if x < 32 else 48 + x - 32
            for y in range(max(0, n)): p.dot(x, y, col(hx, y, 16), 128 + 20 * (x % lock == 1) - 26 * (x % lock == 0) - 22 * max(0, (y - n + 4) / 4))


def mohawk(o, c, sides, tips=None, hang=7):
    """Ирокез: бритые виски, гребень по середине от лба до затылка, в двух слоях."""
    for name in ("head", "hat"):
        p, top = Part(o, name), name == "hat"
        if not top:
            for x in range(64):
                if 16 <= x < 32:
                    for y in range(0, 3 - (x in (16, 17, 30, 31))): p.dot(x, y, sides, 92 + 24 * ((x + y) % 2))
                else:
                    for y in range(0, 8 if x < 48 else 11): p.dot(x, y, sides, 88 + 26 * ((x + y) % 2) + 10 * (y < 3))
        for y in range(16):
            for x in range(16):
                if abs(x - 7.5) < 3.2: p.top[y, x] = [*ramp(tips if tips and (x + y) % 5 == 0 else c, 128 + 44 * (y % 4 == 1) - 46 * (y % 4 == 0) + 8 * top), 255]
                elif not top: p.top[y, x] = [*ramp(sides, 96 + 24 * ((x + y) % 2)), 255]
        for x0, L in ((24, hang - 1), (56, 15)):
            for x in range(x0 - 3, x0 + 3):
                n = L - (x % 3 == 0) * 2 - (abs(x - x0 + .5) > 2) * 2
                for y in range(n): p.dot(x, y, tips if tips and y > n - 4 else c, 130 + 30 * (x % 3 == 1) - 34 * (x % 3 == 0) + 26 * (y in (3, 4)) - 20 * (y > n - 2))


# ================================================================= лицо
def make_up(o, face, liner=True, lip=None, patch=None, ring=None, star=None):
    f = lambda x, y, c: o.__setitem__((16 + y, 16 + x), [*(rgb(c) if isinstance(c, int) else c), 255])
    if liner:
        for q in (0, 1):
            g = lambda x: x if not q else 15 - x
            if face == 0:
                f(g(1), 8, INK); f(g(1), 7, INK)
                for x in (2, 3, 4): o[16 + 10 + 1, 16 + g(x), :3] = o[16 + 11, 16 + g(x), :3] * .84
            else: f(g(1), 8, INK)
    if lip and face != 1:
        for x in (7, 8): f(x, 13, ramp(lip, 118))
        f(6, 13, ramp(lip, 150)); f(9, 13, ramp(lip, 150)); f(7, 14, ramp(lip, 190))
    if patch:                                                              # пластырь
        for x, y, v in ((11, 11, 196), (12, 11, 210), (13, 10, 196), (12, 10, 170), (11, 12, 170)): f(x, y, ramp(patch, v))
    if star:
        for x, y in ((3, 12), (2, 13), (3, 13), (4, 13), (3, 14)): f(x, y, star)
    if ring: f(9, 14, ring)


def ears(o, c):
    p = Part(o, "hat")
    for x in (9, 38):
        p.dot(x, 11, c, 190); p.dot(x, 12, c, 150)
        p.dot(x, 14, c, 200)


# ================================================================= верх
def tee(o, c, sleeve=10, neck=2, art=None, ink=None, torn=False, seed=1, low=24):
    p = Part(o, "body")
    p.cloth(c, 0, low, fold=(17, 21), seed=seed)
    for x in range(p.F[0] + 4, p.F[1] - 4):
        for y in range(neck - (x in (p.F[0] + 4, p.F[1] - 5))): p.a[y, x] = o_skin(o)
    for x in range(p.F[0] + 4, p.F[1] - 4): p.dot(x, neck, c, 84)
    if art: stamp(p, ART[art], p.F[0] + 8 - len(ART[art][0]) // 2, 8, ink)
    if torn:
        for x, y in ((10, 19), (11, 19), (12, 20), (20, 16), (21, 17), (35, 12), (36, 12), (37, 13), (42, 18), (43, 18)): p.a[y, x] = [*ramp(tuple_(o_skin(o)), 116), 255]
        for x in range(p.W):
            if x % 5 in (1, 2): p.a[low - 1, x] = o_skin(o)
    for q, s in limbs(o, "arm"):
        if sleeve:
            q.cloth(c, 0, sleeve, fold=(sleeve - 4,), seed=seed + 2, cap=True)
            q.band(sleeve - 1, c, 84)


def o_skin(o): return [*o.skin, 255]
def tuple_(c): return np.array(c[:3], float)


ART = {"star": ["...#...", "...#...", "#######", ".#####.", "..###..", ".##.##.", ".#...#."], "bolt": ["...##", "..##.", ".##..", "#####", "..##.", ".##..", ".#..."],
       "skull": [".#####.", "#######", "#..#..#", "#..#..#", "###.###", ".#####.", ".#.#.#."], "heart": [".#...#.", "###.###", "#######", "###.###", ".#.###.", "..###..", "...#..."],
       "cat": ["#.....#", "##...##", "#######", "#.###.#", "###.###", ".#####."], "moon": ["..###..", ".##....", "##.....", "##.....", ".##...#", "..####."], "x": ["#...#", ".#.#.", "..#..", ".#.#.", "#...#"]}


def stamp(p, art, x0, y0, c):
    for j, r in enumerate(art):
        for i, ch in enumerate(r):
            if ch == "#": p.dot(x0 + i, y0 + j, c, 150 - 8 * j)


def jumper(o, a, b, n=3, holes=True, seed=3):
    """Полосатый мохеровый джемпер с дырками, рукава ниже кисти."""
    f = lambda x, y: a if (y // n) % 2 == 0 else b
    p = Part(o, "body")
    p.cloth(f, fold=(18,), seed=seed)
    for x in range(p.W): p.dot(x, 23, b, 90 + 30 * (x % 2))
    for x in range(p.F[0] + 3, p.F[1] - 3): p.a[0, x] = o_skin(o); p.dot(x, 1, a, 80)
    for q, s in limbs(o, "arm"):
        q.cloth(f, 0, 22, fold=(10, 18), seed=seed + 4)
        for x in range(q.W): q.dot(x, 21, b, 90 + 30 * (x % 2))
    for q, s in limbs(o, "cuff"):                                          # широкий край рукава — вторым слоем
        q.cloth(f, 15, 22, seed=seed + 6, cap=False)
    if holes:
        for x, y in ((12, 8), (13, 8), (12, 9), (21, 14), (22, 14), (22, 15), (38, 10), (39, 10), (39, 11), (34, 19), (35, 19)): p.a[y, x] = [*ramp(tuple_(o_skin(o)), 104), 255]


def mesh_sleeves(o, c=INK, y0=0, y1=22, body=False):
    ps = [q for q, _ in limbs(o, "arm")] + ([Part(o, "body")] if body else [])
    for q in ps:
        for y in range(y0, y1):
            for x in range(q.W):
                u, w = (x + y) % 6 == 0, (x - y) % 6 == 0                  # нитка тонкая: сквозь неё светит кожа, узелки темнее
                if u or w: q.a[y, x] = [*(ramp(c, 128) * (.86 if u and w else .6) + tuple_(o_skin(o)) * (.14 if u and w else .4)), 255]
        q.band(y1 - 1, c, 100)


def biker(o, c, lining=None, studs=STEEL, length=24, gloss=1, open_=5, sleeves=True, patch=None, collar=None, zip_=STEEL, back_art=None, ink=BONE):
    """Косуха вторым слоем: лацканы, косая молния, клёпки на плечах, ремень с пряжкой; спереди видна футболка."""
    p = Part(o, "coat")
    L = length
    for y in range(L):
        for x in range(p.W):
            if p.F[0] + open_ + (y > 8) * -0 <= x < p.F[1] - open_ + 1: continue
            p.dot(x, y, c, p.light(x, y, 1.1, gloss, (L - 6,), 5))
    top = Part(o, "coat").top
    for y in range(8):
        for x in range(16):
            if not (4 <= x < 12 and 1 < y): top[y, x] = [*ramp(c(x, y) if callable(c) else c, 176 - 20 * ((x + y) % 5 == 0)), 255]
    lp = collar or c
    for s in (0, 1):                                                       # лацканы
        for y in range(0, 9):
            n = 4 - y // 3
            for i in range(n):
                x = p.F[0] + open_ - 1 + 1 - i if not s else p.F[1] - open_ + i
                p.dot(x, y, lp, 176 - 40 * (i == n - 1) - 6 * y)
    for y in range(9, L - 1): p.dot(p.F[0] + open_ - 1, y, zip_, 190 if y % 2 else 104)
    for y in range(3, 9): p.dot(p.F[1] - open_ + 3 - (y - 3) // 2, y, zip_, 190 if y % 2 else 110)
    for i in range(4):                                                     # косой карман
        p.dot(p.F[1] - 1 - i, 14 + i // 2, zip_, 200 if i % 2 else 130)
        p.dot(p.F[0] + i, 15 + (3 - i) // 2, zip_, 200 if i % 2 else 130)
    if L > 20:
        for x in range(p.W):
            if p.a[L - 3, x, 3]: p.dot(x, L - 3, c, 74); p.dot(x, L - 2, c, 150); p.dot(x, L - 1, c, 84)
        for x in (p.F[0] + 2, p.F[1] - 3, p.B[0] + 3, p.B[1] - 4): p.dot(x, L - 2, studs or STEEL, 210)
    if studs:
        for x in list(range(p.R[0], p.R[1], 2)) + list(range(p.L[0], p.L[1], 2)) + list(range(p.B[0], p.B[1], 2)): p.dot(x, 1, studs, 205)
        for x in range(0, 16, 3): top[2, x if x < 4 or x > 11 else 2] = [*ramp(studs, 215), 255]
    if patch:
        for k, (x, y, q) in enumerate(patch):
            for i in range(3):
                for j in range(3): p.dot(x + i, y + j, q, 168 - 30 * (j == 2))
            p.dot(x + 1, y + 1, BONE, 180)
    if back_art: stamp(p, ART[back_art], p.B[0] + 8 - len(ART[back_art][0]) // 2, 7, ink)
    if not sleeves:
        for x in list(range(*p.R)) + list(range(*p.L)):                    # жилет: рваная пройма
            p.dot(x, 0, c, 190 if x % 2 else 110)
        return
    for q, s in limbs(o, "arm"):
        q.cloth(c, 0, 21, k=1.1, gloss=gloss, fold=(9, 12), seed=6 + s)
    for q, s in limbs(o, "cuff"):
        q.cloth(c, 0, 5, k=1.1, gloss=gloss, seed=8 + s)                   # плечо с погоном
        q.cloth(c, 16, 21, k=1.1, gloss=gloss, seed=9 + s, cap=False)      # манжета
        for x in range(q.W): q.dot(x, 20, c, 80); q.dot(x, 4, c, 70)
        for y in range(16, 20): q.dot(outer(q, s, 2), y, zip_, 200 if y % 2 else 120)
        if studs:
            for x in range(1, q.W, 3): q.dot(x, 2, studs, 212)


def blouse(o, c, frill=True, tie=None):
    p = Part(o, "body")
    p.cloth(c, fold=(19,), seed=11)
    for q, s in limbs(o, "arm"):
        q.cloth(c, 0, 20, fold=(8, 14), seed=12)
        for x in range(q.W): q.dot(x, 20, c, 170 if x % 3 else 96); q.dot(x, 21, c, 130 if x % 3 == 1 else 84)
    m = (p.F[0] + p.F[1]) // 2
    if frill:
        t = Part(o, "coat")
        for y in range(1, 13):
            for i in range(-2, 2): t.dot(m + i, y, c, 190 - 60 * ((y + (i in (-2, 1))) % 3 == 0) - 14 * (i in (-2, 1)))
        for x in range(p.F[0] + 3, p.F[1] - 3): t.dot(x, 0, c, 196 if x % 2 else 130)
    else:
        for y in range(3, 24): p.dot(m, y, c, 92)
        for y in range(4, 24, 4): p.dot(m + 1, y, STEEL, 120)
    if tie:
        t = Part(o, "coat")
        for y in range(1, 15):
            for i in range(2 + (y > 9)): t.dot(m - 1 + i, y + (i > 1) * 0, tie, 150 - 40 * (y == 3) + 30 * (i == 0))


def corset(o, c, lace=BONE, y0=10):
    p = Part(o, "coat")
    for y in range(y0, 24):
        for x in range(p.W):
            p.a[y, x] = [*ramp(c, p.light(x, y, 1.1, .5, (), 14) - 34 * (x % 4 == 0)), 255]
    m = (p.F[0] + p.F[1]) // 2
    for y in range(y0 + 1, 23):
        for i in (-2, -1, 0, 1):
            if (y + i) % 3 == 0 or (y - i) % 3 == 0: p.dot(m + i, y, lace, 170)
    for x in range(p.W): p.dot(x, y0, lace, 186 if x % 2 else 120)


def parade(o, c, trim=GOLD):
    """Гусарская куртка: ряды шнуров, эполеты, высокий ворот."""
    p = Part(o, "coat")
    p.cloth(c, 0, 22, fold=(17,), seed=15)
    m = (p.F[0] + p.F[1]) // 2
    for y in range(4, 20, 3):
        for i in range(1, 6):
            for s in (-1, 1): p.dot(m + (i if s > 0 else -i - 1), y + (i > 3), trim, 190 if i % 2 else 128)
        p.dot(m - 1, y, trim, 220); p.dot(m, y, trim, 200)
    for x in range(p.W): p.dot(x, 0, trim, 180 if x % 2 else 120); p.dot(x, 1, c, 176); p.dot(x, 21, trim, 176 if x % 2 else 130)
    for q, s in limbs(o, "arm"): q.cloth(c, 0, 20, fold=(9, 13), seed=16)
    for q, s in limbs(o, "cuff"):
        for x in range(q.W):
            q.dot(x, 0, trim, 205); q.dot(x, 1, trim, 150 if x % 2 else 196)
            if x % 2: q.dot(x, 2, trim, 140); q.dot(x, 3, trim, 100)
            q.dot(x, 17, trim, 186); q.dot(x, 18, c, 168); q.dot(x, 19, c, 90)
        q.top[:] = [*ramp(trim, 168), 255]


def coat(o, c, trim=STEEL, lining=0x8A2A3C):
    """Длинный плащ: полы заходят на ноги вторым слоем."""
    biker(o, c, studs=None, length=24, gloss=.6, zip_=trim, collar=c)
    for q, s in limbs(o, "boot"):
        for x in range(q.W):
            f = q.F[0] <= x < q.F[1]
            inner = f and (x >= q.F[0] + 3 if s > 0 else x < q.F[1] - 3)
            if inner: continue
            for y in range(0, 15 - (x % 5 == 0)): q.dot(x, y, c, q.light(x, y, 1.1, .6, (), 18))
            q.dot(x, 14, c, 78)
        e = q.F[0] + 2 if s > 0 else q.F[1] - 3
        for y in range(0, 14): q.dot(e, y, lining, 150)


# ================================================================= низ
def trousers(o, c, y1=20, gloss=0, torn=None, seed=20, lace=None, straps=None, seam=True):
    """torn — цвет в прорехах; lace — шнуровка по наружному шву; straps — бондажные ремни."""
    p = Part(o, "body")
    for q, s in limbs(o, "leg"):
        q.cloth(c, 0, y1, k=1.1, gloss=gloss, fold=(11, 17), seed=seed + s)
        if seam:
            for y in range(y1): q.dot(outer(q, s, 4), y, c if not callable(c) else INK, 82)
        if torn is not None:
            for y, a, b in ((9, 1, 6), (10, 0, 7), (12, 2, 7)) if s > 0 else ((6, 1, 5), (14, 1, 7), (15, 2, 6)):
                for i in range(a, b): q.dot(q.F[0] + i, y, torn, 150 if (i + y) % 3 else 226)
        if lace:
            for y in range(1, y1 - 1):
                i = 3 + (y % 4 in (1, 2))
                q.dot(outer(q, s, i), y, lace, 180); q.dot(outer(q, s, 7 - i), y, lace, 150)
        if straps:
            for y in (5, 13):
                for x in range(q.W): q.dot(x, y, straps, 120); q.dot(x, y + 1, straps, 72)
                q.dot(q.F[0] + (5 if s > 0 else 2), y, STEEL, 220); q.dot(q.F[0] + (5 if s > 0 else 2), y + 1, STEEL, 150)
            for y in (9, 10): q.dot(q.F[0] + 3, y, STEEL, 200)


def shorts(o, c, y1=6, seed=24):
    for q, s in limbs(o, "leg"):
        q.cloth(c, 0, y1, fold=(3,), seed=seed + s)
        for x in range(q.W): q.dot(x, y1 - 1, c, 168 if x % 2 else 96)


def skirt(o, c, y1=9, hem=None, pleat=4, under=None):
    """Складчатая юбка: нижний слой и второй, чуть длиннее, — стоит колоколом."""
    for q, s in limbs(o, "leg"):
        q.cloth(c, 0, y1 - 1, seed=26 + s)
    for q, s in limbs(o, "boot"):
        for x in range(q.W):
            n = y1 - (x % pleat == 0)
            for y in range(n):
                v = 138 - 40 * (x % pleat == 0) + 20 * (x % pleat == 1) - 10 * (y > n - 3)
                q.dot(x, y, c(x, y) if callable(c) else c, v)
            if hem: q.dot(x, n - 1, hem, 160)
            if under and x % 2: q.dot(x, n, under, 180)


def fishnet(o, c=INK, y0=6, y1=20):
    for q, s in limbs(o, "leg"):
        for y in range(y0, y1):
            for x in range(q.W):
                u, w = (x + y) % 6 == 0, (x - y) % 6 == 0                  # нитка тонкая: сквозь неё светит кожа, узелки темнее
                if u or w: q.a[y, x] = [*(ramp(c, 128) * (.86 if u and w else .6) + tuple_(o_skin(o)) * (.14 if u and w else .4)), 255]


def stockings(o, c, y0=9, y1=20, stripe=None, n=2, garter=None):
    for q, s in limbs(o, "leg"):
        q.cloth((lambda x, y: stripe if (y // n) % 2 else c) if stripe else c, y0, y1, seed=30 + s, cap=False)
        q.band(y0, c, 84)
        if garter:
            for y in range(4, y0): q.dot(q.F[0] + 4, y, garter, 130)


def belt(o, c=INK, studs=STEEL, chain=None, buckle=STEEL):
    p = Part(o, "coat")
    for x in range(p.W): p.dot(x, 22, c, 140); p.dot(x, 23, c, 84)
    if studs:
        for x in range(0, p.W, 2): p.dot(x, 22, studs, 205)
    m = (p.F[0] + p.F[1]) // 2
    for i in (-1, 0):
        for y in (22, 23): p.dot(m + i, y, buckle, 215 - 40 * (y == 23))
    if chain:
        q = Part(o, "bootR")
        for i, y in enumerate((0, 2, 3, 4, 4, 3, 2, 0)): q.dot(q.R[1] - 1 - i + 4, y, chain, 214 if i % 2 else 150)
        for i, y in enumerate((0, 1, 1, 0)): q.dot(q.F[0] + 2 + i, y, chain, 200 if i % 2 else 140)


# ================================================================= обувь
def boots(o, c, y0=14, sole=INK, plat=3, lace=BONE, buckles=None, gloss=.8, fold=True):
    """Ботинки на платформе: нижний слой целиком, верхний — носок, подошва и отворот."""
    for q, s in limbs(o, "leg"):
        q.cloth(c, y0, 24 - plat, k=1.15, gloss=gloss, seed=34 + s, cap=False)
        for y in range(24 - plat, 24):
            for x in range(q.W): q.dot(x, y, sole, 150 if y == 24 - plat else 100 - 18 * (x % 3 == 0))
        q.low[:] = [*ramp(sole, 60), 255]
    for q, s in limbs(o, "boot"):
        for y in range(y0, 24):
            for x in range(q.W):
                edge = y < y0 + 2 and fold
                if edge or y >= 24 - plat - 2: q.dot(x, y, sole if y >= 24 - plat else c, (172 if y == y0 else 110) if edge else q.light(x, y, 1.1, gloss, (), 36) if y < 24 - plat else 156 if y == 24 - plat else 104 - 20 * (x % 3 == 0))
        q.low[:] = [*ramp(sole, 60), 255]
        if lace:
            for y in range(y0 + 2, 24 - plat - 1):
                if (y - y0) % 2 == 0:
                    for i in (2, 3, 4, 5): q.dot(q.F[0] + i, y, lace, 196 if i in (2, 5) else 150)
        if buckles:
            for y in range(y0 + 3, 24 - plat - 1, 3):
                for x in range(q.W): q.dot(x, y, c, 72)
                q.dot(outer(q, s, 1), y, buckles, 224); q.dot(outer(q, s, 2), y, buckles, 176)


# ================================================================= мелочи
def choker(o, c=INK, stud=None, ring=None):
    p = Part(o, "coat")
    h = Part(o, "head")
    for x in range(64):
        h.dot(x, 15, c, 120)
        if stud and x % 3 == 0: h.dot(x, 15, stud, 220)
    if ring: p.dot(15, 0, ring, 224); p.dot(16, 0, ring, 170); p.dot(15, 1, ring, 190); p.dot(16, 1, ring, 224)


def pendant(o, c=STEEL, cross=True, y=7):
    p = Part(o, "coat")
    for i in range(y - 1):
        a = max(0, 4 - i * 4 // (y - 1))
        p.dot(15 - a, i, c, 196 if i % 2 else 130); p.dot(16 + a, i, c, 196 if i % 2 else 130)
    for j in range(4): p.dot(15, y - 1 + j, c, 214 - 14 * j); p.dot(16, y - 1 + j, c, 150)
    if cross: p.dot(14, y, c, 205); p.dot(17, y, c, 160)


def wrists(o, c=INK, stud=STEEL, both=True, y=18, n=3):
    for q, s in limbs(o, "cuff"):
        if not both and s < 0: continue
        for x in range(q.W):
            for k in range(n): q.dot(x, y + k, c, 140 - 26 * k)
            if stud and x % 2 == 0: q.dot(x, y + 1, stud, 222)


def gloves(o, c, y0=12, y1=21, stripe=None):
    for q, s in limbs(o, "arm"):
        q.cloth((lambda x, y: stripe if (y // 2) % 2 else c) if stripe else c, y0, y1, seed=40, cap=False)
        q.band(y0, c, 84)


def pins(o, spots, part="coat"):
    """Английские булавки."""
    p = Part(o, part)
    for x, y in spots:
        for i in range(4): p.dot(x + i, y, STEEL, 220 - 10 * i)
        p.dot(x, y + 1, STEEL, 150); p.dot(x + 3, y + 1, STEEL, 150); p.dot(x + 1, y + 1, STEEL, 120)


def nails(o, c):
    for q, s in limbs(o, "arm"):
        for x in range(q.F[0], q.F[1], 2): q.dot(x, 23, c, 150)


class Skin(np.ndarray):
    """Холст, который помнит цвет кожи."""
    def __new__(cls, skin):
        a = np.zeros((128, 128, 4)).view(cls)
        a.skin = ramp(skin, 140)
        return a

    def __array_finalize__(self, o): self.skin = getattr(o, "skin", None)


LIST = []


def person(name, skin, iris, brow, eye, hairc, wear, **face):
    for f, tag in ((0, ""), (1, "_joy"), (6, "_blink")):
        o = Skin(skin)
        put(o, "base", skin, skin)
        eyes(o, eye, brow, iris, skin, hairc, f)
        make_up(o, f, **face)
        wear(o)
        Image.fromarray(np.asarray(o).clip(0, 255).astype(np.uint8), "RGBA").save(OUT + name + tag + ".png", optimize=True)
    LIST.append(name)
    if name.startswith("punk"): S.sing(name)


# ================================================================= люди
FAIR, WARM, TAN, BROWN_, DEEP = 0xFCE2CC, 0xF6D2B4, 0xE6B892, 0x94664E, 0x6E4C3E
RED, WINE, PINK, LILAC, TEAL, LIME, MUSTARD, BLUE, SNOW = 0xC8404A, 0x7E2A3E, 0xE88FB0, 0xA58BD0, 0x4E9EA0, 0xA6C85A, 0xD9A83C, 0x4A62A8, 0xEDEBF0
GREY = 0x6A6672


def wolf_girl(o):                                                          # гитаристка: алая рваная стрижка, косуха, зелёная клетка
    tee(o, BONE, art="star", ink=INK, torn=True)
    fishnet(o); skirt(o, tartan(0x3E7A5C, INK, MUSTARD), 9, INK)
    boots(o, INK, 13, buckles=STEEL)
    biker(o, INK, length=20, back_art="star", ink=RED, patch=((26, 9, RED),)); belt(o, chain=STEEL)
    hair(o, 0xB8323E, [7, 6, 8, 7, 5, 6, 7, 8, 6, 7, 5, 6, 8, 7, 8, 7], 14, 16, tips=(0x5E1A28, 11), back_body=13, front_body=11)
    choker(o, INK, ring=STEEL); nails(o, RED)


def mohawk_boy(o):                                                         # мятный ирокез, жилет в нашивках
    tee(o, INK, art="skull", ink=BONE)
    trousers(o, 0x3A3742, torn=TAN); boots(o, 0xA83440, 14, lace=BONE)
    biker(o, 0x51658E, gloss=0, sleeves=False, studs=STEEL, zip_=GOLD, patch=((9, 12, RED), (10, 17, LIME), (20, 5, MUSTARD), (34, 3, TEAL), (43, 17, RED)), back_art="x", ink=BONE)
    wrists(o); belt(o, chain=STEEL)
    mohawk(o, 0x6FCBA8, 0x4A4048, tips=0xC8F0DC)


def violet_girl(o):                                                        # клавишница: жабо, корсет, сиреневая грива
    blouse(o, SNOW, tie=None); corset(o, 0x4A3358)
    stockings(o, INK, 9, 20, stripe=0x9A86BE, garter=INK); skirt(o, tartan(0x7C5FA8, INK, SNOW), 8, SNOW, under=SNOW)
    boots(o, INK, 15, lace=LILAC)
    hair(o, LILAC, [8] * 16, 16, 16, root=0x4C3A5E, tips=(0xE6D6F6, 12), back_body=16, front_body=14)
    choker(o, INK); pendant(o, STEEL, y=6)


def silver_boy(o):                                                         # басист: серебряная чёлка на глаз, плащ
    tee(o, WINE, neck=5); trousers(o, INK, gloss=1, lace=STEEL); boots(o, INK, 13, buckles=STEEL, plat=3)
    coat(o, 0x35323E); pendant(o, STEEL, y=8)
    hair(o, 0xC9CCD8, [6, 5, 4, 5, 6, 7, 8, 9, 10, 11, 12, 12, 12, 13, 13, 12], 12, 14, tips=(0x8E93A8, 9), back_body=6, part_x=-3)


def ginger_girl(o):                                                        # барабанщица: рыжий боб, полосатый мохер
    fishnet(o, y1=16); shorts(o, INK, 7); boots(o, RED, 14, lace=BONE, gloss=.5)
    jumper(o, INK, RED); pins(o, ((13, 5), (20, 11))); belt(o)
    hair(o, 0xE0803C, [6, 7, 6, 7, 6, 7, 7, 6, 7, 6, 7, 6, 7, 6, 7, 6], 12, 12, root=0x8A4424, tips=(0xF6B878, 9))
    nails(o, INK)


def split_boy(o):                                                          # чёрно-белые шипы, жёлтая бондажная клетка
    mesh_sleeves(o, body=True); tee(o, INK, sleeve=0, neck=4, art="bolt", ink=MUSTARD, torn=True)
    trousers(o, tartan(MUSTARD, INK, RED), straps=INK, seam=False); boots(o, INK, 15)
    wrists(o, INK, STEEL); belt(o, buckle=GOLD, chain=STEEL)
    hair(o, 0x35313C, [5, 8, 4, 7, 5, 8, 4, 7, 7, 4, 8, 5, 7, 4, 8, 5], 9, 11, split=0xF0ECEA, lock=4, spikes=1)
    choker(o, INK, stud=STEEL)


def gold_girl(o):                                                          # фуксия-кудри, золотая куртка, кожа со шнуровкой
    tee(o, INK, sleeve=0, neck=4); trousers(o, INK, gloss=1, lace=GOLD); boots(o, 0x8E6A2A, 15, lace=None, gloss=1)
    biker(o, 0xC79A3E, studs=None, length=17, collar=INK, zip_=INK, gloss=1.2, back_art="heart", ink=INK)
    hair(o, 0xC2407E, [7, 6, 7, 5, 6, 5, 4, 5, 5, 4, 5, 6, 5, 7, 6, 7], 13, 15, lock=2, tips=(0xF08AB4, 9), back_body=7)
    ears(o, GOLD); pendant(o, GOLD, cross=False, y=6)


def glam_boy(o):                                                           # вокалист: винная шевелюра, леопард
    spot = lambda x, y: 0x5A3A24 if (x * 3 + y * 5) % 11 in (0, 1) or (x * 5 - y * 3) % 13 == 0 else 0xD6A25C
    tee(o, INK, neck=7, sleeve=0); trousers(o, SNOW, seam=True); boots(o, INK, 16, lace=None, plat=2, gloss=1)
    biker(o, spot, studs=None, gloss=0, zip_=GOLD, collar=INK, length=23)
    hair(o, 0x8C2C46, [5, 6, 7, 6, 5, 4, 5, 6, 7, 6, 5, 6, 7, 8, 7, 6], 13, 15, tips=(0x4E1628, 9), back_body=9, front_body=6, part_x=2)
    pendant(o, GOLD, y=9); belt(o, buckle=GOLD)


def parade_girl(o):                                                        # платина с розовыми концами, гусарская куртка
    stockings(o, INK, 10, 20, garter=INK); shorts(o, INK, 6); boots(o, INK, 11, lace=RED, buckles=None)
    tee(o, SNOW); parade(o, 0xA02C3A); belt(o, INK, GOLD, buckle=GOLD)
    hair(o, 0xF0E6D2, [8, 8, 7, 8, 8, 7, 8, 7, 8, 8, 7, 8, 8, 7, 8, 8], 16, 16, tips=(0xEE8CAE, 10), back_body=18, front_body=16)


def teal_boy(o):                                                           # длинный чёрный волос с бирюзой, худи под косухой
    tee(o, 0x6C6878, sleeve=22, neck=1, art="moon", ink=TEAL); trousers(o, 0x52688E, torn=FAIR); boots(o, INK, 16, lace=TEAL, plat=3)
    biker(o, INK, studs=STEEL, back_art="moon", ink=TEAL); belt(o, chain=STEEL)
    c = Part(o, "coat")
    for x in range(*c.B):
        for y in range(7): c.dot(x, y, 0x6C6878, 150 - 10 * (y == 6) - 30 * (y == 0))
    hair(o, 0x2C2A36, [7, 8, 9, 8, 7, 5, 4, 3, 3, 4, 5, 7, 8, 9, 8, 7], 15, 16, tips=(TEAL, 11), front_body=9, back_body=10)


def bun_girl(o):                                                           # зрители
    mesh_sleeves(o, INK); stockings(o, PINK, 12, 20, stripe=SNOW); shorts(o, 0x4A62A8, 8); boots(o, SNOW, 17, sole=PINK, lace=PINK, gloss=.3)
    tee(o, INK, sleeve=8, art="cat", ink=PINK, low=24); belt(o, PINK, STEEL)
    hair(o, 0xEE9CBE, [7, 8, 7, 6, 7, 6, 7, 7, 7, 7, 6, 7, 6, 7, 8, 7], 11, 10, root=0xB8588A)
    h = Part(o, "hat")
    for s in (2, 10):                                                      # пучки на макушке
        for y in range(6, 12):
            for x in range(s, s + 5): h.top[y, x] = [*ramp(0xEE9CBE, 190 - 24 * ((x + y) % 3) - 60 * (x in (s, s + 4) or y in (6, 11))), 255]
    choker(o, INK, ring=STEEL)


def spike_boy(o):
    tee(o, SNOW, art="x", ink=RED, torn=True); trousers(o, INK, straps=RED); boots(o, INK, 15, lace=RED)
    biker(o, tartan(RED, INK, SNOW), studs=None, gloss=0, sleeves=True, zip_=STEEL, collar=RED); belt(o)
    hair(o, 0xE8742C, [4, 7, 3, 6, 4, 7, 3, 6, 4, 7, 3, 6, 4, 7, 3, 6], 7, 8, lock=4, root=0x7A2E18, tips=(0xF8D060, 5), spikes=1)
    wrists(o)


def moon_girl(o):                                                          # готика: чёрное платье, белый воротник
    tee(o, 0x35313E, sleeve=0, neck=1); blouse(o, 0x35313E, frill=False)
    stockings(o, INK, 8, 20); skirt(o, 0x35313E, 12, SNOW, under=SNOW); boots(o, INK, 16, lace=SNOW)
    c = Part(o, "coat")
    for x in range(c.W):
        for y in range(3): c.dot(x, y, SNOW, 186 - 30 * y if (x + y) % 3 else 120)
    for i in range(-3, 3): c.dot(16 + i, 3 + (abs(i + .5) > 2), WINE, 150); c.dot(16 + i, 4, WINE, 110)
    hair(o, 0x3A3346, [8] * 16, lambda x, s: 13 if x % 16 > 9 or x < 7 else 11, 16, back_body=20, lock=4)
    pendant(o, STEEL, y=8); nails(o, WINE)


def patch_boy(o):
    tee(o, 0x5E7A4A, art="bolt", ink=MUSTARD); trousers(o, 0x3E4A6E, torn=BROWN_); boots(o, 0x7A4A2C, 16, lace=MUSTARD, gloss=.3)
    biker(o, 0x6E4A34, studs=GOLD, zip_=GOLD, patch=((9, 9, TEAL), (26, 14, RED), (35, 12, LIME), (42, 5, MUSTARD)), gloss=.6)
    hair(o, 0x3E3038, [5, 4, 5, 4, 5, 4, 5, 4, 5, 4, 5, 4, 5, 4, 5, 4], 6, 7, lock=2)
    h = Part(o, "hat")
    for x in range(64):                                                    # вязаная шапка
        for y in range(6): h.dot(x, y, RED if y < 4 else INK, 150 - 30 * (x % 2) + 14 * (y == 4))
    h.top[:] = [*ramp(RED, 150), 255]


def blue_girl(o):
    jumper(o, SNOW, BLUE, 4, holes=False); stockings(o, INK, 10, 20); skirt(o, tartan(BLUE, INK, SNOW), 9, INK); boots(o, INK, 14, lace=BLUE)
    hair(o, 0x3E62C4, [7, 7, 8, 7, 7, 8, 7, 7, 6, 5, 4, 3, 4, 5, 7, 8], 13, 11, tips=(0x86B4F4, 9), part_x=3)
    choker(o, INK, stud=STEEL); pins(o, ((20, 6),))


def mullet_boy(o):
    mesh_sleeves(o, INK, body=False); tee(o, 0x8A3E74, sleeve=0, neck=3, art="heart", ink=PINK); trousers(o, INK, gloss=1); boots(o, SNOW, 17, sole=INK, lace=INK, gloss=.4)
    hair(o, 0xF2D98C, [5, 6, 5, 4, 5, 4, 3, 4, 4, 3, 4, 5, 4, 5, 6, 5], 8, 16, root=0x6A4A34, back_body=9)
    pendant(o, STEEL, y=7); wrists(o, INK, STEEL, both=False); belt(o, chain=STEEL)


WHO = [  # имя, кожа, глаза, брови, разрез, цвет волос, наряд, грим
    ("punk0", FAIR, 0x6A9E6E, "thin", "lash", 0xB8323E, wolf_girl, dict(lip=0xB03040)),
    ("punk1", TAN, 0x6896C4, "thick", "sharp", 0x4A4048, mohawk_boy, dict(ring=STEEL)),
    ("punk2", FAIR, 0x8C74BA, "thin", "star", 0x6E5886, violet_girl, dict(lip=0x8A4A8E, star=0x6E4A9A)),
    ("punk3", FAIR, 0x848EA0, "flat", "sleepy", 0x8E93A8, silver_boy, dict()),
    ("punk4", WARM, 0xA87042, "thin", "round", 0xB05A2C, ginger_girl, dict(patch=0xE8C49A, lip=0xC4504E)),
    ("punk5", FAIR, 0xC8404A, "flat", "sharp", 0x35313C, split_boy, dict(ring=STEEL)),
    ("punk6", DEEP, 0xD6964A, "thin", "lash", 0x5E2440, gold_girl, dict(lip=0xA03A5E)),
    ("punk7", WARM, 0x509C9C, "thick", "calm", 0x6A2034, glam_boy, dict()),
    ("punk8", FAIR, 0x6896C4, "thin", "star", 0xC8B898, parade_girl, dict(lip=0xC84A62)),
    ("punk9", FAIR, 0x4E9EA0, "flat", "sleepy", 0x2C2A36, teal_boy, dict(patch=0xF0D8B4)),
    ("mosh0", FAIR, 0xB8588A, "thin", "round", 0xB8588A, bun_girl, dict(star=PINK, lip=0xD86A8E)),
    ("mosh1", WARM, 0xA87042, "thick", "sharp", 0x9A3E1E, spike_boy, dict(patch=0xE8C49A)),
    ("mosh2", FAIR, 0x7A5A9A, "thin", "lash", 0x3A3346, moon_girl, dict(lip=0x6E2A4A)),
    ("mosh3", BROWN_, 0xA87042, "thick", "calm", 0x3E3038, patch_boy, dict(liner=False)),
    ("mosh4", FAIR, 0x4A7AC8, "thin", "soft", 0x2E4A9A, blue_girl, dict(lip=0xC4607A)),
    ("mosh5", TAN, 0x68966C, "flat", "soft", 0xB89A54, mullet_boy, dict())]
if __name__ == "__main__":
    for w in WHO: person(*w[:7], **w[7])
    print(len(LIST), "человек")
