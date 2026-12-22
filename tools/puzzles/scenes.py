"""Пейзажи тем 480x306: окно показывает их середину, прижатую к низу."""
import math, random
from px import *
W, H = 480, 306

def ridge(p, base, waves, c, y1=H, top=None, rows=2):
    """Холм: линия из синусов; top — светлая кромка толщиной rows."""
    line = []
    for x in range(W):
        y = int(base + sum(a * math.sin(x / l + ph) for a, l, ph in waves)); line.append(y)
        for yy in range(max(0, y), y1): p[x, yy] = top if top and yy < y + rows else c
    return line

def puff(p, cx, cy, r, cols, R, n=9, squash=0.8):
    """Кудрявая крона или облако из кружков: снизу тень, сверху свет."""
    blobs = [(cx + R.uniform(-r, r) * 0.75, cy + R.uniform(-r, r) * 0.5 * squash, r * R.uniform(0.42, 0.62)) for _ in range(n)] + [(cx, cy, r * 0.75)]
    for k, c in enumerate(cols):
        for bx, by, br in blobs: disc(p, bx - k * br * 0.18, by - k * br * 0.24, br * (1 - 0.17 * k), br * squash * (1 - 0.17 * k), c, W, H)

def cloud(p, x, y, w, c, sh):
    for (dx, dy, rx, ry) in ((0.2, 0, .2, .16), (0.45, -.12, .26, .24), (0.72, -.02, .22, .18), (0.5, .06, .5, .13)):
        disc(p, x + dx * w, y + dy * w, rx * w, ry * w, c, W, H)
    for xx in range(int(x), int(x + w) + 1):
        for yy in range(int(y + .1 * w), int(y + .2 * w) + 1):
            if 0 <= xx < W and p[xx, yy] == c: p[xx, yy] = sh

def rect(p, x, y, w, h, c):
    for yy in range(max(0, y), min(H, y + h)):
        for xx in range(max(0, x), min(W, x + w)): p[xx, yy] = c

def garden():
    im = new(W, H); p = im.load(); R = random.Random(3)
    bands(p, 0, W, 0, 200, [hx(c) for c in ("5DB9F2", "74C6F5", "93D5F8", "B4E4FA", "D5F2FC")])
    disc(p, 402, 58, 21, 21, hx("FFF3B0")); disc(p, 402, 58, 16, 16, hx("FFE05C")); disc(p, 398, 53, 8, 7, hx("FFF0A0"))
    for (x, y, w) in ((60, 66, 74), (190, 44, 54), (300, 84, 88), (440, 100, 60), (8, 118, 50)): cloud(p, x, y, w, hx("FFFFFF"), hx("DDF0FA"))
    ridge(p, 168, [(13, 48, 0), (6, 21, 1)], hx("8FCFC0"), top=hx("A8DDCE"))
    ridge(p, 186, [(12, 63, 2.2), (5, 25, 0)], hx("74BF8A"), top=hx("90D29C"))
    line = ridge(p, 204, [(9, 80, 4.2), (3, 30, 1)], hx("7CC75C"), top=hx("9ADD72"), rows=3)
    for x, r in ((24, 17), (58, 12), (330, 13), (356, 19), (468, 16), (118, 10)):
        y = line[min(W - 1, x)]; rect(p, x - 2, y - 12, 4, 14, hx("7B4F33")); rect(p, x + 1, y - 12, 1, 14, hx("5E3B26"))
        puff(p, x, y - 14 - r * 0.6, r, [hx("3F8F47"), hx("55AD52"), hx("7ACB62")], R)
    x, y = 418, line[418] - 24                                    # домик
    rect(p, x, y, 38, 28, hx("FFF1D8")); rect(p, x + 33, y, 5, 28, hx("E6CFA8"))
    for k in range(17): rect(p, x - 5 + k, y - k, 48 - 2 * k, 1, hx("E4584F") if k % 4 else hx("C6423F"))
    rect(p, x + 27, y - 18, 6, 11, hx("B9674B")); rect(p, x + 26, y - 19, 8, 2, hx("8E4A37"))
    rect(p, x + 14, y + 12, 10, 16, hx("9A5E36")); rect(p, x + 21, y + 20, 1, 2, hx("FFD24A"))
    for wx in (4, 27): rect(p, x + wx, y + 8, 8, 8, hx("FFFFFF")); rect(p, x + wx + 1, y + 9, 6, 6, hx("8AD4F2")); rect(p, x + wx + 3, y + 9, 1, 6, hx("FFFFFF")); rect(p, x + wx, y + 16, 8, 2, hx("E889A0"))
    ridge(p, 233, [(5, 90, 1.0), (2, 31, 0)], hx("8AD457"), top=hx("B2EE7C"), rows=3)
    for x in range(-2, W, 13):                                    # забор
        if 150 < x < 330: continue
        rect(p, x, 218, 7, 24, hx("FFFFFF")); rect(p, x + 1, 216, 5, 2, hx("FFFFFF")); rect(p, x + 2, 215, 3, 1, hx("FFFFFF")); rect(p, x + 6, 218, 1, 24, hx("CFDDE8"))
    for x0, x1 in ((0, 150), (330, W)):
        for y in (223, 233): rect(p, x0, y, x1 - x0, 3, hx("F2F7FB")); rect(p, x0, y + 3, x1 - x0, 1, hx("BFD2DF"))
    ridge(p, 246, [(3, 70, 2.0), (1.5, 23, 0)], hx("79C94B"), top=hx("A6E66C"), rows=2)
    for _ in range(420):
        x, y = R.randrange(W), R.randrange(252, H - 3); rect(p, x, y, 1, 3, hx("63B23C")); rect(p, x + 1, y + 1, 1, 2, hx("8EDB5C"))
    for _ in range(70):
        x, y = R.randrange(3, W - 3), R.randrange(256, H - 4); c = hx(R.choice(["FFFFFF", "FF9EC4", "FFE05C", "FF7A6B", "C9A0FF"]))
        rect(p, x, y + 2, 1, 3, hx("4F9A33")); rect(p, x - 1, y, 3, 1, c); rect(p, x, y - 1, 1, 3, c); p[x, y] = hx("FFC23C") if c != hx("FFE05C") else hx("E08A2E")
    return im

def ocean():
    im = new(W, H); p = im.load(); R = random.Random(8)
    bands(p, 0, W, 0, 140, [hx(c) for c in ("4FC0F0", "6ECDF4", "91DDF8", "BDEDFB", "E4F9FC")])
    disc(p, 96, 52, 18, 18, hx("FFF6C8")); disc(p, 96, 52, 14, 14, hx("FFE680"))
    for (x, y, w) in ((150, 48, 66), (258, 84, 50), (330, 50, 84), (30, 104, 58), (430, 92, 60)): cloud(p, x, y, w, hx("FFFFFF"), hx("DFF4FA"))
    bands(p, 0, W, 140, 226, [hx(c) for c in ("1F8FCB", "2BA3DA", "3FB8E6", "5CCBEE", "86DEF3")], soft=0.5)
    rect(p, 0, 140, W, 1, hx("BDEBFA"))
    for _ in range(170):
        y = R.randrange(144, 224); x = R.randrange(W); n = R.randrange(3, 5 + (y - 140) // 8); rect(p, x, y, n, 1, hx("A9E9F8") if R.random() < .6 else hx("E6FBFF"))
    puff(p, 398, 138, 34, [hx("2F8F6A"), hx("45AB74"), hx("6FCB86")], R, n=10, squash=0.4)   # островок
    rect(p, 0, 141, 0, 0, hx("000000"))
    for y in range(140, 146):
        for x in range(360, 438):
            if p[x, y] in (hx("2F8F6A"), hx("45AB74"), hx("6FCB86")): p[x, y] = hx("F1DCA4") if y < 143 else hx("2BA3DA")
    x, y = 226, 128                                               # кораблик
    rect(p, x, y + 13, 30, 3, hx("FFFFFF")); rect(p, x + 2, y + 16, 26, 3, hx("E4584F")); rect(p, x + 4, y + 19, 22, 1, hx("B23B3B")); rect(p, x + 14, y - 14, 1, 27, hx("7B4F33"))
    for k in range(22): rect(p, x + 16, y - 12 + k, 1 + k // 2, 1, hx("FFFFFF")); rect(p, x + 13 - k // 3, y - 8 + k * 18 // 22, k // 3, 1, hx("FFD9A0"))
    def shore(b, c):
        for xx in range(W):
            yy = int(b + 4 * math.sin(xx / 52 + 0.6) + 2 * math.sin(xx / 19)); rect(p, xx, yy, 1, H - yy, c)
    shore(219, hx("D8F6FB")); shore(222, hx("FFFFFF")); shore(225, hx("E2C68C")); shore(231, hx("F3DCA6")); shore(246, hx("FBE8BC"))
    for _ in range(300): x, y = R.randrange(W), R.randrange(240, H); p[x, y] = hx(R.choice(["E6CC94", "FFF6DC", "E9D29C"]))
    x, y = 424, 262                                               # зонтик и полотенце
    for k in range(52): rect(p, x + k // 9, y - k, 2, 1, hx("C98F56"))
    for yy in range(26):
        half = int(38 * math.sqrt(max(0, 1 - ((25 - yy) / 26) ** 2)))
        for xx in range(-half, half + 1):
            seg = int((xx / max(1, half) + 1) * 3.49); p_x = x + 6 + xx
            if 0 <= p_x < W: p[p_x, y - 78 + yy] = [hx("F0505A"), hx("FFFFFF")][seg % 2] if yy < 23 or (xx + 38) % 9 > 2 else p[p_x, y - 78 + yy]
    for k in range(9): rect(p, x - 34 + k, y + 8 + k, 52, 1, hx("5CB8F0") if (k // 2) % 2 else hx("FFFFFF"))
    def star(x, y, c, d):
        for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, -2), (0, -3), (3, -1), (-3, -1), (-2, 2), (2, 2), (-3, 3), (3, 3), (1, 1), (-1, 1)): p[x + dx, y + dy] = c
        p[x, y] = d
    star(52, 272, hx("FF8A5C"), hx("FFC9A0")); star(300, 288, hx("F27AA0"), hx("FFD0E0"))
    for x, y in ((108, 284), (206, 270), (356, 280)):             # ракушки
        disc(p, x, y, 5, 4, hx("FFF7F0")); [rect(p, x + d, y - 3, 1, 6, hx("F0B8A8")) for d in (-3, 0, 3)]; rect(p, x - 2, y + 3, 4, 2, hx("E89C8C"))
    x, y = 24, 246                                                # ведёрко
    for k in range(14): rect(p, x + k // 4, y + k, 18 - k // 2, 1, hx("FFC93C") if k > 2 else hx("FFE48A"))
    rect(p, x + 5, y + 5, 5, 5, hx("E4584F"))
    return im

def sakura():
    im = new(W, H); p = im.load(); R = random.Random(12)
    bands(p, 0, W, 0, 200, [hx(c) for c in ("FFC9DB", "FFD6E2", "FFE3E8", "FFEFEC", "FFF8EE")])
    disc(p, 330, 74, 24, 24, hx("FFF9EC")); disc(p, 330, 74, 20, 20, hx("FFFFFF"))
    for x in range(W):                                            # гора со снегом
        y = 96 + abs(x - 214) * 0.62 + 3 * math.sin(x / 7)
        for yy in range(int(max(92, y)), 206): p[x, yy] = hx("C6B4DC") if yy > 122 + 5 * math.sin(x / 5) + abs(x - 214) * .16 else hx("FFFFFF")
        for yy in range(int(max(92, y)), 206):
            if x > 214 + (yy - 92) * .25: p[x, yy] = mix(p[x, yy], hx("A48FC6"), .28)
    for (x, y, w) in ((40, 60, 70), (392, 118, 72), (120, 128, 46)): cloud(p, x, y, w, hx("FFFFFF"), hx("FBE4EC"))
    ridge(p, 188, [(8, 60, 0.4), (4, 22, 0)], hx("E9B2CC"), top=hx("F5C8DA"))
    ridge(p, 208, [(7, 85, 2.4), (3, 28, 0)], hx("B9D9A0"), top=hx("D2ECB6"), rows=3)
    for x in (150, 176, 262, 292, 318): puff(p, x, 200, 13, [hx("E889AE"), hx("F7A8C4"), hx("FFC9DB")], R, n=7)
    x, y = 214, 214                                               # мостик над ручьём
    ridge(p, 236, [(3, 80, 1)], hx("A5CE86"), top=hx("C6E8A4"), rows=2)
    for yy in range(216, H):
        c = 238 + 16 * math.sin(yy / 17) - (yy - 216) * .5; w = 7 + (yy - 216) * .42
        for xx in range(int(c - w), int(c + w)):
            if 0 <= xx < W: p[xx, yy] = hx("BDE8F2") if (xx - yy // 3) % 17 else hx("FFFFFF")
        for e in (int(c - w) - 2, int(c - w) - 1, int(c + w), int(c + w) + 1):
            if 0 <= e < W: p[e, yy] = hx("8DB86E")
    for k in range(-34, 35):
        yy = 238 - int(11 * math.cos(k / 24)); rect(p, 226 + k, yy, 1, 5, hx("C8463F")); rect(p, 226 + k, yy, 1, 1, hx("E8695C")); rect(p, 226 + k, yy - 10, 1, 2, hx("DB544A"))
        if k % 11 == 0: rect(p, 226 + k, yy - 13, 2, 13, hx("B23B3B"))
    def tree(x, y, h, r, lean):
        for k in range(h):
            w = 9 - 5 * k / h; c = x + lean * (k / h) ** 1.6; rect(p, int(c - w / 2), y - k, int(w), 1, hx("6B4550")); rect(p, int(c + w / 2) - 2, y - k, 2, 1, hx("523240"))
        for dx, dy, q in ((0, 0, 1), (-r * .9, 10, .75), (r * .9, 12, .72), (r * .3, -r * .5, .8)): puff(p, x + lean + dx, y - h + dy, r * q, [hx("DD6F9B"), hx("F28FB4"), hx("FFB4CE"), hx("FFD5E3")], R, n=11)
    tree(34, 274, 96, 42, 12); tree(446, 268, 104, 46, -14)
    for x, y in ((92, 262), (384, 258)):                          # каменные фонарики
        rect(p, x - 3, y, 6, 14, hx("A9A6B4")); rect(p, x - 7, y - 11, 14, 11, hx("C4C1CE")); rect(p, x - 4, y - 8, 8, 6, hx("FFD977")); rect(p, x - 10, y - 14, 20, 3, hx("8E8A9C")); rect(p, x - 6, y - 17, 12, 3, hx("A9A6B4")); rect(p, x - 6, y + 14, 12, 3, hx("8E8A9C"))
    for _ in range(240): x, y = R.randrange(W), R.randrange(244, H - 2); rect(p, x, y, 1, 2, hx("8FBF70"))
    for _ in range(190): x, y = R.randrange(W - 2), R.randrange(238, H - 1); rect(p, x, y, 2, 1, hx(R.choice(["FFB4CE", "FFD5E3", "F28FB4"])))
    return im

def night():
    im = new(W, H); p = im.load(); R = random.Random(21)
    bands(p, 0, W, 0, 230, [hx(c) for c in ("0D0B28", "15123A", "201B52", "30276E", "463590", "6646A8")])
    for _ in range(190):
        x, y = R.randrange(W), int(R.random() ** 1.4 * 170); p[x, y] = hx(R.choice(["FFFFFF", "C9C4FF", "FFE9B0", "8F88D8"]))
        if R.random() < .06 and 1 < x < W - 2 and y > 1:
            for d in ((1, 0), (-1, 0), (0, 1), (0, -1)): p[x + d[0], y + d[1]] = hx("8F88D8")
    disc(p, 388, 60, 25, 25, hx("FFF3C4")); disc(p, 383, 56, 19, 19, hx("FFFBE4"))
    for a, b, r in ((396, 66, 5), (380, 48, 4), (392, 47, 3), (377, 70, 3)): disc(p, a, b, r, r * .85, hx("EBD9A0"))
    def city(base, lo, hi, wlo, whi, wall, edge, wins, dens):
        x = -R.randrange(10)
        while x < W:
            w = R.randrange(wlo, whi); h = R.randrange(lo, hi); y = base - h
            rect(p, x, y, w, H - y, wall); rect(p, x, y, w, 1, edge); rect(p, x, y, 1, H - y, edge)
            if R.random() < .4: rect(p, x + w // 2, y - R.randrange(5, 14), 1, 14, edge)
            if R.random() < .3: rect(p, x + 3, y - 4, w // 3, 4, wall)
            c = hx(R.choice(wins))
            for yy in range(y + 5, base + 30, 6):
                for xx in range(x + 3, x + w - 3, 5):
                    if R.random() < dens: rect(p, xx, yy, 2, 3, c if R.random() < .75 else hx("FFE08A"))
            x += w + R.randrange(0, 4)
    city(206, 34, 92, 22, 46, hx("241E5C"), hx("3A3184"), ["5C4FC0", "4A3FA8"], .4)
    city(240, 30, 84, 26, 54, hx("17133F"), hx("4A3FB0"), ["FFD27A", "7DE8FF", "FF8FD0"], .33)
    for (x, y, t, c) in ((66, 176, 5, "FF5CA8"), (300, 184, 4, "5CE8FF"), (440, 170, 5, "FFD25C")):   # вывески
        rect(p, x, y, 9, t * 8 + 4, hx("0F0C2C"))
        for k in range(t): rect(p, x + 2, y + 3 + k * 8, 5, 5, hx(c)); rect(p, x + 3, y + 4 + k * 8, 3, 3, mix(hx(c), (255, 255, 255), .6))
    rect(p, 0, 250, W, H - 250, hx("2B2560")); rect(p, 0, 250, W, 3, hx("6A5CD8")); rect(p, 0, 253, W, 2, hx("1B174A"))
    for y in range(262, H, 11):
        rect(p, 0, y, W, 1, hx("221D52"))
        for x in range((y // 11 % 2) * 14, W, 28): rect(p, x, y, 1, 11, hx("221D52"))
    for _ in range(60): x, y = R.randrange(W), R.randrange(258, H); rect(p, x, y, 3, 1, hx("3A3380"))
    for x in (24, 444):                                           # цветы в горшках
        rect(p, x - 7, 244, 15, 11, hx("D8708F")); rect(p, x - 8, 242, 17, 3, hx("F090AC")); puff(p, x, 234, 11, [hx("1F6B5C"), hx("2F9477"), hx("58C894")], R, n=7)
        for d in (-6, 0, 6): rect(p, x + d, 230 - abs(d) // 2, 2, 2, hx("FFD25C"))
    for a in range(0, W, 24):                                     # гирлянда
        for k in range(24):
            y = 40 + int(7 * math.sin(math.pi * k / 24)) + int(8 * math.sin(a / 90)); 
            if a + k < W and False: p[a + k, y] = hx("4A3FB0")
    return im

def retro():
    im = new(W, H, hx("008080")); p = im.load()
    B = ["..X......X..", ".XXX....XXX.", ".XXXXXXXXXX.", "XXXXXXXXXXXX", "XXX..XX..XXX", "XXX..XX..XXX", "XXXXXXXXXXXX", "XXXXX..XXXXX", ".XXXXXXXXXX.", "...XXXXXX..."]
    F = ["XXXXXX..", "XXXXXXXX", "XXXXXX..", "XX......", "XX......", "XX......", "XXXX...."]
    for j, y in enumerate(range(6, H, 26)):
        for i, x in enumerate(range(-6 + (j % 2) * 20, W, 40)):
            for yy, r in enumerate(B if (i + j) % 2 else F):
                for xx, ch in enumerate(r):
                    if ch == "X" and 0 <= x + xx < W and y + yy < H: p[x + xx, y + yy] = hx("0C8A8A")
    x, y = 392, 190                                               # старый монитор
    def bevel(x, y, w, h, c, a, b): rect(p, x, y, w, h, c); rect(p, x, y, w, 2, a); rect(p, x, y, 2, h, a); rect(p, x, y + h - 2, w, 2, b); rect(p, x + w - 2, y, 2, h, b)
    bevel(x, y, 76, 60, hx("D8D2C0"), hx("FFFBEC"), hx("9A9482")); rect(p, x + 7, y + 7, 62, 42, hx("7C7768")); rect(p, x + 9, y + 9, 58, 38, hx("0A2A6A"))
    for k in range(9, 46, 3): rect(p, x + 9, y + k, 58, 1, hx("0C3480"))
    rect(p, x + 14, y + 14, 34, 22, hx("C6C6C6")); rect(p, x + 14, y + 14, 34, 5, hx("000084")); rect(p, x + 43, y + 15, 3, 3, hx("C6C6C6"))
    for k in range(3): rect(p, x + 18, y + 23 + k * 4, 22 - k * 5, 2, hx("848484"))
    rect(p, x + 60, y + 52, 6, 3, hx("5CE05C")); bevel(x + 20, y + 60, 36, 8, hx("C4BEAC"), hx("E8E2D0"), hx("8C8674")); bevel(x - 6, y + 68, 88, 24, hx("D8D2C0"), hx("FFFBEC"), hx("9A9482"))
    rect(p, x + 42, y + 76, 32, 3, hx("6A6558")); rect(p, x + 2, y + 76, 10, 6, hx("B8B2A0"))
    rect(p, 0, 282, W, 24, hx("C6C6C6")); rect(p, 0, 282, W, 1, hx("FFFFFF")); rect(p, 0, 283, W, 1, hx("E4E4E4"))
    return im

ALL = dict(garden=garden, ocean=ocean, sakura=sakura, night=night, retro=retro)
if __name__ == "__main__":
    import sys, cat
    c = cat.cat("open", 0, "helmet"); ims = []
    for f in ALL.values(): im = f(); im.alpha_composite(c, (100, 238)); ims.append(im)
    o = new(W * 2, H * 3)
    for i, im in enumerate(ims): o.alpha_composite(im, (i % 2 * W, i // 2 * H))
    o.resize((W * 4, H * 6), 0).save(sys.argv[1])
