"""Рыжий котик: талисман обеих игр (в каске сапёра или с карандашом) и рожица на кнопке."""
from px import *

O, L, D, K = hx("F5A04A"), hx("FFC27D"), hx("D9782A"), hx("4B2616")
B, P, N, W, E = hx("FFF1DC"), hx("FF9FB4"), hx("E35D78"), hx("FFFFFF"), hx("2A1710")

def put(p, pts, c):
    for x, y in pts: p[x, y] = c

def head(p, cx, cy, look="open", shade=True):
    """Голова 28x22 с центром (cx, cy)."""
    for s in (-1, 1):                                             # уши
        for k in range(9):
            for q in range(k + 1):
                x = cx + s * (12 - q * 1) if False else cx + (s * (13 - q) if s > 0 else -(14 - q))
                p[x, cy - 15 + k] = O
        for k in range(4):
            for q in range(k + 1): p[cx + (s * (11 - q) if s > 0 else -(12 - q)), cy - 11 + k] = P
    disc(p, cx, cy, 14.2, 11.2, O)
    for y in range(cy - 11, cy + 12):                             # свет слева сверху, тень справа снизу
        for x in range(cx - 14, cx + 15):
            if p[x, y] == O:
                d = (x - cx) * 0.8 + (y - cy) * 1.2
                if d < -13.5: p[x, y] = L
                elif d > 13.5: p[x, y] = D
    disc(p, cx, cy + 6, 6.2, 4.4, B)                              # мордочка
    put(p, [(cx - 1, cy - 10), (cx, cy - 10), (cx - 1, cy - 9), (cx, cy - 9), (cx - 1, cy - 8), (cx, cy - 8), (cx - 5, cy - 9), (cx - 5, cy - 8), (cx + 4, cy - 9), (cx + 4, cy - 8)], D)
    put(p, [(cx - 13, cy + 1), (cx - 12, cy + 1), (cx - 13, cy + 4), (cx - 12, cy + 4), (cx + 12, cy + 1), (cx + 11, cy + 1), (cx + 12, cy + 4), (cx + 11, cy + 4)], D)
    put(p, [(cx - 1, cy + 3), (cx, cy + 3)], N)
    eyes(p, cx, cy, look)

def eyes(p, cx, cy, look):
    l, r = cx - 8, cx + 5
    if look in ("open", "up"):
        for x0 in (l, r):
            for y in range(5):
                for x in range(3):
                    if (y in (0, 4)) and x != 1 and False: continue
                    p[x0 + x, cy - 3 + y] = E
            p[x0 + (0 if look == "open" else 1), cy - 3] = W; p[x0 + 1, cy - 3] = W if look == "up" else E
            p[x0, cy - 2] = W if look == "open" else E
            p[x0 + 2, cy + 1] = hx("7A4A30")
    elif look in ("blink", "sleep"):
        for x0 in (l, r): put(p, [(x0 - 1, cy), (x0, cy + 1), (x0 + 1, cy + 1), (x0 + 2, cy + 1), (x0 + 3, cy)], E)
    elif look == "happy":
        for x0 in (l, r): put(p, [(x0 - 1, cy), (x0, cy - 1), (x0 + 1, cy - 2), (x0 + 2, cy - 1), (x0 + 3, cy), (x0, cy), (x0 + 2, cy)], E)
    elif look == "dead":
        for x0 in (l, r): put(p, [(x0 - 1, cy - 2), (x0 + 3, cy - 2), (x0, cy - 1), (x0 + 2, cy - 1), (x0 + 1, cy), (x0, cy + 1), (x0 + 2, cy + 1), (x0 - 1, cy + 2), (x0 + 3, cy + 2)], E)
    elif look == "oh":
        for x0 in (l - 1, r):
            for y in range(6):
                for x in range(4):
                    if (x in (0, 3)) and (y in (0, 5)): continue
                    p[x0 + x, cy - 4 + y] = E
            p[x0 + 1, cy - 3] = p[x0 + 1, cy - 2] = W
    # ротик и щёки
    if look == "oh": put(p, [(cx - 1, cy + 5), (cx, cy + 5), (cx - 1, cy + 6), (cx, cy + 6), (cx - 1, cy + 7), (cx, cy + 7)], hx("8C2F3E"))
    elif look == "happy": put(p, [(cx - 3, cy + 5), (cx - 2, cy + 6), (cx - 1, cy + 5), (cx, cy + 5), (cx + 1, cy + 6), (cx + 2, cy + 5), (cx - 1, cy + 6), (cx, cy + 6), (cx - 1, cy + 7), (cx, cy + 7)], hx("8C2F3E"))
    elif look == "dead": put(p, [(cx - 3, cy + 6), (cx - 2, cy + 5), (cx - 1, cy + 6), (cx, cy + 5), (cx + 1, cy + 6), (cx + 2, cy + 5)], K)
    else: put(p, [(cx - 3, cy + 5), (cx - 2, cy + 6), (cx - 1, cy + 5), (cx, cy + 5), (cx + 1, cy + 6), (cx + 2, cy + 5)], K)
    if look != "dead": put(p, [(cx - 11, cy + 3), (cx - 10, cy + 3), (cx - 11, cy + 4), (cx - 10, cy + 4), (cx + 9, cy + 3), (cx + 10, cy + 3), (cx + 9, cy + 4), (cx + 10, cy + 4)], P)

def helmet(p, cx, cy):
    Y, y2, y3 = hx("FFD34A"), hx("E8A92A"), hx("FFEFA6")
    for y in range(cy - 16, cy - 5):
        for x in range(cx - 13, cx + 13):
            if ((x + .5 - cx) / 12.5) ** 2 + ((y + .5 - (cy - 5)) / 10.5) ** 2 <= 1:
                c = Y if x < cx + 5 else y2
                if x < cx - 6 and y < cy - 10: c = y3
                p[x, y] = c
    for x in range(cx - 15, cx + 15): p[x, cy - 6] = y2; p[x, cy - 5] = hx("B87C18")
    disc(p, cx, cy - 11, 4, 4, hx("6B6F80")); disc(p, cx, cy - 11, 3, 3, hx("FFFBE0")); p[cx - 1, cy - 12] = W; p[cx + 1, cy - 10] = hx("FFE58A")

def glasses(p, cx, cy):
    c = hx("3B5BD0")
    for x0 in (cx - 7, cx + 6):
        for y in range(-6, 7):
            for x in range(-6, 7):
                d = ((x) ** 2 + (y) ** 2) ** .5
                if 4.4 <= d < 5.5: p[x0 + x, cy + y - 1] = c
    put(p, [(cx - 1, cy - 2), (cx, cy - 2)], c)

def cat(look="open", tail=0, gear=None, arms="down", soot=False, dy=0):
    """Сидящий котик 46x52. tail 0..2 — кончик хвоста, dy — насколько голова опущена (дыхание)."""
    im = new(46, 54); p = im.load(); cx = 21; by = 42
    tip = [(39, 33), (40, 35), (38, 31)][tail]
    pts = [(31, 48), (35, 47), (38, 44), (39, 40), (39, 37), tip]
    for i in range(len(pts) - 1):
        (x0, y0), (x1, y1) = pts[i], pts[i + 1]
        for k in range(5):
            t = k / 4; disc(p, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 2.4, 2.4, O if i < 3 else D if i == 4 else O)
    disc(p, cx, by, 10.5, 9.5, O); disc(p, cx, by + 1, 6.4, 7.6, B)
    for y in range(by - 6, by + 8):
        for x in range(cx + 7, cx + 11):
            if p[x, y] == O: p[x, y] = D
    if arms == "up":
        for s in (-1, 1):
            for k in range(8): disc(p, cx + s * (9 + k * 0.75), by - 4 - k * 1.1, 2.3, 2.3, O)
            disc(p, cx + s * 15.2, by - 13, 2.7, 2.7, B)
    elif arms == "pencil":
        for k in range(6): disc(p, cx + 8 + k * 0.7, by - 2 - k * 0.6, 2.2, 2.2, O)
        disc(p, cx - 6, by + 3, 2.4, 3, O); disc(p, cx - 6, by + 6, 2.4, 2, B)
    else:
        for s in (-1, 1): disc(p, cx + s * 5.5, by + 3, 2.4, 3.4, O); disc(p, cx + s * 5.5, by + 6.5, 2.6, 2, B)
    for s in (-1, 1): disc(p, cx + s * 6, by + 9, 4, 2.2, O); disc(p, cx + s * 6, by + 9.5, 2.6, 1.4, B)
    hd = new(46, 54); q = hd.load(); head(q, cx, 19, look)
    if gear == "helmet": helmet(q, cx, 19)
    if gear == "glasses": glasses(q, cx, 19)
    hd = outline(hd, K)
    im = outline(im, K)
    if arms == "pencil":                                          # карандаш в лапке
        p = im.load()
        for k in range(13):
            for w in range(3):
                x, y = cx + 14 + k // 2 + w, by - 1 - k
                if 0 <= x < im.width: p[x, y] = [hx("FFE08A"), hx("FFC23C"), hx("E09A1E")][w] if k < 11 else hx("FF8FA8")
        put(p, [(cx + 14, by), (cx + 15, by), (cx + 16, by)], hx("F3D9B0")); put(p, [(cx + 14, by + 1), (cx + 15, by + 1)], E)
        disc(p, cx + 14.5, by - 4, 2.4, 2.4, B)
    im.alpha_composite(hd.crop((0, 0, 48, 50)), (0, 4 + dy))
    if soot:
        p = im.load()
        for y in range(im.height):
            for x in range(im.width):
                if p[x, y][3] and p[x, y] != W: p[x, y] = mix(p[x, y], hx("2A2430"), 0.6)
        put(p, [(cx - 6, 4), (cx - 5, 3), (cx - 5, 2), (cx + 1, 3), (cx + 2, 2), (cx + 1, 1), (cx + 8, 4), (cx + 7, 3), (cx + 8, 2)], hx("8D8794"))
    return im

def face(look):
    """Рожица 20x18 для кнопки: та же мордочка, но нарисована заново в малом размере."""
    im = new(18, 16); p = im.load()
    for s in (0, 1):
        for k in range(5):
            for q_ in range(k + 1):
                x = 1 + q_; x = x if s == 0 else 17 - x
                p[x, k] = O
        for k in range(2):
            for q_ in range(k + 1): x = 2 + q_; p[x if s == 0 else 17 - x, 2 + k] = P
    disc(p, 9, 9, 8.6, 6.8, O)
    for y in range(2, 16):
        for x in range(18):
            if p[x, y] == O and (x - 9) + (y - 9) * 1.3 > 8: p[x, y] = D
            elif p[x, y] == O and (x - 9) + (y - 9) * 1.3 < -8.5 and y > 3: p[x, y] = L
    disc(p, 9, 12.5, 3.8, 2.6, B); put(p, [(8, 3), (9, 3), (8, 4), (9, 4)], D); put(p, [(8, 11), (9, 11)], N)
    l, r = 4, 12
    if look in ("open", "up"):
        for x0 in (l, r):
            put(p, [(x0, 7), (x0 + 1, 7), (x0, 8), (x0 + 1, 8), (x0, 9), (x0 + 1, 9)], E); p[x0 + (0 if look == "open" else 1), 7] = W
    elif look == "blink": [put(p, [(x0 - 1, 8), (x0, 9), (x0 + 1, 9), (x0 + 2, 8)], E) for x0 in (l, r)]
    elif look == "happy": [put(p, [(x0 - 1, 9), (x0, 8), (x0 + 1, 8), (x0 + 2, 9)], E) for x0 in (l, r)]
    elif look == "oh":
        for x0 in (l, r):
            for y in range(6, 10):
                for x in (-1, 0, 1, 2):
                    if not (x in (-1, 2) and y in (6, 9)): p[x0 + x, y] = E
            p[x0, 7] = W
    elif look == "dead": [put(p, [(x0 - 1, 7), (x0 + 1, 7), (x0, 8), (x0 - 1, 9), (x0 + 1, 9)], E) for x0 in (l, r + 1)]
    elif look == "cool":
        for x in range(2, 16): p[x, 7] = E
        for x0 in (3, 10):
            for y in (8, 9):
                for x in range(5 if y == 8 else 4): p[x0 + x - (0 if x0 == 3 else 0), y] = E
            p[x0 + 1, 8] = hx("7FA8FF"); p[x0 + 2, 8] = hx("4A70D0")
    if look in ("oh",): put(p, [(8, 13), (9, 13), (8, 14), (9, 14)], hx("8C2F3E"))
    elif look in ("cool", "happy"): put(p, [(6, 12), (7, 13), (8, 13), (9, 13), (10, 13), (11, 12)], hx("8C2F3E"))
    elif look == "dead": put(p, [(7, 13), (8, 12), (9, 13), (10, 12)], K)
    else: put(p, [(7, 12), (8, 13), (9, 13), (10, 12)], K)
    im = outline(im, K)
    if look == "dead":
        q = im.load()
        for y in range(im.height):
            for x in range(im.width):
                if q[x, y][3]: q[x, y] = mix(q[x, y], hx("2A2430"), 0.45)
    return im

def all_cats():
    out = {}
    for g, name in (("helmet", "mine"), ("glasses", "sudo")):
        a = "down" if g == "helmet" else "pencil"
        for t in range(3): out[f"cat_{name}_{t}"] = cat("open", t, g, a)
        out[f"cat_{name}_blink"] = cat("blink", 0, g, a); out[f"cat_{name}_up"] = cat("up", 1, g, a)
        out[f"cat_{name}_happy"] = cat("happy", 2, g, "up"); out[f"cat_{name}_sleep"] = cat("sleep", 1, g, "down", dy=2)
    out["cat_mine_oops"] = cat("dead", 1, "helmet", "down", soot=True)
    for l in ("open", "blink", "up", "happy", "oh", "dead", "cool"): out["face_" + l] = face(l)
    return out

if __name__ == "__main__":
    import sys
    s = all_cats(); im = new(52 * 8, 140, hx("9CC7A8")); x = y = 0
    for k, v in s.items():
        if k.startswith("face"): continue
        im.alpha_composite(v, (x, y)); x += 50
        if x > 52 * 8 - 50: x = 0; y += 57
    x = 0
    for k, v in s.items():
        if k.startswith("face"): im.alpha_composite(v, (x, 118)); x += 24
    im.resize((im.width * 4, im.height * 4), 0).save(sys.argv[1])
