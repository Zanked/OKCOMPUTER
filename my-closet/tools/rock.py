"""Рок-наряды: восемь образов, у каждого голова, верх и низ. python3 rock.py — собрать и положить в общую картинку."""
import numpy as np
from paint import Strip, cloth, tartan, leopard, shade, rgb, noise, tones
from build import Part, flat, rot, both

INK, STEEL, SILVER, GOLD, BRASS = rgb('1C1A24'), rgb('8E93A2'), rgb('D5D9E2'), rgb('E8B94E'), rgb('B98529')
BONE_, WHITE, RED, SKIN = rgb('E9E0CC'), rgb('F2ECE0'), rgb('B3262E'), rgb('F0C8A8')
SKULL = ['.www.w.', 'wwwwwww', 'wkkwkkw', 'wkkwkkw', 'wwwkwww', '.wwwww.', '.w.w.w.']
FONT = dict(N=['x...x', 'xx..x', 'xx..x', 'x.x.x', 'x.x.x', 'x..xx', 'x..xx', 'x...x', 'x...x'], O=['.xxx.'] + ['x...x'] * 7 + ['.xxx.'], I=['x'] * 9,
            S=['.xxxx', 'x....', 'x....', 'x....', '.xxx.', '....x', '....x', '....x', 'xxxx.'], E=['xxxxx', 'x....', 'x....', 'x....', 'xxxx.', 'x....', 'x....', 'x....', 'xxxxx'])
KANA = ['.....x...|....x...|.xxxxx.x.x', '.....x...|...xx...|.....x.x.x', '....x....|..xx.x..|....x.....', '....x....|.x...x..|...x......', '...x.....|.....x..|..xxx.....', '..x......|.....x..|.x...x....', 'xx.......|.....x..|x.....x...']


def body_strip():
    return Strip(18, 20, 54)


def body(st, half=4.5, deep=2.5, low=-13.2, caps=None):
    p = Part()
    return p.shell(st, (.28, half, deep), (low, half, deep), low, caps=caps or (shade(st.a[1, 50, :3], .15), shade(st.a[-2, 50, :3], -.5)))


def arm_strip(h=47):
    return Strip(10, 21, h)


def arm(st, low=-9.6, deep=2.62, caps=None, out=3.45):
    """Левая рука: сустав у плеча, наружу +x."""
    p = Part()
    m, a = (out - 1.4) / 2, (out + 1.4) / 2
    return p.shell(st, (2.12, a, deep), (low, a, deep), low, x=m, caps=caps or (shade(st.a[1, 30, :3], .2), shade(st.a[-2, 30, :3], -.5)))


def leg_strip(h=45):
    return Strip(9, 18, h)


def leg(st, low=-10.9, half=2.25):
    p = Part()
    return p.shell(st, (.3, half, half), (low, half, half), low, caps=(None, shade(st.a[-2, 30, :3], -.5)))


def belt(c, seed, weave='leather', half=4.25, buckle=None, studs=None, loops=None):
    st = Strip(17, 18, 9)
    cloth(st, c, seed, weave, .25)
    st.rect('all', 0, 8, st.w, 9, shade(c, -.5), .6)
    if loops is not None:
        for x in range(4, st.w, 13):
            st.rect('all', x, 0, x + 2, 9, loops)
    if studs is not None:
        for x in range(1, st.w, 4):
            st.put('all', [x], [3], studs)
            st.put('all', [x], [4], shade(studs, -.5))
    if buckle is not None:
        st.rect('front', 13, 1, 21, 8, shade(buckle, -.2))
        st.rect('front', 14, 2, 20, 7, shade(c, -.6))
        st.rect('front', 14, 4, 20, 5, buckle)
    p = Part()
    return p.shell(st, (-10.1, half, 2.25), (-12.3, half, 2.25), -12.3, caps=(shade(c, -.3), shade(c, -.5)))


def boot(p, c, seed, high=-8.0, sole=None, toe=3.3, weave='leather', lace=None, plat=0.0, half=2.5, draw=None):
    """Ботинок: голенище и носок вперёд."""
    sole = rgb('15131A') if sole is None else sole
    st = Strip(10, 20, max(4, round((high + 10.2) * 4)))
    cloth(st, c, seed, weave, .35)
    st.rect('all', 0, 0, st.w, 1, shade(c, .25))
    st.rect('all', 0, 1, st.w, 2, shade(c, -.45))
    if lace is not None:
        for y in range(3, st.h, 2):
            st.rect('front', 7, y, 13, y + 1, shade(c, -.6))
            st.put('front', [7, 12], [y, y], lace)
            st.put('front', [9, 10], [y, y], shade(lace, -.25))
    if draw:
        draw(st)
    top = -10.15 + plat
    p.shell(st, (high, half, half), (top, half, half), top, caps=(shade(c, -.55), None))
    f = Strip(10, 22, 8)
    cloth(f, c, seed + 1, weave, .25)
    f.rect('all', 0, 6, f.w, 8, sole)
    f.rect('all', 0, 5, f.w, 6, shade(c, -.5))
    f.rect('front', 4, 1, 16, 2, shade(c, .35), .7)
    if lace is not None:
        f.rect('front', 8, 0, 12, 1, lace, .8)
    low = -12.06
    s = half + .03
    if plat:
        g = Strip(10, 22, max(3, round(plat * 4) + 2))
        g.fill(sole)
        for y in range(0, g.h, 2):
            g.rect('all', 0, y, g.w, y + 1, shade(sole, .18))
        p.shell(f, (top, s, s), (low + plat, s, s, toe), low + plat, caps=(shade(c, .1), None))
        p.shell(g, (low + plat, s + .12, s + .12, toe + .15), (low, s + .05, s + .05, toe + .05), low, caps=(shade(sole, .2), shade(sole, -.5)))
    else:
        p.shell(f, (top, s, s), (low, s, s, toe), low, caps=(shade(c, .1), shade(sole, -.4)))
    return p


def zipper(st, x, y0, y1, c=SILVER):
    for y in range(y0, y1):
        st.put('front', [x - 1, x + 2], [y, y], INK, .55)
        st.put('front', [x, x + 1], [y, y], [c, shade(c, -.45)] if y % 2 else [shade(c, -.45), c])


def stitch(st, face, x0, y0, x1, y1, c):
    st.line(face, x0, y0, x1, y1, c, .8, step=2)


def patch(st, face, x, y, w, h, c, edge):
    st.rect(face, x, y, x + w, y + h, c)
    st.tint(face, x, y + h, x + w, y + h + 1, -.45)
    for i in range(w):
        if i % 2 == 0:
            st.put(face, [x + i, x + i], [y, y + h - 1], edge)
    for j in range(h):
        if j % 2 == 0:
            st.put(face, [x, x + w - 1], [y + j, y + j], edge)


def word(st, face, x, y, text, c, drip=None, seed=1):
    """Надпись кистью: неровный край и потёки."""
    r = np.random.default_rng(seed)
    for ch in text:
        g, top = FONT[ch], int(r.integers(-1, 2))
        for j, row in enumerate(g):
            for i, v in enumerate(row):
                if v == 'x':
                    X, Y = x + i, y + j * 2 + top
                    for d in (0, 1):
                        st.put(face, [X], [Y + d], c if r.random() > .14 else shade(c, -.25))
                    if drip and j == len(g) - 1 and r.random() < .4:
                        st.rect(face, X, Y + 2, X + 1, Y + 2 + int(r.integers(2, 6)), c)
        x += len(g[0]) + 1


# ==================================================================== 1. Noise: панк
def riot():
    BLACK, PINK = rgb('2A2733'), rgb('E8447F')
    TART = lambda w, h: tartan(w, h, rgb('A8222C'), [(2, 4, rgb('231A28'), .72), (6, 1, rgb('E9D9B0'), .8), (10, 2, rgb('5C1420'), .7), (0, 1, rgb('D8D2C8'), .55)], 14)
    o = {}
    # ирокез: шесть перьев, к корням темнее
    p = Part()
    for i, (z, hi, lean) in enumerate([(3.3, 2.9, 20), (2.0, 4.1, 11), (.6, 4.8, 3), (-.8, 4.7, -6), (-2.2, 3.9, -16), (-3.5, 2.8, -28)]):
        im = np.zeros((20, 8, 4))
        im[..., 3] = 255
        g = np.linspace(1, 0, 20)[:, None] ** .9
        c = PINK * g[..., None] + rgb('45163F') * (1 - g[..., None])
        t = (np.arange(8)[None] % 3 == 1) * .22 - (np.arange(8)[None] % 3 == 2) * .2 + (np.random.default_rng(i).random((20, 8)) - .5) * .15
        im[..., :3] = shade(np.broadcast_to(c, (20, 8, 3)), t)
        t = rot('x', lean, (0, 8, z))
        w, d = .62, 1.0
        b = [(-w, 7.9, z - d), (w, 7.9, z - d), (w, 7.9, z + d), (-w, 7.9, z + d)]
        a = [(-.16, 8 + hi, z - .3), (.16, 8 + hi, z - .3), (.16, 8 + hi, z + .3), (-.16, 8 + hi, z + .3)]
        b, a = [t(np.array(v, float)) for v in b], [t(np.array(v, float)) for v in a]
        for q in range(4):
            r = (q + 1) % 4
            p.quad([b[r], b[q], a[q], a[r]], im)
        p.quad([a[3], a[2], a[1], a[0]], flat(shade(PINK, .35)))
    p.box((-.95, 7.85, -4.6), (.95, 8.35, 4.3), rgb('3A1536'))
    o['head'] = p
    # кожаный жилет: шипы на плечах, сзади краской NOISE
    st = body_strip()
    cloth(st, BLACK, 11, 'leather')
    st.rect('front', 13, 0, 23, 54, rgb('E6E0D6'))
    st.tint('front', 13, 0, 14, 54, -.5); st.tint('front', 22, 0, 23, 54, -.5)
    for y in range(3, 54, 7):
        st.rect('front', 14, y, 22, y + 3, RED)
        st.tint('front', 14, y + 2, 22, y + 3, -.2)
    st.rect('front', 15, 0, 21, 2, SKIN)
    for x0, x1, s in ((12, 7, 1), (23, 28, -1)):                # отвороты
        for y in range(14):
            a, b = sorted((x0, round(x0 + (x1 - x0) * min(1, y / 9 if y < 9 else (14 - y) / 5))))
            st.rect('front', a, y, b + 1, y + 1, shade(BLACK, .16))
        st.line('front', x1, 9, x0, 14, shade(BLACK, -.7))
    for x, y in ((8, 8), (10, 4), (27, 8), (25, 4)):
        st.put('front', [x], [y], SILVER)
    for y in range(17, 50, 4):                                  # булавки держат полы
        if y % 8 == 1:
            st.line('front', 11, y, 24, y + 1, STEEL); st.put('front', [11, 24], [y, y + 1], SILVER); st.line('front', 11, y + 1, 24, y + 2, INK, .5)
    st.art('front', 3, 17, SKULL, dict(w=BONE_, k=INK))
    patch(st, 'front', 26, 18, 7, 7, PINK, WHITE); st.line('front', 28, 20, 31, 23, INK); st.line('front', 31, 20, 28, 23, INK)
    st.rect('all', 0, 48, st.w, 54, shade(BLACK, -.25))
    for x in range(1, st.w, 4):
        st.put('all', [x, x], [50, 51], [SILVER, STEEL])
    st.rect('front', 13, 48, 23, 54, rgb('CFC8BC'))
    word(st, 'back', 5, 10, 'NOISE', WHITE, True, 5)
    for j, row in enumerate(KANA):                              # то же по-японски
        for i, ch in enumerate(row.replace('|', '')):
            if ch == 'x':
                st.put('back', [5 + i, 5 + i], [36 + j, 37 + j], PINK if j % 7 else shade(PINK, .2))
    o['body'] = body(st, caps=(shade(BLACK, .1), shade(BLACK, -.5)))
    # рукава: рваная полоска, сетка, напульсник с шипами
    st = arm_strip()
    c = np.zeros((47, st.w, 3))
    for y in range(47):
        c[y] = rgb('B02A32') if (y // 5) % 2 else rgb('26222E')
    cloth(st, c, 21, 'knit', .45)
    st.rect('all', 0, 0, st.w, 9, 0); cloth_part = Strip(10, 21, 47); cloth(cloth_part, BLACK, 23, 'leather', .3); st.a[:9] = cloth_part.a[:9]
    st.rect('all', 0, 8, st.w, 9, shade(BLACK, -.6))
    r = np.random.default_rng(3)
    for x, y, w in ((32, 20, 8), (60, 26, 7), (12, 30, 6), (44, 14, 5)):
        for k in range(3):
            st.rect('all', x + k, y + k * 2, x + w - k, y + k * 2 + 1, SKIN); st.rect('all', x + k, y + k * 2 + 1, x + w - k, y + k * 2 + 2, shade(SKIN, -.5))
    p = arm(st, caps=(shade(BLACK, .1), None))
    w = Strip(11, 22, 9)
    cloth(w, BLACK, 24, 'leather', .2)
    w.rect('all', 0, 0, w.w, 1, shade(BLACK, .3)); w.rect('all', 0, 8, w.w, 9, shade(BLACK, -.6))
    for x in range(2, w.w, 5):
        w.rect('all', x, 3, x + 2, 5, SILVER); w.put('all', [x + 1, x], [5, 5], STEEL)
    p.shell(w, (-7.2, 2.58, 2.80), (-9.4, 2.58, 2.80), -9.4, x=1.02, caps=(shade(BLACK, -.3), shade(BLACK, -.6)))
    for z in (-1.3, 0, 1.3):
        p.spike((2.9, 2.1, z), (.55, 1, 0), .42, 1.5, STEEL)
        p.spike((1.3, 2.1, z), (.12, 1, 0), .42, 1.3, SILVER)
    o['larm'] = p
    o['rarm'] = p.mirror()
    # клетчатые штаны со стропами и цепью
    b = belt(BLACK, 31, studs=SILVER, buckle=SILVER)
    k = Strip(17, 18, 14)
    k.a[..., 3] = 0                                            # цепь висит дугой
    for i in range(24):
        x, y = i, round(2 + 9 * (1 - ((i - 11.5) / 11.5) ** 2))
        k.put('right', [x - 3], [y], SILVER if i % 2 else STEEL); k.put('right', [x - 3], [y + 1], INK, .8)
    k.put('front', [33, 32, 31, 30], [3, 5, 7, 8], [SILVER, STEEL, SILVER, STEEL])
    b.shell(k, (-10.9, 4.72, 2.98), (-14.4, 4.72, 2.98), -14.4)
    o['hips'] = b
    for side, s in (('lleg', 1), ('rleg', 2)):
        st = leg_strip()
        cloth(st, TART(st.w, st.h), 32 + s, 'cotton', .45)
        for y in (12, 27):
            st.rect('all', 0, y, st.w, y + 2, INK)
            st.rect('all', 0, y + 2, st.w, y + 3, shade(rgb('7E1A22'), -.5))
            st.rect('front', 12 if s == 1 else 3, y - 1, 15 if s == 1 else 6, y + 3, STEEL); st.put('front', [13 if s == 1 else 4] * 2, [y, y + 1], INK)
        if s == 1:
            patch(st, 'front', 4, 17, 8, 7, rgb('3C6E8E'), BONE_)
        st.line('back', 9, 0, 9, 44, INK, .35)
        p = leg(st)
        o[side] = boot(p, rgb('26222B'), 40 + s, -6.9, lace=rgb('E0525E'), plat=.5, toe=3.35)
    return o


# ==================================================================== 2. «Роза»: токийский вокал
def rose():
    BLACK, ROSE, LACE = rgb('25202B'), rgb('A31D32'), rgb('EFE6DA')
    TART = lambda w, h, s=14: tartan(w, h, rgb('B02636'), [(1, 3, rgb('2A1522'), .7), (5, 1, rgb('F0DFB8'), .75), (9, 3, rgb('6B1526'), .65), (13, 1, rgb('2A1522'), .6)], s)
    o = {}
    # маленькая корона набок
    p = Part()
    turn = both(rot('z', -13, (0, 8, 0)), lambda q: q + np.array([1.5, .15, .4]))
    c = Strip(9, 18, 11)
    cloth(c, GOLD, 51, 'vinyl', .25)
    for x in range(c.w):
        up = abs((x % 9) - 4.5)
        cut_ = int(min(6, up * 1.5))
        if cut_:
            c.cut('all', np.full(cut_, x), np.arange(cut_))
    c.rect('all', 0, 9, c.w, 11, shade(GOLD, -.3))
    for x in range(4, c.w, 9):
        c.put('all', [x, x + 1, x, x + 1], [7, 7, 8, 8], [rgb('F2647A'), rgb('C42440'), rgb('C42440'), rgb('7E1228')]); c.put('all', [x], [0], WHITE)
    p.shell(c, (11.1, 2.5, 2.5), (8.35, 2.15, 2.15), 8.35, turn=turn)
    inn = Strip(9, 18, 11); inn.a[:] = c.a; inn.a[..., :3] = shade(c.a[..., :3], np.full(c.a.shape[:2], -.5))
    q = Part(); q.shell(inn, (11.1, 2.4, 2.4), (8.35, 2.05, 2.05), 8.35, turn=turn)
    p.q += [(a[[1, 0, 3, 2]], g, t[[1, 0, 3, 2]]) for a, g, t in q.q]
    p.quad([turn(np.array(v, float)) for v in ((-2.1, 8.55, 2.1), (2.1, 8.55, 2.1), (2.1, 8.55, -2.1), (-2.1, 8.55, -2.1))], flat(rgb('7A1226')))
    o['head'] = p
    # чёрный жакет в талию, кружевная рубашка, красный бант
    st = body_strip()
    cloth(st, BLACK, 61, 'cotton')
    for y in range(40):
        w = 4 if y > 30 else 7 - y // 9
        st.rect('front', 18 - w, y, 18 + w, y + 1, LACE)
        st.put('front', [18 - w, 17 + w], [y, y], shade(BLACK, -.6))
    for y in range(3, 38, 4):                                   # жабо волнами
        st.tint('front', 12, y + 2, 24, y + 3, -.38); st.tint('front', 12, y, 24, y + 1, .3)
        st.put('front', range(13 + (y // 4) % 2, 24, 2), [y + 2] * len(range(13 + (y // 4) % 2, 24, 2)), shade(LACE, -.25))
    for f in ('front', 'back'):
        st.line(f, 7, 0, 10, 34, shade(BLACK, -.75)); st.line(f, 28, 0, 25, 34, shade(BLACK, -.75))
    for y in (24, 30, 36, 42):
        st.put('front', [9, 9, 26, 26], [y, y + 1, y, y + 1], [GOLD, BRASS, GOLD, BRASS])
        st.line('front', 10, y, 13, y, GOLD); st.line('front', 22, y, 25, y, GOLD)
    for y in range(40, 54):
        d = (y - 40) // 2
        st.rect('front', 17 - d, y, 19 + d, y + 1, rgb('7C1628')); st.put('front', [16 - d, 19 + d], [y, y], GOLD)
    st.rect('all', 0, 52, st.w, 54, ROSE); st.rect('all', 0, 51, st.w, 52, GOLD, .9)
    for k in range(7):                                          # шнуровка на спине
        y = 14 + k * 4
        st.line('back', 13, y, 22, y + 3, ROSE); st.line('back', 22, y, 13, y + 3, ROSE); st.put('back', [12, 23], [y, y], GOLD)
    st.art('front', 4, 9, ['.rr.r.', 'rRrrRr', 'rrRRrr', '.rrRr.', '..rr..', '.g.g..', '..gg..'], dict(r=rgb('D23A4E'), R=rgb('7C1628'), g=rgb('4E7A46')))
    p = body(st)
    col = Strip(14, 12, 7)
    cloth(col, LACE, 62, 'cotton', .3)
    for x in range(0, col.w, 4):
        col.cut('all', [x, x + 1], [6, 6]); col.put('all', [x + 2], [4], shade(LACE, -.35)); col.put('all', [x + 3], [0], shade(LACE, .5))
    p.shell(col, (1.0, 3.6, 2.75), (-.75, 4.35, 2.98), -.75, caps=(shade(LACE, -.25), None))
    for s in (1, -1):                                           # бант
        t = rot('z', -14 * s, (0, -1.6, 0))
        p.box((min(.5 * s, 2.5 * s), -2.3, 2.95), (max(.5 * s, 2.5 * s), -.9, 3.45), dict(all=ROSE, front=bow(ROSE, s)), turn=t)
        p.box((min(.15 * s, 1.1 * s), -4.3, 2.9), (max(.15 * s, 1.1 * s), -1.9, 3.2), shade(ROSE, -.2), turn=rot('z', 10 * s, (0, -1.9, 0)))
    p.box((-.55, -2.15, 2.95), (.55, -1.05, 3.65), shade(ROSE, -.3))
    o['body'] = p
    st = arm_strip()
    cloth(st, BLACK, 63, 'cotton')
    st.rect('all', 0, 8, st.w, 9, shade(BLACK, -.6)); st.tint('all', 0, 0, st.w, 8, .07)
    st.rect('all', 0, 32, st.w, 33, GOLD); st.rect('all', 0, 33, st.w, 47, ROSE); cl = Strip(10, 21, 47); cloth(cl, TART(cl.w, 47), 64, 'cotton', .3); st.a[33:] = cl.a[33:]
    st.rect('all', 0, 33, st.w, 34, shade(ROSE, -.6))
    for y in (16, 22, 28):
        st.put('right', [10, 10], [y, y + 1], [GOLD, BRASS])
    p = arm(st)
    fr = Strip(11, 22, 8)
    cloth(fr, LACE, 65, 'cotton', .35)
    for x in range(0, fr.w, 4):
        fr.cut('all', [x, x + 1], [7, 7]); fr.cut('all', [x], [6]); fr.put('all', [x + 2], [4], shade(LACE, -.4))
    fr.rect('all', 0, 0, fr.w, 1, shade(LACE, -.4))
    p.shell(fr, (-9.0, 2.5, 2.75), (-11.0, 2.95, 3.2), -11, x=1.02)
    o['larm'], o['rarm'] = p, p.mirror()
    o['hips'] = belt(BLACK, 66, 'cotton', buckle=None)
    for side, s in (('lleg', 1), ('rleg', -1)):
        st = leg_strip()
        cloth(st, rgb('E9C4A8'), 67, 'cotton', .0)
        st.a[..., :3] = SKIN + (st.a[..., :3] - rgb('E9C4A8')) * .5
        low = Strip(9, 18, 45); cloth(low, rgb('2B2532'), 68, 'rib', .35); st.a[19:] = low.a[19:]
        st.rect('all', 0, 18, st.w, 21, rgb('3A3342')); st.rect('all', 0, 21, st.w, 22, ROSE); st.put('all', range(0, st.w, 3), [17] * len(range(0, st.w, 3)), rgb('3A3342'))
        st.rect('front', 8, 9, 10, 18, INK, .9)
        p = leg(st, half=2.22)
        boot(p, rgb('2A1F2A'), 69, -7.4, lace=GOLD, plat=.9, toe=3.3, sole=rgb('3A2A30'))
        skirt(p, s, TART, 70, hem=BLACK, lace=rgb('F3ECE2'), long=-5.4, wide=3.75)
        o[side] = p
    return o


def bow(c, s):
    """Крыло банта: складки к узлу."""
    im = np.zeros((6, 8, 4)); im[..., 3] = 255
    t = np.zeros((6, 8)); t[0] = .25; t[-1] = -.35
    for x in range(8):
        k = x if s > 0 else 7 - x
        if k < 3:
            t[2 + (k == 0), x] = -.4; t[3 - (k == 0), x] = -.4
    im[..., :3] = shade(np.broadcast_to(c, (6, 8, 3)), t)
    return im


def skirt(p, s, cover, seed, hem=None, lace=None, long=-5.6, wide=3.55, pleats=4, top=2.42):
    """Половина юбки на своей ноге: складки, кайма, кружево."""
    n = round((.95 - long) * 4)
    st = Strip(12, 28, n)
    cloth(st, cover(st.w, n) if callable(cover) else cover, seed, 'cotton', .2)
    for x in range(0, st.w, pleats * 2):
        st.tint('all', x, 3, x + 1, n, -.42); st.tint('all', x + 1, 3, x + 2, n, -.2); st.tint('all', x + 4, 3, x + 6, n, .12)
    st.tint('all', 0, 0, st.w, 3, -.25)
    if hem is not None:
        st.rect('all', 0, n - 3, st.w, n, hem); st.tint('all', 0, n - 3, st.w, n - 2, .25)
    inn, out = (-2.37, 3.6) if s > 0 else (-3.6, 2.37)
    it, ot = (-2.37, 2.47) if s > 0 else (-2.47, 2.37)
    more = top - 2.42                                          # верхняя юбка поверх нижней шире и с боков
    out, ot = (out + more * 1.5, ot + more) if s > 0 else (out, ot)
    inn, it = (inn, it) if s > 0 else (inn - more * 1.5, it - more)
    f = lambda a, b: ((a + b) / 2, (b - a) / 2)
    m0, h0 = f(it, ot); m1, h1 = f(inn, out)

    def sh(strip, y0, y1, grow=0.0, caps=None):
        k0, k1 = [(.95 - y) / (.95 - long) for y in (y0, y1)]
        R = []
        for y, k in ((y0, k0), (y1, k1)):
            a, b = it + (inn - it) * k, ot + (out - ot) * k
            if s > 0: b += grow
            else: a -= grow
            R.append((y, a, b, top + (wide - top) * k + grow))
        q = []
        for y, a, b, z in R:
            m = (a + b) / 2
            q.append([(m, y, -z), (a, y, -z), (a, y, z), (b, y, z), (b, y, -z), (m, y, -z)])
        cuts = [0, strip.half, strip.half + strip.side, 3 * strip.half + strip.side, 3 * strip.half + 2 * strip.side, strip.w]
        for i in range(5):
            p.quad([q[1][i], q[1][i + 1], q[0][i + 1], q[0][i]], strip.a, [(cuts[i], strip.h), (cuts[i + 1], strip.h), (cuts[i + 1], 0), (cuts[i], 0)])
        if caps is not None:
            p.quad([q[0][1], q[0][2], q[0][3], q[0][4]], flat(caps)); 
            p.quad([q[1][4], q[1][3], q[1][2], q[1][1]], flat(shade(caps, -.5)))
    base = st.a[2, 40, :3]
    sh(st, .95, long, 0, base)
    if lace is not None:
        l = Strip(12, 28, 6)
        cloth(l, lace, seed + 1, 'cotton', .2)
        for x in range(0, l.w, 4):
            l.cut('all', [x, x + 1], [5, 5]); l.cut('all', [x], [4]); l.put('all', [x + 2], [3], shade(lace, -.4)); l.put('all', [x + 1], [1], shade(lace, -.3))
        sh(l, long + .55, long - .95, .14)


# ==================================================================== 3. «Кукла»: кружево и розовое
def doll():
    PINK, WHITE_, CREAM, BERRY = rgb('F0A9BC'), rgb('FAF3EE'), rgb('F4E4D8'), rgb('D2668A')
    o = {}
    p = Part()
    b = Strip(18, 36, 8)                                        # кружевной ободок от уха до уха
    im = np.zeros((7, 38, 4)); im[..., 3] = 255
    im[..., :3] = shade(np.broadcast_to(WHITE_, (7, 38, 3)), tones(38, 7, 81, .3))
    for x in range(0, 38, 4):
        im[0, x:x + 2, 3] = 0; im[6, x:x + 2, 3] = 0; im[1, x + 2 if x < 36 else x, :3] = shade(WHITE_, -.3)
    im[3, :, :3] = PINK; im[3, ::3, :3] = BERRY
    side = im[:, :30]
    for z0, z1, up in ((-.1, 1.7, 0),):
        p.quad([(-4.75, 8.72, z1), (4.75, 8.72, z1), (4.75, 8.72, z0), (-4.75, 8.72, z0)], im)
        p.quad([(-4.75, 8.5, z1), (4.75, 8.5, z1), (4.75, 8.72, z1), (-4.75, 8.72, z1)], flat(shade(WHITE_, -.15)))
        p.quad([(4.75, 8.5, z0), (-4.75, 8.5, z0), (-4.75, 8.72, z0), (4.75, 8.72, z0)], flat(shade(WHITE_, -.15)))
        p.quad([(4.75, 2.0, z1), (4.75, 2.0, z0), (4.75, 8.72, z0), (4.75, 8.72, z1)], np.rot90(side, 1))
        p.quad([(-4.75, 2.0, z0), (-4.75, 2.0, z1), (-4.75, 8.72, z1), (-4.75, 8.72, z0)], np.rot90(side, 1))
        for x in (1, -1):
            p.quad([(4.63 * x, 2, z0 if x > 0 else z1), (4.63 * x, 2, z1 if x > 0 else z0), (4.63 * x, 8.6, z1 if x > 0 else z0), (4.63 * x, 8.6, z0 if x > 0 else z1)], flat(shade(WHITE_, -.3)))
            e = [(4.63 * x, 2, z1), (4.75 * x, 2, z1), (4.75 * x, 8.6, z1), (4.63 * x, 8.6, z1)]
            p.quad(e if x > 0 else e[::-1], flat(WHITE_))
            e = [(4.75 * x, 2, z0), (4.63 * x, 2, z0), (4.63 * x, 8.6, z0), (4.75 * x, 8.6, z0)]
            p.quad(e if x > 0 else e[::-1], flat(WHITE_))
    for s in (1, -1):                                           # два банта
        c = (3.5 * s, 9.0, .8)
        for d in (1, -1):
            t = both(rot('z', 16 * d * 1, c), rot('z', -24 * s, c))
            lo, hi = sorted((c[0] + .35 * d, c[0] + 2.5 * d))
            p.box((lo, 8.35, .1), (hi, 9.85, 1.5), dict(all=PINK, front=bow(PINK, d), back=bow(shade(PINK, -.1), -d)), turn=t)
        p.box((c[0] - .5, 8.5, 0), (c[0] + .5, 9.6, 1.75), BERRY, turn=rot('z', -24 * s, c))
        for d, z in ((.5, .2), (-.5, .9)):
            p.box((c[0] + s * .9 - .35, 5.6 + d, z), (c[0] + s * .9 + .35, 8.9, z + .35), shade(PINK, -.12 if d > 0 else .05), turn=rot('z', 9 * s + 8 * d, c))
    o['head'] = p
    st = body_strip()
    cloth(st, PINK, 91, 'cotton')
    st.rect('front', 11, 0, 25, 54, WHITE_)
    for y in range(0, 54):
        st.put('front', [10, 25], [y, y], BERRY); 
    for x in (13, 16, 19, 22):
        st.tint('front', x, 2, x + 1, 50, -.18)
    for y in range(5, 50, 6):
        st.put('front', [17, 18, 17, 18], [y, y, y + 1, y + 1], [BERRY, BERRY, shade(BERRY, -.3), shade(BERRY, -.3)])
    for y in range(0, 54, 3):
        for x, s in ((9, -1), (26, 1)):
            st.put('front', [x, x + s], [y, y], WHITE_); st.put('front', [x], [y + 1], shade(WHITE_, -.25))
    for k in range(6):
        y = 16 + k * 5
        st.line('back', 12, y, 23, y + 4, WHITE_); st.line('back', 23, y, 12, y + 4, WHITE_)
    st.art('front', 28, 14, ['.r.r.', 'rrrrr', 'rrrrr', '.rrr.', '..r..'], dict(r=BERRY))
    st.rect('all', 0, 50, st.w, 52, BERRY)
    p = body(st)
    col = Strip(14, 12, 9)
    cloth(col, WHITE_, 92, 'cotton', .3)
    for x in range(0, col.w, 4):
        col.cut('all', [x, x + 1], [8, 8]); col.put('all', [x + 2], [6], PINK)
    p.shell(col, (.9, 3.7, 2.7), (-1.5, 4.68, 3.0), -1.5, caps=(shade(WHITE_, -.2), None))
    for s in (1, -1):
        t = rot('z', 14 * s, (0, -1.2, 0))
        lo, hi = sorted((.4 * s, 2.7 * s))
        p.box((lo, -2.0, 3.05), (hi, -.4, 3.6), dict(all=BERRY, front=bow(BERRY, s)), turn=t)
        p.box((min(.1 * s, .9 * s), -4.6, 3.0), (max(.1 * s, .9 * s), -1.6, 3.25), shade(BERRY, -.15), turn=rot('z', 8 * s, (0, -1.5, 0)))
    p.box((-.5, -1.8, 3.05), (.5, -.6, 3.8), shade(BERRY, -.3))
    o['body'] = p
    st = arm_strip()
    cloth(st, WHITE_, 93, 'cotton', .4)
    st.rect('all', 0, 22, st.w, 23, PINK)
    st.tint('all', 0, 23, st.w, 24, -.3)
    p = arm(st, caps=(WHITE_, shade(WHITE_, -.4)))
    puff = Strip(12, 24, 20)                                    # рукав-фонарик
    cloth(puff, PINK, 94, 'cotton', .6)
    for x in range(2, puff.w, 6):
        puff.tint('all', x, 0, x + 1, 5, -.35); puff.tint('all', x, 15, x + 1, 20, -.35)
    puff.rect('all', 0, 18, puff.w, 20, WHITE_); puff.put('all', range(0, puff.w, 2), [19] * (puff.w // 2), shade(WHITE_, -.3))
    p.shell(puff, (2.45, 2.55, 2.8), (-2.4, 2.6, 2.85), -2.4, x=1.1, caps=(shade(PINK, .15), shade(PINK, -.4)), step=[(1.5, 3.0, 3.25), (-1.3, 3.05, 3.3)])
    fr = Strip(11, 22, 8)
    cloth(fr, WHITE_, 95, 'cotton', .3)
    for x in range(0, fr.w, 4):
        fr.cut('all', [x, x + 1], [7, 7]); fr.put('all', [x + 2], [5], PINK)
    fr.rect('all', 0, 0, fr.w, 2, BERRY)
    p.shell(fr, (-8.4, 2.5, 2.75), (-10.4, 2.9, 3.15), -10.4, x=1.02)
    o['larm'], o['rarm'] = p, p.mirror()
    o['hips'] = belt(BERRY, 96, 'cotton')
    for side, s in (('lleg', 1), ('rleg', -1)):
        st = leg_strip()
        c = np.zeros((45, st.w, 3))
        for y in range(45):
            c[y] = WHITE_ if (y // 4) % 2 else rgb('F4B8C8')
        cloth(st, c, 97, 'rib', .25)
        st.a[:14, :, :3] = SKIN
        st.rect('all', 0, 13, st.w, 16, WHITE_); st.put('all', range(0, st.w, 3), [12] * len(range(0, st.w, 3)), WHITE_); st.put('all', range(1, st.w, 4), [14] * len(range(1, st.w, 4)), BERRY)
        p = leg(st, half=2.22)
        boot(p, BERRY, 98, -9.2, lace=None, plat=.7, toe=3.3, sole=rgb('FBEFE6'), weave='vinyl')
        p.box((-.7, -9.6, 2.55), (.7, -8.6, 3.0), dict(all=WHITE_, front=bow(WHITE_, 1)))
        skirt(p, s, WHITE_, 99, lace=rgb('FFF8F2'), long=-6.0, wide=4.1)
        skirt(p, s, PINK, 101, hem=None, lace=WHITE_, long=-4.2, wide=4.5, top=2.74)
        o[side] = p
    return o


# ==================================================================== 4. «Леопард»: глэм
def leo():
    TAN, RING, CORE, FUR = rgb('D8A868'), rgb('33211E'), rgb('A8682E'), rgb('3A2A2E')
    PLAT = rgb('B9BED0')
    o = {}
    p = Part()                                                  # очки-звёзды
    star = ['.....g.....', '....ggg....', '....gPg....', 'gggggPggggg', '.gPPpPPPPg.', '..gPPPPPg..', '..gPPPPPg..', '.gPPPgPPPg.', '.gPgg.ggPg.', '.gg.....gg.']
    im = np.zeros((10, 11, 4))
    for j, r in enumerate(star):
        for i, ch in enumerate(r):
            if ch != '.':
                im[j, i, :3] = dict(g=GOLD, P=rgb('C23A6A'), p=rgb('FFC2D6'))[ch]; im[j, i, 3] = 255
    for s in (1, -1):
        x0, x1 = (.2, 3.9) if s > 0 else (-3.9, -.2)
        for z, k in ((4.92, 0), (4.80, 0), (4.68, -.45)):
            g = im.copy(); g[..., :3] = shade(im[..., :3], np.full(im.shape[:2], k - (0 if z > 4.9 else .35)))
            p.quad([(x0, 2.1, z), (x1, 2.1, z), (x1, 5.45, z), (x0, 5.45, z)], g)
        g = im.copy(); g[..., :3] = shade(im[..., :3], np.full(im.shape[:2], -.4))
        p.quad([(x1, 2.1, 4.62), (x0, 2.1, 4.62), (x0, 5.45, 4.62), (x1, 5.45, 4.62)], g)
        lo, hi = sorted((4.62 * s, 4.82 * s))
        p.box((lo, 3.9, -2.2), (hi, 4.35, 4.85), GOLD)
        lo, hi = sorted((3.3 * s, 4.82 * s))
        p.box((lo, 3.9, 4.6), (hi, 4.35, 4.85), GOLD)
    p.box((-.5, 3.95, 4.62), (.5, 4.3, 4.9), GOLD)
    o['head'] = p
    st = body_strip()
    cloth(st, leopard(st.w, st.h, 5, TAN, RING, CORE), 111, 'fur', .5)
    for y in range(54):                                         # распахнута, под ней чёрная майка
        w = 5 + (y > 8) + (y > 24)
        st.rect('front', 18 - w, y, 18 + w, y + 1, shade(rgb('2A2530'), -.1 * (y % 7 == 0)))
        st.put('front', [18 - w, 17 + w], [y, y], shade(TAN, -.6)); st.put('front', [17 - w, 18 + w], [y, y], shade(TAN, .2))
    st.rect('front', 14, 0, 22, 4, SKIN); st.rect('front', 15, 4, 21, 5, SKIN)
    for k, n in ((6, 5), (11, 4)):                              # цепочки
        for x in range(-n, n):
            st.put('front', [18 + x], [k + n - abs(x) + 1], GOLD if x % 2 else BRASS)
    st.art('front', 15, 20, ['..g..', '.ggg.', 'ggggg', '.ggg.', '..g..'], dict(g=rgb('C9CDDA')))
    st.art('front', 14, 29, ['.pp..pp.', 'pPPppPPp', 'pPPPPPPp', '.pPPPPp.', '..pPPp..', '...pp...'], dict(p=rgb('D2447A'), P=rgb('F58AAE')), shadow=0)
    p = body(st, low=-13.6, half=4.55, deep=2.55)
    col = Strip(16, 14, 13)                                     # пушистый воротник
    cloth(col, FUR, 112, 'fur', .7)
    for x in range(0, col.w, 3):
        col.cut('all', [x], [12]); col.cut('all', [x + 1], [0])
    p.shell(col, (1.35, 4.0, 2.9), (-2.0, 4.35, 2.95), -2, caps=(shade(FUR, -.2), shade(FUR, -.5)), step=[(.5, 4.9, 3.5), (-1.3, 4.9, 3.55)])
    for s in (1, -1):
        g = np.zeros((30, 7, 4)); g[..., 3] = 255
        g[..., :3] = shade(np.broadcast_to(FUR, (30, 7, 3)), tones(7, 30, 113, .4, .5))
        lo, hi = sorted((1.6 * s, 3.1 * s))
        p.box((lo, -9.0, 2.5), (hi, -1.5, 3.25), dict(all=FUR, front=g), turn=rot('z', 3 * s, (2.3 * s, -1.5, 0)))
    o['body'] = p
    st = arm_strip(44)
    cloth(st, leopard(st.w, st.h, 9, TAN, RING, CORE), 114, 'fur', .5)
    p = arm(st, low=-8.6, caps=(shade(TAN, .1), None))
    cf = Strip(12, 24, 12)
    cloth(cf, FUR, 115, 'fur', .7)
    for x in range(0, cf.w, 3):
        cf.cut('all', [x], [11]); cf.cut('all', [x + 1], [0])
    p.shell(cf, (-7.0, 2.62, 2.85), (-9.9, 2.62, 2.85), -9.9, x=1.03, caps=(shade(FUR, -.2), shade(FUR, -.5)), step=[(-7.6, 3.0, 3.25), (-9.3, 3.0, 3.25)])
    o['larm'], o['rarm'] = p, p.mirror()
    o['hips'] = belt(rgb('C43A5C'), 116, 'vinyl', buckle=GOLD)
    for side, s in (('lleg', 1), ('rleg', -1)):
        st = leg_strip()
        cloth(st, PLAT, 117 + s, 'vinyl', .7)
        st.line('front', 9, 0, 9, 44, shade(PLAT, .5), .5)
        st.line('left' if s < 0 else 'right', 9, 0, 9, 44, rgb('C43A5C'), .9, width=2)
        p = leg(st)
        o[side] = boot(p, rgb('C43A5C'), 119, -7.2, plat=1.3, toe=3.4, sole=rgb('E8C25A'), weave='vinyl')
    return o


# ==================================================================== 5. «Гранж»
def grunge():
    KNIT, TEE, JEAN = rgb('6E6A3C'), rgb('E4DCCB'), rgb('6F93B4')
    PLAID = lambda w, h: tartan(w, h, rgb('9C2F2A'), [(1, 4, rgb('2A2430'), .7), (8, 1, rgb('E6C27A'), .7), (10, 2, rgb('5A1C22'), .6)], 14)
    o = {}
    p = Part()                                                  # вытянутая шапка, свисает назад
    st = Strip(19, 38, 19)
    c = np.zeros((19, st.w, 3))
    for y in range(19):
        c[y] = rgb('2F4A3E') if (y // 4) % 2 else rgb('25242C')
    cloth(st, c, 121, 'knit', .4)
    p.shell(st, (9.4, 4.0, 4.0), (4.9, 4.7, 4.7), 4.9, caps=(None, rgb('1A1A20')), step=[(8.4, 4.72, 4.72)])
    tip = Strip(16, 32, 11)
    cloth(tip, rgb('2F4A3E'), 122, 'knit', .5)
    p.shell(tip, (11.3, 2.1, 2.0), (9.35, 4.0, 4.0), 9.35, caps=(rgb('25242C'), None), z=0, step=[(10.6, 3.2, 3.3)], turn=lambda q: np.array([q[0], q[1], q[2] - max(0, q[1] - 9.35) * .9]))
    cf = Strip(20, 39, 8)
    cloth(cf, rgb('3B5A4B'), 123, 'rib', .3)
    cf.rect('all', 0, 7, cf.w, 8, shade(rgb('3B5A4B'), -.5)); cf.art('front', 27, 1, ['.yy.', 'ykky', 'yyyy', '.kk.', '.yy.'], dict(y=rgb('F0C84A'), k=INK)); cf.put('front', [8, 9, 10, 11], [5, 4, 3, 2], SILVER)
    p.shell(cf, (6.6, 4.86, 4.86), (4.6, 4.86, 4.86), 4.6, caps=(shade(rgb('3B5A4B'), .1), shade(rgb('3B5A4B'), -.5)))
    o['head'] = p
    st = body_strip()
    cloth(st, KNIT, 131, 'knit', .5)
    for y in range(54):
        w = 6 + (y > 30)
        st.rect('front', 18 - w, y, 18 + w, y + 1, rgb('2B2833') if (y // 3) % 2 else TEE)
        st.put('front', [18 - w, 17 + w], [y, y], shade(KNIT, -.8))
        for a, b in ((15 - w, 18 - w), (18 + w, 21 + w)):       # широкая планка
            st.tint('front', a, y, b, y + 1, .14 if y % 2 else -.05)
    st.rect('front', 14, 0, 22, 2, SKIN)
    for y in (18, 28, 38, 48):
        st.put('front', [26, 27, 26, 27], [y, y, y + 1, y + 1], [rgb('C9A66A'), rgb('A5803F'), rgb('A5803F'), rgb('6E5226')])
    for x0 in (1, 28):                                          # карманы
        st.rect('front', x0, 36, x0 + 7, 37, shade(KNIT, -.5)); st.tint('front', x0, 37, x0 + 7, 48, .07)
    st.art('back', 15, 22, ['.x...x.', '..x.x..', '...x...', '..x.x..', '.x...x.'], dict(x=shade(KNIT, -.6)), shadow=0)   # штопка
    st.line('back', 24, 40, 30, 41, rgb('C9A66A')); st.line('back', 24, 43, 30, 42, rgb('C9A66A'))
    p = body(st, low=-14.0, half=4.62, deep=2.62)
    hem = Strip(19, 21, 8)
    cloth(hem, shade(KNIT, -.12), 132, 'rib', .2)
    hem.rect('front', 13, 0, 26, 8, 0); hem.a[:, hem.span('front')[13:26], 3] = 0
    p.shell(hem, (-12.4, 4.75, 2.75), (-14.3, 4.75, 2.75), -14.3)
    o['body'] = p
    st = arm_strip()
    cloth(st, KNIT, 133, 'knit', .55)
    st.rect('right', 7, 26, 13, 28, rgb('2B2833')); st.tint('right', 7, 25, 13, 26, -.4); st.tint('right', 6, 28, 14, 29, .25)
    p = arm(st, deep=2.75, out=3.6)
    cf = Strip(11, 23, 10)
    cloth(cf, shade(KNIT, -.12), 134, 'rib', .2)
    p.shell(cf, (-8.2, 2.62, 2.9), (-10.7, 2.62, 2.9), -10.7, x=1.1, caps=(shade(KNIT, -.2), shade(KNIT, -.6)))
    o['larm'], o['rarm'] = p, p.mirror()
    b = belt(rgb('4E3222'), 135, 'leather')                     # рубашка завязана на поясе
    w = Strip(19, 20, 9)
    cloth(w, PLAID(w.w, 9), 136, 'cotton', .5)
    b.shell(w, (-10.5, 4.75, 2.98), (-12.6, 4.8, 3.02), -12.6, caps=(shade(rgb('7A2826'), 0), shade(rgb('7A2826'), -.5)))
    back = np.zeros((36, 40, 4)); back[..., 3] = 255
    q = Strip(10, 10, 36); cloth(q, PLAID(q.w, 36), 137, 'cotton', .6); back[:] = np.concatenate([q.a, q.a], 1)[:, :40]
    back[33:, ::5, 3] = 0
    b.box((-4.7, -20.6, -3.7), (4.7, -11.6, -3.3), dict(all=rgb('7A2826'), back=back, front=back[:, ::-1].copy()), turn=rot('x', 6, (0, -11.6, -3.2)))
    sl = np.zeros((26, 7, 4)); sl[..., 3] = 255; sl[..., :3] = q.a[:26, 5:12, :3]
    for s in (1, -1):
        lo, hi = sorted((.2 * s, 1.9 * s))
        b.box((lo, -18.0, 3.14), (hi, -11.7, 3.5), dict(all=rgb('7A2826'), front=sl), turn=rot('z', 13 * s, (0, -11.7, 0)))
    b.box((-.9, -12.6, 3.0), (.9, -11.0, 3.85), dict(all=rgb('8C2C2A'), front=q.a[8:14, 20:27].copy()))
    o['hips'] = b
    for side, s in (('lleg', 1), ('rleg', -1)):
        st = leg_strip()
        cloth(st, JEAN, 138 + s, 'denim', .6)
        st.tint('front', 4, 8, 14, 34, .22)
        for y, w in ((15, 10), (20, 8)) if s > 0 else ((24, 11), (12, 6)):
            x = 9 - w // 2
            st.rect('front', x, y, x + w, y + 3, SKIN); st.rect('front', x, y, x + w, y + 1, shade(SKIN, -.5))
            for i in range(x, x + w):
                if i % 2: st.put('front', [i, i], [y + 1, y + 2], rgb('DDE6EC'), .9)
                st.put('front', [i], [y - 1 + (i % 3 == 0)], rgb('E8EEF2')); st.put('front', [i], [y + 3], rgb('E8EEF2'), .8)
        stitch(st, 'right' if s > 0 else 'left', 9, 0, 9, 44, rgb('D49A4E'))
        for x in range(0, st.w, 2): st.put('all', [x], [44], rgb('E8EEF2')); 
        p = leg(st, low=-11.1)
        o[side] = sneaker(p, rgb('2B2A33'), 140, WHITE)
    return o


def sneaker(p, c, seed, sole, high=-9.4, star=None, stripe=None):
    """Кеды: белая подошва, шнурки, носок."""
    st = Strip(10, 21, 12)
    cloth(st, c, seed, 'denim', .25)
    st.rect('all', 0, 0, st.w, 1, shade(c, .3)); st.rect('all', 0, 8, st.w, 12, sole); st.rect('all', 0, 9, st.w, 10, stripe if stripe is not None else rgb('B3262E'))
    st.rect('front', 3, 5, 17, 8, sole); st.tint('front', 3, 7, 17, 8, -.15)
    for y in (1, 3):
        st.rect('front', 6, y, 14, y + 1, WHITE)
    if star is not None:
        for f in ('left', 'right'):
            st.art(f, 8, 2, ['..s..', 'sssss', '.sss.', '.s.s.'], dict(s=star), shadow=0)
    return p.shell(st, (high, 2.5, 2.5, 2.55), (-12.06, 2.53, 2.53, 3.45), -12.06, caps=(shade(c, -.4), shade(sole, -.4)), step=[(-10.5, 2.52, 2.52, 2.95)])


# ==================================================================== 6. «Гром»: метал
def thunder():
    JEAN, BLACK, BOLT = rgb('3F5F86'), rgb('24222B'), rgb('F4D24A')
    o = {}
    p = Part()                                                  # бандана с узлом сзади
    st = Strip(18, 36, 15)
    cloth(st, rgb('B02A30'), 151, 'cotton', .4)
    r = np.random.default_rng(8)
    for x in range(4, st.w, 12):
        for y in (3, 10):
            X = x + (6 if y > 5 else 0)
            st.put('all', [X % st.w, (X + 1) % st.w, (X - 1) % st.w, X % st.w, X % st.w], [y, y, y, y - 1, y + 1], WHITE); st.put('all', [X % st.w], [y], INK)
            st.put('all', [(X + 4) % st.w], [y + 2], WHITE)
    st.rect('all', 0, 13, st.w, 15, shade(rgb('B02A30'), -.35)); st.rect('all', 0, 12, st.w, 13, WHITE, .75)
    p.shell(st, (8.85, 4.1, 4.1), (5.1, 4.66, 4.66), 5.1, caps=(rgb('B8343A'), rgb('4A1218')), step=[(8.1, 4.68, 4.68)])
    p.box((-.8, 5.2, -5.5), (.8, 6.5, -4.6), rgb('8E2026'))
    for s, a in ((1, 24), (-1, 34)):
        g = np.zeros((20, 6, 4)); g[..., 3] = 255; g[..., :3] = shade(np.broadcast_to(rgb('A8262C'), (20, 6, 3)), tones(6, 20, 152 + a, .5)); g[18, :, :3] = WHITE; g[19, ::2, 3] = 0
        lo, hi = sorted((-.1 * s, 1.5 * s))
        p.box((lo, .9, -5.35), (hi, 6.0, -5.05), dict(all=rgb('8E2026'), back=g, front=g), turn=both(rot('z', a * .6 * s, (0, 6, 0)), rot('x', 10, (0, 6, -5.2))))
    o['head'] = p
    st = body_strip()
    cloth(st, JEAN, 161, 'denim', .55)
    for y in range(54):
        w = 4 + (y > 10) + (y > 34)
        st.rect('front', 18 - w, y, 18 + w, y + 1, shade(BLACK, -.15 * (y % 9 == 4))); st.put('front', [18 - w, 17 + w], [y, y], shade(JEAN, -.8))
        st.put('front', [17 - w, 18 + w], [y, y], rgb('D49A4E') if y % 2 else shade(JEAN, .2))
    st.rect('front', 15, 0, 21, 2, SKIN)
    st.art('front', 15, 12, ['...yy', '..yy.', '.yyy.', 'yyyyy', '..yy.', '.yy..', '.y...'], dict(y=rgb('C9CDDA')), shadow=0)
    patch(st, 'front', 2, 13, 9, 8, rgb('5A2A6A'), BONE_); st.art('front', 3, 14, SKULL[:6], dict(w=BONE_, k=INK), shadow=0)
    patch(st, 'front', 26, 12, 8, 6, rgb('C23A30'), WHITE); st.line('front', 28, 14, 31, 15, WHITE, 1, width=2)
    patch(st, 'front', 27, 21, 6, 6, rgb('E2B93E'), INK); st.put('front', [29, 30, 29, 30], [23, 23, 24, 24], INK)
    st.rect('front', 2, 26, 10, 27, shade(JEAN, -.5)); stitch(st, 'front', 2, 28, 10, 28, rgb('D49A4E'))
    for x, y in ((3, 32), (6, 35), (30, 32), (28, 37), (32, 41), (4, 41)):
        st.put('front', [x, x + 1], [y, y], [SILVER, STEEL])
    for f in ('front', 'back', 'left', 'right'):
        n = len(st.span(f)); st.rect(f, 0, 48, n, 49, shade(JEAN, -.55)); stitch(st, f, 0, 50, n, 50, rgb('D49A4E'))
    st.rect('front', 12, 48, 24, 54, BLACK)
    # спина: молния с крыльями
    patch(st, 'back', 4, 8, 28, 29, rgb('1E1B26'), rgb('C23A30'))
    for s in (1, -1):
        for k in range(5):
            for i in range(10 - k):
                x = 18 + s * (4 + i) - (s < 0); st.put('back', [x, x], [14 + k * 3 - i // 3, 15 + k * 3 - i // 3], [rgb('E8E2D4'), rgb('A8A4B4')])
    b = ['....yyyy..', '...yyyy...', '..yyyy....', '..yyy.....', '.yyyyyyy..', 'yyyyyyy...', '...yyyy...', '...yyy....', '..yyy.....', '..yy......', '.yy.......', '.y........']
    for j, row in enumerate(b):
        for i, ch in enumerate(row):
            if ch == 'y': st.rect('back', 13 + i, 11 + j * 2, 14 + i, 13 + j * 2, shade(BOLT, .25 if i < 4 else -.1))
    for x in range(6, 30, 4): st.put('back', [x, x + 1], [34, 34], BOLT)
    p = body(st, caps=(JEAN, shade(JEAN, -.5)))
    for s in (1, -1):                                           # лохматая пройма
        for z in (-1.7, 0, 1.7):
            p.spike((3.9 * s, .28, z), (.3 * s, 1, 0), .32, .75, SILVER)
    o['body'] = p
    st = arm_strip()
    cloth(st, BLACK, 162, 'cotton', .5)
    for x0 in range(0, st.w, 9):                                # белое пламя снизу
        for i in range(9):
            hgt = int(9 + 9 * abs(np.sin((x0 + i) * np.pi / 9)) ** .6 + (x0 // 9 % 2) * 5)
            x = (x0 + i) % st.w
            st.rect('all', x, 47 - hgt, x + 1, 47, rgb('E8E2D4')); st.put('all', [x], [47 - hgt], rgb('B8B2C4'))
            if hgt > 13: st.rect('all', x, 47 - hgt + 7, x + 1, 47, BLACK)
    st.rect('all', 0, 45, st.w, 47, shade(BLACK, -.3))
    vest = Strip(10, 21, 47); cloth(vest, JEAN, 163, 'denim', .3); st.a[:5] = vest.a[:5]
    for x in range(st.w):
        st.put('all', [x], [5 + (x * 7 % 3)], rgb('B9CBDD') if x % 2 else shade(JEAN, .2))
    p = arm(st, caps=(JEAN, shade(BLACK, -.5)))
    o['larm'], o['rarm'] = p, p.mirror()
    b = belt(BLACK, 164, 'leather')                             # патронташ
    bl = Strip(18, 20, 10)
    bl.fill(shade(BLACK, -.3))
    for x in range(bl.w):
        k = x % 3
        if k < 2:
            bl.rect('all', x, 1, x + 1, 7, shade(GOLD, .15 if k == 0 else -.35)); bl.rect('all', x, 7, x + 1, 9, shade(rgb('C8763A'), .1 if k == 0 else -.4))
    bl.rect('all', 0, 4, bl.w, 5, shade(BRASS, -.4))
    b.shell(bl, (-10.3, 4.72, 2.98), (-12.5, 4.72, 2.98), -12.5, caps=(INK, INK), turn=rot('z', -4, (0, -11.4, 0)))
    o['hips'] = b
    for side, s in (('lleg', 1), ('rleg', -1)):
        st = leg_strip()
        cloth(st, rgb('2E2C38'), 165 + s, 'denim', .55)
        st.tint('front', 4, 8, 14, 32, .10)
        if s < 0:
            st.rect('front', 4, 19, 14, 22, SKIN); st.rect('front', 4, 19, 14, 20, shade(SKIN, -.5)); st.put('front', range(4, 14, 2), [20] * 5, rgb('8E8C9C')); st.put('front', range(4, 14), [22] * 10, rgb('6A6878'))
        else:
            patch(st, 'front', 5, 16, 8, 8, rgb('3A6E4A'), BONE_); st.line('front', 7, 18, 10, 21, BONE_)
        p = leg(st)
        o[side] = sneaker(p, rgb('ECE6DA'), 167, rgb('F4F0E8'), -8.9, star=rgb('2F4F8F'), stripe=INK)
    return o


# ==================================================================== 7. «Парад»
def parade():
    CRIM, NAVY, IVORY = rgb('9E1F2C'), rgb('232A44'), rgb('EFE7D6')
    o = {}
    p = Part()                                                  # кивер с пером
    st = Strip(18, 36, 24)
    cloth(st, NAVY, 171, 'cotton', .35)
    st.rect('all', 0, 0, st.w, 2, GOLD); st.rect('all', 0, 2, st.w, 3, shade(NAVY, -.6)); st.rect('all', 0, 19, st.w, 21, GOLD); st.rect('all', 0, 21, st.w, 24, shade(NAVY, -.35))
    for x in range(36):                                         # шнур дугами
        y = round(5 + 8 * np.sin(x / 35 * np.pi)); st.put('front', [x, x], [y, y + 1], [GOLD if x % 2 else BRASS, BRASS])
    st.art('front', 13, 5, ['g.......g', 'gg..g..gg', '.g.gwg.g.', '.g.gwg.g.', '.gggwggg.', '..g.w.g..', '..ggwgg..', '...ggg...', '..ggggg..'], dict(g=GOLD, w=WHITE))   # лира, как у духового оркестра
    p.shell(st, (11.0, 4.75, 4.75), (5.0, 4.68, 4.68), 5.0, caps=(shade(NAVY, .12), shade(NAVY, -.7)))
    vis = np.zeros((9, 32, 4)); vis[..., 3] = 255; vis[..., :3] = shade(np.broadcast_to(rgb('1D1A24'), (9, 32, 3)), np.linspace(.3, -.1, 9)[:, None] * np.ones(32)); vis[-1, :, :3] = GOLD
    p.box((-4.2, 5.1, 4.3), (4.2, 5.4, 6.7), dict(all=rgb('15131A'), top=vis, front=GOLD), turn=rot('x', 13, (0, 5.3, 4.6)))
    pl = Strip(4, 8, 22)                                        # перо: белое снизу, красный кончик
    c = np.array([WHITE if y > 9 + (y % 2) else rgb('D23A4A') for y in range(22)])[:, None] * np.ones((1, pl.w, 1))
    cloth(pl, c, 172, 'fur', .3)
    for x in range(0, pl.w, 2): pl.tint('all', x, 0, x + 1, 22, -.16)
    p.shell(pl, (15.4, .35, .35), (10.3, .65, .6), 10.3, z=4.85, caps=(rgb('E8606C'), WHITE), step=[(14.2, .95, .85), (12.2, 1.05, .95)], turn=rot('x', 7, (0, 10.3, 4.8)))
    p.box((-.75, 9.7, 4.7), (.75, 10.7, 5.4), GOLD)
    o['head'] = p
    st = body_strip()
    cloth(st, CRIM, 181, 'cotton')
    for k, y in enumerate(range(5, 45, 6)):                     # бранденбуры
        w = 14 - k
        st.rect('front', 18 - w, y, 18 + w, y + 2, GOLD); st.rect('front', 18 - w, y + 1, 18 + w, y + 2, BRASS); st.tint('front', 18 - w, y + 2, 18 + w, y + 3, -.4)
        for s in (-1, 1):
            x = 18 + s * w - (s > 0)
            st.put('front', [x, x, x - s, x + s, x + s, x], [y - 1, y + 2, y - 1, y, y + 1, y - 1], GOLD)
            st.put('front', [18 + s * 7, 18 + s * 7], [y, y + 1], WHITE)
    st.rect('front', 17, 0, 19, 46, shade(CRIM, -.55))
    for y in range(5, 45, 6): st.put('front', [17, 18, 17, 18], [y, y, y + 1, y + 1], [WHITE, GOLD, GOLD, BRASS])
    st.rect('all', 0, 0, st.w, 3, NAVY); st.rect('all', 0, 3, st.w, 4, GOLD)
    st.rect('all', 0, 46, st.w, 51, IVORY); st.rect('all', 0, 46, st.w, 47, shade(IVORY, -.35)); st.rect('all', 0, 50, st.w, 51, shade(IVORY, -.35)); st.rect('front', 14, 45, 22, 52, GOLD); st.rect('front', 15, 46, 21, 51, BRASS); st.art('front', 16, 46, ['.ww.', 'wwww', 'wwww', '.ww.'], dict(w=rgb('FBE39C')), shadow=0)
    for s, x in ((1, 12), (-1, 23)):
        st.line('back', x, 4, x + 3 * s, 45, GOLD)
    for y in (30, 36, 42): st.put('back', [15, 20], [y, y], GOLD)
    p = body(st, caps=(NAVY, shade(CRIM, -.5)))
    for y, sag in ((-.9, 1.5), (-1.0, 2.9)):                    # аксельбант: два шнура
        n = 13
        pts = [(4.1 - 3.6 * i / n, y - 1.1 * i / n - np.sin(i / n * np.pi) * sag) for i in range(n + 1)]
        for i in range(n):
            (x0, y0), (x1, y1) = pts[i], pts[i + 1]
            p.box((min(x0, x1) - .1, min(y0, y1) - .12, 2.52), (max(x0, x1) + .1, max(y0, y1) + .12, 2.86), GOLD if i % 2 else shade(GOLD, -.28), skip='back')
    p.box((.3, -2.5, 2.5), (.8, -1.7, 3.0), GOLD)
    o['body'] = p
    st = arm_strip()
    cloth(st, CRIM, 182, 'cotton')
    st.rect('all', 0, 36, st.w, 47, NAVY); cl = Strip(10, 21, 47); cloth(cl, NAVY, 183, 'cotton', .3); st.a[36:] = cl.a[36:]
    st.rect('all', 0, 35, st.w, 37, GOLD); st.rect('all', 0, 44, st.w, 45, GOLD)
    for f in ('right',):
        for i in range(8): st.put(f, [10 - i, 11 + i, 10 - i, 11 + i], [26 + i, 26 + i, 27 + i, 27 + i], [GOLD, GOLD, BRASS, BRASS])
    p = arm(st, caps=(shade(CRIM, .15), None))
    fr = np.zeros((7, 24, 4)); fr[..., 3] = 255
    for x in range(24): fr[:, x, :3] = shade(GOLD, .2 if x % 2 else -.35); fr[6, x, 3] = 255 * (x % 3 > 0)
    tp = np.zeros((16, 22, 4)); tp[..., 3] = 255; tp[..., :3] = shade(np.broadcast_to(GOLD, (16, 22, 3)), tones(22, 16, 184, .4)); tp[::4, :, :3] = BRASS; tp[6:10, 9:13, :3] = WHITE
    p.box((-.6, 2.1, -2.9), (4.3, 2.65, 2.9), dict(all=BRASS, top=tp, front=shade(GOLD, -.1), right=shade(GOLD, -.1), left=BRASS, back=shade(GOLD, -.1)))   # эполет
    fs = Part(); fs.box((-.4, .5, -2.95), (4.15, 2.12, 2.95), dict(all=fr), skip='top bottom left'); p.q += fs.q
    o['larm'], o['rarm'] = p, p.mirror()
    o['hips'] = belt(rgb('1F1C26'), 185, 'leather')
    for side, s in (('lleg', 1), ('rleg', -1)):
        st = leg_strip()
        cloth(st, IVORY, 186 + s, 'cotton', .5)
        f = 'right' if s > 0 else 'left'
        st.rect(f, 7, 0, 11, 45, GOLD); st.rect(f, 8, 0, 10, 45, CRIM)
        p = leg(st)
        def shaft(b):
            b.rect('all', 0, 0, b.w, 2, GOLD); b.rect('front', 8, 2, 12, 7, GOLD); b.put('front', [9, 10, 9, 10], [3, 3, 4, 4], rgb('D8404E'))
            b.line('front', 5, 6, 5, b.h - 2, shade(rgb('231F29'), .55), .7)
        o[side] = boot(p, rgb('231F29'), 188, -5.6, toe=3.3, weave='cotton', draw=shaft)
    return o


# ==================================================================== 8. «Вольт»: новая волна
def volt():
    COAT, NEON, CYAN, DARK = rgb('ECEAF2'), rgb('F23F8C'), rgb('3FD8D2'), rgb('22202C')
    o = {}
    p = Part()                                                  # очки-жалюзи
    im = np.zeros((11, 38, 4))
    for y in range(11):
        for x in range(38):
            edge = y in (0, 10) or x in (0, 1, 36, 37) or 17 <= x <= 20 and y < 7
            hole = 17 <= x <= 20 and y >= 7
            if hole: continue
            if edge or y % 2 == 0:
                im[y, x, :3] = shade(NEON if x < 19 else CYAN, .25 if y % 2 == 0 and not edge else -.05); im[y, x, 3] = 255
    for z, k in ((4.98, 0), (4.86, -.35), (4.74, -.55)):
        g = im.copy(); g[..., :3] = shade(im[..., :3], np.full(im.shape[:2], k))
        p.quad([(-4.7, 2.5, z), (4.7, 2.5, z), (4.7, 5.25, z), (-4.7, 5.25, z)], g)
    g = im[:, ::-1].copy(); g[..., :3] = shade(g[..., :3], np.full(g.shape[:2], -.5))
    p.quad([(4.7, 2.5, 4.68), (-4.7, 2.5, 4.68), (-4.7, 5.25, 4.68), (4.7, 5.25, 4.68)], g)
    for s, c in ((1, CYAN), (-1, NEON)):
        lo, hi = sorted((4.62 * s, 4.86 * s)); p.box((lo, 4.5, -2.4), (hi, 5.1, 4.98), c)
    o['head'] = p
    st = body_strip()
    cloth(st, COAT, 201, 'cotton', .5)
    for y in range(54):
        w = max(2, 8 - y // 5) if y < 34 else 2 + (y - 34) // 4
        for x in range(18 - w, 18 + w):
            st.put('front', [x], [y], DARK if (x // 3 + y // 3) % 2 else rgb('F4F2F8'))
        st.put('front', [18 - w, 17 + w], [y, y], shade(COAT, -.5))
        if y < 30:
            for s in (1, -1):
                for i in range(3): st.put('front', [18 + s * (w + 1 + i) - (s > 0)], [y], shade(COAT, .35 if i < 2 else -.4))
    st.rect('front', 15, 0, 21, 2, SKIN)
    for y in range(2, 34): st.rect('front', 17, y, 19, y + 1, shade(NEON, -.3 * (y % 6 == 0))); 
    st.rect('front', 16, 2, 20, 5, NEON); st.tint('front', 16, 5, 20, 6, -.5); st.put('front', [17, 18], [34, 34], NEON)
    st.put('front', [14, 14, 22, 22], [36, 37, 36, 37], DARK)
    st.art('front', 27, 14, ['c...', 'cc.p', 'cccp', 'cc.p', 'c...'], dict(c=CYAN, p=NEON))
    st.rect('front', 2, 36, 10, 37, shade(COAT, -.5)); st.rect('front', 26, 36, 34, 37, shade(COAT, -.5))
    for k, c in enumerate((NEON, CYAN, rgb('F6D84A'))):         # зигзаг на спине
        y = 14 + k * 6
        for x in range(4, 32): yy = y + abs((x % 12) - 6); st.put('back', [x, x], [yy, yy + 1], [c, shade(c, -.25)])
    st.line('back', 18, 38, 18, 53, shade(COAT, -.6))
    o['body'] = body(st, low=-13.5)
    st = arm_strip(34)
    cloth(st, COAT, 202, 'cotton', .6)
    p = arm(st, low=-6.4, caps=(shade(COAT, .2), None))
    cf = Strip(11, 22, 9)                                       # подвёрнуто, видна полосатая подкладка
    c = np.zeros((9, cf.w, 3)); c[:, :] = NEON; c[:, np.arange(cf.w) % 4 < 2] = rgb('F8C0D8')
    cloth(cf, c, 203, 'cotton', .25)
    p.shell(cf, (-4.9, 2.6, 2.8), (-7.1, 2.6, 2.8), -7.1, x=1.02, caps=(shade(NEON, -.2), shade(NEON, -.6)))
    pad = np.zeros((20, 20, 4)); pad[..., 3] = 255; pad[..., :3] = shade(np.broadcast_to(COAT, (20, 20, 3)), tones(20, 20, 204, .3))
    p.box((-1.45, 2.0, -2.85), (4.35, 2.95, 2.85), dict(all=COAT, top=pad, bottom=shade(COAT, -.5)))      # плечо
    br = Strip(8, 17, 3); br.fill(DARK); br.put('all', range(0, br.w, 2), [1] * (br.w // 2), CYAN)
    p.shell(br, (-8.3, 2.32, 2.32), (-9.0, 2.32, 2.32), -9, x=1.0, caps=(DARK, DARK))
    o['larm'], o['rarm'] = p, p.mirror()
    o['hips'] = belt(NEON, 205, 'vinyl', buckle=rgb('F6F4FA'))
    for side, s in (('lleg', 1), ('rleg', -1)):
        st = leg_strip()
        y, x = np.mgrid[0:45, 0:st.w]
        c = np.where(((x // 3 + y // 3) % 2)[..., None], DARK, rgb('EFEDF5'))
        cloth(st, c, 206, 'cotton', .4)
        p = leg(st)
        f = Strip(10, 22, 9)
        cloth(f, NEON, 207, 'vinyl', .2); f.rect('all', 0, 7, f.w, 9, DARK); f.rect('front', 5, 2, 15, 4, shade(NEON, -.45)); f.rect('front', 8, 2, 12, 3, rgb('F6D84A'))
        o[side] = p.shell(f, (-10.0, 2.5, 2.5, 2.9), (-12.06, 2.53, 2.53, 3.4), -12.06, caps=(shade(NEON, -.3), DARK))
    return o


SETS = dict(riot=riot, rose=rose, doll=doll, leo=leo, grunge=grunge, thunder=thunder, parade=parade, volt=volt)


def make():
    return {n: {k: p.done() for k, p in f().items()} for n, f in SETS.items()}


if __name__ == '__main__':
    import atlas, flicker
    meshes, old = atlas.load()
    for n, o in make().items():
        for k, p in o.items():
            if k not in ('in',):
                flicker.inside(p)
        flicker.limbs(o)
        meshes[n] = o
    atlas.save(meshes, atlas.pack(meshes, old, 2048))
