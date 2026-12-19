"""Пиксельный атлас комнаты Рыжика (128x128): обои, доски, полка с книгами, коврик, подушка, листья, горшок,
картина, шторы, абажур, белый квадрат для окрашенных вершин. Раскладку плиток повторяет CatRoom.java.
Запуск: python3 tools/cat/gen_room.py <project-root>"""
import math, random, sys
from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
OUT = f"{ROOT}/src/main/resources/assets/retrotech/textures/phone/cat/room.png"
random.seed(7)
im = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
px = im.load()


def hexc(s, a=255):
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))


def rect(x, y, w, h, c):
    for j in range(y, y + h):
        for i in range(x, x + w):
            px[i, j] = c


# обои (0,0,32,32): тёплые, вертикальные полоски и мелкие цветочки
base, stripe, dot = hexc("FFE3C7"), hexc("FFD6B3"), hexc("FFB9A0")
for y in range(32):
    for x in range(32):
        px[x, y] = stripe if (x // 4) % 2 == 0 else base
for (x, y) in [(5, 5), (21, 13), (13, 25), (29, 29)]:
    for dx, dy in [(0, -1), (-1, 0), (1, 0), (0, 1)]:
        px[(x + dx) % 32, (y + dy) % 32] = dot
    px[x, y] = hexc("FFF4E6")

# доски пола (32,0,32,32): четыре доски, швы, волокна
plank = [hexc("D69A62"), hexc("C98A52"), hexc("DDA56E"), hexc("CF9058")]
for y in range(32):
    p = y // 8
    for x in range(32):
        c = plank[(p + (1 if x >= (12 + p * 9) % 32 else 0)) % 4]
        if random.random() < 0.08:
            c = mix(c, hexc("A86A3A"), 0.35)
        px[32 + x, y] = c
    if y % 8 == 7:
        for x in range(32):
            px[32 + x, y] = hexc("9C6436")
for p in range(4):
    sx = (12 + p * 9) % 32
    for y in range(p * 8, p * 8 + 7):
        px[32 + sx, y] = hexc("A86E3E")

# плинтус (64,0,32,8)
rect(64, 0, 32, 8, hexc("FFF6EC"))
rect(64, 0, 32, 1, hexc("FFFFFF"))
rect(64, 7, 32, 1, hexc("E2CDB6"))

# дерево мебели (64,8,16,16)
for y in range(16):
    for x in range(16):
        c = hexc("B77A4B") if (x + (y // 4) * 3) % 7 else hexc("A56B3F")
        px[64 + x, 8 + y] = c
rect(64, 8, 16, 1, hexc("CF9563"))

# тёмный металл/дерево (80,8,16,16)
rect(80, 8, 16, 16, hexc("5B4A57"))
rect(80, 8, 16, 1, hexc("74626F"))

# полка с книгами (96,0,32,32): две полки, корешки
rect(96, 0, 32, 32, hexc("8E5A35"))
rect(98, 2, 28, 13, hexc("5E3A22"))
rect(98, 17, 28, 13, hexc("5E3A22"))
cols = ["E85D75", "4FA3E0", "F2C14E", "62C370", "9B6DD6", "F08A4B", "E8E1D4", "3E7CB1"]
for shelf, top in enumerate((2, 17)):
    x = 99
    i = shelf * 3
    while x < 125:
        w = 2 + (i * 5) % 3
        h = 9 + (i * 7) % 4
        if x + w > 125:
            break
        c = hexc(cols[i % len(cols)])
        rect(x, top + 13 - h, w, h, c)
        rect(x, top + 13 - h, w, 1, mix(c, hexc("FFFFFF"), 0.35))
        rect(x, top + 13 - h + 3, w, 1, mix(c, hexc("000000"), 0.25))
        x += w + (1 if i % 4 == 3 else 0)
        i += 1

# коврик (0,32,32,32): круглый, розовые кольца, прозрачный снаружи
for y in range(32):
    for x in range(32):
        d = math.hypot(x - 15.5, y - 15.5)
        if d > 15.5:
            continue
        c = hexc("FF9DB0") if d > 13 else hexc("FFC2CE") if d > 10.5 else hexc("FFB0C0") if d > 8 else hexc("FFD3DC")
        if 13 < d < 13.9 or 8 < d < 8.8:
            c = hexc("FFFFFF")
        px[x, 32 + y] = c

# подушка (32,32,16,16)
for y in range(16):
    for x in range(16):
        d = max(abs(x - 7.5), abs(y - 7.5))
        c = hexc("7FD3D6") if d < 6.5 else hexc("5FBEC2")
        px[32 + x, 32 + y] = c
for i in range(2, 14, 2):
    px[32 + i, 32 + 3] = hexc("B8F0F0"); px[32 + i, 32 + 12] = hexc("B8F0F0")

# листья (48,32,16,16)
for y in range(16):
    for x in range(16):
        r = random.random()
        px[48 + x, 32 + y] = hexc("4FB36A") if r < 0.45 else hexc("3E9C58") if r < 0.8 else hexc("7AD38C")

# горшок (64,32,16,16)
for y in range(16):
    for x in range(16):
        px[64 + x, 32 + y] = hexc("E07B4F") if y > 2 else hexc("F2956A")
rect(64, 35, 16, 1, hexc("C4643C"))

# картина (80,32,16,16): рамка, холмы и солнце
rect(80, 32, 16, 16, hexc("C98A52"))
rect(81, 33, 14, 14, hexc("9FD8FF"))
for x in range(14):
    hgt = int(4 + 2 * math.sin(x * 0.7))
    rect(81 + x, 47 - hgt, 1, hgt, hexc("7CC46B"))
rect(90, 35, 2, 2, hexc("FFE070"))

# шторы (96,32,16,16): складки
for y in range(16):
    for x in range(16):
        px[96 + x, 32 + y] = hexc("FF9FB4") if (x // 2) % 2 == 0 else hexc("FF8AA3")
rect(96, 32, 16, 1, hexc("FFC7D3"))

# абажур (112,32,16,16)
for y in range(16):
    for x in range(16):
        px[112 + x, 32 + y] = hexc("FFF1C9") if (x + y) % 5 else hexc("FFE6A8")

# белый (124,124,4,4) — под цвет вершин (небо, солнце, рама окна)
rect(124, 124, 4, 4, hexc("FFFFFF"))
im.save(OUT)
print("wrote", OUT)
