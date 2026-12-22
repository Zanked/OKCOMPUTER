"""Мелочи для пиксельного рисования: цвета, маски, буквы-картинки, упаковка в лист."""
import math, random
from PIL import Image

def hx(s, a=255):
    s = s.lstrip("#"); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)

def mix(a, b, t): return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + ((a[3] if len(a) > 3 else 255),)
def light(c, t): return mix(c, (255, 255, 255), t)
def dark(c, t): return mix(c, (20, 10, 40), t)

def new(w, h, c=(0, 0, 0, 0)): return Image.new("RGBA", (w, h), c)

def art(rows, pal):
    rows = [r for r in rows.strip("\n").split("\n")]
    w = max(len(r) for r in rows); im = new(w, len(rows)); p = im.load()
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in pal: p[x, y] = pal[ch]
    return im

def white(rows): return art(rows, {"X": (255, 255, 255, 255)})

BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
def dith(x, y): return (BAYER[y % 4][x % 4] + 0.5) / 16

def bands(p, x0, x1, y0, y1, stops, soft=0.35):
    """Вертикальный градиент крупными полосами: на стыке цветов — узкий пиксельный узор, а не каша."""
    n = len(stops) - 1; H = max(1, y1 - y0)
    for y in range(y0, y1):
        t = (y - y0) / H * n; k = min(n, int(t)); f = t - k
        for x in range(x0, x1):
            q = k + (1 if f > 1 - soft and (f - (1 - soft)) / soft > dith(x, y) else 0)
            p[x, y] = stops[min(n, q)]

def disc(p, cx, cy, rx, ry, c, W=None, H=None, only=None):
    for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
        for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
            if W and not (0 <= x < W and 0 <= y < H): continue
            if ((x + .5 - cx) / rx) ** 2 + ((y + .5 - cy) / ry) ** 2 <= 1:
                if only is None or only(x, y): p[x, y] = c

def outline(im, c, diag=False):
    """Контур в 1 пиксель вокруг непрозрачного (картинка вырастает на 1 с каждой стороны)."""
    w, h = im.size; out = new(w + 2, h + 2); o = out.load(); p = im.load()
    near = [(1, 0), (-1, 0), (0, 1), (0, -1)] + ([(1, 1), (-1, -1), (1, -1), (-1, 1)] if diag else [])
    for y in range(h):
        for x in range(w):
            if p[x, y][3] > 127:
                for dx, dy in near:
                    if o[x + 1 + dx, y + 1 + dy][3] == 0: o[x + 1 + dx, y + 1 + dy] = c
    out.alpha_composite(im, (1, 1)); return out

def pack(sprites, size):
    """Полочная упаковка {имя: картинка} → (лист, {имя: (x, y, w, h)})."""
    sheet = new(size, size); pos = {}; x = y = 1; row = 0
    for name in sorted(sprites, key=lambda k: (-sprites[k].height, -sprites[k].width, k)):
        im = sprites[name]
        if x + im.width + 1 > size: x = 1; y += row + 1; row = 0
        assert y + im.height + 1 <= size, f"лист {size} переполнен на {name}"
        sheet.alpha_composite(im, (x, y)); pos[name] = (x, y, im.width, im.height)
        x += im.width + 1; row = max(row, im.height)
    return sheet, pos, y + row
