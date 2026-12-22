"""Темы: палитры и клетки поля для каждого размера."""
import random
from px import *

SIZES = (12, 14, 16, 20)
NAMES = ["garden", "ocean", "sakura", "night", "retro"]
T = {
 "garden": dict(a="93D95E", b="87CE53", hi="C2F08F", ed="5FAA3C", lip=("9A6438", "7C4C2A"), sh="6B4A2A", oa="F0D9AE", ob="E6CC9C",
    num=["2F78D8", "2B8A3E", "D8343F", "7A3FC0", "C2571A", "128089", "3A2B4D", "77707F"],
    frame=("C48A52", "E2AE74", "8A5630"), panel="FFF9EC", panel2="F3E6CB", ink="4A3A2A", ink2="9A8468", acc="4FA83A", lcd="B6FF6A", lcdbg="23351C"),
 "ocean": dict(a="55C8EE", b="49BBE4", hi="A8EAFB", ed="2E92C2", lip=("F2FCFF", "8FD9EC"), sh="B08A50", oa="FDEEC8", ob="F6E1B0",
    num=["2466D0", "22884A", "E0403E", "7440C4", "CC5C10", "0F7F92", "2C3552", "727A8C"],
    frame=("F3F8FB", "FFFFFF", "B9D3E0"), panel="F6FDFF", panel2="D9F1F8", ink="1F4560", ink2="6C98AD", acc="1E95CC", lcd="6FF0FF", lcdbg="10303F"),
 "sakura": dict(a="FFC4D8", b="FFB6CD", hi="FFE6EE", ed="E68FAF", lip=("CF7596", "B05A7C"), sh="A87C74", oa="FFF7EE", ob="FAECDF",
    num=["3E7BD6", "3A9458", "DB3A5E", "8A4CC8", "CF6428", "20878F", "4C2F4A", "8A7A88"],
    frame=("E7A0B8", "FBD0DD", "B86A88"), panel="FFFAFB", panel2="FBE3EA", ink="5C3148", ink2="B28499", acc="E0608C", lcd="FF9EC4", lcdbg="3D1E30"),
 "night": dict(a="4644A0", b="3E3C92", hi="7D7AE0", ed="2A2870", lip=("1C1A52", "141240"), sh="08071C", oa="1D1B42", ob="232150",
    num=["62CCFF", "6CF09A", "FF7391", "C795FF", "FFB454", "4DE8DC", "FFFFFF", "B4B2D4"],
    frame=("5A56C8", "8F8BFF", "2C2A78"), panel="25234F", panel2="332F6B", ink="F0EEFF", ink2="A5A1DA", acc="8F7BFF", lcd="7DE8FF", lcdbg="0E0D24"),
 "retro": dict(a="C6C6C6", b="C6C6C6", hi="FFFFFF", ed="848484", lip=("848484", "848484"), sh="848484", oa="BDBDBD", ob="BDBDBD",
    num=["0000F0", "007B00", "F00000", "00007B", "7B0000", "007B7B", "000000", "7B7B7B"],
    frame=("C6C6C6", "FFFFFF", "848484"), panel="C6C6C6", panel2="DADADA", ink="101010", ink2="5A5A5A", acc="000084", lcd="FF2020", lcdbg="200000"),
}

def closed(name, s, k):
    """Закрытая клетка: k 0/1 — шахматный оттенок, 2/3 — они же с украшением."""
    t = T[name]; im = new(s, s); p = im.load(); base = hx(t["a"] if k % 2 == 0 else t["b"]); hi, ed = hx(t["hi"]), hx(t["ed"])
    R = random.Random(NAMES.index(name) * 100 + s * 7 + k)
    if name == "retro":
        b = 1 if s < 16 else 2
        for y in range(s):
            for x in range(s):
                c = base
                if x < b or y < b: c = hi
                if x >= s - b or y >= s - b: c = ed if not (x + y < s - 1 + 0 and (x < b or y < b)) else hi
                if (x < b and y >= s - b and x + y < s - 1) or (y < b and x >= s - b and x + y < s - 1): c = hi
                p[x, y] = c
        return im
    low = 2 if s >= 16 else 1
    for y in range(s):
        for x in range(s):
            c = base
            if y == 0: c = mix(base, hi, 0.75)
            elif y == 1 and s >= 16: c = mix(base, hi, 0.28)
            elif y >= s - low: c = mix(base, ed, 0.8 if y == s - 1 else 0.45)
            elif x == 0: c = mix(base, hi, 0.3)
            elif x == s - 1: c = mix(base, ed, 0.35)
            p[x, y] = c
    for (x, y) in ((0, 0), (s - 1, 0), (0, s - 1), (s - 1, s - 1)): p[x, y] = mix(base, ed, 0.55)
    # фактура
    n = s * s // 40
    if name == "garden":
        for _ in range(n):
            x, y = R.randrange(2, s - 2), R.randrange(3, s - 3); p[x, y] = mix(base, ed, 0.45); p[x, y - 1] = mix(base, hi, 0.4)
    elif name == "ocean":
        for _ in range(max(1, n // 3)):
            x, y = R.randrange(2, max(3, s - 6)), R.randrange(3, s - 3)
            for i in range(4 if s < 16 else 5): p[x + i, y + (0 if i in (1, 2) else 1)] = mix(base, hi, 0.55)
    elif name == "sakura":
        for _ in range(n // 2):
            x, y = R.randrange(2, s - 3), R.randrange(3, s - 3); p[x, y] = p[x + 1, y] = mix(base, hi, 0.7)
    elif name == "night":
        for _ in range(max(1, n // 4)):
            x, y = R.randrange(2, s - 2), R.randrange(3, s - 3); p[x, y] = mix(base, hi, 0.55)
    if k >= 2:
        cx, cy = R.randrange(4, s - 4), R.randrange(4, s - 5)
        if name == "garden":
            col = hx(["FFFFFF", "FFD9EC"][k - 2]); mid = hx("FFC93C")
            for d in ((-1, 0), (1, 0), (0, -1), (0, 1)): p[cx + d[0], cy + d[1]] = col
            p[cx, cy] = mid; p[cx, cy + 2] = hx(t["ed"])
            if s >= 16:
                q = (cx + 6) % (s - 6) + 3; r = (cy + 5) % (s - 8) + 4
                if abs(q - cx) > 2 or abs(r - cy) > 2: p[q, r] = p[q + 1, r] = hx("FFB3D1"); p[q, r + 1] = hx(t["ed"])
        elif name == "ocean":
            for (a, b) in ((1, 0), (2, 0), (0, 1), (3, 1), (0, 2), (3, 2), (1, 3), (2, 3)): p[cx - 2 + a, cy - 2 + b] = mix(base, (255, 255, 255), 0.75)
            p[cx - 1, cy - 1] = (255, 255, 255, 255)
        elif name == "sakura":
            col, deep = hx("FF7FA8"), hx("E85B8A")
            for d in ((0, 0), (1, 0), (0, 1), (-1, 0) if k == 2 else (1, 1)): p[cx + d[0], cy + d[1]] = col
            p[cx, cy] = deep
        elif name == "night":
            col = hx("FFF3B0")
            for d in ((-1, 0), (1, 0), (0, -1), (0, 1)): p[cx + d[0], cy + d[1]] = mix(base, col, 0.6)
            p[cx, cy] = hx("FFFFFF")
    return im

def opened(name, s, k):
    t = T[name]; c = hx(t["oa"] if k % 2 == 0 else t["ob"]); im = new(s, s, c); p = im.load(); R = random.Random(s * 31 + k)
    if name == "retro":
        for i in range(s): p[i, 0] = p[0, i] = hx("848484")
        return im
    if k >= 2:
        for _ in range(2 if s < 16 else 3):
            x, y = R.randrange(1, s - 2), R.randrange(1, s - 2); q = mix(c, hx(t["sh"]), 0.16 if name != "night" else -0.12 + 0.3)
            p[x, y] = q; p[x + 1, y] = mix(c, q, 0.7)
    return im

def lip(name, s):
    """Срез дёрна над открытой клеткой и тень под ним."""
    t = T[name]; h = 3 if s < 16 else 4; im = new(s, h + 2); p = im.load()
    if name == "retro": return im
    R = random.Random(s)
    for x in range(s):
        for y in range(h):
            c = hx(t["lip"][0 if y < h - 1 else 1])
            if name in ("garden", "sakura") and y == 0 and R.random() < 0.3: c = hx(t["ed"])
            if name == "ocean" and y == h - 1 and (x + 1) % 5 < 2: c = hx(t["lip"][0])
            p[x, y] = c
        p[x, h] = hx(t["sh"], 90); p[x, h + 1] = hx(t["sh"], 45)
    return im

def shade(name, s):
    """Тень сбоку от закрытой клетки слева."""
    im = new(2, s); p = im.load()
    if name == "retro": return im
    for y in range(s): p[0, y] = hx(T[name]["sh"], 80); p[1, y] = hx(T[name]["sh"], 34)
    return im

def all_tiles():
    out = {}
    for name in NAMES:
        for s in SIZES:
            for k in range(4): out[f"{name}_c{s}_{k}"] = closed(name, s, k); out[f"{name}_o{s}_{k}"] = opened(name, s, k)
            out[f"{name}_l{s}"] = lip(name, s); out[f"{name}_s{s}"] = shade(name, s)
    return out

if __name__ == "__main__":
    import sys, glyphs
    G = glyphs.all_glyphs(); A = all_tiles()
    def tint(im, c):
        o = new(*im.size); p, q = im.load(), o.load()
        for y in range(im.height):
            for x in range(im.width):
                if p[x, y][3]: q[x, y] = c[:3] + (p[x, y][3],)
        return o
    R = random.Random(4); board = new(1010, 560, hx("7FA8C8"))
    for ti, name in enumerate(NAMES):
        for si, (s, n) in enumerate(((20, 7), (12, 9))):
            w = h = n; mine = [[R.random() < 0.16 for _ in range(w)] for _ in range(h)]
            near = [[sum(mine[yy][xx] for yy in range(max(0, y - 1), min(h, y + 2)) for xx in range(max(0, x - 1), min(w, x + 2))) for x in range(w)] for y in range(h)]
            op = [[(x - n / 2) ** 2 + (y - n / 2) ** 2 < (n * 0.42) ** 2 and not mine[y][x] for x in range(w)] for y in range(h)]
            ox, oy = 10 + ti * 160, 10 + si * 160
            for y in range(h):
                for x in range(w):
                    X, Y = ox + x * s, oy + y * s; v = (x * 7 + y * 13 + x * y) % 11
                    if not op[y][x]:
                        board.alpha_composite(A[f"{name}_c{s}_{(x + y) % 2 + (2 if v == 3 else 0)}"], (X, Y))
                        if mine[y][x]:
                            f = G["flag" + {20: "16", 12: "10"}[s]] if (x + y) % 3 else G["bomb" + {20: "16", 12: "10"}[s] + "_up"]
                            board.alpha_composite(f, (X + (s - f.width + 1) // 2, Y + (s - f.height) // 2))
                    else:
                        board.alpha_composite(A[f"{name}_o{s}_{(x + y) % 2 + (2 if v % 3 == 0 else 0)}"], (X, Y))
                        if y > 0 and not op[y - 1][x]: board.alpha_composite(A[f"{name}_l{s}"], (X, Y))
                        if x > 0 and not op[y][x - 1]: board.alpha_composite(A[f"{name}_s{s}"], (X, Y))
                        k = near[y][x]
                        if k:
                            d = tint(G[("nm" if s == 20 else "ns") + str(k)], hx(T[name]["num"][k - 1]))
                            board.alpha_composite(d, (X + (s - d.width + 1) // 2, Y + (s - d.height + 1) // 2 + (1 if s == 20 else 0)))
    board.crop((0, 0, 800, 290)).resize((2400, 870), 0).save(sys.argv[1])
