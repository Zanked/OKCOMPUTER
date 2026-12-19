"""Фон вкладки RetroTech в творческом режиме: пастельная лаванда, ячейки как у ванили (9x5 + хотбар), полоса прокрутки,
пиксельные звёздочки и сердечки по краям. Раскладка совпадает с tab_items.png (195x136 в листе 256x256)."""
import os
from PIL import Image
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "retrotech", "textures", "gui", "creative_tab.png")
W, H = 195, 136
im = Image.new("RGBA", (256, 256), (0, 0, 0, 0)); px = im.load()
def mix(a, b, t): return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)
TOP, BOT = (238, 228, 252), (250, 232, 242)
EDGE, DARK, LIGHT = (122, 98, 168), (170, 148, 210), (255, 255, 255)
# фон с мягким градиентом и закруглёнными углами
for y in range(H):
    for x in range(W):
        corner = (x < 2 and y < 2) or (x > W - 3 and y < 2) or (x < 2 and y > H - 3) or (x > W - 3 and y > H - 3)
        if (x, y) in ((0, 0), (W - 1, 0), (0, H - 1), (W - 1, H - 1)): continue
        c = mix(TOP, BOT, y / H)
        # лёгкая клетка-«пиксели»
        if (x // 4 + y // 4) % 2 == 0: c = mix(c, (255, 255, 255), 0.18)
        px[x, y] = c
for x in range(1, W - 1):
    px[x, 0] = EDGE + (255,); px[x, H - 1] = EDGE + (255,)
    px[x, 1] = LIGHT + (255,); px[x, H - 2] = mix(BOT, EDGE, 0.35)
for y in range(1, H - 1):
    px[0, y] = EDGE + (255,); px[W - 1, y] = EDGE + (255,)
    px[1, y] = LIGHT + (255,); px[W - 2, y] = mix(BOT, EDGE, 0.35)
for (x, y) in ((1, 1), (W - 2, 1), (1, H - 2), (W - 2, H - 2)): px[x, y] = EDGE + (255,)
def slot(x, y, w=18, h=18):
    for j in range(h):
        for i in range(w):
            c = (226, 214, 246)
            if i == 0 or j == 0: c = DARK
            elif i == w - 1 or j == h - 1: c = LIGHT
            px[x + i, y + j] = c + (255,)
for r in range(5):
    for c in range(9): slot(8 + c * 18, 17 + r * 18)
for c in range(9): slot(8 + c * 18, 111)
# полоса прокрутки
slot(174, 17, 14, 112)
# разделитель перед хотбаром — пунктир сердечек
HEART = ["X.X", "XXX", ".X."]
STAR = [".X.", "XXX", ".X."]
def sprite(art, x, y, col):
    for j, row in enumerate(art):
        for i, ch in enumerate(row):
            if ch == "X": px[x + i, y + j] = col + (255,)
PINK, MINT, SKY, GOLD = (246, 143, 182), (126, 211, 170), (124, 186, 240), (248, 200, 96)
cols = [PINK, SKY, MINT, GOLD]
for k in range(11):
    sprite(HEART if k % 2 == 0 else STAR, 10 + k * 15, 107, cols[k % 4])
# звёздочки в шапке справа от названия
for k, x in enumerate((128, 140, 152, 164, 176)):
    sprite(STAR if k % 2 else HEART, x, 6 + (k % 2), cols[k % 4])
im.save(OUT)
print("creative tab background ok")
