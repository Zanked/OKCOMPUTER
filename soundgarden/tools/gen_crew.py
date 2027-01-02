"""Остальные люди той же рукой, что и токийский панк (gen_punks): восемь музыкантов, двенадцать зрителей, оркестр и оперные певцы.
Запуск: gen_crew.py <папка npc> (оттуда — только тело и глаза). Одежда — сцены США, Европы и Японии; персонажи свои, ни с кого не срисованы."""
from gen_punks import *
import gen_punks as G

CREAM, SAND, MOSS, NAVY, BERRY, MINT, PEACH, COAL, ASH, COCOA, LEMON, SKY = 0xF0E2C4, 0xC9A67A, 0x6E8452, 0x35456E, 0x8A2F4E, 0x86CDB2, 0xF2A98A, 0x3A3742, 0xA8A4AE, 0x6E4A38, 0xE8D05A, 0x86B0D8


# ================================================================= верх
def face(o): return Part(o, "hat")


def hoodie(o, c, string=BONE, art=None, ink=None, seed=50, back=None):
    """Худи: капюшон лежит на плечах, карман-кенгуру, резинки."""
    tee(o, c, sleeve=22, neck=1, art=art, ink=ink, seed=seed)
    p = Part(o, "coat")
    for x in range(p.W):
        back_, front = p.B[0] <= x < p.B[1], p.F[0] <= x < p.F[1]
        n = 7 - (x in (p.B[0], p.B[1] - 1)) * 2 if back_ else 3 if not front else (3 if x < p.F[0] + 4 or x >= p.F[1] - 4 else 0)
        for y in range(n): p.dot(x, y, c, 172 - 16 * y - 30 * (y == n - 1))
        p.dot(x, 22, c, 150 - 50 * (x % 2)); p.dot(x, 23, c, 110 - 30 * (x % 2))
    p.top[:3] = [*ramp(c, 176), 255]
    for y in range(14, 21):                                                # карман
        a = max(0, 17 - y)
        for x in range(p.F[0] + 2 + a, p.F[1] - 2 - a): p.dot(x, y, c, 168 if y == 14 else 88 if x in (p.F[0] + 2 + a, p.F[1] - 3 - a) else 138 - 3 * (y - 14))
    for x in (p.F[0] + 5, p.F[1] - 6):
        for y in range(2, 8 + (x & 1)): p.dot(x, y, string, 190 - 9 * y)
    if back: stamp(p, ART[back], p.B[0] + 8 - len(ART[back][0]) // 2, 10, ink)
    for q, s in limbs(o, "cuff"):
        for x in range(q.W):
            for y in (19, 20, 21): q.dot(x, y, c, 156 - 46 * (x % 2) - 10 * (y == 21))


def cardigan(o, c, open_=5, length=24, button=BONE, rib=None, sleeves=True, pattern=None, seed=52):
    """Кофта нараспашку: вязка столбиками, планка и широкие резинки."""
    rib = rib or c
    p, f = Part(o, "coat"), pattern or (lambda x, y: c)
    knit = lambda x, y: 16 * ((x + (y // 2) % 2) % 2)
    for y in range(length):
        for x in range(p.W):
            if p.F[0] + open_ <= x < p.F[1] - open_: continue
            p.dot(x, y, f(x, y), p.light(x, y, 1, 0, (17,), seed) - 8 + knit(x, y))
        for x in (p.F[0] + open_ - 1, p.F[1] - open_): p.dot(x, y, rib, 176 - 40 * (y % 2)); p.dot(x + (1 if x > p.F[0] + 8 else -1), y, rib, 96)
    for y in range(5, length - 2, 4): p.dot(p.F[1] - open_, y, button, 210)
    for x in range(p.W):
        if p.a[length - 1, x, 3]:
            for y in (length - 2, length - 1): p.dot(x, y, rib, 160 - 56 * (x % 2))
    p.top[:4] = [*ramp(c, 168), 255]
    if not sleeves: return
    for q, s in limbs(o, "arm"): q.cloth(f, 0, 22, fold=(9, 15), seed=seed + 3)
    for q, s in limbs(o, "cuff"):
        for x in range(q.W):
            for y in range(0, 4): q.dot(x, y, f(x, y), 160 - 10 * y + knit(x, y))
            for y in range(18, 23): q.dot(x, y, rib if y > 19 else f(x, y), 156 - 50 * (x % 2) * (y > 19) + knit(x, y) * (y < 20))


def suit(o, c, lapel=None, shirt=SNOW, deep=13, tails=False, buttons=GOLD, square=None, cuff=SNOW, gloss=.3, length=24, trim=None, pads=True):
    """Фрак или пиджак: вырез клином, атласные лацканы, белые манжеты; tails — фалды сзади."""
    lapel = lapel or c
    b = Part(o, "body")
    b.cloth(shirt, fold=(20,), seed=60)
    p, m = Part(o, "coat"), 16
    for y in range(length):
        gap = max(0, 5.5 * (1 - y / deep)) if y < deep else 0
        if tails and y > 17: gap = (y - 16) * 1.3
        for x in range(p.W):
            d = abs(x + .5 - m)
            front = p.F[0] <= x < p.F[1]
            if front and d < gap: continue
            if front and y < deep + 1 and d < gap + 2.6 - (y > deep - 3):
                p.dot(x, y, lapel, 186 - 5 * y - 54 * (d >= gap + 1.6) - 60 * (abs(y - 5) < .5 and d > gap + 1)); continue
            p.dot(x, y, c, p.light(x, y, 1.05, gloss, (16,), 62) - 34 * (front and abs(x + .5 - m) < 1 and x == m) - 26 * (x == (p.B[0] + p.B[1]) // 2))
    p.top[:4] = [*ramp(c, 172), 255]
    for x in range(p.F[0] + 5, p.F[1] - 5): p.a[0, x, 3] = 0
    if buttons and not tails:
        for y in range(deep + 2, length - 2, 4): p.dot(m - 1, y, buttons, 220)
    if buttons and tails:
        for y in (11, 14, 17):
            for x in (p.F[0] + 3, p.F[1] - 4): p.dot(x, y, buttons, 220)
    if square:
        for i in range(3): p.dot(p.F[1] - 5 + i, 7, square, 210 - 24 * i); p.dot(p.F[1] - 4, 6, square, 230)
    if trim:
        for x in range(p.W):
            if p.a[length - 1, x, 3]: p.dot(x, length - 1, trim, 180 if x % 2 else 130)
    for q, s in limbs(o, "arm"):
        q.cloth(c, 0, 20, k=1.05, gloss=gloss, fold=(9, 14), seed=64 + s)
        for x in range(q.W): q.dot(x, 20, cuff, 200 - 20 * (x % 3 == 0)); q.dot(x, 21, cuff, 150)
    if pads:
        for q, s in limbs(o, "cuff"):
            q.cloth(c, 0, 3, k=1.05, gloss=gloss, seed=66 + s, cap=True)
            for x in range(q.W): q.dot(x, 3, c, 78); q.dot(x, 18, lapel, 168); q.dot(x, 19, c, 86)
            q.dot(outer(q, s, 2), 17, buttons or STEEL, 216); q.dot(outer(q, s, 2), 15, buttons or STEEL, 190)
            q.low[:] = 0
    if tails:
        for q, s in limbs(o, "boot"):
            for x in range(q.W):
                if q.F[0] <= x < q.F[1]: continue
                back = q.B[0] <= x < q.B[1]
                i = (x - q.B[0]) if s > 0 else (q.B[1] - 1 - x)
                n = 15 - (i < 2) * 3 if back else 9 + 3 * ((x - q.R[0]) < 3 if s > 0 else (x - q.L[0]) > 4)
                for y in range(n): q.dot(x, y, c if y < n - 1 else lapel, q.light(x, y, 1.05, gloss, (), 68) if y < n - 1 else 150)


def cravat(o, c, pin=None, big=True):
    """Шейный платок: пышный узел и складки."""
    t = Part(o, "coat")
    for x in range(11, 21): t.dot(x, 0, c, 190 - 50 * (x % 3 == 0))
    for y in range(1, 9 if big else 5):
        w = (3, 3, 2, 3, 3, 3, 2, 2, 1)[y]
        for i in range(-w, w): t.dot(16 + i, y, c, 186 - 7 * y - 54 * ((i + y) % 3 == 0) - 30 * (y == 2))
    if pin: t.dot(15, 2, pin, 226); t.dot(16, 2, pin, 190)


def bow_tie(o, c):
    t = Part(o, "coat")
    for x, y in ((13, 0), (13, 1), (13, 2), (14, 1), (17, 1), (18, 0), (18, 1), (18, 2), (12, 0), (12, 2), (19, 0), (19, 2), (12, 1), (19, 1)): t.dot(x, y, c, 168 - 34 * (y == 2))
    t.dot(15, 1, c, 100); t.dot(16, 1, c, 84)


def tie(o, c, n=15, stripe=None, loose=0):
    t = Part(o, "coat")
    for x in range(12, 20): t.dot(x, 0 + (x in (14, 15, 16, 17)) * loose, c if 13 < x < 18 else SNOW, 130 if 13 < x < 18 else 196)
    for y in range(1 + loose, n):
        for i in range(-1 - (y > n - 6) * 1, 1 + (y > n - 6)):
            if y == n - 1 and i not in (-1, 0): continue
            t.dot(16 + i, y, stripe if stripe and (y + i) % 4 == 0 else c, 166 - 50 * (y == 1 + loose) - 24 * (i == 0))


def braces(o, c, clip=STEEL, w=2):
    p = Part(o, "coat")
    for y in range(0, 23):
        for x0 in (p.F[0] + 2, p.F[1] - 2 - w, p.B[0] + 2 + y // 4, p.B[1] - 2 - w - y // 4):
            for i in range(w): p.dot(x0 + i, y, c(x0 + i, y) if callable(c) else c, 160 - 40 * i)
    for x0 in (p.F[0] + 2, p.F[1] - 2 - w):
        for i in range(w): p.dot(x0 + i, 20, clip, 214); p.dot(x0 + i, 9, clip, 190)


def dungarees(o, c, clip=GOLD, patch=None, loose=False, seed=70):
    """Комбинезон: нагрудник с карманом, лямки; loose — одна спущена."""
    p = Part(o, "coat")
    for y in range(24):
        for x in range(p.W):
            f, b = p.F[0] <= x < p.F[1], p.B[0] <= x < p.B[1]
            bib = f and p.F[0] + 3 <= x < p.F[1] - 3 and y >= 7
            if not (y >= 15 or bib or b and y >= 13): continue
            p.dot(x, y, c, p.light(x, y, 1.1, 0, (20,), seed) - 44 * (bib and y < 15 and x in (p.F[0] + 3, p.F[1] - 4)) + 36 * (bib and y == 7))
    for y in range(0, 8):
        for k, x0 in enumerate((p.F[0] + 3, p.F[1] - 5)):
            if loose and k: continue
            for i in (0, 1): p.dot(x0 + i, y, c, 170 - 50 * i)
    for y in range(0, 14):
        for x0 in (p.B[0] + 3 + y // 4, p.B[1] - 5 - y // 4):
            for i in (0, 1): p.dot(x0 + i, y, c, 166 - 46 * i)
    for x0 in (p.F[0] + 3, p.F[1] - 5): p.dot(x0, 8, clip, 226); p.dot(x0 + 1, 8, clip, 180)
    for y in range(10, 15):
        for x in range(p.F[0] + 5, p.F[1] - 5): p.dot(x, y, c, 172 if y == 10 else 92 if y == 14 or x in (p.F[0] + 5, p.F[1] - 6) else 140)
    if loose:
        for y in range(15, 22): p.dot(p.L[0] + 2 - (y > 19), y - 4, c, 176)
    for x, y, q in patch or ():
        for i in range(3):
            for j in range(3): p.dot(x + i, y + j, q, 176 - 30 * (j == 2))
        p.dot(x + 1, y + 1, BONE, 190)


def bomber(o, c, arms, rib=INK, art="moon", ink=GOLD, chest=True):
    """Сукадзян: атласная куртка с вышивкой, рукава другого цвета."""
    p = Part(o, "coat")
    for y in range(21):
        for x in range(p.W):
            if p.F[0] + 6 <= x < p.F[1] - 6: continue
            p.dot(x, y, c, p.light(x, y, 1.15, 1, (15,), 74))
        for x in (p.F[0] + 5, p.F[1] - 6): p.dot(x, y, GOLD, 196 if y % 2 else 120)
    for x in range(p.W):
        if p.a[5, x, 3]:
            for y in (0, 1): p.dot(x, y, rib if y else ink, 170 - 50 * (x % 2))
            for y in (21, 22, 23): p.dot(x, y, ink if y == 22 else rib, 160 - 46 * (x % 2))
    p.top[:4] = [*ramp(c, 190), 255]
    a = ART[art]
    stamp(p, a, p.B[0] + 8 - len(a[0]) // 2, 5, ink)
    for x, y, v in ((-5, 13, 200), (-4, 14, 170), (-3, 13, 210), (-2, 14, 170), (-1, 15, 190), (0, 14, 210), (1, 15, 170), (2, 14, 190), (3, 13, 210), (4, 14, 170), (5, 13, 200)): p.dot(p.B[0] + 8 + x, y, ink, v)
    if chest:
        for x0 in (p.F[0] + 2, p.F[1] - 4):
            for x, y in ((0, 5), (1, 5), (1, 6), (0, 7), (1, 7)): p.dot(x0 + x, y, ink, 200 - 12 * y)
    for q, s in limbs(o, "arm"): q.cloth(arms, 0, 22, k=1.15, gloss=1, fold=(9, 14), seed=76 + s)
    for q, s in limbs(o, "cuff"):
        q.cloth(arms, 0, 5, k=1.15, gloss=1, seed=78 + s)
        for x in range(q.W):
            for y in (19, 20, 21): q.dot(x, y, ink if y == 20 else rib, 160 - 46 * (x % 2))
        for y in range(0, 19): q.dot(outer(q, s, 3), y, ink, 190 if y % 3 else 130)


def fringe(o, c, seed=80):
    """Замшевая куртка с бахромой."""
    biker(o, c, studs=None, gloss=0, zip_=c, collar=c, length=21)
    p = Part(o, "coat")
    for x in range(p.W):
        if p.F[0] + 5 <= x < p.F[1] - 4: continue
        for y in range(8, 13 + x % 3): p.dot(x, y, c, 186 - 60 * (x % 2) - 5 * (y - 8))
        p.dot(x, 7, c, 80)
        for y in range(20, 24): p.dot(x, y, c, 168) if x % 2 else None
    for q, s in limbs(o, "cuff"):
        for y in range(5, 20):
            for i in (1, 2, 3, 4): q.dot(outer(q, s, i + 1), y, c, 184 - 64 * ((i + y) % 2))


def frill_cuffs(o, c, y=17, n=6):
    for q, s in limbs(o, "cuff"):
        for x in range(q.W):
            for k in range(n - (x % 2)): q.dot(x, y + k, c, 200 - 56 * (x % 3 == 0) - 9 * k)


def straps(o, c, xs=(4, 10)):
    """Голые плечи на бретелях: красить поверх готового верха."""
    p = Part(o, "body")
    for x in range(p.W):
        for y in range(4 if not p.F[0] <= x < p.F[1] else 4 + (4 < x - p.F[0] < 11)): p.a[y, x] = [*(tuple_(o_skin(o)) * (.97 - .02 * y)), 255]
    p.top[:] = o_skin(o)
    for z in (p.F, p.B):
        for i in xs:
            for y in range(5):
                for k in (0, 1): p.dot(z[0] + i + k, y, c, 170 - 40 * k)


def shoulders(o, c, n=5, trim=None):
    """Рукав-фонарик."""
    for name in ("arm", "cuff"):
        for q, s in limbs(o, name):
            q.cloth(c, 0, n, seed=82 + s, cap=True)
            if name == "cuff": q.low[:] = 0
            else: q.low[:] = [*(tuple_(o_skin(o)) * .8), 255]
            for x in range(q.W):
                for y in range(n): q.dot(x, y, c, 176 - 12 * y - 44 * (x % 4 == 0))
                if trim: q.dot(x, n - 1, trim, 200 - 50 * (x % 2))


# ================================================================= низ и обувь
def gown(o, c, trim=None, glitter=None, sash=None, neck=5, slit=False, seed=84):
    """Концертное платье в пол: лиф по фигуре, юбка складками, второй слой держит подол колоколом."""
    b = Part(o, "body")
    b.cloth(c, 0, 24, k=1.05, gloss=.4, fold=(14,), seed=seed)
    for x in range(b.F[0] + 4, b.F[1] - 4):
        for y in range(neck - abs(x - 15.5).__int__() // 2): b.a[y, x] = o_skin(o)
    shine = lambda x, y: glitter and FIELD[(x * 7 + y * 3) % 256, (y * 11 + x) % 256] > .93
    for name, y1 in (("leg", 24), ("boot", 24)):
        for q, s in limbs(o, name):
            for x in range(q.W):
                if slit and s > 0 and q.F[0] + 1 <= x < q.F[0] + 4 and name == "boot": continue
                for y in range(0 if name == "leg" else 2, y1):
                    w = (x + s) % 5
                    v = 132 + 26 * (w == 2) - 36 * (w == 0) + 14 * (y / 24) - 22 * (y > 21) + 14 * (FIELD[x + 40, y] - .5)
                    q.dot(x, y, glitter if shine(x, y) else c, 226 if shine(x, y) else v)
                if trim: q.dot(x, 23, trim, 176 - 40 * (x % 2)); q.dot(x, 21, trim, 200 if x % 3 else 120)
            q.low[:] = [*ramp(c, 50), 255]
            if name == "leg": q.top[:] = [*ramp(c, 110), 255]
    p = Part(o, "coat")
    if sash:
        for x in range(p.W):
            for y in range(12, 16): p.dot(x, y, sash, 184 - 18 * (y - 12) - 30 * (x % 5 == 0))
        for y in range(16, 24):
            for i in range(-2, 2): p.dot(p.B[0] + 8 + i, y, sash, 170 - 40 * (i == 0))
        for i in range(-4, 4): p.dot(p.B[0] + 8 + i, 12 + abs(i) // 3, sash, 210); p.dot(p.B[0] + 8 + i, 15, sash, 150)
    if glitter:
        for x in range(p.W):
            for y in range(6, 24):
                if shine(x, y): p.dot(x, y, glitter, 230)


def flares(o, c, gloss=0, stripe=None, trim=None, seed=90):
    """Клёш: от колена шире, вторым слоем до самого пола."""
    trousers(o, c, 24, gloss=gloss, seed=seed)
    for q, s in limbs(o, "boot"):
        for x in range(q.W):
            for y in range(13 + (x % 3 == 0), 24): q.dot(x, y, c(x, y) if callable(c) else c, q.light(x, y, 1.1, gloss, (), seed + 3) - 24 * (x % 4 == 0) + 3 * (y - 13))
            if trim: q.dot(x, 23, trim, 180 - 40 * (x % 2))
        q.low[:] = [*ramp(INK, 60), 255]
    if stripe:
        for name in ("leg", "boot"):
            for q, s in limbs(o, name):
                for y in range(0 if name == "leg" else 14, 24):
                    for i in (3, 4): q.dot(outer(q, s, i), y, stripe, 180 - 30 * (i == 4))


def baggy(o, c, y1=15, pockets=True, seed=94):
    """Широкие шорты ниже колена, или штаны (y1=20), с карманами на боку."""
    for name, a in (("leg", 0), ("boot", 1)):
        for q, s in limbs(o, name):
            for x in range(q.W):
                for y in range(a * 2, y1 + a): q.dot(x, y, c(x, y) if callable(c) else c, q.light(x, y, 1.1, 0, (6, 12), seed + s) + 8 * a - 46 * (y == y1 + a - 1))
            if pockets and a:
                for y in range(5, 11):
                    for i in range(1, 7): q.dot(outer(q, s, i), y, c(i, y) if callable(c) else c, 176 if y in (5, 6) else 92 if i in (1, 6) or y == 10 else 140)
                q.dot(outer(q, s, 3), 6, STEEL, 210)


def turnups(o, c, y=17, n=3):
    """Подвёрнутые джинсы."""
    for q, s in limbs(o, "boot"):
        for x in range(q.W):
            for k in range(n): q.dot(x, y + k, c, 206 - 26 * k - 14 * (x % 3 == 0))


def sneakers(o, c, sole=BONE, toe=BONE, lace=BONE, y0=18, check=None, star=None):
    """Кеды: белая подошва с полоской, резиновый носок, шнурки."""
    f = (lambda x, y: check if (x // 2 + y // 2) % 2 else c) if check else c
    for name in ("leg", "boot"):
        for q, s in limbs(o, name):
            for y in range(y0 if name == "leg" else 20, 24):
                for x in range(q.W):
                    if y >= 22: q.dot(x, y, sole, 196 if y == 22 else 130)
                    elif toe and q.F[0] <= x < q.F[1] and y >= 21: q.dot(x, y, toe, 206)
                    else: q.dot(x, y, f(x, y) if callable(f) else f, 158 if y == y0 else 132 - 10 * (x % 3 == 0))
            q.low[:] = [*ramp(sole, 70), 255]
            if lace and name == "leg":
                for y in range(y0 + 1, 21, 2):
                    for i in (2, 3, 4, 5): q.dot(q.F[0] + i, y, lace, 200)
            if star and name == "leg":
                for i, y in ((3, 19), (4, 19), (3, 20), (4, 20)): q.dot(outer(q, s, i), y, star, 200)


def shoes(o, c, sock=None, sole=INK, strap=None, gloss=1):
    """Туфли: низкие, с бликом; strap — ремешок."""
    for name in ("leg", "boot"):
        for q, s in limbs(o, name):
            for x in range(q.W):
                for y in range(19 if name == "leg" else 21, 24):
                    if y < 21: q.dot(x, y, strap if strap and y == 20 and q.F[0] <= x < q.F[1] else sock if sock else c, 168 if sock else 120)
                    else: q.dot(x, y, sole if y == 23 else c, 84 if y == 23 else 190 if gloss and q.F[0] + 2 <= x < q.F[0] + 4 and y == 21 else 132)
            q.low[:] = [*ramp(sole, 56), 255]


def loose_socks(o, c, y0=13):
    for name in ("leg", "boot"):
        for q, s in limbs(o, name):
            for x in range(q.W):
                for y in range(y0 if name == "leg" else y0 + 1, 21): q.dot(x, y, c, 196 - 66 * ((y + (x % 7 > 3)) % 3 == 0) - 10 * (x % 2))


# ================================================================= голова
def glasses(o, c, lens=None, round_=True):
    h = face(o)
    for s in (0, 1):
        g = lambda x: 16 + (x if not s else 15 - x)
        for x in range(1, 7):
            for y in range(7, 12):
                edge = x in (1, 6) or y in (7, 11)
                if round_ and x in (1, 6) and y in (7, 11): continue
                if edge: h.dot(g(x), y, c, 150 + 30 * (y == 7))
                elif lens is not None: h.dot(g(x), y, lens, 190 if x + y == 10 else 150 - 8 * (y - 7))
        h.dot(g(7), 8, c, 160)
    for x in (12, 13, 14, 15, 32, 33, 34, 35): h.dot(x, 8, c, 140)


def shades(o, c=INK, shine=0x6C7490):
    """Тёмные очки: сплошное стекло с бликом."""
    h = face(o)
    for s in (0, 1):
        for x in range(1, 7):
            for y in range(7, 11 + (1 < x < 6)):
                q = 16 + (x if not s else 15 - x)
                h.dot(q, y, shine if y - 7 == (q - 16) % 8 - 1 and y < 10 else c, 150 if y > 7 else 196)
    for x in (7, 8): h.dot(16 + x, 8, c, 150)
    for x in (12, 13, 14, 15, 32, 33, 34, 35): h.dot(x, 8, c, 120)


def beard(o, c, long=0, full=True):
    for name in ("head", "hat"):
        h = Part(o, name)
        for x in range(8, 40):
            f = 16 <= x < 32
            i = x - 16
            for y in range(12 if f else 9, 16):
                if f and (y == 13 and i in (6, 7, 8, 9) or y == 12 and not 3 <= i <= 12 and not (i < 2 or i > 13)): continue
                if f and not full and not 4 <= i <= 11: continue
                if not f and (not full or (x < 12 or x >= 36)): continue
                if name == "hat" and (x + y) % 3 == 0: continue
                h.dot(x, y, c, 128 + 24 * (x % 3 == 1) - 26 * (x % 3 == 0) - 12 * (y == 15))
    if long:
        p = Part(o, "coat")
        for i in range(-5, 5):
            for y in range(long - abs(i) // 2 * 2 - (i % 2)): p.dot(16 + i, y, c, 140 + 22 * (i % 3 == 1) - 28 * (i % 3 == 0) - 2 * y)


def mustache(o, c, curl=True):
    h = Part(o, "hat")
    for i in range(4, 12): h.dot(16 + i, 12, c, 168 - 40 * (i in (7, 8)))
    for i in (3, 12): h.dot(16 + i, 12 if not curl else 11, c, 150)
    for i in (4, 11): h.dot(16 + i, 13 if not curl else 12, c, 120)


def curls(o, c, front=5, side=12, back=14, puff=True, tips=None):
    """Кудри и афро: круглые завитки вразнобой, каждый со своим бликом; край неровный."""
    spot = [(x + 3.4 * FIELD[x // 3, y + 30], y + 2.6 * FIELD[x // 3 + 90, y + 30]) for y in range(-3, 20, 3) for x in range(0, 64, 3)]
    def curl(x, y, wrap=True):
        d, k = min((min(abs(x - u), 64 - abs(x - u) if wrap else 99) ** 2 + (y - w) ** 2 * 1.2, i) for i, (u, w) in enumerate(spot))
        u, w = spot[k]
        return 158 - 13 * math.sqrt(d) ** 1.5 + 9 * ((u - x) * .5 + (w - y)) + 18 * (FIELD[k % 256, 77] - .5)
    for name, add in (("head", 0), ("hat", 1)):
        p = Part(o, name)
        for x in range(64):
            L = (front + (3 if x in (16, 17, 30, 31) else 0)) if 16 <= x < 32 else side - 3 * (12 < x < 16 or 32 <= x < 35) if x < 48 else back
            L += 2.6 * (FIELD[x // 2, 21] - .5) + add * (.8 if puff else 0)
            for y in range(int(round(L))):
                v = curl(x + add, y + add)
                if add and y > 1 and v < 112: continue                     # между завитками виден нижний слой
                p.dot(x, y, tips if tips and y > L - 4 else c, max(40, min(226, v + 8 * add)))
        for y in range(16):
            for x in range(16): p.top[y, x] = [*ramp(c, max(40, min(226, 10 + curl(x + 20 + add, y + 2, False)))), 255]


def bald(o, c):
    """Лысина, седина кругом от виска до виска."""
    h = Part(o, "head")
    for x in list(range(0, 14)) + list(range(34, 64)):
        for y in range(5 - (x >= 48), 12 - (x % 3 == 0) + (x >= 48)): h.dot(x, y, c, 130 + 26 * (x % 3 == 1) - 28 * (x % 3 == 0) + 16 * (y == 6) - 20 * (y > 10))
    for y in range(16):
        for x in range(16):
            if math.hypot(x - 7.5, y - 9) < 4: h.top[y, x] = [*(tuple_(o_skin(o)) * 1.06).clip(0, 255), 255]


def rim(o):
    """Верхний край причёски без зазубрин: где макушка есть, там есть и первые строчки пряди."""
    h = Part(o, "hat")
    for x in range(64):
        t = h.top[0 if x >= 48 else 15 if 16 <= x < 32 else x if x < 16 else 47 - x, x - 16 if 16 <= x < 32 else 63 - x if x >= 48 else 0 if x < 16 else 15]
        if t[3]:
            for y in (0, 1):
                if not h.a[y, x, 3]: h.a[y, x] = [*(np.array(t[:3]) * (1 - .07 * y)), 255]


def locs(o, c, beads=GOLD, n=12):
    """Дреды: жгуты с кольцами."""
    for name in ("head", "hat"):
        p = Part(o, name)
        for x in range(64):
            L = (3 if 20 <= x < 28 else 6) if 16 <= x < 32 else 13 if x < 48 else 16
            L -= 2 * ((x // 3) % 2)
            if name == "hat" and (x // 3) % 2 and not x < 16: L -= 2
            for y in range(int(L)): p.dot(x, y, c, 128 + 30 * (x % 3 == 1) - 46 * (x % 3 == 0) - 22 * (y % 3 == 2))
            if not 16 <= x < 32 and x % 3 == 1 and (x // 3) % 3 == 0: p.dot(x, int(L) - 3, beads, 214)
        for y in range(16):
            for x in range(16): p.top[y, x] = [*ramp(c, 128 + 26 * (x % 3 == 1) - 40 * (x % 3 == 0) - 18 * (y % 3 == 2)), 255]
    p = Part(o, "coat")
    for x in range(p.B[0] + 1, p.B[1] - 1):
        m = n - 3 * ((x // 3) % 2) - (x % 3 == 0)
        for y in range(m): p.dot(x, y, c, 128 + 30 * (x % 3 == 1) - 46 * (x % 3 == 0) - 22 * (y % 3 == 2))
        if x % 3 == 1: p.dot(x, m - 2, beads, 214)


def braids(o, c, tie_=RED, n=15, front=True):
    p = Part(o, "coat")
    for x0 in (p.F[0] + 1, p.F[1] - 4) if front else (p.B[0] + 6,):
        for y in range(n):
            for i in range(3 if front else 4):
                if y == n - 1 and i != 1: continue
                p.dot(x0 + i, y, tie_ if y == n - 4 else c, 190 if y == n - 4 else 128 + 40 * ((i + y) % 4 == 1) - 40 * ((i + y) % 4 == 3))


def tail(o, c, tie_=INK, n=14, w=4, tips=None):
    """Хвост на спине."""
    p, h = Part(o, "coat"), Part(o, "hat")
    for i in range(w + 2):
        for y in range(8, 11): h.dot(56 - w // 2 - 1 + i, y, tie_ if y == 9 else c, 150 + 16 * (y == 8))
    for i in range(w):
        for y in range(n - 2 * (i in (0, w - 1))): p.dot(p.B[0] + 8 - w // 2 + i, y, tips if tips and y > n - 6 else c, 134 + 30 * (i == 1) - 30 * (i == w - 1) - 2 * y)


def bun(o, c, size=6, y0=5, pin=None):
    """Пучок на затылке и на макушке."""
    h = Part(o, "hat")
    for y in range(size):
        for x in range(size):
            if (x in (0, size - 1)) and (y in (0, size - 1)): continue
            h.dot(56 - size // 2 + x, y0 + y - 3, c, 176 - 30 * ((x + y) % 3 == 0) - 40 * (x in (0, size - 1) or y == size - 1))
    if pin:
        for i in range(size + 2): h.dot(55 - size // 2 + i, y0 + i // 2 - 2, pin, 214)


def low_hair(o, c, body, n, lock=3, tips=None):
    """Пряди на груди по бокам."""
    p = Part(o, "coat")
    for x in list(range(p.F[0], p.F[0] + 3)) + list(range(p.F[1] - 3, p.F[1])):
        for y in range(n - 2 * (x % lock == 0)): p.dot(x, y, tips if tips and y > n - 5 else c, 130 + 22 * (x % lock == 1) - 26 * (x % lock == 0) - 2 * y)


def beanie(o, c, rib=None, y1=5, badge=None):
    h = Part(o, "hat")
    for x in range(64):
        for y in range(y1): h.dot(x, y, c, 156 - 34 * (x % 2) - 4 * y)
        for y in (y1, y1 + 1): h.dot(x, y, rib or c, 176 - 56 * (x % 2) - 30 * (y > y1))
    for y in range(16):
        for x in range(16): h.top[y, x] = [*ramp(c, 168 - 36 * ((x if abs(x - 7.5) > abs(y - 7.5) else y) % 2) - 30 * (abs(x - 7.5) + abs(y - 7.5) < 2)), 255]
    if badge:
        for x, y in ((21, y1), (22, y1), (21, y1 + 1), (22, y1 + 1)): h.dot(x, y, badge, 206)


def cap(o, c, front=None, back=False, brim=None):
    """Бейсболка; back — козырьком назад."""
    h = Part(o, "hat")
    for x in range(64):
        for y in range(5): h.dot(x, y, front if front and (20 <= x < 28 if not back else False) else c, 150 - 8 * y - 30 * (x % 8 == 0))
        z = 50 <= x < 62 if back else 17 <= x < 31
        h.dot(x, 5, brim or c, 190 if z else 92)
        if z: h.dot(x, 6, brim or c, 96)
    if back:
        for x in range(21, 27):
            for y in (2, 3): h.a[y, x, 3] = 0
        for x in range(20, 28): h.dot(x, 4, STEEL if x == 23 else c, 190)
    for y in range(16):
        for x in range(16): h.top[y, x] = [*ramp(c, 160 - 34 * (x in (7, 8)) * (y % 2) - 26 * (y in (7, 8)) * (x % 2) + 40 * (6 < x < 9 and 6 < y < 9)), 255]


def beret(o, c, pin=None):
    h = Part(o, "hat")
    for x in range(64):
        n = 4 + (x < 14) * 2 + (44 > x >= 34) * -1
        for y in range(n): h.dot(x, y, c, 164 - 10 * y - 34 * (y == n - 1))
    for y in range(16):
        for x in range(16): h.top[y, x] = [*ramp(c, 170 - 16 * (math.hypot(x - 5, y - 8) > 7) - 60 * (x in (7, 8) and y in (7, 8))), 255]
    if pin:
        for x, y in ((19, 2), (20, 2), (19, 3), (20, 3)): h.dot(x, y, pin, 214 - 30 * (y == 3))


def porkpie(o, c, ribbon=INK, check=None):
    h = Part(o, "hat")
    for x in range(64):
        for y in range(4): h.dot(x, y, c, 158 - 6 * y)
        for y in (3, 4): h.dot(x, y, (check if (x // 2 + y) % 2 else ribbon) if check else ribbon, 150)
        h.dot(x, 5, c, 196); h.dot(x, 6, c, 84)
    for y in range(16):
        for x in range(16): h.top[y, x] = [*ramp(c, 176 - 50 * (math.hypot(x - 7.5, y - 7.5) > 5.4) + 20 * (math.hypot(x - 7.5, y - 7.5) > 7)), 255]


def headband(o, c, y=4, n=2, knot=True, dots=None, layer="hat"):
    h = Part(o, layer)
    for x in range(64):
        for k in range(n): h.dot(x, y + k, dots if dots and x % 4 == 1 and k == n // 2 else c, 170 - 34 * k)
    if knot:
        p = Part(o, "coat")
        for i, L in ((-2, 6), (-1, 7), (1, 5), (2, 8)):
            for y_ in range(L): p.dot(p.B[0] + 8 + i, y_, c, 160 - 30 * (i % 2))
        for x in (54, 55, 56, 57): h.dot(x, y + n, c, 190)


def headphones(o, c, pad=INK):
    h = Part(o, "hat")
    for x0 in (4, 36):
        for x in range(8):
            for y in range(5, 12):
                if x in (0, 7) and y in (5, 11): continue
                e = x in (0, 1, 6, 7) or y in (5, 11)
                h.dot(x0 + x, y, pad if e else c, 120 if e else 190 - 12 * (y - 6) + 30 * (x == 3 and y == 7))
        for y in range(5): h.dot(x0 + 3, y, c, 170); h.dot(x0 + 4, y, c, 110)
    h.top[7:9, :] = [*ramp(c, 176), 255]
    h.top[8, :] = [*ramp(c, 110), 255]


def scarf(o, c, c2=None, n=4, hang=12, side=-1):
    p = Part(o, "coat")
    f = lambda x, y: c2 if c2 and (x + y) % 6 < 2 else c
    for x in range(p.W):
        for y in range(n): p.dot(x, y, f(x, y), 176 - 14 * y - 40 * ((x + y) % 4 == 0))
    x0 = p.F[0] + 2 if side < 0 else p.F[1] - 6
    for y in range(n, hang):
        for i in range(4): p.dot(x0 + i, y, c2 if c2 and y in (hang - 3, hang - 4) else c, 168 - 40 * (i == 3) - 30 * (y == hang - 1 and i % 2))
    if n > 2:
        h = Part(o, "hat")
        for x in range(64): h.dot(x, 15, f(x, 15), 180 - 40 * (x % 3 == 0))


def freckles(o, c=0xC07A4E):
    for x, y in ((3, 12), (5, 12), (12, 12), (10, 12), (4, 13), (11, 13)): o[16 + y, 16 + x] = [*(tuple_(o_skin(o)) * .5 + rgb(c) * .5), 255]


def earrings(o, c, n=3):
    p = Part(o, "hat")
    for x in (11, 36):
        for k in range(n): p.dot(x, 11 + k, c, 216 - 30 * (k % 2))


def pearls(o, c=BONE, rows=1):
    p = Part(o, "coat")
    for x in range(8, 24):
        d = abs(x + .5 - 16)
        for r in range(rows): p.dot(x, int(max(0, 3.2 + 2 * r - d * .6)), c, 226 if x % 2 else 150)


def camo(a, b, c):
    def f(x, y):
        v = FIELD[(x // 2 * 5 + y // 2) % 256, (y // 2 * 3 + 9) % 256] * .6 + FIELD[(x // 4 * 7) % 256, (y // 3 * 13 + 50) % 256] * .7
        return a if v < .5 else b if v < .8 else c
    return f


def argyle(a, b, c):
    def f(x, y):
        u, w = x % 8 - 3.5, y % 12 - 5.5
        return c if (x + y) % 12 == 0 or (x - y) % 12 == 0 else b if abs(u) / 4 + abs(w) / 6 < .8 else a
    return f


def zebra(a, b): return lambda x, y: b if math.sin(x * .9 + 2.2 * math.sin(y * .5)) > .45 else a
def checks(a, b, n=3): return lambda x, y: b if (x // n + y // n) % 2 else a
def leopard(x, y): return 0x5A3A24 if (x * 3 + y * 5) % 11 in (0, 1) or (x * 5 - y * 3) % 13 == 0 else 0xD6A25C


# ================================================================= музыканты
def greaser(o):                                                            # рокабилли: кок, косуха, подвёрнутые джинсы
    tee(o, BONE, art=None); trousers(o, 0x3E5078); sneakers(o, INK, y0=17, star=None); turnups(o, 0x8FA6CC, 15)
    biker(o, INK, studs=STEEL, back_art="skull", ink=BONE, length=22); belt(o, chain=STEEL)
    hair(o, 0x2C2A36, [3, 3, 2, 2, 3, 3, 4, 5, 5, 5, 4, 3, 2, 2, 3, 3], lambda x, s: 10 if x > 9 else 8, 9, lock=3, tips=None)
    h = Part(o, "hat")
    for x in range(18, 30):                                                # кок: валик вперёд
        for y in range(0, 4 + (21 < x < 28)): h.dot(x, y, 0x2C2A36, 190 - 44 * ((x - y) % 4 == 0) - 20 * y)
    shades(o); pendant(o, STEEL, cross=False, y=6)


def grunge_girl(o):                                                        # Сиэтл: платье-комбинация, безразмерная кофта, рваные колготки
    tee(o, 0x4A3A58, sleeve=0, neck=3); straps(o, 0x4A3A58); stockings(o, INK, 8, 20)
    for q, s in limbs(o, "leg"):
        for x, y in ((2, 11), (3, 11), (3, 12), (6, 15), (5, 15), (10, 10), (11, 11), (20, 13), (21, 13), (22, 14)): q.a[y, x] = o_skin(o)
    floral = lambda x, y: (PINK if (x // 2 + y // 3) % 2 else SNOW) if FIELD[x // 2 + 3, y // 2 + 7] > .8 else 0x4A3A58
    skirt(o, floral, 9, INK, pleat=5); boots(o, 0x6A4232, 14, lace=MUSTARD, gloss=.4)
    cardigan(o, MUSTARD, 5, 22, rib=0xA87A2A)
    hair(o, 0xD9BE8A, [8, 9, 8, 7, 6, 5, 4, 3, 3, 4, 5, 6, 7, 8, 9, 8], 15, 16, root=0x6E5236, tips=(0xF0DCAE, 11), back_body=12, front_body=12)
    choker(o, INK, ring=None); nails(o, WINE)


def shibuya_boy(o):                                                        # джей-рок: лёд и белый, сетка, широкие ремни
    mesh_sleeves(o, INK); tee(o, SNOW, sleeve=0, neck=3, art="x", ink=INK); baggy(o, COAL, 18); boots(o, SNOW, 16, sole=INK, lace=INK, gloss=.5)
    p = Part(o, "coat")
    for y in range(24):                                                    # безрукавка-худи нараспашку
        for x in range(p.W):
            if p.F[0] + 4 <= x < p.F[1] - 4: continue
            p.dot(x, y, 0x8AA6C8, p.light(x, y, 1.1, .3, (17,), 101))
        for x in (p.F[0] + 3, p.F[1] - 4): p.dot(x, y, STEEL, 200 if y % 2 else 120)
    for x in range(*p.B):
        for y in range(7): p.dot(x, y, 0x8AA6C8, 176 - 12 * y - 30 * (y == 6))
    for y in (11, 12):
        for x in range(p.W): p.dot(x, y, INK, 150 - 40 * (y == 12))
    for x in (13, 18): p.dot(x, 11, STEEL, 224); p.dot(x, 12, STEEL, 170)
    wrists(o, INK, STEEL); belt(o, INK, None)
    hair(o, 0xBFDCEC, [6, 9, 5, 8, 9, 6, 8, 5, 6, 8, 5, 7, 9, 6, 9, 7], 11, 14, tips=(0x6F9CC4, 8), lock=2, back_body=7, spikes=1)
    ears(o, STEEL); pendant(o, STEEL, y=7)


def funk_man(o):                                                           # фанк семидесятых: афро, бархат, клёш
    suit(o, 0x7E2A3E, lapel=0xA8465C, shirt=CREAM, deep=15, buttons=GOLD, cuff=CREAM, gloss=.8)
    frill_cuffs(o, CREAM, 18, 5); flares(o, 0x7E2A3E, gloss=.6, stripe=0xC46A7C, trim=None)
    t = Part(o, "coat")
    for s in (-1, 1):                                                      # острые углы ворота
        for y in range(0, 6):
            for i in range(0, 5 - y // 2): t.dot(16 + (i + 2 if s > 0 else -i - 3), y, CREAM, 206 - 14 * y - 40 * (i == 4 - y // 2))
    curls(o, 0x3A2C30, 4, 13, 15); pendant(o, GOLD, cross=False, y=8)
    glasses(o, GOLD, lens=0xE0903C, round_=False); headband(o, GOLD, 2, 1, knot=False)


def sailor_girl(o):                                                        # сэйлор-панк: матроска, два хвоста, алые гольфы
    tee(o, INK, sleeve=0, neck=3); blouse(o, 0x3A3A52, frill=False); skirt(o, 0x3A3A52, 9, RED, pleat=3); stockings(o, RED, 11, 20, stripe=INK, n=2); boots(o, INK, 16, lace=RED)
    c = Part(o, "coat")
    for x in range(c.W):
        f, b = c.F[0] <= x < c.F[1], c.B[0] <= x < c.B[1]
        d = abs(x + .5 - 16)
        n = 8 if b else 3 if not f else (0 if d < 2 else int(9 - d * 1.0))
        for y in range(n): c.dot(x, y, SNOW if y == n - 2 and n > 2 else 0x4C4C70, 190 if y == n - 2 else 140 - 5 * y)
    for i in range(-3, 3):                                                 # галстук-бант
        for y in range(6, 9): c.dot(16 + i, y, RED, 180 - 40 * (abs(i + .5) < 1) - 20 * (y == 8))
    for i, L in ((-2, 14), (-1, 12), (0, 12), (1, 14)):
        for y in range(9, L): c.dot(16 + i, y, RED, 156 - 30 * (i == 0))
    belt(o, INK, STEEL); hair(o, PEACH, [8, 8, 7, 8, 7, 7, 8, 7, 7, 8, 7, 7, 8, 7, 8, 8], 11, 11, tips=(0xB04A5A, 9), lock=4)
    braid = Part(o, "coat")
    for x0, d in ((braid.F[0], 0), (braid.F[1] - 3, 0)):                  # хвосты лежат на плечах
        for i in range(3):
            for y in range(17 - 2 * (i == 1)): braid.dot(x0 + i, y, 0xB04A5A if y > 10 else PEACH, 138 + 26 * (i == 1) - 26 * (i == 0) - y)
    h = Part(o, "hat")
    for x0 in (8, 36):
        for x in range(4):
            for y in (3, 4, 5): h.dot(x0 + x, y, RED if y != 4 else INK, 190)
    wrists(o, INK, STEEL, both=False); nails(o, RED)


def veteran(o):                                                            # старый байкер: седина, борода, жилет на фланели
    flannel = tartan(0xA83A3E, INK, 0xE0A08A)
    tee(o, BONE); trousers(o, 0x52688E, torn=None); boots(o, 0x5A3A2A, 16, lace=MUSTARD, gloss=.5)
    p = Part(o, "body")
    for x in range(p.W):
        for y in range(24):
            if p.F[0] + 6 <= x < p.F[1] - 6: continue
            p.dot(x, y, flannel(x, y), p.light(x, y, 1, 0, (17,), 104))
    for q, s in limbs(o, "arm"): q.cloth(flannel, 0, 20, fold=(9, 14), seed=105)
    for q, s in limbs(o, "cuff"):
        for x in range(q.W):
            for y in (17, 18, 19): q.dot(x, y, flannel(x, y + 2), 156 - 50 * (y == 19))
    biker(o, INK, studs=STEEL, sleeves=False, length=24, patch=((10, 10, RED), (19, 6, MUSTARD), (35, 15, TEAL), (43, 15, RED)), back_art="skull", ink=BONE, gloss=.8); belt(o, buckle=GOLD, chain=STEEL)
    hair(o, 0xC4C0C6, [3, 4, 3, 3, 3, 2, 2, 2, 2, 2, 2, 3, 3, 3, 4, 3], 15, 16, tips=(0xE6E2E6, 12), back_body=12, front_body=8)
    beard(o, 0xB6B2BA, long=9); headband(o, RED, 3, 3, dots=SNOW)


def mod_girl(o):                                                           # новая волна: строгое каре, платье в квадрат, белые сапоги
    tee(o, SNOW, sleeve=0, neck=2); q = Part(o, "body")
    q.cloth(SNOW, 0, 24, fold=(18,), seed=106)
    for x in range(q.W):
        for y in range(24):
            if x % 12 in (7, 8) or y in (9, 10, 19, 20): q.dot(x, y, INK, 130)
            elif x % 12 > 8 and 10 < y < 19: q.dot(x, y, RED, 140)
            elif x % 12 < 4 and y < 9: q.dot(x, y, LEMON, 150)
    for x in range(q.F[0] + 4, q.F[1] - 4): q.a[0, x] = o_skin(o)
    skirt(o, lambda x, y: INK if x % 12 in (7, 8) or y > 7 else SNOW, 9, INK, pleat=99)
    gloves(o, INK, 14, 24); stockings(o, 0xB8323E, 9, 15); boots(o, SNOW, 12, sole=INK, plat=2, lace=None, gloss=1.2, fold=True)
    hair(o, 0x2C2A36, [8] * 16, lambda x, s: 14 if x < 13 else 13, 11, lock=8); earrings(o, LEMON, 3); belt(o, INK, None, buckle=STEEL)


def skater(o):                                                             # рэп-метал девяностых: дреды, олимпийка, шорты
    tee(o, INK, art="skull", ink=LIME); baggy(o, 0x6A6658, 15); loose = Part(o, "legR")
    stockings(o, SNOW, 16, 19, stripe=None); sneakers(o, 0x3A6E74, y0=19)
    biker(o, 0x3A7A80, studs=None, gloss=.5, zip_=SNOW, collar=SNOW, length=23)
    for q, s in limbs(o, "cuff"):
        for y in range(0, 20):
            for i in (2, 3, 5): q.dot(outer(q, s, i), y, SNOW, 200)
    c = Part(o, "coat")
    for x in range(c.W): c.dot(x, 22, SNOW, 180 - 40 * (x % 2))
    locs(o, 0x3A2C30, GOLD, 12); cap(o, INK, back=True, brim=LIME); wrists(o, LIME, None, n=3)


# ================================================================= зрители
def gyaru(o):                                                              # гяру: карамельные локоны, кардиган, гетры гармошкой
    blouse(o, SNOW, frill=False); skirt(o, tartan(0x8A6A4A, 0x5A3E2E, SNOW), 8, None, pleat=3); loose_socks(o, SNOW); shoes(o, 0x5A3A2E)
    cardigan(o, 0xE8A0A8, 4, 21, button=GOLD, rib=0xC87E8A); tie(o, WINE, 12, stripe=SNOW, loose=1)
    hair(o, 0xD8A468, [8, 8, 7, 6, 6, 5, 6, 7, 7, 6, 5, 6, 6, 7, 8, 8], 15, 16, root=0x8A5A34, tips=(0xF2D2A0, 10), back_body=15, front_body=14, lock=4)
    h = Part(o, "hat")
    for x, y in ((18, 3), (19, 2), (19, 3), (19, 4), (20, 3), (17, 3)): h.dot(x, y, PINK, 200)
    nails(o, PINK)


def skate_kid(o):                                                          # скейтер: полосатый лонгслив под футболкой, клетчатые слипоны
    stripe = lambda x, y: INK if (y // 2) % 2 else SNOW
    tee(o, MUSTARD, sleeve=0, neck=2, art="skull", ink=INK)
    for q, s in limbs(o, "arm"): q.cloth(stripe, 0, 22, fold=(10,), seed=110)
    for q, s in limbs(o, "cuff"):
        for x in range(q.W):
            for y in range(9): q.dot(x, y, MUSTARD, 160 - 6 * y - 50 * (y == 8) - 20 * (x % 4 == 0))
        q.top[:] = [*ramp(MUSTARD, 170), 255]
    p = Part(o, "coat")
    for x in range(p.W):
        for y in range(20, 24): p.dot(x, y, MUSTARD, 150 - 20 * (x % 3 == 0) - 40 * (y == 23))
    trousers(o, 0x4A4E62, torn=TAN); sneakers(o, INK, y0=20, check=SNOW, lace=None, toe=None)
    hair(o, 0x7A5238, [7, 8, 7, 6, 7, 6, 5, 6, 7, 6, 5, 6, 7, 8, 7, 8], 9, 10, lock=2); beanie(o, 0x8A3038, badge=BONE, y1=4)


def patch_girl(o):                                                         # рыжие косы, комбинезон в нашивках
    stripes = lambda x, y: 0xC8404A if (y // 2) % 2 else CREAM
    p = Part(o, "body"); p.cloth(stripes, fold=(18,), seed=112)
    for x in range(p.F[0] + 4, p.F[1] - 4): p.a[0, x] = o_skin(o)
    for q, s in limbs(o, "arm"): q.cloth(stripes, 0, 14, fold=(8,), seed=113); q.band(13, RED, 90)
    trousers(o, 0x4A5A82, torn=WARM); boots(o, INK, 15, lace=LEMON); dungarees(o, 0x4A5A82, patch=((9, 17, RED), (21, 18, LIME), (36, 17, PINK), (43, 19, LEMON)), loose=True)
    hair(o, 0xD87A3E, [6, 7, 7, 6, 5, 4, 3, 2, 2, 3, 4, 5, 6, 7, 7, 6], 10, 11, tips=(0xE89A5A, 8)); braids(o, 0xD87A3E, LIME); freckles(o); wrists(o, INK, STEEL, both=False)


def indie_girl(o):                                                         # инди: ромбы, круглые очки, клетчатые брюки
    blouse(o, CREAM, frill=False); flares(o, tartan(0x6E5A46, 0x4A3A30, CREAM)); shoes(o, 0x6A3A2E, sock=None)
    cardigan(o, MOSS, 5, 23, button=0x6A3A2E, rib=0x4E6040, pattern=argyle(MOSS, 0xA8B87E, CREAM)); tie(o, WINE, 10)
    hair(o, 0xB9A88E, [8, 7, 8, 7, 8, 7, 8, 7, 8, 7, 8, 7, 8, 7, 8, 7], 13, 12, root=0x6E6252, tips=(0xD6C8AE, 9)); glasses(o, 0xC79A3E)


def boho_girl(o):                                                          # семидесятые: замша с бахромой, клёш, лента на лбу
    tee(o, SNOW, sleeve=0, neck=5, art=None); flares(o, 0x5E7CAA, trim=CREAM); fringe(o, 0x9A6238); belt(o, 0x6A3E24, GOLD, buckle=GOLD)
    hair(o, 0x3A2A2C, [14, 12, 8, 6, 4, 3, 2, 1, 1, 2, 3, 4, 6, 8, 12, 14], 16, 16, tips=(0x6A4634, 13), back_body=20, front_body=15)
    headband(o, 0xD8703C, 4, 2, knot=False, dots=LEMON); pendant(o, TEAL, cross=False, y=9); earrings(o, GOLD, 4)


def hardcore_kid(o):                                                       # хардкор: худи, камуфляж, высокие кеды
    hoodie(o, 0x3A3842, string=LIME, art="x", ink=LIME, back="x"); baggy(o, camo(0x6A7A4E, 0x45523A, 0xA89A6E), 15); stockings(o, INK, 16, 18); sneakers(o, 0xC8404A, y0=17)
    hair(o, 0x3A2C30, [3] * 16, 5, 6, lock=2, over=False, shaved=lambda x: 0x3A2C30); headband(o, LIME, 3, 2, knot=True, layer="head"); wrists(o, INK, STEEL)


def lolita(o):                                                             # винная лолита: рюши, берет, белые чулки
    blouse(o, CREAM, frill=True); stockings(o, SNOW, 9, 20); skirt(o, WINE, 11, CREAM, pleat=3, under=CREAM); shoes(o, 0x5A1E2E, strap=0x5A1E2E); corset(o, WINE, lace=CREAM, y0=8); shoulders(o, CREAM, 6, trim=WINE)
    for q, s in limbs(o, "boot"):
        for x in range(q.W): q.dot(x, 7, CREAM, 196 - 50 * (x % 2))
    hair(o, 0x7A5A8E, [8] * 16, 15, 16, tips=(0xB08CC4, 12), back_body=10, front_body=12, lock=4); beret(o, WINE, pin=GOLD); frill_cuffs(o, CREAM, 16, 5); choker(o, WINE, ring=GOLD)


def old_punk(o):                                                           # панк со стажем: седые виски, очки, клетчатые брюки
    tee(o, 0xC8404A, art="bolt", ink=BONE); trousers(o, tartan(0xA83A3E, INK, MUSTARD), straps=None, seam=False); boots(o, 0x7A2630, 14, lace=LEMON)
    biker(o, INK, studs=STEEL, back_art="bolt", ink=LEMON, patch=((9, 11, BLUE), (20, 4, LIME))); belt(o, chain=STEEL)
    bald(o, 0xC4C0C6)
    mustache(o, 0xC4C0C6); glasses(o, INK, round_=False); pins(o, ((18, 14),))


def sukajan_girl(o):                                                       # сукадзян: атласная куртка с вышивкой, двухцветные волосы
    tee(o, INK, art="star", ink=PINK); trousers(o, INK, gloss=.6, torn=FAIR); sneakers(o, PINK, y0=17)
    bomber(o, 0x3E5EA8, CREAM, rib=INK, art="cat", ink=0xF0B04A)
    hair(o, MINT, [7, 8, 7, 8, 6, 7, 6, 5, 5, 6, 7, 6, 8, 7, 8, 7], 14, 14, split=PINK, tips=None, front_body=7); choker(o, INK, stud=STEEL); ears(o, GOLD)


def rude_boy(o):                                                           # ту-тон: шляпа, подтяжки, узкий галстук, шахматка
    blouse(o, SNOW, frill=False); trousers(o, COAL, 19); shoes(o, INK, sock=SNOW); braces(o, checks(INK, SNOW, 1)); tie(o, INK, 17); belt(o, INK, None)
    q = Part(o, "coat")
    for x in range(q.W): q.dot(x, 21, SNOW if (x // 2) % 2 else INK, 190 if (x // 2) % 2 else 110); q.dot(x, 20, INK if (x // 2) % 2 else SNOW, 110 if (x // 2) % 2 else 190)
    curls(o, 0x3A2C30, 3, 8, 9, puff=False); porkpie(o, COAL, INK, check=SNOW); wrists(o, INK, None, both=False, n=2)


def rock_lady(o):                                                          # дама за шестьдесят: серебро, косуха, леопард
    tee(o, 0x4A3A58, art="heart", ink=PINK); stockings(o, INK, 9, 20); skirt(o, leopard, 11, INK, pleat=99); boots(o, INK, 14, lace=None, buckles=GOLD)
    biker(o, 0x6A3A5E, studs=GOLD, zip_=GOLD, length=20, back_art="heart", ink=PINK, gloss=1); scarf(o, 0x4E9EA0, CREAM, n=3, hang=13)
    hair(o, 0xE2DEE4, [4, 4, 3, 4, 5, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 12], lambda x, s: 9 if s > 0 else 14, 10, tips=(0xB89ACC, 8), part_x=-3); earrings(o, GOLD, 3)


def scene_kid(o):                                                          # сцен-кид: косая чёлка, кислотные узкие джинсы
    hoodie(o, COAL, string=SKY, art="heart", ink=0xE85A9A, back="bolt"); trousers(o, 0x8FC04A, 20, seam=True); sneakers(o, INK, y0=17, check=SNOW, toe=SNOW)
    gloves(o, INK, 15, 22, stripe=0xE85A9A); belt(o, 0xE85A9A, STEEL)
    hair(o, 0x35313C, [3, 4, 5, 6, 7, 8, 9, 10, 10, 11, 11, 12, 12, 13, 13, 13], 13, 12, tips=(0x4A9EE0, 8), part_x=-4, lock=2, back_body=5); headphones(o, 0x4A9EE0)


# ================================================================= оркестр: чёрное, но не скучное
VELVET, SATIN, PEARL = 0x34303C, 0x5A5468, 0xEFE8E0


def o_lace(o):                                                             # бархат, кружевные рукава, жемчуг
    gown(o, VELVET, trim=SATIN, sash=SATIN, neck=5); mesh_sleeves(o, VELVET, 0, 22); corset(o, VELVET, lace=STEEL, y0=9); pearls(o, rows=2); shoulders(o, VELVET, 4)
    hair(o, 0x7A4A36, [8, 7, 5, 4, 4, 5, 6, 6, 6, 5, 4, 4, 4, 5, 7, 8], 9, 9, tips=(0x9C6446, 7)); bun(o, 0x7A4A36, 8, 4, pin=STEEL); low_hair(o, 0x9C6446, 0, 5); earrings(o, PEARL, 2)


def o_tails(o):                                                            # классический фрак, белый жилет
    suit(o, VELVET, SATIN, SNOW, deep=14, tails=True, buttons=STEEL); trousers(o, VELVET, 20, lace=None); shoes(o, INK); bow_tie(o, SNOW)
    p = Part(o, "body")
    for x in range(p.F[0] + 2, p.F[1] - 2):
        for y in range(12, 22 - abs(x - 15) // 3): p.dot(x, y, CREAM, 196 - 40 * (x == 16) - 20 * (x % 4 == 0))
    for y in (14, 17): p.dot(15, y, GOLD, 210)
    hair(o, 0x8E5C3C, [6, 5, 4, 3, 3, 4, 5, 6, 6, 7, 7, 7, 8, 7, 8, 7], 8, 9, tips=(0xB47C52, 6), part_x=-3); glasses(o, STEEL)


def o_vest(o):                                                             # жабо, жилет на шнуровке, широкие брюки
    blouse(o, SNOW); flares(o, VELVET, gloss=.3); corset(o, VELVET, lace=STEEL, y0=9); frill_cuffs(o, SNOW, 17, 6)
    hair(o, 0x2C2A36, [8] * 16, lambda x, s: 14 if x < 12 else 11, 16, back_body=20, lock=4, tips=(0x5A4A70, 13)); glasses(o, INK); choker(o, INK, ring=STEEL)


def o_maestro(o):                                                          # седой мастер: винный платок, цепочка часов
    suit(o, VELVET, SATIN, SNOW, deep=15, tails=True, buttons=GOLD); trousers(o, 0x4A4652, 20); shoes(o, INK, sock=SNOW); cravat(o, WINE, pin=GOLD)
    p = Part(o, "coat")
    for i, y in enumerate((14, 15, 16, 16, 15, 14)): p.dot(13 + i, y, GOLD, 214 if i % 2 else 150)
    bald(o, 0xCFCBD2)
    mustache(o, 0xCFCBD2)


def o_diva(o):                                                             # блёстки, открытые плечи, пышные кудри
    gown(o, VELVET, trim=STEEL, glitter=0xD8D4E4, neck=6); straps(o, VELVET); gloves(o, VELVET, 11, 24); curls(o, 0x3A2C30, 4, 14, 16, tips=0x6A4438); earrings(o, GOLD, 4); pearls(o, GOLD)


def o_prince(o):                                                           # длинные волосы, сюртук, рюши
    blouse(o, SNOW); trousers(o, VELVET, 20, gloss=.8, lace=STEEL); boots(o, INK, 13, buckles=STEEL, lace=None, plat=2); coat(o, VELVET, trim=STEEL, lining=WINE); cravat(o, SNOW); frill_cuffs(o, SNOW, 18, 5)
    hair(o, 0x2C2A36, [14, 12, 9, 6, 4, 3, 2, 2, 3, 5, 7, 9, 10, 11, 12, 14], 16, 16, back_body=16, front_body=12, part_x=-2, tips=(0x5A4038, 14))


def o_collar(o):                                                           # рыжая коса, белый воротник, пышные рукава
    gown(o, VELVET, trim=SNOW, sash=None, neck=0); blouse_ = Part(o, "coat"); shoulders(o, VELVET, 7, trim=SNOW)
    for q, s in limbs(o, "arm"): q.cloth(VELVET, 7, 20, fold=(12,), seed=120, cap=False); q.band(20, SNOW, 200); q.band(21, SNOW, 150)
    for x in range(blouse_.W):
        for y in range(4 - (x % 4 == 0)): blouse_.dot(x, y, SNOW, 204 - 22 * y - 20 * (x % 2))
    for i in range(-2, 2): blouse_.dot(16 + i, 3, WINE, 170); blouse_.dot(16 + i, 4, WINE, 120)
    for y in range(7, 22, 4): blouse_.dot(15, y, STEEL, 220)
    hair(o, 0xD07A44, [7, 7, 6, 5, 4, 3, 3, 4, 5, 6, 6, 7, 7, 7, 7, 7], 10, 11, tips=(0xE89C62, 8)); braids(o, 0xD07A44, SNOW, 18, front=False); freckles(o)


def o_noir(o):                                                             # водолазка под смокингом, борода, медальон
    suit(o, VELVET, SATIN, 0x45414E, deep=16, buttons=None, cuff=0x45414E, square=STEEL, gloss=.6); trousers(o, VELVET, 20, lace=None); shoes(o, INK)
    h = Part(o, "head")
    for x in range(64): h.dot(x, 15, 0x45414E, 150 - 40 * (x % 2))
    curls(o, 0x3A2C30, 5, 11, 12); beard(o, 0x3A2C30); pendant(o, STEEL, y=9)


def o_sheer(o):                                                            # платина, прозрачные рукава, тонкий пояс
    gown(o, VELVET, trim=None, sash=STEEL, neck=4, glitter=None); mesh_sleeves(o, SATIN, 0, 22); p = Part(o, "coat")
    for y in range(12, 24):
        for x in range(p.W):
            if p.a[y, x, 3] and y != 13: p.a[y, x, 3] = 0
    hair(o, 0xEADFC6, [10, 9, 8, 6, 5, 4, 3, 2, 2, 3, 4, 5, 6, 8, 9, 10], 16, 16, tips=(0xC9B48C, 12), back_body=18, front_body=14); choker(o, INK, ring=STEEL); earrings(o, STEEL, 3)


def o_silver(o):                                                           # серебро с выбритым виском, чёрная рубашка, белый галстук
    suit(o, VELVET, SATIN, INK, deep=14, tails=True, buttons=STEEL, cuff=INK); trousers(o, VELVET, 20, gloss=.5); boots(o, INK, 17, lace=None, plat=2); tie(o, SNOW, 13)
    hair(o, 0xD6D4DE, [3, 3, 4, 5, 6, 7, 8, 9, 9, 10, 10, 11, 11, 12, 12, 12], lambda x, s: 4 if s > 0 else 12, 10, tips=(0x9A98B0, 8), part_x=-4, lock=2); ears(o, STEEL)


# ================================================================= оперные певцы
def s_rose(o):                                                             # алое платье, золотое кружево
    gown(o, 0xB8303E, trim=GOLD, glitter=0xF2C46A, sash=0x7E1E30, neck=6); straps(o, 0xB8303E); shoulders(o, 0xB8303E, 6, trim=GOLD); gloves(o, 0x8E2230, 11, 24); corset(o, 0x8E2230, lace=GOLD, y0=7)
    hair(o, 0x6E2C2A, [8, 7, 6, 5, 4, 3, 3, 2, 2, 3, 3, 4, 5, 6, 7, 8], 11, 11, tips=(0x9A443A, 8)); bun(o, 0x6E2C2A, 8, 3, pin=GOLD); low_hair(o, 0x9A443A, 0, 8); pearls(o, GOLD, 2); earrings(o, GOLD, 4)
    h = Part(o, "hat")
    for x in range(18, 30): h.dot(x, 1, GOLD, 210); h.dot(x, 0, GOLD, 226) if x % 3 == 0 else None


def s_baron(o):                                                            # фрак с красной лентой и орденом
    suit(o, VELVET, 0x8A2A3C, SNOW, deep=14, tails=True, buttons=GOLD); trousers(o, VELVET, 20, lace=GOLD); shoes(o, INK); cravat(o, SNOW, pin=GOLD)
    p = Part(o, "coat")
    for y in range(2, 21):                                                 # лента через плечо
        x = 22 - int(y * .68)
        for k in range(3): p.dot(x + k, y, RED, 176 - 30 * (k == 2))
        x = p.B[0] + 2 + int(y * .68)
        for k in range(3): p.dot(x + k, y, RED, 160 - 30 * (k == 0))
    for x, y in ((20, 10), (19, 11), (20, 11), (21, 11), (20, 12)): p.dot(x, y, GOLD, 224)
    hair(o, 0x35303A, [5, 4, 3, 3, 3, 3, 4, 5, 5, 4, 3, 3, 3, 4, 5, 5], 10, 12, tips=(0x54485A, 9), back_body=3); beard(o, 0x35303A); mustache(o, 0x35303A)


def s_night(o):                                                            # ночное небо: синий бархат, золотые звёзды
    gown(o, 0x35508E, trim=GOLD, glitter=0xF2D47A, sash=GOLD, neck=6); straps(o, 0x35508E); gloves(o, 0x2A3E70, 11, 24)
    hair(o, 0x352C38, [14, 11, 8, 6, 4, 3, 2, 2, 2, 2, 3, 4, 6, 8, 11, 14], 16, 16, tips=(0x6A4A5A, 13), back_body=20, front_body=14); pearls(o, GOLD, 2); earrings(o, GOLD, 5)
    h = Part(o, "hat")
    for x in range(64): h.dot(x, 3, GOLD, 200 if x % 2 else 140)
    for x, y in ((23, 1), (24, 1), (22, 2), (23, 2), (24, 2), (25, 2), (23, 4), (24, 4)): h.dot(x, y, GOLD, 226)


def s_dandy(o):                                                            # бархатный смокинг, белый шарф, седина
    suit(o, 0x8A2A3C, INK, SNOW, deep=15, buttons=GOLD, square=SNOW, gloss=.9); trousers(o, VELVET, 20); shoes(o, INK); bow_tie(o, INK)
    p = Part(o, "coat")
    for x0 in (p.F[0] + 1, p.F[1] - 4):
        for y in range(0, 19):
            for i in range(3): p.dot(x0 + i, y, SNOW, 206 - 40 * (i == 2) - 60 * (y > 16 and i % 2) - 20 * (y in (14, 15)))
    for x in range(*p.B):
        for y in range(3): p.dot(x, y, SNOW, 200 - 30 * y)
    hair(o, 0xD2CED4, [4, 3, 3, 3, 4, 5, 6, 7, 7, 7, 6, 6, 5, 5, 6, 6], 9, 10, part_x=-3, tips=(0xEFECF0, 7)); mustache(o, 0xC4C0C6)


WHO = [  # имя, кожа, глаза, брови, разрез, цвет бровей, наряд, грим
    ("rock0", WARM, 0x848EA0, "thick", "sharp", 0x35313C, greaser, dict(liner=False)),
    ("rock1", FAIR, 0x509C9C, "thin", "sleepy", 0xA88A5A, grunge_girl, dict(lip=0x8E3A4A)),
    ("rock2", FAIR, 0x6896C4, "flat", "sharp", 0x7E9CB4, shibuya_boy, dict(ring=STEEL, patch=0xE8C49A)),
    ("rock3", DEEP, 0xA87042, "thick", "calm", 0x3A2C30, funk_man, dict(liner=False)),
    ("rock4", FAIR, 0xC4504E, "thin", "star", 0xC07A5E, sailor_girl, dict(star=RED, lip=0xC84A5A)),
    ("rock5", WARM, 0x6896C4, "thick", "old", 0xB6B2BA, veteran, dict(liner=False)),
    ("rock6", FAIR, 0x68966C, "thin", "lash", 0x35313C, mod_girl, dict(lip=0xB8303E)),
    ("rock7", 0xA87252, 0xA87042, "flat", "calm", 0x3A2C30, skater, dict(liner=False)),
    ("fan0", TAN, 0xA87042, "thin", "lash", 0xA87844, gyaru, dict(lip=0xD86A7E)),
    ("fan1", WARM, 0x68966C, "thick", "calm", 0x684838, skate_kid, dict(liner=False, patch=0xE8C49A)),
    ("fan2", FAIR, 0x6896C4, "thin", "round", 0xB0622E, patch_girl, dict(lip=0xC8685E)),
    ("fan3", FAIR, 0x8A7A5A, "flat", "sleepy", 0x8A7C66, indie_girl, dict(liner=False)),
    ("fan4", 0xC28E6A, 0xD6964A, "thin", "lash", 0x3A2A2C, boho_girl, dict(lip=0xA8504A)),
    ("fan5", BROWN_, 0xA87042, "thick", "sharp", 0x3A2C30, hardcore_kid, dict(liner=False, ring=STEEL)),
    ("fan6", FAIR, 0x8C74BA, "thin", "star", 0x5E4470, lolita, dict(lip=0x9A3050)),
    ("fan7", WARM, 0x6896C4, "thick", "old", 0xB6B2BA, old_punk, dict(liner=False)),
    ("fan8", FAIR, 0xE0709A, "thin", "round", 0x6AA890, sukajan_girl, dict(star=LEMON, lip=0xD86A8E)),
    ("fan9", DEEP, 0xA87042, "thick", "soft", 0x3A2C30, rude_boy, dict(liner=False)),
    ("fan10", FAIR, 0x68966C, "high", "calm", 0xB0A8B4, rock_lady, dict(lip=0xB84A5E)),
    ("fan11", WARM, 0x6896C4, "flat", "sleepy", 0x35313C, scene_kid, dict(ring=STEEL)),
    ("orch0", FAIR, 0x509C9C, "thin", "lash", 0x684838, o_lace, dict(lip=0x9A3A4A)),
    ("orch1", WARM, 0x6896C4, "thick", "calm", 0x7A4E34, o_tails, dict(liner=False)),
    ("orch2", TAN, 0xA87042, "thin", "soft", 0x35313C, o_vest, dict(lip=0x8E3A4A)),
    ("orch3", FAIR, 0x848EA0, "thick", "old", 0xBAB6BC, o_maestro, dict(liner=False)),
    ("orch4", DEEP, 0xD6964A, "thin", "lash", 0x2E2830, o_diva, dict(lip=0x8E2E3E)),
    ("orch5", 0xC28E6A, 0xD6964A, "flat", "sharp", 0x2E2830, o_prince, dict()),
    ("orch6", FAIR, 0x68966C, "thin", "star", 0xA85E34, o_collar, dict(lip=0xB84E4A)),
    ("orch7", BROWN_, 0xA87042, "thick", "sleepy", 0x3A2C30, o_noir, dict(liner=False)),
    ("orch8", FAIR, 0x6896C4, "thin", "calm", 0xB8A272, o_sheer, dict(lip=0xA83A4E)),
    ("orch9", FAIR, 0x8C74BA, "flat", "sleepy", 0x9A98A8, o_silver, dict(ring=STEEL)),
    ("star0", FAIR, 0x68966C, "thin", "star", 0x6E2C2A, s_rose, dict(lip=0xB8202E)),
    ("star1", WARM, 0x6896C4, "thick", "sharp", 0x35303A, s_baron, dict(liner=False)),
    ("star2", BROWN_, 0xA87042, "thin", "lash", 0x2E2830, s_night, dict(lip=0x8E2E3E)),
    ("star3", FAIR, 0x509C9C, "thick", "calm", 0xA8A4AE, s_dandy, dict(liner=False))]
if __name__ == "__main__":
    for w in WHO:
        wear = w[6]
        person(*w[:6], lambda o: (wear(o), rim(o)), **w[7])
        if not w[0].startswith("fan"): S.sing(w[0])
    print(len(WHO), "человек")
