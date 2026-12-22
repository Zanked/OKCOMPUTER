"""Значки приложений ParanoidOS, 28x28. Один стиль на всех: цветная плитка, один крупный предмет, свет слева сверху,
без чёрных обводок (край — тёмный тон того же цвета), тень предмета — тёмный тон плитки.
icons() → {имя: (верх плитки, низ плитки, рисунок)}, discs() — значки дисков аддона «Игры»"""
import math
import numpy as np
from PIL import Image

N = 28
YY, XX = np.mgrid[0:N, 0:N] + .5


def hx(s): return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))
def R(*c): return [hx(s) for s in c]


# ---- фигуры: маски по центрам пикселей
def ell(cx, cy, rx, ry=None): return ((XX - cx) / rx) ** 2 + ((YY - cy) / (ry or rx)) ** 2 <= 1
def box(x0, y0, x1, y1, r=0):
    dx = np.maximum(np.maximum(x0 + r - XX, XX - (x1 - r)), 0); dy = np.maximum(np.maximum(y0 + r - YY, YY - (y1 - r)), 0)
    return (XX > x0) & (XX < x1) & (YY > y0) & (YY < y1) & (dx * dx + dy * dy <= r * r + .01)
def seg(x0, y0, x1, y1, w0, w1=None):
    """Толстая линия (радиус от w0 к w1)."""
    w1 = w0 if w1 is None else w1; vx, vy = x1 - x0, y1 - y0; t = np.clip(((XX - x0) * vx + (YY - y0) * vy) / (vx * vx + vy * vy + 1e-9), 0, 1)
    return np.hypot(XX - x0 - vx * t, YY - y0 - vy * t) <= w0 + (w1 - w0) * t
def poly(*p):
    m = np.zeros((N, N), bool)
    for i in range(len(p)):
        (xa, ya), (xb, yb) = p[i], p[i - 1]
        if ya == yb: continue
        c = (ya > YY) != (yb > YY); m ^= c & (XX < (xb - xa) * (YY - ya) / (yb - ya) + xa)
    return m
def rows(x, y, s):
    """Маска, нарисованная от руки."""
    m = np.zeros((N, N), bool)
    for j, r in enumerate(s.strip("\n").split("\n")):
        for i, c in enumerate(r):
            if c not in ". ": m[y + j, x + i] = True
    return m


class Pic:
    def __init__(self): self.a = np.zeros((N, N, 4), np.uint8)
    def fill(self, m, c):
        self.a[m] = (*(hx(c) if isinstance(c, str) else c), 255); return self
    def dots(self, c, *p):
        for x, y in p: self.a[y, x] = (*hx(c), 255)
        return self
    def cast(self, m, dx=0, dy=1, k=.72):
        """Тень фигуры на том, что уже нарисовано."""
        s = np.zeros_like(m); s[max(0, dy):, max(0, dx):] = m[:N - max(0, dy), :N - max(0, dx)]; s &= ~m & (self.a[..., 3] > 0)
        self.a[s, :3] = (self.a[s, :3] * k).astype(np.uint8); return self
    def vol(self, m, ramp, r=3., k=1., top=0., cast=True, light=(-.55, -.83)):
        """Объём: ramp — тона от блика к тени; r — ширина скругления, k — сила света, top — добавка сверху вниз."""
        if cast: self.cast(m)
        ys, xs = np.nonzero(m); oy, ox = np.nonzero(~np.pad(m, 1)); oy = oy - 1; ox = ox - 1
        d = np.full((N + 2, N + 2), 0.)
        for y, x in zip(ys, xs): d[y + 1, x + 1] = min(r, math.sqrt(((oy - y) ** 2 + (ox - x) ** 2).min()) - .35)
        h = np.sqrt(np.maximum(0, r * r - (r - d) ** 2)); hp = np.pad(h, 1, mode="edge")
        gx = (hp[1:-1, 2:] - hp[1:-1, :-2])[1:-1, 1:-1] / 2; gy = (hp[2:, 1:-1] - hp[:-2, 1:-1])[1:-1, 1:-1] / 2
        nz = 1 / np.sqrt(1 + gx * gx + gy * gy); lit = (gx * -light[0] + gy * -light[1]) * nz * -1
        y0, y1 = ys.min(), ys.max() + 1; v = .5 + .5 * k * lit * -1 * -1 + top * ((YY - (y0 + y1) / 2) / max(1, y1 - y0))
        n = len(ramp); i = np.clip(np.floor(v * n), 0, n - 1).astype(int)
        for y, x in zip(ys, xs): self.a[y, x] = (*ramp[i[y, x]], 255)
        return self
    def img(self): return Image.fromarray(self.a, "RGBA")


WHT = R("FFFFFF", "FFFFFF", "F1F3FA", "D3D9EA", "B4BDD8")
CAT = R("FFC580", "FFA94E", "F8923A", "DE7428", "BC5A1E")


def food():
    p = Pic()
    p.vol(box(4, 19, 24, 24, 2.4), R("FFD08A", "F5B25E", "E99C46", "CC7A30", "AE6024"), 2.2)                                  # нижняя булка
    p.vol(box(3.4, 16, 24.6, 20, 1.6), R("B4694A", "95523A", "7C402D", "643123", "50261C"), 2)                                 # котлета
    c = box(4, 14, 24, 17) | poly((6, 17), (12, 17), (9, 20)) | poly((16, 17), (21, 17), (18.5, 19.4)); p.cast(c); p.fill(c, "FFCF3D"); p.fill(c & (YY < 15), "FFE680")   # сыр уголками
    l = rows(3, 13, "XXXXXXXXXXXXXXXXXXXXXX\n.XX..XXX..XXXX..XXX.XX."); p.cast(l); p.fill(l, "58C24A"); p.fill(l & (YY < 14), "93E574")          # салат
    p.vol(ell(14, 13.4, 10.2, 9.6) & (YY < 13), R("FFE2AC", "FFCB80", "F7AE56", "E08C38", "C06F28"), 6, 1.05)
    p.dots("FFF6DC", (9, 8), (13, 6), (17, 7), (11, 10), (15, 10), (20, 10), (7, 11)); return p


def tools():
    p = Pic()
    p.vol(seg(6, 23, 18.6, 10.4, 1.75), R("E8B074", "D0935A", "B67844", "935C32", "744524"), 1.7, 1.2)                         # рукоять
    a = np.hypot(XX - 4.4, YY - 24.6); an = np.degrees(np.arctan2(24.6 - YY, XX - 4.4)); w = 2.9 - np.abs(an - 45) * .042
    h = (np.abs(a - 18.4) < w) & (an > 1) & (an < 89)
    p.vol(h, R("FFFFFF", "F2FBFF", "D3E9F6", "9DC3DF", "709CC4"), 2.4, 1.15)                                                    # головка
    p.vol(seg(16, 13, 19, 10, 2.5) & seg(12, 6, 24, 16, 9), R("8C9CC0", "7384AC", "5D6D96", "4B587E", "3C4769"), 2)               # хомут
    return p


def chat():
    p = Pic()
    p.fill(rows(10, 22, ".X...X\n.X...X\nXX..XX"), "FF9C22")
    p.vol(poly((2, 11.6), (8.4, 14), (6.4, 19.4)) | poly((3.4, 15), (9, 15), (8, 21)), R("FFFFFF", "E6F1FF", "C4DBF6", "9DBFE8"), 2)            # хвост
    p.vol(ell(13.9, 13.9, 9.4, 9.2), WHT, 7.5, 1.0)
    p.vol(rows(22, 11, "XX..\nXXXX\nXXX."), R("FFD35A", "FFB733", "FF9C22", "EE7F16"), 1.6)                                       # клюв
    w = (ell(9.2, 16, 5, 4)) & (XX + YY < 30); p.cast(w, 0, 1, .86); p.vol(w, R("D8EDFF", "B4DAFF", "8CC4F8", "68A6EC", "4C8CDA"), 3.4, 1, cast=False)       # крыло
    p.fill(rows(17, 8, ".XX\nXXX\nXXX\nXXX\n.XX"), "26304A").dots("FFFFFF", (18, 9)); p.fill(rows(18, 14, "XXX"), "FFB3C4"); p.fill(rows(12, 2, "XX.\n.XX\n.XX"), "FFFFFF"); return p


def store():
    p = Pic(); o = ell(14, 9, 5.2, 6.4) & ~ell(14, 9, 3.2, 4.4) & (YY < 10); p.vol(o, R("FFFFFF", "E9F0FF", "CFDCF8", "A9BFEA"), 1.4)
    p.vol(box(4.6, 8, 23.4, 24.6, 2.6), WHT, 2.2, .9); p.fill(box(6, 9, 22, 10), "D3DCF0")
    p.dots("B9C6E4", (9, 9), (10, 9), (17, 9), (18, 9))
    pear = ell(14, 18.6, 4.9, 4.3) | ell(14, 14.6, 2.7, 3); p.vol(pear, R("F0FA9A", "CBEB5C", "A5D63C", "7DB72C", "5F9824"), 4, 1.05, cast=False)
    p.dots("8A5A30", (14, 11), (14, 10)); p.fill(rows(15, 10, ".XX\nXX."), "3FAE4A"); return p


DIG = {"2": "XXX\n..X\nXXX\nX..\nXXX", "0": "XXX\nX.X\nX.X\nX.X\nXXX", "4": "X.X\nX.X\nXXX\n..X\n..X", "8": "XXX\nX.X\nXXX\nX.X\nXXX"}
def tiles():
    p = Pic()
    for d, x, y, rp in (("2", 4, 4, R("FFFFFF", "FFF7E8", "FBEBD2", "E6CFAE", "C9AE8C")), ("0", 15, 4, R("FFF0A0", "FFDF62", "FFCB36", "EBA91E", "C98814")),
                        ("4", 4, 15, R("FFD0A0", "FFB066", "FF9640", "E67628", "BE5A1C")), ("8", 15, 15, R("FFB0B4", "FF8088", "F85C6C", "D94058", "B02C48"))):
        m = box(x, y + 1, x + 9, y + 9, 1.6) | rows(x, y - 1, ".X.....X.\nXX.....XX\nXXX...XXX"); p.vol(m, rp, 1.8, 1)
        p.fill(rows(x + 3, y + 3, DIG[d]), "7A5534" if d in "20" else "FFFFFF")
    return p


def sweets():
    p = Pic()
    ring = ell(12, 12, 9.4, 9); hole = ell(12, 11.6, 2.9, 2.6)
    p.vol(ring & ~hole, R("FFDFA8", "F6C27C", "E9A85C", "CC8640", "A96A30"), 4)
    g = (ell(12, 11.4, 8.5, 7.9) | rows(4, 17, "..XX....XXX.....")) & ~ell(12, 11.6, 3.7, 3.3); p.vol(g, R("FFD6E8", "FF9FC8", "FF7DB2", "EE5C98", "D0447E"), 4, 1.05, cast=False)
    p.fill(ell(12, 11.6, 2.9, 2.6), (0, 0, 0)); p.a[ell(12, 11.6, 2.9, 2.6)] = 0
    for c, a in (("FFFFFF", ((7, 8), (8, 8), (17, 13), (17, 14))), ("FFE14D", ((13, 5), (14, 5), (6, 13), (6, 14))), ("59D6F2", ((17, 8), (18, 8), (9, 16), (10, 16))), ("8BE36B", ((10, 5), (5, 10), (15, 17)))): p.dots(c, *a)
    s = ell(17.4, 17.2, 3.6, 3.4) | ell(21.6, 17.2, 3.4, 3.4) | poly((14, 18), (25, 18), (20.6, 25.6), (18.4, 25.6))
    p.vol(s, R("FF9A98", "FF5F68", "F23C50", "CE2440", "A51833"), 4, 1.1)
    p.dots("FFE08A", (16, 18), (19, 19), (22, 18), (18, 22), (21, 22)); lf = rows(16, 12, "...XX...\nX..XX..X\n.XXXXXX.\n..X..X.."); p.cast(lf); p.fill(lf, "4CBF4B"); p.dots("93E574", (19, 12), (17, 14), (18, 14)); return p


def paint():
    p = Pic(); hole = ell(18.6, 19.4, 1.9, 1.7)
    b = (ell(12.6, 15.4, 9.9, 8.9) | ell(17, 17, 7, 6.4)) & ~hole; p.vol(b, R("FFFFFF", "FFF6E6", "FCE6C8", "E6C39A", "C6A074"), 2.6)
    for c, l, d, x, y in (("FF5A6E", "FFA8B0", "D93A54", 4, 12), ("FFC52E", "FFE896", "E39D14", 7, 8), ("4FD06C", "A8F0B4", "2FA850", 12, 7), ("3FA9FF", "A6D8FF", "2380DC", 5, 17), ("A66BFF", "D6BCFF", "7E45DC", 10, 19)):
        m = rows(x, y, ".XX.\nXXXX\nXXXX\n.XX."); p.fill(m, c); p.fill(m & (YY > y + 3), d); p.dots(d, (x + 3, y + 2)); p.dots(l, (x + 1, y), (x, y + 1))
    p.vol(seg(24.6, 3.2, 18.4, 10.8, 1.75, 1.35), R("FF9A7A", "FF6F5C", "EE4F4A", "C6373E", "9E2834"), 1.6, 1.2)
    p.vol(seg(18.4, 10.8, 16.8, 12.8, 1.75), R("FFFFFF", "E4EAF6", "BFC9DF", "93A0C0"), 1.5)
    p.vol(seg(16, 13.8, 13.6, 16.8, 2, .8), R("8CD4FF", "57B4FF", "2F90F0", "1F6CC8"), 1.7); return p


BMB = R("9C8AF0", "6F5CC8", "4C3C9C", "372A78", "271C58")
def mines():
    p = Pic()
    p.vol(seg(19, 8.6, 21.6, 5.8, 1.05), R("F2D9A8", "D9B67A", "B08C54"), 1)
    p.fill(rows(20, 2, "..X..\n.XXX.\nXXXXX\n.XXX.\n..X.."), "FFB02E"); p.fill(rows(21, 3, ".X.\nXXX\n.X."), "FFF3B0")
    e = poly((3.6, 14), (4.4, 4.4), (11.6, 8.6)) | poly((20.4, 14), (19.6, 4.4), (12.4, 8.6)); p.vol(e, BMB, 2)
    p.fill(poly((5.4, 10.6), (5.8, 7), (9, 9)) | poly((18.6, 10.6), (18.2, 7), (15, 9)), "FF8FB0")
    p.vol(ell(12, 16, 9.8, 8.4), BMB, 7.6, 1.1)
    for x in (5, 15): p.fill(rows(x, 14, ".XX.\nX..X"), "FFFFFF")
    p.dots("FF8FB0", (4, 17), (5, 17), (18, 17), (19, 17), (11, 16), (12, 16)); p.fill(rows(10, 17, "X..X\n.XX."), "FFFFFF"); return p


# ---- соседи: те же правила
def tube():
    p = Pic(); W = R("FFFFFF", "FFF7F7", "FFE6E6", "F6C2C2", "DC9898")
    p.vol(seg(10, 3.6, 13.6, 7.6, .7) | seg(18, 3.6, 14.4, 7.6, .7), W, 1); p.vol(rows(7, 22, "XX..........XX\nXX..........XX"), W, 1); p.vol(box(4, 7, 24, 23, 3), W, 2)
    s = box(6, 9, 19, 21, 1.6); p.vol(s, R("5E3A52", "4A2A42", "3C2036"), 2, .8, cast=False); p.dots("8A6480", (7, 10), (8, 10), (7, 11))
    p.vol(poly((10.4, 11), (16, 15), (10.4, 19)), R("FF8A80", "FF5A56", "F23A44", "CC2438"), 2, cast=False)
    p.dots("FF6A64", (21, 11), (21, 12)); p.dots("E2A6A6", (21, 14), (21, 16), (21, 18)); return p


def mail():
    p = Pic(); b = box(4, 7, 24, 22, 2.4); p.vol(b, WHT, 1.8, .9)
    p.fill(seg(5, 20.6, 11.4, 14.4, .55) & b, "CBD8F0"); p.fill(seg(23, 20.6, 16.6, 14.4, .55) & b, "CBD8F0")
    f = poly((4, 7), (24, 7), (14, 16.6)) & b; s = np.zeros_like(f); s[1:] = f[:-1]; p.fill(s & ~f & b, "8FB2EA"); p.fill(f, "FFFFFF"); p.fill(f & (YY > 11), "F1F5FD")
    p.vol(ell(14, 14.6, 2.7, 2.6), R("FF9A98", "FF5F68", "F23C50", "C62440"), 2.4, 1.1); return p


def bank():
    p = Pic(); p.vol(box(6, 5, 25, 17, 2.2), R("FFE79A", "FFD355", "FAB932", "DE9620", "B87616"), 1.8)
    p.vol(box(3, 9, 23, 22, 2.4), R("FFFFFF", "FFFFFF", "EDF7F2", "C6E0D3", "9FC4B2"), 1.8, .9); c = box(3, 12, 23, 14); p.fill(c, "2C5A46")
    p.vol(box(5, 16, 10, 20, 1), R("FFE79A", "FFD355", "F4B02C", "D08C1C"), 1.4, cast=False); p.dots("C98A1E", (7, 17), (7, 18))
    p.fill(rows(17, 16, ".XX.\nXXXX\nXXXX\n.XX."), "35CB7C"); p.dots("A6F0C6", (18, 16), (17, 17)); p.dots("1C9A5A", (20, 18), (19, 19)); return p


def weather():
    p = Pic()
    for i in range(8):
        a = i * math.pi / 4; p.fill(seg(10.5 + 6.9 * math.cos(a), 10 + 6.9 * math.sin(a), 10.5 + 7.9 * math.cos(a), 10 + 7.9 * math.sin(a), .75), "FFD54A")
    p.vol(ell(10.5, 10, 5), R("FFF7B8", "FFE467", "FFCF38", "F2AE22", "D98E16"), 4.5, 1.05)
    c = ell(16.4, 15.6, 5.2) | ell(10.6, 18.4, 4) | ell(21, 18.4, 3.6) | box(8, 17, 22.4, 22.4, 2); p.vol(c, R("FFFFFF", "FFFFFF", "EFF5FE", "CBDDF5", "A4C0E6"), 4); return p


def sudoku():
    p = Pic(); p.vol(box(4, 4, 24, 24, 2.4), WHT, 1.4, .9)
    p.fill(box(5, 5, 23, 23), "E9A3BC")
    col = {(1, 1): "FF7FAA", (2, 0): "FFE07A", (0, 2): "AEE0FF"}; D = {(0, 0): "XXX\nX..\nXX.\n..X\nXX.", (2, 0): "XX.\n..X\n.X.\n..X\nXX.", (1, 1): "XXX\nX.X\nXXX\n..X\nXXX", (0, 2): DIG["2"], (2, 2): "XXX\n..X\n.X.\n.X.\n.X."}
    for j in range(3):
        for i in range(3):
            x, y = 5 + i * 6 + (i > 0) * 0, 5 + j * 6
            c = box(x + (i > 0), y + (j > 0), x + 6, y + 6); p.fill(c, col.get((i, j), "FFFFFF"))
            if (i, j) in D: p.fill(rows(x + 1 + (i > 0), y + (j > 0), D[i, j]), "FFFFFF" if (i, j) == (1, 1) else "7A3454")
    return p


def cards():
    p = Pic(); W = R("FFFFFF", "FFFFFF", "F4F1F8", "D3CDE2", "AFA8C8")
    b = poly((3.6, 8.4), (13.6, 4), (20, 19), (10, 23.4)); p.vol(b, R("FF9CB6", "F2688E", "DC4A74", "B8345C", "922648"), 1.6)
    p.dots("FFC2D2", (8, 9), (9, 12), (10, 15), (7, 12), (11, 18)); m = box(10, 5, 24, 25, 2.2); p.vol(m, W, 1.6, .9)
    p.fill(rows(12, 7, "X.X\nXX.\nX.X"), "F23C50")
    e = poly((12.6, 16), (13, 10.4), (17, 13)) | poly((21.4, 16), (21, 10.4), (17, 13)); p.vol(e, CAT, 1.6); p.vol(ell(17, 17.2, 4.9, 4.4), CAT, 4)
    p.dots("4A2A18", (14, 16), (14, 17), (19, 16), (19, 17)); p.fill(rows(15, 18, "XXXX\n.XX."), "FFF3E2"); p.dots("FF6F8C", (16, 18), (17, 18))
    return p


def cat():
    p = Pic(); e = poly((4, 14), (4.6, 3.4), (12.4, 8.6)) | poly((24, 14), (23.4, 3.4), (15.6, 8.6)); p.vol(e, CAT, 2)
    p.fill(poly((6, 11), (6.4, 6.6), (10, 9)) | poly((22, 11), (21.6, 6.6), (18, 9)), "FFB0C0")
    p.vol(ell(14, 15.6, 10.6, 8.8) | box(4.4, 12, 23.6, 20, 4), CAT, 6, 1.05); p.fill(rows(11, 7, "X.XX.X\nX.XX.X\n..XX.."), "D06A24")
    for x in (7, 17):
        p.fill(rows(x, 12, ".XX.\nXXXX\nXXXX\nXXXX\nXXXX\n.XX."), "2A2030"); p.fill(rows(x, 15, "XXXX\nXXXX\n.XX."), "4FAE48"); p.dots("2A2030", (x + 1, 15), (x + 2, 15)); p.dots("B6F08A", (x + 1, 17), (x + 2, 17)); p.dots("FFFFFF", (x + 1, 13), (x + 2, 13), (x + 1, 14))
    p.fill(ell(14, 20.6, 4.4, 2.8), "FFF3E2"); p.fill(rows(13, 18, "XX"), "FF6F8C"); p.fill(rows(12, 20, "X..X\n.XX."), "8A4A30"); p.dots("FFB0A0", (5, 18), (6, 18), (21, 18), (22, 18)); return p


def english():
    p = Pic(); e = poly((3.6, 17), (3.4, 7), (10.4, 11.6)) | poly((24.4, 17), (24.6, 7), (17.6, 11.6)); p.vol(e, CAT, 2)
    p.vol(ell(14, 17.4, 10.2, 7.6), CAT, 6, 1.05)
    for x in (8, 17): p.fill(rows(x, 15, ".X.\nXXX\nXXX\nXXX"), "2A2030"); p.dots("FFFFFF", (x + 1, 15), (x, 16))
    p.fill(ell(14, 20.9, 4, 2.7), "FFF3E2"); p.fill(rows(13, 19, "XX"), "FF6F8C"); p.fill(rows(12, 21, "X..X\n.XX."), "8A4A30"); p.dots("FFB0A0", (5, 19), (6, 19), (21, 19), (22, 19))
    K = R("5C6CB0", "44528E", "323E72", "242E58", "1A2244")
    p.vol(box(8, 7, 20, 13, 1.4), K, 1.6); p.vol(poly((2.6, 6.6), (14, 1.8), (25.4, 6.6), (14, 11.4)), K, 1.8, 1.1)
    p.fill(rows(14, 6, "XXXXXXX\n.......X\n.......X\n.......X\n......XXX\n......XXX\n......XXX"), "FFC62E"); p.dots("FFE896", (20, 10), (20, 11)); return p


def music():
    p = Pic()
    b = poly((9, 6.4), (22, 3.6), (22, 8.4), (9, 11.2)) | box(9, 7, 11.6, 21) | box(19.4, 4, 22, 19); p.vol(b, WHT, 1.4, .9)
    p.vol(ell(8, 20.8, 3.9, 3.2), WHT, 3); p.vol(ell(18.4, 18.8, 3.9, 3.2), WHT, 3); return p


def phone():
    p = Pic(); m = ell(16.4, 11.6, 14, 14) & ~ell(18.8, 9.2, 11.4, 11.4) & (XX < 21) & (YY > 7)
    m = seg(7.6, 8, 9.4, 14, 2) | seg(9.4, 14, 14, 18.6, 2.1) | seg(14, 18.6, 20, 20.4, 2) | seg(7, 8.4, 9.8, 6.8, 2.5) | seg(19.6, 21, 21.2, 18.2, 2.5)
    p.vol(m, WHT, 2.4, .95); return p


def msgs():
    p = Pic(); p.vol(ell(14, 13, 10.4, 8.4) | poly((5, 24), (8, 16), (14, 20.6)), WHT, 5, .95)
    for x in (8, 13, 18): p.fill(box(x, 12, x + 2, 14), "4ACB62")
    return p


def pad():
    """Магазин игр (аддон)."""
    p = Pic(); W = R("FFFFFF", "FFFFFF", "F4F1FC", "D6CEEE", "B2A6DA"); p.vol(box(7, 5, 11, 9, 1.4) | box(17, 5, 21, 9, 1.4), R("D6CEEE", "B2A6DA", "9486C4"), 1.4)
    p.vol(box(4, 7, 24, 18.4, 5) | seg(6.6, 13, 5.4, 20, 3.3, 2.5) | seg(21.4, 13, 22.6, 20, 3.3, 2.5), W, 4)
    p.fill(rows(6, 9, "..X..\n..X..\nXXXXX\n..X..\n..X.."), "5C44C8")
    for c, x, y in (("FF5A6E", 19, 8), ("FFC02E", 17, 10), ("3FA9FF", 21, 10), ("46C86A", 19, 12)): p.fill(box(x, y, x + 2, y + 2), c)
    p.fill(box(12, 9, 16, 10), "B2A6DA"); return p


def blocks():
    p = Pic(); C = {"b": R("C4F0FF", "7FDCFF", "44BFF5", "2496D8", "1874B4"), "y": R("FFF3AE", "FFE062", "FFC930", "E6A21A", "BE8010"), "r": R("FFC0C8", "FF8595", "F85A72", "D43A58", "A82844"), "g": R("CBF7B8", "8FE67C", "57CC55", "36A844", "268434")}
    for x, y, c in ((4, 4, "b"), (4, 11, "b"), (11, 11, "b"), (18, 4, "r"), (18, 11, "y"), (4, 18, "g"), (11, 18, "g"), (18, 18, "y")):
        m = box(x, y, x + 6.4, y + 6.4, .9); rp = C[c]; p.fill(m, rp[2]); p.fill(m & (YY < y + 1), rp[0]); p.fill(m & (XX < x + 1), rp[1]); p.fill(m & (YY > y + 5), rp[3]); p.fill(m & (XX > x + 5) & (YY > y + 1), rp[3])
        p.dots("FFFFFF", (x + 1, y + 1))
    return p


def bird():
    p = Pic(); Y = R("FFF9C4", "FFEB7E", "FFD94A", "F2B62C", "D29420")
    p.vol(poly((1.8, 13), (8, 12), (7, 19)), Y, 2); p.vol(ell(13.6, 15, 9, 8.2), Y, 7, 1.05)
    p.vol(rows(21, 14, "XXX..\nXXXXX\nXXXX."), R("FFC08A", "FF9A52", "F47A34", "D45E22"), 1.6); w = ell(8.6, 16.6, 4.7, 3.3); p.cast(w); p.vol(w, R("FFFFFF", "FFFBEA", "FBF0CE", "E6CE96"), 3, cast=False)
    p.vol(ell(17.4, 11.6, 3.4, 3.6), WHT, 3, .8, cast=False); p.fill(box(18, 10, 20, 13), "2A2438").dots("FFFFFF", (18, 10)); p.dots("FFA2B0", (17, 17), (18, 17)); p.fill(rows(11, 4, "X..\nXX.\n.XX\n.XX"), "FFD94A"); return p


def snake():
    p = Pic(); G = R("E4FFB8", "B8F27A", "88DA50", "5CB63A", "42922E"); pts = [(6, 22), (15, 22), (18.4, 20.4), (18.4, 17.6), (15, 15.6), (9.4, 15.6), (6.6, 13.6), (6.6, 10.4), (9.4, 8), (15, 8)]
    m = np.zeros((N, N), bool)
    for i in range(len(pts) - 1): m |= seg(*pts[i], *pts[i + 1], .9 + min(1, i / 2) * 1.35, .9 + min(1, (i + 1) / 2) * 1.35)
    p.vol(m, G, 2.2, 1.1); p.dots("5CB63A", (9, 22), (12, 22), (15, 22), (18, 18), (13, 16), (10, 15), (6, 12), (9, 8)); p.vol(ell(18.2, 8, 5.2, 4.3), G, 4, 1.05)
    for x in (17, 20): p.fill(box(x, 5, x + 2, 8), "2C3A24"); p.dots("FFFFFF", (x, 5))
    p.fill(rows(23, 9, "XX\n..X"), "F2445C"); p.dots("FFA2A8", (16, 10), (22, 9))
    p.vol(ell(23, 20.6, 2.9, 2.8), R("FFA8A4", "FF6A6E", "F0404E", "C42840"), 2.6, 1.1); p.dots("4CA83C", (23, 17), (24, 17)); return p


def calc():
    p = Pic(); p.vol(box(4, 3.4, 24, 24.6, 3), R("8A8A98", "6C6C7A", "555562", "3E3E4A", "2C2C36"), 1.8); s = box(6, 6, 22, 11, 1); p.fill(s, "D8F0D4"); p.fill(s & (YY < 7), "B4D6B0"); p.fill(rows(14, 7, "XXX.XXX\n..X...X\n..X...X"), "4E6E52")
    for j in range(3):
        for i, x in enumerate((6, 10, 15, 19)):
            y = 12 + j * 4; m = box(x, y, x + 3, y + 3); c = ("FFB04A", "FF9500", "D97400") if i == 3 else ("F2F2F8", "D6D6E0", "A8A8B8"); p.fill(m, c[1]); p.fill(m & (YY < y + 1), c[0]); p.fill(m & (YY > y + 2), c[2])
    return p


def notes():
    p = Pic(); p.vol(box(5, 5, 24, 25, 2), R("FFFFFF", "F4EDD8", "E6DCC0", "CBBE9A"), 1.4, .8); b = box(4, 4, 22, 23, 2.2); p.vol(b, WHT, 1.6, .85)
    h = b & (YY < 9); p.fill(h, "FFC62E"); p.fill(h & (YY < 5), "FFE07A"); p.fill(b & (YY > 8) & (YY < 9), "E39E14")
    for y, w in ((11, 14), (14, 11), (17, 13), (20, 7)): p.fill(box(6, y, 6 + w, y + 1), "B9BDCC")
    p.vol(seg(23.6, 11.4, 17.4, 20.4, 1.65), R("FFD36A", "FFB02E", "F08C1C", "C46A12"), 1.5, 1.2); p.vol(seg(24, 10.8, 23.4, 11.7, 1.65), R("FFB0BC", "FF7D90", "E05A72"), 1.5)
    p.fill(poly((15.6, 19.2), (18.8, 21.4), (15.2, 23.6)), "FFE8C8"); p.dots("4A4458", (15, 22), (15, 23)); return p


# ---- диски аддона «Игры»
PLATE = R("FFFFFF", "FFFFFF", "EFF1FA", "C9CFE4", "A2AACB")
PINK = R("FFE0EC", "FFB4D0", "FF92BC", "F06C9E", "D04A80")
def d_cakes():
    p = Pic(); p.vol(box(2, 21, 26, 24.4, 1.7), PLATE, 1.6); p.vol(box(4, 13, 24, 22.4, 1.6), R("FFE3A8", "FBCB82", "F0B264", "D08E44", "AC6E30"), 2.2)
    p.fill(box(4, 17, 24, 19), "FFF8EA"); g = box(4, 9.4, 24, 15, 3) | rows(4, 14, "XX..XXX...XXX..XXX.X\nXX..XX....XX...XX...\n.X...X..........X..."); p.vol(g, PINK, 2.8)
    for x in (6, 20): p.vol(ell(x + .5, 9, 2.1, 1.9), WHT, 1.8)
    p.vol(ell(13.6, 6.6, 3.4, 3.2), R("FF9A98", "FF5F68", "F23C50", "C62440", "981A34"), 3, 1.1); p.fill(rows(14, 1, "..XX\n.X..\n.X.."), "4C9A3A"); p.dots("7FD060", (17, 1)); return p


def d_lids():
    p = Pic(); W = R("FFFFFF", "FBF8FF", "E9E2FA", "C9BEE8", "A093CC")
    e = poly((5, 14), (4.6, 5), (11.6, 9.6)) | poly((23, 14), (23.4, 5), (16.4, 9.6)); p.vol(e, W, 2); p.fill(poly((6.6, 11.4), (6.4, 8), (9.4, 10)) | poly((21.4, 11.4), (21.6, 8), (18.6, 10)), "FF9DB4")
    p.vol(ell(14, 19, 10.6, 11.4) & (YY < 21), W, 6.5, 1.05); p.vol(ell(14, 6.8, 2.3, 2.2), R("FFF3B0", "FFDB5C", "FFC02E", "DE981A"), 2, 1.1)
    p.vol(box(2, 20, 26, 23.6, 1.7), R("E4DCFA", "C4B8EC", "A496DA", "8374C0", "6A5CA6"), 1.6)
    for x in (7, 17): p.fill(rows(x, 14, "X..X\n.XX."), "4A3F78")
    p.fill(rows(13, 15, "XX"), "FF7F9F"); p.fill(rows(12, 16, "X..X\n.XX."), "4A3F78"); p.dots("FFA9BE", (5, 17), (6, 17), (21, 17), (22, 17)); return p


def d_granny():
    p = Pic(); p.vol(box(2, 22, 26, 25, 1.4), PLATE, 1.4)
    for y0, y1, r in ((18, 23, R("B87C56", "9A6040", "7C482E", "5E3422")), (14, 19, R("FFB0C0", "FF8AA2", "F26884", "CE4666")), (10, 15, R("D6FBE6", "AEEFCB", "86DCB0", "60BC90"))): p.vol(box(4, y0, 24, y1, 1), r, 1.5); p.fill(box(4, y1 - 1, 24, y1), "FFF8EA")
    g = box(4, 8, 24, 11.4, 1.8) | rows(4, 11, "XXX..XX..XXX..XX..XX\n.X....X...X....X...."); p.vol(g, PINK, 1.8)
    for x, c in ((8, "5CC0FF"), (13, "FFD84A"), (18, "A67CFF")): p.fill(box(x, 4, x + 2, 8), c); p.fill(box(x, 4, x + 1, 8), "FFFFFF"); p.fill(rows(x, 1, "X.\nXX\nXX"), "FFB02E"); p.dots("FFF3B0", (x, 3))
    return p


def face(p, cx, cy, eyes=True, col="2A2030"):
    if eyes: p.fill(box(cx - 5, cy, cx - 3, cy + 3), col); p.fill(box(cx + 3, cy, cx + 5, cy + 3), col); p.dots("FFFFFF", (cx - 5, cy), (cx + 3, cy))
    p.fill(ell(cx, cy + 4, 3, 1.9), "FFF3E2"); p.fill(box(cx - 1, cy + 2, cx + 1, cy + 3), "FF6F8C"); p.fill(box(cx - 1, cy + 4, cx + 1, cy + 5), "8A4A30")
RED = R("FFA8A0", "FF6E6E", "F0404E", "CA2A40", "9C1E34"); TYRE = R("7C7498", "5A5276", "3E3658", "2A2440")
def d_courier():
    p = Pic(); e = poly((6, 12), (6, 2), (12.6, 7)) | poly((22, 12), (22, 2), (15.4, 7)); p.vol(e, CAT, 2); p.fill(poly((7.6, 9), (7.6, 5), (10.6, 7.4)) | poly((20.4, 9), (20.4, 5), (17.4, 7.4)), "FFB0C0")
    p.vol(ell(14, 12.8, 8.2, 6.8), CAT, 5.5, 1.05); p.vol(ell(14, 11, 8.6, 7) & (YY < 10), RED, 4.5); p.fill(box(13, 4, 15, 10), "FFFFFF"); face(p, 14, 12)
    p.vol(seg(4, 19, 9, 21.4, 1.5) | seg(24, 19, 19, 21.4, 1.5), TYRE, 1.4); p.vol(box(7.4, 19, 20.6, 26, 3), RED, 2.6); p.vol(ell(14, 22.4, 2.8, 2.6), R("FFFFFF", "FFF6B8", "FFE27A", "F0B83C"), 2.4); return p


def d_bombers():
    p = Pic(); p.vol(seg(18.6, 9, 21.4, 6, 1.1), R("F2D9A8", "D9B67A", "B08C54"), 1); p.fill(rows(18, 1, "...X...\n.X.X.X.\n..XXX..\nXXXXXXX\n..XXX..\n.X.X.X.\n...X..."), "F0482E"); p.fill(rows(20, 3, ".X.\nXXX\n.X."), "FFF3B0")
    e = poly((3.6, 14), (4.4, 5), (11.6, 9)) | poly((20.4, 14), (19.6, 5), (12.4, 9)); p.vol(e, BMB, 2); p.vol(ell(12, 16.4, 9.8, 8.6), BMB, 7.6, 1.1)
    for x in (5, 14): p.fill(rows(x, 14, "XXXXX\nXXXXX\n.XXX."), "FFFFFF"); p.fill(rows(x + (2 if x == 5 else 1), 14, "XX\nXX\nXX"), "5A2FD0")
    p.fill(rows(4, 12, "XX.............XX\n.XXXX.......XXXX."), "271C58"); p.fill(rows(10, 19, "XXXX\n.XX."), "FF7F9F"); return p


def d_race():
    p = Pic(); e = poly((7, 12), (7, 2.4), (13, 7)) | poly((21, 12), (21, 2.4), (15, 7)); p.vol(e, CAT, 2); p.fill(poly((8.4, 8.6), (8.4, 5), (11, 7)) | poly((19.6, 8.6), (19.6, 5), (17, 7)), "FFB0C0"); p.vol(ell(14, 11.4, 7.4, 6.2), CAT, 5); face(p, 14, 10)
    for x in (2, 20): p.vol(box(x, 14, x + 6, 25, 2), TYRE, 2)
    p.vol(box(6, 17, 22, 24, 2.6), RED, 2.6); p.fill(box(12, 17, 16, 24), "FFFFFF"); p.vol(box(4, 22, 24, 25, 1.4), PLATE, 1.4); p.fill(rows(7, 19, "XX..........XX\nXX..........XX"), "FFE27A"); return p


def d_tower():
    p = Pic()                                                                                                                  # сверху вниз: уши нижнего ложатся на верхнего
    for cx, y, r in ((13, 7.6, WHT), (15, 14.4, R("E4E9F6", "BEC8E0", "98A4C4", "7480A4", "5A668A")), (12.6, 21.4, CAT)):
        p.vol(ell(cx + 1.6, y + .4, 9, 3.7), r, 3.2); h = ell(cx - 3.4, y - .2, 5.4, 4.2) | poly((cx - 8.6, y), (cx - 8.4, y - 5.8), (cx - 4.4, y - 3)) | poly((cx + 1.8, y), (cx + 1.6, y - 5.8), (cx - 2.4, y - 3)); p.vol(h, r, 3.4)
        x, y = int(cx - 3.4), int(y); p.fill(rows(x - 3, y - 1, "X....X\nX....X"), "2A2030"); p.fill(rows(x - 1, y, "XX"), "FF6F8C"); p.dots("8A4A30", (x - 1, y + 1), (x, y + 1))
    return p


def d_pinball():
    p = Pic(); p.vol(ell(14, 9.8, 7.6), R("FFFFFF", "E9F0FF", "BECBEC", "8C9BCB", "6070A4"), 7, 1.15); p.fill(rows(9, 5, ".XX\nXX.\nX.."), "FFFFFF")
    for s in (-1, 1): p.vol(seg(14 + s * 10.4, 19, 14 + s * 3.4, 23.2, 2.9, 2), CAT, 2.8, 1.05); p.vol(ell(14 + s * 3.8, 23, 2.6, 2.2), R("FFFFFF", "FFFAF0", "FFF0DC", "E6CDA8"), 2); p.vol(ell(14 + s * 10.6, 19, 1.4), R("FFF3B0", "FFDB5C", "E0A020"), 1.3, cast=False)
    return p


ALL = dict(food=("FFA24C", "EC3A5A", food), tools=("4AD6E2", "2A6BD6", tools), chat=("6AD0FF", "2478E6", chat), store=("5CB8FF", "2458E0", store), tiles=("A08CFF", "5638C4", tiles),
           sweets=("FFE58A", "FF9A3E", sweets), paint=("B08CFF", "5A3EE0", paint), mines=("B6EE74", "47A844", mines), tube=("FF6A5A", "D01C34", tube), mail=("62BCFF", "2064E0", mail),
           bank=("44DC8C", "0E8A56", bank), weather=("5CBAFF", "2466DC", weather), sudoku=("FFB2CC", "DC4C84", sudoku), cards=("56CC96", "17805A", cards), cat=("FFE7B4", "FFA860", cat),
           blocks=("8A7CF0", "4A38B4", blocks), bird=("8CDCFF", "2FA4E6", bird), snake=("7CE0C0", "1F9A86", snake), calc=("C9CBD6", "82869A", calc), notes=("FFF0B4", "F2C65A", notes),
           english=("7CC0FF", "2E6CE4", english), music=("C08AFF", "EE4C98", music), phone=("7CF08E", "1CB04C", phone), msgs=("88F290", "22BC4A", msgs), pad=("A98CF6", "6A4AD6", pad))
DISCS = [("A6E4F8", "4AA0D8", d_cakes), ("8F7CE0", "4A3A9C", d_lids), ("9ADCCB", "3F9484", d_granny), ("8CE0FF", "3E6ED0", d_courier),
         ("FFE07A", "F6A02C", d_bombers), ("C4EC74", "4FA83E", d_race), ("FFB48A", "D8508C", d_tower), ("7CC8FF", "3A3AB8", d_pinball)]


def icons(): return {n: (a, b, f().img()) for n, (a, b, f) in ALL.items()}
def discs(): return [(a, b, f().img()) for a, b, f in DISCS]
