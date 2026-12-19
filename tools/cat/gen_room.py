"""Пастельный пиксельный атлас комнаты Рыжика (128x128). Раскладку плиток повторяет CatRoom.java.
Запуск: python3 tools/cat/gen_room.py <project-root>"""
import math, random, sys
from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
OUT = f"{ROOT}/src/main/resources/assets/retrotech/textures/phone/cat/room.png"
random.seed(11)
im = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
px = im.load()


def c(s, a=255):
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))


def rect(x, y, w, h, col):
    for j in range(y, y + h):
        for i in range(x, x + w):
            px[i, j] = col


def disc(cx, cy, r, col):
    for j in range(int(cy - r - 1), int(cy + r + 2)):
        for i in range(int(cx - r - 1), int(cx + r + 2)):
            if (i + 0.5 - cx) ** 2 + (j + 0.5 - cy) ** 2 <= r * r:
                px[i, j] = col


CREAM, PEACH, PINK, ROSE = c("FFF5EA"), c("FFE2D0"), c("FFC9D9"), c("F7A8C0")
LAV, LAV2, MINT, MINT2 = c("E3D5FF"), c("C9B6F2"), c("CFF2E0"), c("A9DEC4")
SKY, BUTTER, WOOD, WOOD2 = c("BFE6FF"), c("FFF0B8"), c("F0D6B6"), c("E2C29E")
INK = c("8A7A99")

# верх стен (0,0,32,32): кремовые обои, маленькие розовые сердечки в шахматку
rect(0, 0, 32, 32, CREAM)
heart = [".X.X.", "XXXXX", ".XXX.", "..X.."]
for (hx, hy) in [(3, 4), (19, 4), (11, 20), (27, 20)]:
    for j, row in enumerate(heart):
        for i, ch in enumerate(row):
            if ch == "X":
                px[(hx + i) % 32, (hy + j) % 32] = PINK
for y in range(32):
    for x in range(32):
        if (x + y * 3) % 16 == 0 and px[x, y] == CREAM:
            px[x, y] = PEACH

# панели снизу (32,0,32,32): мятные доски, тени швов
for y in range(32):
    for x in range(32):
        px[32 + x, y] = MINT if x % 8 not in (0, 7) else MINT2
        if x % 8 == 1:
            px[32 + x, y] = mix(MINT, c("FFFFFF"), 0.45)

# пол (64,0,32,32): светлое дерево, мягкие швы
for y in range(32):
    p = y // 8
    for x in range(32):
        col = [WOOD, mix(WOOD, WOOD2, 0.5), WOOD, mix(WOOD, c("FFFFFF"), 0.25)][(p + (1 if x >= (10 + p * 11) % 32 else 0)) % 4]
        if random.random() < 0.05:
            col = mix(col, WOOD2, 0.6)
        px[64 + x, y] = col
    if y % 8 == 7:
        rect(64, y, 32, 1, WOOD2)
for p in range(4):
    sx = (10 + p * 11) % 32
    rect(64 + sx, p * 8, 1, 7, WOOD2)

# небо днём (96,0,32,32): голубой градиент и пушистые облака
for y in range(32):
    rect(96, y, 32, 1, mix(c("9FD6FF"), c("DDF2FF"), y / 31))
for (cx, cy, r) in [(104, 12, 4), (109, 10, 5), (114, 12, 4), (118, 24, 3), (122, 23, 3.5), (100, 25, 2.5)]:
    disc(cx, cy, r, c("FFFFFF"))
disc(122, 6, 3.5, c("FFE79A"))

# небо ночью (96,32,32,32): синий градиент, звёзды, месяц
for y in range(32):
    rect(96, 32 + y, 32, 1, mix(c("2B2F6B"), c("5A4E9C"), y / 31))
for (sx, sy) in [(99, 36), (106, 41), (115, 35), (124, 44), (101, 52), (119, 55), (110, 58), (125, 38)]:
    px[sx, sy] = c("FFF6D8")
disc(118, 44, 4.5, c("FFF2C4"))
disc(120, 42.5, 4.0, mix(c("2B2F6B"), c("5A4E9C"), 0.35))

# коврик (0,32,32,32): круглый, розово-лавандовые кольца
for y in range(32):
    for x in range(32):
        d = math.hypot(x - 15.5, y - 15.5)
        if d > 15.5:
            continue
        col = PINK if d > 12.5 else LAV if d > 9.5 else c("FFE0EA") if d > 6 else LAV
        if 12.5 < d < 13.3 or 6 < d < 6.7:
            col = c("FFFFFF")
        px[x, 32 + y] = col

# фасад комода (32,32,32,32): белый корпус, три пастельных ящика с ручками
rect(32, 32, 32, 32, c("FFFFFF"))
for k, col in enumerate((LAV, MINT, PINK)):
    y = 34 + k * 10
    rect(34, y, 28, 8, col)
    rect(34, y, 28, 1, mix(col, c("FFFFFF"), 0.5))
    rect(34, y + 7, 28, 1, mix(col, INK, 0.25))
    rect(46, y + 3, 4, 2, c("FFFFFF"))

# книжки (64,32,32,16)
rect(64, 32, 32, 16, c("FFFFFF"))
cols = [PINK, LAV2, MINT2, BUTTER, c("FFC9A8"), SKY]
x = 65
i = 0
while x < 94:
    w = 3 + i % 2
    h = 11 + (i * 5) % 4
    if x + w > 95:
        break
    col = cols[i % len(cols)]
    rect(x, 47 - h, w, h, col)
    rect(x, 47 - h + 2, w, 1, mix(col, c("FFFFFF"), 0.6))
    x += w + 1
    i += 1

# канат когтеточки (64,48,16,16)
for y in range(16):
    for x in range(16):
        px[64 + x, 48 + y] = c("EBD2A8") if (x + y) % 4 < 2 else c("D9BB8C")

# часы (80,48,16,16): круглые, лавандовая рамка
for y in range(16):
    for x in range(16):
        d = math.hypot(x - 7.5, y - 7.5)
        if d <= 7.6:
            px[80 + x, 48 + y] = LAV2 if d > 6.2 else c("FFFFFF")
for k in range(12):
    a = k * math.pi / 6
    px[80 + int(7.5 + math.sin(a) * 5), 48 + int(7.5 - math.cos(a) * 5)] = INK if k % 3 == 0 else LAV
rect(87, 52, 1, 4, INK)
rect(87, 55, 3, 1, ROSE)

# мелкие плитки 16x16 (ряд y=64)
def tile(tx, ty, fn):
    for y in range(16):
        for x in range(16):
            px[tx + x, ty + y] = fn(x, y)


tile(0, 64, lambda x, y: c("FFFFFF") if y not in (0, 15) else c("F1E8F6"))                         # белая планка
tile(16, 64, lambda x, y: LAV if (x // 2) % 2 == 0 else LAV2)                                       # шторы
tile(32, 64, lambda x, y: [c("8FD9A8"), c("A8E6BC"), c("74C792")][(x * 3 + y * 5 + x * y) % 3])    # листья
tile(48, 64, lambda x, y: MINT2 if y > 2 else MINT)                                                 # горшок
tile(64, 64, lambda x, y: LAV if max(abs(x - 7.5), abs(y - 7.5)) < 6 else LAV2)                    # лежанка
tile(80, 64, lambda x, y: ROSE if (x + y // 2) % 3 else PINK)                                       # клубок
# картинка с лапкой (96,64) и с сердцем (112,64)
tile(96, 64, lambda x, y: WOOD2 if x in (0, 15) or y in (0, 15) else c("FFF8EF"))
for (x, y, r) in [(104, 74, 2.5), (100.5, 70, 1.2), (103, 68.5, 1.2), (106, 68.5, 1.2), (108.5, 70, 1.2)]:
    disc(x, y, r, ROSE)
tile(112, 64, lambda x, y: WOOD2 if x in (0, 15) or y in (0, 15) else MINT)
for j, row in enumerate([".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."]):
    for i, ch in enumerate(row):
        if ch == "X":
            px[116 + i, 69 + j] = c("FF8FB1")
# ряд y=80
tile(0, 80, lambda x, y: WOOD if (x + y // 3) % 6 else WOOD2)                                       # светлое дерево
tile(16, 80, lambda x, y: BUTTER if (x + y) % 4 else c("FFE59A"))                                    # абажур
tile(32, 80, lambda x, y: [PINK, BUTTER, MINT, LAV][(x // 8) + 2 * (y // 8)])                        # лампочки гирлянды
tile(48, 80, lambda x, y: PEACH if (x * 7 + y * 3) % 5 else c("FFD2BC"))                            # ворс площадки
tile(64, 80, lambda x, y: c("FFFFFF"))                                                               # белый
rect(124, 124, 4, 4, c("FFFFFF"))
im.save(OUT)
print("wrote", OUT)
