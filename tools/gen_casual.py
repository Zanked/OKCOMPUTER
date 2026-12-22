#!/usr/bin/env python3
"""«2048», «Сладкий ряд» и «Котынка»: лист картинок casual.png, фоны и CasualAtlas.java. Рисунки — в tools/casual/*.py.
Запуск: python3 tools/gen_casual.py"""
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE + "/casual")
from sweets import *
import cards as KD, rooms
from px import pack, new
HERE = os.path.dirname(os.path.abspath(__file__))
TEX = f"{HERE}/../src/main/resources/assets/retrotech/textures/gui/os"
JAVA = f"{HERE}/../src/main/java/com/retrotech/client/os/gen/CasualAtlas.java"
SIZE = 1024
S = {}
# ---------------------------------------------------------------- плитки 2048
TC = {1:'FFF0D2',2:'FFDDA8',3:'FFC07C',4:'FF9A6A',5:'FF7A74',6:'F2568C',7:'B65CE0',8:'5E6CF0',9:'2FA8E8',10:'FFC02E',11:'4E3AAE',12:'20B890',13:'2A2A5E'}
CTS = {1:('ginger',(11,9),'open',None),2:('cream',(12,10),'happy','bow'),3:('grey',(13,10.5),'open','cap'),4:('black',(14.5,11.5),'open',None),5:('white',(14.5,11.5),'happy','chef'),6:('ginger',(14.5,11.5),'wink','pirate'),7:('blue',(14.5,11.5),'open','wizard'),
       8:('grey',(13.5,10.5),'happy',None),9:('siam',(15,12),'open','tiara'),10:('choco',(16,12.5),'happy','crown'),11:('star',(16.5,13),'happy',None),12:('white',(16.5,13),'happy','crown'),13:('black',(16.5,13),'happy','crown')}
SIZES = (58, 50, 40, 26, 21)
def rr(d, x, y, w, h, r, c): d.rounded_rectangle((x, y, x + w - 1, y + h - 1), r, fill=hx(c) if isinstance(c, str) else c)
def tile(v, s, sil=False):
    k = s / 58; r = 7 if s > 45 else 5 if s > 30 else 3; low = 3 if s > 30 else 2; t = Image.new('RGBA', (s, s + low), (0, 0, 0, 0)); d = ImageDraw.Draw(t); c = hx(TC[v]); W_ = (255, 255, 255, 255); dk = pmix(c, hx('3A1A5C'), .38)
    rr(d, 0, low, s, s, r, dk); rr(d, 0, 0, s, s, r, c)
    if s > 30: rr(d, 2, 1, s - 4, s - 8, r - 1, pmix(c, W_, .22)); rr(d, 2, 3, s - 4, s - 8, r - 1, c)
    else: d.line((r, 0, s - r - 1, 0), fill=pmix(c, W_, .4))
    if v >= 10:                                              # лучи за королями
        b = Image.new('RGBA', t.size, (0, 0, 0, 0)); dd = ImageDraw.Draw(b); cx, cy = s / 2, 25 * k
        for q in range(8):
            a = q / 8 * 2 * math.pi + .2; dd.polygon([(cx + rr_ * math.cos(a + e), cy + rr_ * math.sin(a + e)) for rr_, e in ((8 * k, -.12), (30 * k, -.14), (30 * k, .14), (8 * k, .12))], fill=pmix(c, W_, .30))
        m = Image.new('L', t.size, 0); ImageDraw.Draw(m).rounded_rectangle((2 if s > 30 else 1, 3 if s > 30 else 1, s - 3, s - (6 if s > 30 else 2)), r - 1, fill=255); t.paste(b, (0, 0), Image.composite(b.getchannel('A'), Image.new('L', t.size, 0), m))
    elif s > 30:
        q = pmix(c, W_, .16)
        for a, b in ((6, 8), (43, 6), (5, 32), (46, 31)):
            a, b = int(a * k), int(b * k)
            for dx, dy in ((0, 0), (3, -1), (5, 1)): d.rectangle((a + dx, b + dy, a + dx + 1, b + dy + 1), fill=q)
            d.rectangle((a + 1, b + 3, a + 5, b + 5), fill=q)
    co, (rx, ry), lk, g = CTS[v]; co = 'sil' if sil else co; small = s < 30; y0 = int(round((29 if v <= 2 else 32 if v in (5, 7) else 30) * k)) - (1 if small and v not in (5, 7, 10) else 0)
    kk = min(1, k * (1.06 if s > 30 else 1.12)); h, cx, cy = khead(co, rx * kk, ry * kk, look=lk if not small or lk != 'wink' else 'open', eye={'black': 'FFE27A', 'siam': '5AB4F2'}.get(co), stripes=not small)
    L = Image.new('RGBA', (s, s), (0, 0, 0, 0)); X, Y = s // 2 - cx, y0 - cy; L.alpha_composite(h.crop((max(0, -X), max(0, -Y), h.width, h.height)), (max(0, X), max(0, Y)))
    if g and not sil: gear(L, g, s // 2, int(y0 - ry * kk * .62), kk if s < 45 else 1 if s > 55 else .92)
    if v == 8 and not sil:                                   # скафандр
        q = Zoom(ImageDraw.Draw(a := Image.new('RGBA', (s, s), (0, 0, 0, 0))), s // 2, y0, kk if s < 55 else 1)
        q.ellipse((s // 2 - 20, y0 - 22, s // 2 + 19, y0 + 16), fill=(206, 240, 255, 64), outline=hx('EAF6FF')); q.arc((s // 2 - 17, y0 - 19, s // 2 + 16, y0 + 13), 200, 245, fill=(255, 255, 255, 255))
        if not small: q.rectangle((s // 2 - 13, y0 + 11, s // 2 + 12, y0 + 16), fill=hx('E8ECF8'), outline=hx('2A1F48')); q.rectangle((s // 2 - 3, y0 + 13, s // 2 + 2, y0 + 14), fill=hx('FF5A6E'))
        L.alpha_composite(a)
    t.alpha_composite(L)
    m = tm(str(2 ** v) if v < 13 else '8K', 'p8' if s > 30 else 't5'); m = m.crop(m.getbbox())
    if m.width > s - 3: m = tm(str(2 ** v), 't5'); m = m.crop(m.getbbox())
    x, y = s // 2 - m.width // 2, s - m.height - (6 if s > 45 else 4 if s > 30 else 1)
    if s < 30:
        ink = hx('8A5630') if v <= 2 else hx('FFFFFF')
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (1, 1), (-1, 1)): t.paste(Image.new('RGBA', m.size, dk if v > 2 else c), (x + dx, y + dy), m)
        t.paste(Image.new('RGBA', m.size, ink), (x, y), m); return t
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1, 2): t.paste(Image.new('RGBA', m.size, hx('2A1F48') if v > 2 else hx('8A5630')), (x + dx, y + dy), m)
    t.paste(Image.new('RGBA', m.size, hx('FFFFFF')), (x, y), m); return t
for i, s in enumerate(SIZES):
    for v in TC: S[f't{i}_{v}'] = tile(v, s)
S['mystery'] = tile(11, 58, True)
for v in TC:                                                 # рожицы в списке котов
    c = hx(TC[v]); im = new(11, 11); d = ImageDraw.Draw(im); d.polygon([(1, 4), (2, 0), (5, 3)], fill=c); d.polygon([(9, 4), (8, 0), (5, 3)], fill=c); rr(d, 0, 2, 11, 9, 3, c)
    for q in (2, 7): d.rectangle((q, 5, q + 1, 6), fill=hx('2A1F48'))
    d.point((5, 8), fill=hx('2A1F48')); S[f'mug{v}'] = im
# ---------------------------------------------------------------- сладости
KC = {'s': ('F2455A', 'C42C48', 'FF8A92', '7A1830'), 'd': ('FF8CC0', 'E8609E', 'FFC2E0', '7A2C50'), 'c': ('FFDC6A', 'F2B03C', 'FFF2B8', '7A4A18'), 'm': ('86E6B8', '4CBE92', 'D4FBE0', '1C5A4A'), 'l': ('4E9CF2', '2E70CC', '8CC4FF', '1C3A7A'), 'h': ('B47A5A', '86543C', 'DCA684', '3A1E14')}
ORDER = 'sdcmlh'
def small(ch):
    """та же сладость, нарисованная заново в размере 13x13"""
    a, b, l, ink = KC[ch]; im = new(13, 13); p = im.load()
    for y in range(13):
        for x in range(13):
            X, Y = x - 6, y - 6; r = math.hypot(X, Y); c = None; lt = X * .6 + Y * .8
            if ch == 's':
                w = 5.6 * (1 - max(0, (Y + 2) / 8.6) ** 2) ** .7 if Y >= -3 else 0
                if Y >= -3 and abs(X) <= w: c = l if lt < -2.6 else b if lt > 3.2 else a
                if (X, Y) in ((-2, 0), (1, -1), (0, 2), (3, 1), (-1, 4)): c = 'FFE08A' if c else None
                if Y in (-4, -3) and abs(X) <= 5 - (Y == -3) * (X % 2) * 1: c = '6FD068' if Y == -4 else '4FB24E'
                if Y in (-6, -5) and X == 0: c = '3E9444'
            elif ch == 'd':
                if 1.5 <= r <= 6.2: c = 'E8A85C' if r > 5.4 else l if lt < -3 else b if lt > 3.4 else a
                if c and (X, Y) in ((-3, 1), (2, -3), (3, 2), (-1, 4), (0, -4)): c = ['FFFFFF', 'FFE05C', '7CE0FF', 'FFFFFF', '9CF0A0'][(X + Y) % 5]
            elif ch == 'c':
                q = math.atan2(X, -(Y - .4)); rr0 = math.hypot(X, Y - .4); k = abs(((q / (2 * math.pi) * 5 + .5) % 1) - .5) * 2; R0 = 6.6 - 2.7 * k ** 1.1
                if rr0 <= R0: c = a if rr0 <= R0 - 1.1 else b
                if (X, Y) in ((-1, 0), (1, 0), (0, 2)): c = '5A3418'
            elif ch == 'm':
                if -5 <= Y <= -1 and (abs(X) / 6.4) ** 2.4 + ((-1 - Y) / 4.4) ** 2.2 <= 1: c = l if Y < -3 and X < 2 else b if Y == -1 else a
                if Y == 0 and abs(X) <= 5: c = 'FFFFFF'
                if 1 <= Y <= 5 and (abs(X) / 6.4) ** 2.4 + ((Y - 1) / 4.4) ** 2.2 <= 1: c = b if Y > 3 else a
            elif ch == 'l':
                if r <= 6.1: q = (math.atan2(Y, X) / (2 * math.pi) * 3 + r / 5) % 1; c = 'FFFFFF' if q < .42 else b if lt > 3 else a
            else:
                if abs(X) <= 5 and abs(Y) <= 5: c = b if X == 0 or Y == 0 or Y == 5 else l if Y in (-5, 1) else a
            if c: p[x, y] = hx(c)
    return outline(im, ink)
def fishy(ch, n, up):
    """рыбка-ракета в цвет сладости: голова вправо или вверх"""
    a, b, l, ink = KC[ch]; k = n / 26; im = new(n, n); d = Zoom(ImageDraw.Draw(im), 0, 0, k); d.polygon([(8, 13), (0, 4), (2, 13), (0, 22)], fill=hx(b)); d.polygon([(12, 8), (17, 2), (21, 8)], fill=hx(b)); d.polygon([(13, 17), (16, 23), (20, 17)], fill=hx(b)); d.ellipse((4, 5, 25, 20), fill=hx(a)); d.ellipse((8, 6, 22, 12), fill=hx(l))
    if n > 20: d.rectangle((18, 9, 21, 13), fill=hx('2A1F48')); d.rectangle((18, 9, 19, 10), fill=hx('FFFFFF')); d.arc((8, 7, 14, 18), 290, 70, fill=hx(b)); d.arc((3, 7, 9, 18), 290, 70, fill=hx(b)); d.line((22, 16, 24, 15), fill=hx(ink))
    else: d.rectangle((18, 10, 20, 13), fill=hx('2A1F48'))
    return outline(im.transpose(2) if up else im, ink)
def cakey(ch, n):
    a, b, l, ink = KC[ch]; k = n / 26; im = new(n, n); d = Zoom(ImageDraw.Draw(im), 0, 0, k); d.ellipse((2, 16, 23, 24), fill=hx(b)); d.rectangle((2, 12, 23, 20), fill=hx('F6C98C')); d.rectangle((2, 16, 23, 17), fill=hx('FFF6EE')); d.ellipse((2, 7, 23, 16), fill=hx(a)); d.ellipse((4, 8, 19, 12), fill=hx(l))
    for x, h in ((2, 4), (7, 6), (12, 4), (17, 6), (21, 3)): d.rectangle((x, 12, x + 2, 12 + h), fill=hx(a))
    d.rectangle((12, 2, 13, 9), fill=hx('FFFFFF'))
    if n > 20: [d.point([(12 + (q % 2), 3 + q)], fill=hx('F2455A')) for q in range(0, 6, 2)]; d.rectangle((11, 0, 14, 1), fill=hx('FFB43C'))
    else: d.rectangle((12, 0, 13, 1), fill=hx('FFB43C'))
    return outline(im, ink)
def yarn(n):
    im = new(n, n); p = im.load(); c = n / 2
    for y in range(n):
        for x in range(n):
            X, Y = (x + .5 - c) / c, (y + .5 - c) / c
            if X * X + Y * Y > .96: continue
            q = (X * 1.2 + Y * 2.4) if X + Y * .3 < .1 else (X * 2.3 - Y * 1.5); b = [('F2455A'), ('FFC23A'), ('5AC87A'), ('4E9CF2'), ('B65CE0')][int((q + 6) * 2.4) % 5]; h = hx(b); f = ((q + 6) * 2.4) % 1; p[x, y] = PX.light(h, .35) if f < .28 else PX.dark(h, .25) if f > .82 or X * .6 + Y * .8 > .62 else h
    if n > 20: p[7, 5] = p[8, 5] = p[6, 6] = hx('FFFFFF')
    return outline(im, '3A2A5C')
def crate(co, n, hp):
    im = new(n, n); k = n / 28; d = Zoom(ImageDraw.Draw(im), 0, 0, k)
    if hp == 1: h, cx, cy = khead(co, 9.5 * k + .5, 7.5 * k + .5, look='sleep', eye='FFE27A' if co == 'black' else None, stripes=n > 20); im.alpha_composite(h.crop((max(0, cx - n // 2), max(0, cy - int(13 * k)), h.width, h.height)), (max(0, n // 2 - cx), max(0, int(13 * k) - cy)))
    y = 17 if hp == 1 else 6; d.rectangle((1, y, 26, 27), fill=hx('7A4A24')); d.rectangle((2, y + 1, 25, 26), fill=hx('E8AE70')); d.rectangle((2, y + 1, 25, y + (2 if hp == 1 else 6)), fill=hx('F8CC94')); d.rectangle((11, y + 1, 16, 26), fill=hx('F6D8A8'))
    if hp == 2 and n > 20: d.rectangle((2, y + 7, 25, y + 7), fill=hx('B07840')); [d.rectangle((4 + q * 16, 15, 7 + q * 16, 17), fill=hx('7A4A24')) for q in (0, 1)]
    if n > 20:
        for a, b in ((12, 22), (15, 22)): d.rectangle((a, b, a, b), fill=hx('B07840'))
        d.rectangle((13, 24, 14, 24), fill=hx('B07840'))
    return im
def waffle(n, hp):
    im = new(n, n); d = ImageDraw.Draw(im); rr(d, 0, 0, n, n, 3 if n > 20 else 2, '8A5018'); rr(d, 1, 1, n - 2, n - 2, 2 if n > 20 else 1, 'E8AE62'); s = 7 if n > 20 else 5
    for y in range(1, n - 2, s):
        for x in range(1, n - 2, s): d.rectangle((x + 1, y + 1, min(n - 3, x + s - 2), min(n - 3, y + s - 2)), fill=hx('C98238' if hp == 2 else 'F6C078')); d.line((x + 1, y + 1, min(n - 3, x + s - 2), y + 1), fill=hx('A8642A' if hp == 2 else 'E09A4E'))
    if hp == 2: rr(d, 2, 2, n - 4, n // 3, 2, '9A5A3C'); [d.rectangle((x, n // 3, x + 2, n // 3 + 1 + x % 3), fill=hx('9A5A3C')) for x in range(3, n - 4, 5)]; d.line((4, 3, n - 6, 3), fill=hx('C88A6A'))
    return im
for i, ch in enumerate(ORDER, 1):
    S[f'sw0_{i}'] = SW[ch]; S[f'sw1_{i}'] = small(ch)
    for z, n in ((0, 26), (1, 13)): S[f'fh{z}_{i}'] = fishy(ch, n, False); S[f'fv{z}_{i}'] = fishy(ch, n, True); S[f'ck{z}_{i}'] = cakey(ch, n)
for z, n in ((0, 26), (1, 13)): S[f'yarn{z}'] = yarn(n)
for z, n in ((0, 28), (1, 15)):
    for q, co in enumerate(('ginger', 'black', 'white')): S[f'cr{z}_{q}'] = crate(co, n, 1)
    S[f'cr{z}_3'] = crate('ginger', n, 2); S[f'wf{z}_1'] = waffle(n, 1); S[f'wf{z}_2'] = waffle(n, 2)
def awake(co):
    h, cx, cy = khead(co, 9.5, 7.5, look='happy', eye='FFE27A' if co == 'black' else None); return h
for q, co in enumerate(('ginger', 'black', 'white')): S[f'cat{q}'] = awake(co)
q = new(26, 20); d = ImageDraw.Draw(q); d.rounded_rectangle((3, 2, 22, 17), 6, fill=hx('E8A04A')); d.rounded_rectangle((4, 3, 21, 15), 5, fill=hx('FFC96A')); d.rectangle((8, 4, 15, 5), fill=hx('FFEFC0')); S['syrup'] = outline(q, '8A5018')
FI = new(30, 20); d = ImageDraw.Draw(FI); d.polygon([(19, 10), (28, 2), (26, 10), (28, 18)], fill=hx('F29A1F')); d.polygon([(9, 5), (14, 0), (18, 5)], fill=hx('F29A1F')); d.ellipse((1, 3, 22, 17), fill=hx('FFC23A')); d.ellipse((3, 4, 17, 10), fill=hx('FFE27A')); d.rectangle((5, 7, 7, 10), fill=hx('2A1F48')); d.point((5, 7), fill=hx('FFFFFF')); d.arc((9, 5, 15, 15), 290, 70, fill=hx('F29A1F')); d.arc((13, 5, 19, 15), 290, 70, fill=hx('F29A1F')); d.rectangle((2, 12, 4, 12), fill=hx('B8641A')); FI = outline(FI, '8A4A10')
for k, f in (('w', FI), ('e', FI.transpose(0)), ('n', FI.transpose(4)), ('s', FI.transpose(2))): S['fly_' + k] = f
S['b_paw'] = outline(art(['...##..##...', '...##..##...', '##.##..##.##', '##........##', '##..####..##', '...######...', '..########..', '..########..', '...##..##...'], {'#': 'F5A04A'}), '6A3A20')
S['b_pin'] = outline(art(['.............##', '............##.', '.........ww#...', '........wwww...', '.......wwwww...', '......wwwww....', '.....wwwww.....', '....wwwww......', '...wwwww.......', '...wwww........', '..#ww..........', '.##............', '##.............'], {'#': 'C86A3C', 'w': 'F6C98C'}), '6A3A20')
S['b_yarn'] = yarn(14)
ST = ['.....##.....', '.....##.....', '....####....', '############', '.##########.', '..########..', '...######...', '...######...', '..###..###..', '..##....##..']
S['star_on'] = outline(art([r.replace('#', 'a') if i < 4 else r.replace('#', 'b') for i, r in enumerate(ST)], {'a': 'FFE98A', 'b': 'FFC93C'}), '7A4A18'); S['star_off'] = outline(art(ST, {'#': 'E8C8D4'}), 'A87890')
SM = ['...#...', '..###..', '#######', '.#####.', '.##.##.']; S['star_s'] = outline(art(SM, {'#': 'FFD23F'}), '7A4A18'); S['star_n'] = outline(art(SM, {'#': 'E2C4D0'}), 'A87890')
S['lock'] = outline(art(['.####.', '.#..#.', '.#..#.', '######', '##..##', '######'], {'#': 'FFFFFF'}), '8A5A70')
def cookie_(c, c2, e):
    im = new(26, 26); p = im.load()
    for y in range(26):
        for x in range(26):
            X, Y = x - 12.5, y - 12.5; r = math.hypot(X, Y); w = 11.6 + .8 * math.cos(math.atan2(Y, X) * 10)
            if r <= w: p[x, y] = hx(e) if r > w - 1.6 else PX.light(hx(c), .3) if X * .6 + Y * .8 < -5.5 else hx(c2) if X * .6 + Y * .8 > 6 else hx(c)
    return outline(im, '7A4A28' if e != 'C8B4C4' else '9A8498')
S['node_on'] = cookie_('FFD594', 'F2B868', 'E8A45A'); S['node_done'] = cookie_('FFA8C8', 'F284AC', 'FFFFFF'); S['node_off'] = cookie_('E8DCE6', 'D4C4D2', 'C8B4C4')
# ---------------------------------------------------------------- карты
for s in range(4):
    for r in range(1, 14): S[f'card{s * 13 + r - 1}'] = KD.body(r, s); S[f'mini{s * 13 + r - 1}'] = KD.mini(r, s)
    S[f'su{s}'] = KD.white(KD.SU[s]); S[f'sd{s}'] = KD.white(KD.SU[s]).transpose(3); S[f'ss{s}'] = KD.white(KD.SS[s]); S[f'sb{s}'] = KD.bigsuit(s, 21)
for c in dict.fromkeys(KD.RU + KD.EN): n = f'{ord(c[0]):x}{len(c)}'; S['ru' + n] = KD.white(KD.RK[c]); S['rd' + n] = KD.white(KD.RK[c]).transpose(3); S['rs' + n] = KD.white(KD.TK[c])
for i in range(5): S[f'back{i}'] = KD.back(i); S[f'mback{i}'] = KD.back(i, KD.MW, KD.MH)
# ---------------------------------------------------------------- котики-хозяева и вещи на столе
def host(kind):
    out = {}
    for n, (l, t, a, dy) in dict(a=('open', 0, 'down', 0), b=('open', 1, 'down', 0), c=('open', 2, 'down', 0), blink=('blink', 0, 'down', 0), up=('up', 1, 'down', 0), happy=('happy', 2, 'up', 0), sleep=('sleep', 1, 'down', 2), oops=('dead', 1, 'down', 0)).items():
        c = CT.cat(l, t, None, a, dy=dy); im = new(c.width, c.height + 16); im.alpha_composite(c, (0, 16)); y = 16 + dy
        if kind == 'chef': gear(im, 'chef', 22, y + 14)
        elif kind == 'space':
            d = ImageDraw.Draw(im); d.line((22, y + 3, 22, y - 3), fill=hx('2A1F48')); d.ellipse((19, y - 8, 25, y - 2), fill=hx('2A1F48')); d.ellipse((20, y - 7, 24, y - 3), fill=hx('FFD23F')); d.point((21, y - 6), fill=hx('FFFFFF')); d.rounded_rectangle((8, y + 32, 36, y + 36), 2, fill=hx('2A1F48')); d.rectangle((9, y + 33, 35, y + 35), fill=hx('8C7BF0')); d.rectangle((9, y + 33, 35, y + 33), fill=hx('C0B4FF')); d.ellipse((19, y + 33, 25, y + 39), fill=hx('2A1F48')); d.ellipse((20, y + 34, 24, y + 38), fill=hx('FFE27A'))
        else:
            d = ImageDraw.Draw(im); d.rectangle((5, y + 13, 38, y + 18), fill=hx('17503E')); d.rectangle((5, y + 14, 38, y + 15), fill=hx('8CF0B8')); d.rectangle((5, y + 16, 38, y + 17), fill=hx('3EBE84'))
            for sg in (-1, 1): d.polygon([(22, y + 37), (22 + sg * 7, y + 33), (22 + sg * 7, y + 41)], fill=hx('E0304E'))
            d.rectangle((20, y + 35, 23, y + 39), fill=hx('FF7A90'))
        out[n] = im
    return out
for k in ('space', 'chef', 'dealer'):
    for n, im in host(k).items(): S[f'h_{k}_{n}'] = im
S.update(rooms.props())
# ---------------------------------------------------------------- вывески
def word(t, c, edge, k=2, lift=None):
    m = tm(t); m = m.crop(m.getbbox()); m = m.resize((m.width * k, m.height * k), 0); im = new(m.width + 6, m.height + 8)
    for dx in range(-2, 3):
        for dy in range(-2, 5):
            if abs(dx) + max(0, abs(dy) - 2) < 4: im.paste(Image.new('RGBA', m.size, hx(edge)), (3 + dx, 3 + dy), m)
    im.paste(Image.new('RGBA', m.size, hx(c)), (3, 3), m)
    if lift: q = im.load(); [q.__setitem__((x, y), hx(lift)) for y in range(3, 3 + m.height // 2) for x in range(im.width) if q[x, y] == hx(c)]
    return im
S['w_sweet_ru'] = word('СЛАДКИЙ РЯД', 'F2566E', 'FFFFFF', lift='FF7A90'); S['w_sweet_en'] = word('SWEET ROW', 'F2566E', 'FFFFFF', lift='FF7A90')
S['w_cards_ru'] = word('КОТЫНКА', 'FFD98A', '5A2E20', lift='FFF0C8'); S['w_cards_en'] = word('CATLITAIRE', 'FFD98A', '5A2E20', lift='FFF0C8')
for i, (ch, c) in enumerate(zip('2048', ('FF9A6A', 'F2568C', 'B65CE0', '2FA8E8'))):
    im = new(20, 28); d = ImageDraw.Draw(im); c = hx(c); d.polygon([(1, 8), (4, 0), (9, 6)], fill=c); d.polygon([(18, 8), (15, 0), (10, 6)], fill=c); rr(d, 0, 7, 20, 20, 4, pmix(c, hx('3A1A5C'), .4)); rr(d, 0, 5, 20, 20, 4, c); rr(d, 2, 6, 16, 2, 1, pmix(c, (255, 255, 255, 255), .4)); m = tm(ch).crop((0, 2, 8, 10)); m = m.crop(m.getbbox()); m = m.resize((m.width * 2, m.height * 2), 0); X = 10 - m.width // 2; im.paste(Image.new('RGBA', m.size, hx('3A1A5C')), (X + 1, 10), m); im.paste(Image.new('RGBA', m.size, hx('FFFFFF')), (X, 9), m); S[f'dig{i}'] = im
# значки-маски
ICONS = dict(undo=['..#....', '.##....', '#####..', '.##..#.', '..#...#', '.....#.', '..###..'], again=['..###.#', '.#...##', '#...###', '#......', '#.....#', '.#...#.', '..###..'], bulb=['..###..', '.#...#.', '.#...#.', '..#.#..', '..###..', '..###..', '...#...'], deal=['####...', '#..####', '#..#..#', '#..#..#', '####..#', '...#..#', '...####'],
    left=['..#..', '.##..', '#####', '.##..', '..#..'], crown=['#..#..#', '##.#.##', '#######', '#######', '.#####.'], day=['.#...#.', '#######', '#.....#', '#.#.#.#', '#.....#', '#######'], grid=['###.###', '###.###', '###.###', '.......', '###.###', '###.###', '###.###'], big=['##.##.##', '##.##.##', '........', '##.##.##', '##.##.##', '........', '##.##.##', '##.##.##'],
    one=['..##..', '.###..', '..##..', '..##..', '..##..', '.####.'], three=['####..', '...##.', '..##..', '...##.', '...##.', '####..'], map=['#.....#', '##...##', '#.#.#.#', '#..#..#', '#.....#', '#.....#'], close=['#...#', '.#.#.', '..#..', '.#.#.', '#...#'], pin=['.....##','...###.','..####.','.####..','.###...','##.....'], ball=['..###..','.#.#.#.','##.#.##','#.#.#.#','##.#.##','.#.#.#.','..###..'], prev=['...#','..##','.###','..##','...#'], next=['#...','##..','###.','##..','#...'], paw=['.#.#.', '#.#.#', '.###.', '#####', '##.##'], auto=['#...#..', '##..##.', '###.###', '##..##.', '#...#..'], spark=['...#...', '...#...', '..###..', '#######', '..###..', '...#...', '...#...'], check=['.....##', '....##.', '##.##..', '.###...', '..#....'], tail=['######', '.####.', '..##..'], play=['##...', '####.', '#####', '####.', '##...'])
for k, v in ICONS.items(): S['g_' + k] = KD.white(v)
# ---------------------------------------------------------------- значки приложений (сам квадратик рисует gen_os.py)
def icons():
    a = new(28, 28); t = tile(1, 21); u = tile(10, 21)
    h, cx, cy = khead('ginger', 9, 7.5, look='happy'); a.alpha_composite(h, (14 - cx, 17 - cy)); gear(a, 'crown', 14, 12, .8)
    b = new(28, 28); b.alpha_composite(S['sw1_2'], (3, 10)); b.alpha_composite(S['sw1_1'], (11, 4)); b.alpha_composite(S['sw1_3'], (11, 13))
    c = new(28, 28); c.alpha_composite(S['mback1'], (3, 3)); c.alpha_composite(S['mini38'], (9, 4))
    for y, r in enumerate(KD.TK['К']):
        for x, ch in enumerate(r):
            if ch == '#': c.putpixel((11 + x, 6 + y), hx(KD.SCOL[2]))
    c.alpha_composite(art(KD.SS[2], {'#': KD.SCOL[2]}), (18, 6)); return dict(tiles=a, sweets=b, cards=c)
for n, im in icons().items(): im.save(f"{HERE}/casual/icon_{n}.png")
S['px'] = new(4, 4, (255, 255, 255, 255))
sheet, pos, used = pack(S, SIZE); sheet.save(f"{TEX}/casual.png")
for n, im in rooms.scenes().items(): im.convert('RGB').quantize(128, dither=0).save(f"{TEX}/casual_{n}.png")

sp = lambda n: "s(%d, %d, %d, %d)" % pos[n]
arr = lambda ns: "{" + ", ".join(sp(n) for n in ns) + "}"
L = ["// GENERATED by tools/gen_casual.py — do not edit by hand.", "package com.retrotech.client.os.gen;", "", "import com.retrotech.client.os.OsDraw;", "import com.retrotech.client.os.Sprite;", "import net.minecraft.resources.ResourceLocation;", "",
     "/** Картинки «2048», «Сладкого ряда» и «Котынки» (casual.png). C_* — белые маски, красятся при рисовании. */", "public final class CasualAtlas {", "    private CasualAtlas() {}", "",
     f"    public static final int SIZE = {SIZE};", '    public static final ResourceLocation TEX = OsDraw.tex("casual");', '    public static final ResourceLocation SPACE = OsDraw.tex("casual_space"), SHOP = OsDraw.tex("casual_shop");',
     '    public static final ResourceLocation[] FELT = {OsDraw.tex("casual_felt0"), OsDraw.tex("casual_felt1"), OsDraw.tex("casual_felt2"), OsDraw.tex("casual_felt3")};', f"    public static final int SCENE_W = {rooms.W_}, SCENE_H = {rooms.H_};", "",
     "    private static Sprite s(int u, int v, int w, int h) {", "        return new Sprite(u, v, w, h, TEX, SIZE);", "    }", ""]
def one(j, n): L.append(f"    public static final Sprite {j} = {sp(n)};")
def many(j, ns): L.append(f"    public static final Sprite[] {j} = {arr(ns)};")
def two(j, rows): L.append(f"    public static final Sprite[][] {j} = {{\n            " + ",\n            ".join(arr(r) for r in rows) + "};")
L.append("    /** Размеры плиток «2048»; TILE[размер][k − 1] — плитка 2^k. */"); L.append("    public static final int[] TILE_SIZE = {" + ", ".join(map(str, SIZES)) + "};")
two('CATS', [[f't{i}_{v}' for v in TC] for i in range(5)]); one('MYSTERY', 'mystery'); many('MUG', [f'mug{v}' for v in TC]); many('DIGIT', [f'dig{i}' for i in range(4)])
L.append("    /** Сладости: [0 — крупно, 1 — для телефона][вид − 1]. */")
two('SWEET', [[f'sw{z}_{i}' for i in range(1, 7)] for z in (0, 1)]); two('FISH_H', [[f'fh{z}_{i}' for i in range(1, 7)] for z in (0, 1)]); two('FISH_V', [[f'fv{z}_{i}' for i in range(1, 7)] for z in (0, 1)]); two('CAKE', [[f'ck{z}_{i}' for i in range(1, 7)] for z in (0, 1)])
many('YARN', ['yarn0', 'yarn1']); two('CRATE', [[f'cr{z}_{q}' for q in range(4)] for z in (0, 1)]); two('WAFFLE', [[f'wf{z}_{q}' for q in (1, 2)] for z in (0, 1)]); many('KITTEN', ['cat0', 'cat1', 'cat2']); one('SYRUP', 'syrup'); many('FLY', ['fly_w', 'fly_e', 'fly_n', 'fly_s']); many('BOOST', ['b_paw', 'b_pin', 'b_yarn'])
for j, n in (('STAR_ON', 'star_on'), ('STAR_OFF', 'star_off'), ('STAR_S', 'star_s'), ('STAR_N', 'star_n'), ('LOCK', 'lock'), ('NODE_ON', 'node_on'), ('NODE_DONE', 'node_done'), ('NODE_OFF', 'node_off')): one(j, n)
many('CARD', [f'card{i}' for i in range(52)]); many('MINI', [f'mini{i}' for i in range(52)]); many('BACK', [f'back{i}' for i in range(5)]); many('MINI_BACK', [f'mback{i}' for i in range(5)])
for j, k in (('SUIT', 'su'), ('SUIT_DOWN', 'sd'), ('SUIT_S', 'ss'), ('SUIT_BIG', 'sb')): many(j, [f'{k}{i}' for i in range(4)])
nm = lambda c: f'{ord(c[0]):x}{len(c)}'
L.append("    /** Достоинства карт: [0 — русские, 1 — английские][0..12]; DOWN — перевёрнутые, S — мелкие. */")
for j, k in (('RANK', 'ru'), ('RANK_DOWN', 'rd'), ('RANK_S', 'rs')): two(j, [[k + nm(c) for c in r] for r in (KD.RU, KD.EN)])
L.append("    /** Котик: 0–2 — хвост, 3 — моргнул, 4 — смотрит вверх, 5 — радуется, 6 — спит, 7 — ой. */")
for j, k in (('HOST_SPACE', 'space'), ('HOST_CHEF', 'chef'), ('HOST_DEALER', 'dealer')): many(j, [f'h_{k}_{n}' for n in ('a', 'b', 'c', 'blink', 'up', 'happy', 'sleep', 'oops')])
for n in rooms.props(): one(n.upper(), n)
for n in ('w_sweet_ru', 'w_sweet_en', 'w_cards_ru', 'w_cards_en'): one(n.upper(), n)
for k in ICONS: one('C_' + k.upper(), 'g_' + k)
one('PX', 'px'); L.append("    public static final int[] SUIT_COLOR = {" + ", ".join('0xFF' + c for c in KD.SCOL) + "};"); L.append("    public static final int[] CAT_COLOR = {" + ", ".join('0xFF' + TC[v] for v in TC) + "};"); L.append("}")
open(JAVA, "w", encoding="utf-8").write("\n".join(L) + "\n")
print(f"картинок {len(S)}, занято {used} из {SIZE} строк")
