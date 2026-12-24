"""Значки приложений ParanoidOS, 28x28. Один стиль на всех, между macOS и пиксельной игрушкой: ровная цветная плитка, один простой символ
с воздухом вокруг (около 18 из 28 пикселей), чаще белый с одним-двумя цветными акцентами. Объём — одна мягкая тень-полумесяц
снизу справа; ни обводок, ни зерна, ни мелочей, которых не видно в доке.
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
    def hole(self, m): self.a[m] = 0; return self
    def soft(self, m, c, d=None, w=(1, 2)):
        """Символ в два тона: цвет и полумесяц тени снизу справа (w — его ширина по x и y)."""
        c = hx(c); d = hx(d) if d else tuple(int(v * .86) for v in c); s = np.zeros_like(m); s[:N - w[1], :N - w[0]] = m[w[1]:, w[0]:]
        self.a[m] = (*c, 255); self.a[m & ~s] = (*d, 255); return self
    def img(self): return Image.fromarray(self.a, "RGBA")


W, S = "FFFFFF", "DCE4F2"                                                                          # белый символ и его тень
O, OD = "FFA24A", "EE8430"                                                                         # котик
def ears(x0, x1, y, h, w=5):
    """Два ушка: внешний край чуть наклонён, между ними — дуга головы."""
    return poly((x0 - .6, y + h + 3), (x0 + 1, y), (x0 + 2, y), (x0 + w + 2, y + h + 1)) | poly((x1 + .6, y + h + 3), (x1 - 1, y), (x1 - 2, y), (x1 - w - 2, y + h + 1))
def eyes(p, x0, x1, y, c="33283C", h=3): p.fill(box(x0, y, x0 + 2, y + h) | box(x1, y, x1 + 2, y + h), c)


def food():
    p = Pic(); p.soft(ell(14, 13, 9, 7.4) & (YY < 12), "FFD08A", "F7B867", (1, 1)); p.fill(box(4, 13, 24, 15, 1), "7ED666"); p.soft(box(5, 16, 23, 19, 1), "9A5A40", "80462F", (0, 1))
    p.soft(box(5, 20, 23, 23, 2) | box(5, 20, 23, 21.4), "FFD08A", "F7B867", (1, 1)); return p


def tools():
    p = Pic(); p.soft(seg(7, 21.6, 17.6, 11, 1.45), "FFD9A0", "E9B06C", (1, 0))
    a = np.hypot(XX - 5.6, YY - 23.4); an = np.degrees(np.arctan2(23.4 - YY, XX - 5.6)); p.soft((np.abs(a - 16.2) < 2.1 - np.abs(an - 45) * .022) & (an > 3) & (an < 87), W, S, (1, 1)); return p


def chat():
    p = Pic(); p.fill(poly((22, 9), (25.4, 11.4), (21, 13)), "FFB02E")
    p.soft(ell(14.6, 11.6, 7.6, 6.6) | ell(12.6, 15.8, 8.2, 6.4) | poly((3, 11), (9, 13), (6, 19)), W, S, (1, 2))
    p.fill(ell(10.6, 15.6, 4.2, 2.9) & ~ell(10.6, 13.2, 3.6, 1.8), "A9D6FF"); p.fill(box(17, 9, 19, 12, .6), "2C3550"); return p


def store():
    p = Pic(); p.fill(ell(14, 9, 4.6, 5) & ~ell(14, 9, 3, 3.4) & (YY < 9), "E4EDFF"); p.soft(box(5, 8, 23, 23, 3), W, S, (1, 1))
    p.soft(ell(14, 17.6, 3.9, 3.4) | ell(14, 14.6, 2.1, 2.6), "8FD14A", "74B838", (1, 1)); p.fill(rows(14, 10, ".XX\nXX."), "5BB04A"); return p


DIG = {"2": "XXX\n..X\nXXX\nX..\nXXX", "0": "XXX\nX.X\nX.X\nX.X\nXXX", "4": "X.X\nX.X\nXXX\n..X\n..X", "8": "XXX\nX.X\nXXX\nX.X\nXXX"}
def tiles():
    p = Pic()
    for d, x, y, c, e in (("2", 5, 5, "FFFFFF", "E4DEF6"), ("0", 15, 5, "FFD75E", "F2BE38"), ("4", 5, 15, "FFA95E", "F08E3E"), ("8", 15, 15, "FF7C88", "EC5C6E")):
        p.soft(box(x, y, x + 9, y + 9, 2), c, e, (0, 1)); p.fill(rows(x + 3, y + 2, DIG[d]), "6B58B8" if d == "2" else "8A5A14" if d == "0" else W)
    return p


def sweets():
    p = Pic(); h = ell(14, 14, 3, 2.9); r = ell(14, 14, 9.4, 9.2); p.fill(r, "F2B873"); g = ell(14, 13.4, 8.6, 8.2); p.soft(g, "FF9CC4", "F57FAF", (1, 2))
    p.fill(ell(14, 13.8, 4, 3.9), "F2B873"); p.hole(h)
    for c, q in ((W, ((9, 9), (10, 9), (19, 16), (19, 17))), ("FFE27A", ((16, 7), (17, 7), (8, 15), (8, 16))), ("8FE0FF", ((19, 10), (20, 11), (12, 19), (13, 19)))): p.dots(c, *q)
    return p


def paint():
    p = Pic(); p.soft(ell(14, 14, 10.4, 8.4) & ~box(17, 16, 20, 19, .9), W, S, (1, 2))
    for c, x, y in (("FF6474", 6, 13), ("FFC93C", 9, 8), ("5AD07A", 14, 7), ("4AB0FF", 19, 10)): p.fill(rows(x, y, ".X.\nXXX\nXXX\n.X.") if 0 else box(x, y, x + 3, y + 3, .9), c)
    return p


def mines():
    p = Pic(); p.fill(seg(18.4, 9.4, 20.4, 7.2, .9), "E9D3A4"); p.fill(rows(20, 4, ".X.\nXXX\n.X."), "FFD23F"); p.dots("FFF6C8", (21, 5))
    p.soft(ell(13, 16.5, 8.9, 7) | ears(5.4, 20.6, 6, 4, 4), "55479E", "43367F", (1, 2)); p.fill(rows(8, 14, ".X.\nX.X"), W); p.fill(rows(15, 14, ".X.\nX.X"), W); return p


def english():
    p = Pic(); p.soft(ell(14, 17.5, 9.4, 6.5) | ears(5.4, 22.6, 9, 4, 4), O, OD, (1, 2)); eyes(p, 8, 18, 16); p.fill(rows(11, 20, ".XXXX.\nXXXXXX\n.XXXX."), "FFF1DE"); p.fill(box(13, 19, 15, 20), "F2708C")
    p.fill(box(9, 9, 19, 12), "2C3A6E"); p.soft(poly((3.4, 7.6), (14, 3.2), (24.6, 7.6), (14, 12)), "42548F", "35447A", (0, 1)); p.fill(rows(22, 8, "X\nX\nX\nX\nX"), "FFC93C"); return p


def jigsaw():
    p = Pic(); b = box(6, 9, 19, 22, 1.6) | ell(12.5, 7.6, 2.9) | box(11, 8, 14, 11) | ell(20.8, 15.5, 2.9) | box(18, 14, 20, 17); h = ell(6.9, 15.5, 2.5) | ell(12.5, 21.6, 2.5)
    p.soft(b & ~h, W, "FFF0D8", (0, 1)); return p


def music():
    p = Pic(); p.soft(poly((9.6, 6.6), (21, 4.6), (21, 8.4), (9.6, 10.4)) | box(9, 7, 11, 20) | box(19, 5, 21, 18) | ell(8, 20, 3.3, 2.7) | ell(18, 18, 3.3, 2.7), W, S, (0, 1)); return p


def tube():
    p = Pic(); p.fill(seg(10, 4.4, 13.6, 8, .6) | seg(18, 4.4, 14.4, 8, .6), "FFE4E4"); p.soft(box(4, 8, 24, 22, 3.4), W, "F3D2D4", (0, 1)); p.fill(poly((11, 11), (18, 15), (11, 19)), "F2404C"); return p


def mail():
    p = Pic(); b = box(4, 7, 24, 21, 2.6); p.soft(b, W, S, (0, 1)); l = seg(4.6, 8, 14, 15.6, .75) | seg(23.4, 8, 14, 15.6, .75); p.fill(l & b, "A9C6F2"); return p


def bank():
    p = Pic(); p.soft(box(4, 7, 24, 21, 2.8), W, "D2EADD", (0, 1)); p.fill(box(4, 10, 24, 13), "2E6A52"); p.fill(box(7, 15, 11, 18, .8), "FFC93C"); p.fill(box(17, 16, 21, 17), "BFDCCD"); return p


def weather():
    p = Pic(); p.soft(ell(11, 10.6, 5.4), "FFD84E", "FFC02E", (1, 1)); p.soft(ell(16, 15.6, 5) | ell(10, 18, 3.8) | ell(20.6, 18, 3.6) | box(9, 17, 21.4, 21.8, 1), W, S, (0, 2)); return p


def notes():
    p = Pic(); b = box(6, 4, 22, 24, 2.6); p.soft(b, W, "E8E2D0", (0, 1)); p.fill(b & (YY < 9), "FFC838")
    for y, w in ((12, 10), (15, 10), (18, 6)): p.fill(box(9, y, 9 + w, y + 1), "C2C6D2")
    return p


def calc():
    p = Pic(); p.fill(box(6, 5, 22, 10, 1.4), "E9ECF4"); p.fill(rows(16, 6, "XXX\n..X\n..X"), "6A6E80")
    for j in range(3):
        for i, x in enumerate((6, 12, 18)): p.fill(box(x, 12 + j * 4, x + 4, 15 + j * 4, .8), "FF9F2E" if i == 2 else "B9BDCB")
    return p


def sudoku():
    p = Pic(); p.soft(box(4, 4, 24, 24, 2.8), W, "F3D6E1", (0, 1)); p.fill(box(10, 4, 11, 24) | box(17, 4, 18, 24) | box(4, 10, 24, 11) | box(4, 17, 24, 18), "F3A9C2"); p.fill(box(11, 11, 17, 17), "FF86AE")
    for d, x, y, c in (("XXX\nX..\nXXX\n..X\nXXX", 6, 5, "8A4664"), ("XXX\nX.X\nXXX\n..X\nXXX", 13, 11, W), ("XXX\n..X\n.X.\n.X.\n.X.", 19, 18, "8A4664")): p.fill(rows(x, y, d), c)
    return p


def cards():
    p = Pic(); p.fill(poly((4.4, 8.6), (12.6, 5), (19, 19), (10.8, 22.6)), "F98AA4"); p.soft(box(10, 5, 23, 24, 2.4), W, S, (0, 1))
    p.fill(ell(16.5, 15.6, 4.3, 3.8) | ears(12.4, 20.6, 9.6, 3, 2.6), O); p.fill(box(14, 15, 15, 17) | box(18, 15, 19, 17), "33283C"); return p


def phone():
    p = Pic(); p.soft(seg(8.4, 9, 10, 14, 1.8) | seg(10, 14, 14, 18, 1.9) | seg(14, 18, 19, 19.6, 1.8) | seg(7.8, 9, 10, 7.8, 2.2) | seg(19, 20.2, 20.2, 18, 2.2), W, "D4F2DB", (0, 1)); return p


def msgs(): p = Pic(); return p.soft(ell(14, 13, 9.6, 7.6) | poly((6, 23), (8, 16), (13, 20)), W, "D4F2DB", (1, 2))


def cat():
    p = Pic(); p.soft(ell(14, 15.5, 9.9, 7.4) | ears(5.2, 22.8, 5, 4, 4), O, OD, (1, 2)); eyes(p, 8, 18, 14, h=4); p.fill(rows(11, 18, ".XXXX.\nXXXXXX\n.XXXX."), "FFF1DE"); p.fill(box(13, 17, 15, 18), "F2708C"); return p


def blocks():
    p = Pic()
    for x, y, c, d in ((5, 17, "5FD0FF", "3DB6EC"), (11, 17, "5FD0FF", "3DB6EC"), (17, 17, "FFD257", "F0B530"), (11, 11, "5FD0FF", "3DB6EC"), (17, 11, "FFD257", "F0B530"), (17, 5, "FF7C90", "EA5C74")): p.soft(box(x, y, x + 5.6, y + 5.6, 1.1), c, d, (0, 1))
    return p


def bird():
    p = Pic(); p.fill(poly((21, 13), (25.4, 15.6), (21, 18)), "FF9240"); p.soft(ell(13.6, 15, 8.8, 7.8), "FFE066", "F8C93E", (1, 2)); p.fill(ell(9.4, 16.4, 4, 2.8), "FFF4C4"); p.fill(ell(17.6, 12, 3, 3), W); p.fill(box(18, 11, 20, 13), "33283C"); return p


def snake():
    p = Pic(); pts = [(7.6, 21), (15.6, 21), (18.6, 19.4), (18.6, 17), (15.6, 15.2), (11, 15.2), (8, 13.4), (8, 10.6), (10.8, 8.4), (18, 8.4)]; m = np.zeros((N, N), bool)
    for i in range(len(pts) - 1): m |= seg(*pts[i], *pts[i + 1], 1.7)
    p.soft(m | ell(18, 8.4, 3.6, 3), W, "D3EFE4", (0, 1)); p.fill(box(19, 7, 20, 9), "2C5A4C"); p.soft(ell(23, 14, 2), "FF6A78", "EA4C60", (0, 1)); return p


def settings():
    p = Pic(); g = ell(14, 14, 7.4)
    for i in range(4):
        q = math.radians(i * 45); c, s = math.cos(q), math.sin(q); g |= (np.abs((XX - 14) * s - (YY - 14) * c) < 1.7) & (np.hypot(XX - 14, YY - 14) < 10)
    p.soft(g & ~ell(14, 14, 3.1), "7C8292", "626878", (1, 1)); return p


def photos():
    p = Pic(); C = ["FFA12E", "FFD03A", "7ED65A", "3CC8B4", "4AA4FF", "7A78F0", "C870E8", "FF5E6C"]
    for i in list(range(0, 8, 2)) + list(range(1, 8, 2)): q = math.radians(i * 45 - 90); p.fill(seg(14 + 4.2 * math.cos(q), 14 + 4.2 * math.sin(q), 14 + 7.4 * math.cos(q), 14 + 7.4 * math.sin(q), 1.9, 2.3), C[i])
    p.fill(ell(14, 14, 1.8), W); return p


def taxi():
    p = Pic(); p.fill(box(5, 19, 10, 24, 1.2) | box(18, 19, 23, 24, 1.2), "8D92A4"); p.soft(box(10, 3, 18, 7, 1.2), W, S, (0, 1)); p.dots("3A3642", (11, 4), (13, 4), (15, 4), (12, 5), (14, 5), (16, 5))
    p.fill(poly((8, 6), (20, 6), (23.4, 14), (4.6, 14)), "FFD24A"); p.fill(poly((9.4, 8), (18.6, 8), (21, 13), (7, 13)), "C6E6FF"); p.fill(poly((9.4, 8), (13, 8), (9.6, 13), (7, 13)), "E4F4FF")
    p.soft(box(3, 13, 25, 22, 2.6), "FFD24A", "F2B32E", (0, 1)); p.fill(ell(7, 16.5, 2), W); p.fill(ell(21, 16.5, 2), W); p.fill(box(11, 15, 17, 18, .8), "4A4552"); p.fill(box(12, 16, 16, 17), "8D92A4")
    p.dots("3A3642", *[(x, 19 + x % 2) for x in range(5, 23)]); return p


def pad():
    p = Pic(); p.soft(box(4, 8, 24, 18, 5) | seg(7, 14, 6.4, 18.4, 2.8, 2.4) | seg(21, 14, 21.6, 18.4, 2.8, 2.4), W, "DDD5F4", (0, 1)); p.fill(box(7, 12, 12, 13) | box(9, 10, 10, 15), "7A5CDC"); p.fill(box(19, 10, 21, 12), "FF7088"); p.fill(box(16, 12, 18, 14), "FFC93C"); return p


# ---- диски аддона «Игры»
def d_cakes():
    p = Pic(); p.fill(box(5, 13, 23, 22, 1.6), "FFD79A"); p.fill(box(5, 17, 23, 19), W); p.soft(box(5, 10, 23, 15, 2.4) | box(8, 14, 10, 17) | box(17, 14, 19, 17), "FF9CC4", "F57FAF", (0, 1)); p.soft(ell(14, 7.4, 2.8, 2.6), "F2485C", "D63049", (1, 1)); p.fill(box(4, 22, 24, 23), W); return p
def d_lids():
    p = Pic(); p.soft(ell(14, 19, 9.4, 9.6) & (YY < 20) | ears(6, 22, 7, 5, 4), W, "DDD6F2", (1, 2)); p.fill(box(12, 7, 16, 10, 1.4), "FFC93C"); p.fill(rows(8, 14, "X.X\n.X.") | rows(17, 14, "X.X\n.X."), "5A4C96"); p.fill(box(13, 16, 15, 17), "F2809A"); p.fill(box(4, 21, 24, 23, 1), "C9BEEC"); return p
def d_granny():
    p = Pic(); p.fill(box(5, 11, 23, 23, 1.8), W); p.fill(box(5, 15, 23, 17), "FF8FA8"); p.fill(box(5, 19, 23, 21), "A46A4C"); p.fill(box(5, 11, 23, 13, 1.4), "FF9CC4"); p.fill(box(13, 7, 15, 11), "5CC0FF"); p.fill(rows(13, 4, "X.\nXX\nXX"), "FFC93C"); return p
def d_courier():
    p = Pic(); p.soft(ell(14, 16.5, 9.4, 7) | ears(5, 23, 4, 5, 4), O, OD, (1, 2)); p.soft(ell(14, 13.4, 8.4, 7.4) & (YY < 13), "F2505E", "DA3A4C", (0, 1)); p.fill(box(13, 6, 15, 13), W); eyes(p, 8, 18, 15); p.fill(rows(11, 19, ".XXXX.\nXXXXXX\n.XXXX."), "FFF1DE"); p.fill(box(13, 18, 15, 19), "F2708C"); return p
def d_bombers():
    p = Pic(); p.fill(seg(18.4, 9.4, 20.4, 7.2, .9), "FFF0CC"); p.fill(rows(19, 3, "..X..\n.XXX.\nXXXXX\n.XXX.\n..X.."), "FF6A4A"); p.fill(box(20, 5, 23, 6) | box(21, 4, 22, 7), "FFF3B0")
    p.soft(ell(13, 16.5, 8.9, 7) | ears(5.4, 20.6, 6, 4, 4), "55479E", "43367F", (1, 2)); p.fill(box(8, 14, 11, 18, 1) | box(15, 14, 18, 18, 1), W); p.fill(box(9, 15, 11, 17) | box(15, 15, 17, 17), "33285E"); return p
def d_race():
    p = Pic(); p.soft(ell(14, 10.5, 7.4, 5.6) | ears(7.6, 20.4, 3, 3, 2.6), O, OD, (1, 1)); p.fill(box(11, 9, 12, 12) | box(16, 9, 17, 12), "33283C"); p.fill(box(4, 15, 9, 23, 1.8) | box(19, 15, 24, 23, 1.8), "3E3A58"); p.soft(box(8, 15, 20, 22, 2.4), "F2505E", "DA3A4C", (0, 1)); p.fill(box(13, 15, 15, 22), W); return p
def d_tower():
    p = Pic()
    for x, y, c, d in ((13, 7.4, "FFFFFF", "E8DDE4"), (15, 14, "B4C0DA", "9AA8C6"), (13, 20.6, O, OD)): p.soft(box(x - 7, y - 2.4, x + 7, y + 3, 2.6) | ears(x - 6.6, x + 6.6, y - 4.6, 2, 2.4), c, d, (0, 1)); p.fill(box(x - 3, int(y), x - 2, int(y) + 2) | box(x + 2, int(y), x + 3, int(y) + 2), "33283C")
    return p
def d_pinball():
    p = Pic(); p.soft(ell(14, 11, 6.4), W, "C6D2EE", (2, 2)); p.soft(seg(5.6, 18.6, 11, 21.6, 1.9, 1.5) | seg(22.4, 18.6, 17, 21.6, 1.9, 1.5), O, OD, (0, 1)); return p


ALL = dict(food=("FF9A5A", "F2505A", food), tools=("4CC6E8", "2C86DC", tools), chat=("5CC4FF", "2A8CF0", chat), store=("52B0FF", "2A6CEE", store), tiles=("9A86F6", "6A50D8", tiles),
           sweets=("FFF0D2", "FFD9A6", sweets), paint=("A88AFF", "6E50EE", paint), mines=("A4E070", "5CBC50", mines), tube=("FF6A64", "E42C40", tube), mail=("5CB8FF", "2A74F0", mail),
           bank=("48D48C", "1A9C62", bank), weather=("5CB8FF", "2C7CEC", weather), sudoku=("FF9CBE", "EC6494", sudoku), cards=("4CC08C", "20905E", cards), cat=("FFF0D2", "FFD9A6", cat),
           blocks=("5C60A8", "3C3E7C", blocks), bird=("86DAFF", "48B4F0", bird), snake=("4CCCA4", "22A27C", snake), calc=("5E6272", "3A3D4A", calc), notes=("FFF6DC", "F6DE9C", notes),
           taxi=("454956", "1E2028", taxi), jigsaw=("FFCE58", "FF9C3C", jigsaw), english=("74BCFF", "3A80F2", english), music=("C486FF", "F0589C", music), phone=("6CE684", "26BC52", phone), msgs=("6CE684", "26BC52", msgs), pad=("A48AFA", "7454E2", pad), settings=("F4F5F8", "D2D6DF", settings), photos=("FFFFFF", "EEF0F5", photos))
DISCS = [("FFE3EC", "FFB9D0", d_cakes), ("8C7CE0", "5A48B4", d_lids), ("8EDCC4", "4CAE96", d_granny), ("7CCCFA", "4488E2", d_courier),
         ("FFD877", "F8A638", d_bombers), ("A8E070", "5CB850", d_race), ("FFA88C", "EC6A8C", d_tower), ("7EA4FF", "4A56D4", d_pinball)]
def icons(): return {n: (a, b, f().img()) for n, (a, b, f) in ALL.items()}
def discs(): return [(a, b, f().img()) for a, b, f in DISCS]
def tile(top, bottom, m):
    """Готовый значок: ровная плитка, лёгкий блик по верхнему краю, тень символа — тёмный тон плитки."""
    d = ((np.abs(XX - 14) / 14) ** 5 + (np.abs(YY - 14) / 14) ** 5) <= 1; t, b = np.array(hx(top), float), np.array(hx(bottom), float); a = np.zeros((N, N, 4), float)
    k = ((YY - .5) / 27)[..., None]; a[..., :3] = t + (b - t) * k; a[..., 3] = d * 255
    up = d & ~np.pad(d, 1)[:-2, 1:-1]; dn = d & ~np.pad(d, 1)[2:, 1:-1]; a[up, :3] += (255 - a[up, :3]) * .28; a[dn, :3] *= .9
    s = np.array(m.getchannel("A")) > 0; sh = np.pad(s, 1)[:-2, 1:-1] & ~s & d; a[sh, :3] = a[sh, :3] * .72 + b * .28 * .45
    im = Image.fromarray(np.rint(a).clip(0, 255).astype(np.uint8), "RGBA"); im.alpha_composite(m); return im
