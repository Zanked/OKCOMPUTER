"""Телефон-раскладушка: форма и приёмы — как у компьютеров (tools/style_soft32.py: мягкий градиент, прорези, экран в рамке),
а пастель поярче, крылатое сердечко, полоски, звёздочки и срезанные углы — от прежнего «конфетного» телефона.
Пишет models/phone/phone.mesh и textures/item/phone_<цвет>.png. Заменяет tools/phone/ (прежняя «конфетная» модель из Blender).

usage: python3 tools/gen_phone_model.py <project-root>

Координаты — как ждёт PhoneMesh.java: X вправо, Y к шарниру, Z к лицу, телефон закрыт; крышка крутится вокруг (y .48, z .005).
Всё на сетке PX = 0.02, один пиксель текстуры — один шаг сетки (пиксели везде одного размера, без растяжения).
"""
import math, os, struct, sys
HERE = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(HERE, "v6_lib.py"), encoding="utf-8").read())
exec(open(os.path.join(HERE, "style_soft32.py"), encoding="utf-8").read())
S = 128
PX = 0.02
HY, HZ, HR = 0.48, 0.005, 0.062                       # шарнир
SX, SY0, SY1, SZ = 0.1725, -0.2425, 0.2025, -0.0016   # дисплей (PhoneMesh.SX, SY_TOP, SY_BOTTOM, SZ)

# Цвета: body — корпус, lid — крышка, low — боковые клавиши и звёздочки корпуса (если не b2), b1/b2 — кнопки, крылья и значки (между компьютером и прежним телефоном).
PHONE = {
    "sakura": {"body": (246, 190, 212), "lid": (250, 208, 226), "b1": (246, 134, 184), "b2": (136, 222, 240), "low": (240, 128, 176)},
    "sky": {"body": (166, 206, 244), "lid": (186, 226, 244), "b1": (112, 164, 242), "b2": (252, 156, 192)},
    "honey": {"body": (248, 212, 116), "lid": (252, 228, 148), "b1": (246, 142, 108), "b2": (130, 218, 238)},
    "cream": {"body": (246, 222, 192), "lid": (250, 226, 206), "b1": (246, 164, 146), "b2": (146, 226, 178)},
}
# ------------------------------------------------------------------ геометрия
QUADS = []      # (часть, 4 точки: лев-верх, прав-верх, прав-низ, лев-низ, нормаль, рисунок, w px, h px, доля u, доля v)
def quad(part, pts, n, kind, w, h):
    cw, ch = max(1, math.ceil(w / PX - 0.02)), max(1, math.ceil(h / PX - 0.02))
    QUADS.append((part, pts, n, kind, cw, ch, min(1, w / PX / cw), min(1, h / PX / ch)))

def box(part, x0, x1, y0, y1, z0, z1, **f):
    """Грани: top (+Z, верх рисунка к шарниру), under (−Z, верх — ОТ шарнира: так видна раскрытая крышка),
    left/right (±X), hinge (+Y), tip (−Y). Чего нет — не рисуется (спрятано)."""
    w, h, d = x1 - x0, y1 - y0, z1 - z0
    if "top" in f: quad(part, [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], (0, 0, 1), f["top"], w, h)
    if "under" in f: quad(part, [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)], (0, 0, -1), f["under"], w, h)
    if "right" in f: quad(part, [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)], (1, 0, 0), f["right"], d, h)
    if "left" in f: quad(part, [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)], (-1, 0, 0), f["left"], d, h)
    if "tip" in f: quad(part, [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)], (0, -1, 0), f["tip"], w, d)
    if "hinge" in f: quad(part, [(x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0)], (0, 1, 0), f["hinge"], w, d)
def cbox(part, x0, x1, y0, y1, z0, z1, c=.04, **f):
    """Коробка со срезанными углами (вид сверху): грани top/under — восьмиугольники, side — все стенки, left/right/tip/hinge."""
    w, h, d = x1 - x0, y1 - y0, z1 - z0
    ring = [(x0 + c, y1), (x1 - c, y1), (x1, y1 - c), (x1, y0 + c), (x1 - c, y0), (x0 + c, y0), (x0, y0 + c), (x0, y1 - c)]
    for name, z, nz in (("top", z1, 1), ("under", z0, -1)):
        if name not in f: continue
        cw, ch = math.ceil(w / PX - .02), math.ceil(h / PX - .02)
        uv = lambda p: ((p[0] - x0) / PX, ((y1 - p[1]) if nz > 0 else (p[1] - y0)) / PX)
        for q in ((0, 1, 2, 7), (7, 2, 3, 6), (6, 3, 4, 5)):
            QUADS.append((part, [(*ring[i], z) for i in q], (0, 0, nz), f[name], cw, ch, [uv(ring[i]) for i in q], None))
    r = math.sqrt(.5)
    for (a, b, n, kind) in ((0, 1, (0, 1, 0), "hinge"), (2, 3, (1, 0, 0), "right"), (4, 5, (0, -1, 0), "tip"), (6, 7, (-1, 0, 0), "left")):
        if kind not in f: continue
        (xa, ya), (xb, yb) = ring[a], ring[b]
        if kind in ("hinge", "tip"):
            quad(part, [(xb, yb, z1), (xa, ya, z1), (xa, ya, z0), (xb, yb, z0)], n, f[kind], abs(xb - xa), d)
        elif kind == "right": quad(part, [(xa, ya, z0), (xa, ya, z1), (xb, yb, z1), (xb, yb, z0)], n, f[kind], d, abs(yb - ya))
        else: quad(part, [(xb, yb, z1), (xb, yb, z0), (xa, ya, z0), (xa, ya, z1)], n, f[kind], d, abs(yb - ya))
    for (a, b, n) in ((1, 2, (r, r, 0)), (3, 4, (r, -r, 0)), (5, 6, (-r, -r, 0)), (7, 0, (-r, r, 0))):
        (xa, ya), (xb, yb) = ring[a], ring[b]
        quad(part, [(xa, ya, z1), (xb, yb, z1), (xb, yb, z0), (xa, ya, z0)], n, f.get("corner", "step"), 2 * PX, d)

HEART = [".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."]
WING = ["####", "####", ".###", "..#."]          # правое крыло зеркалится; ближний к сердцу край — справа
def winged(y, up, z0, z1, face):
    """Крылатое сердечко из кубиков: y — верхняя кромка, up=+1 — верх картинки к шарниру (снаружи), −1 — от шарнира (внутри)."""
    def row(cells, x, r, kind, z):
        i = 0
        while i < len(cells):
            j = i
            while j < len(cells) and cells[j] == "#": j += 1
            if j > i:
                a, b = sorted((y - up * r * PX, y - up * (r + 1) * PX))
                box("Lid", x + i * PX, x + j * PX, a, b, *z, **{face: f"{kind}{r}"}, **rim(kind + "_side"))
            i = j + 1
    for r, s in enumerate(HEART): row(s, -.07, r, "heart", (z0, z1))
    dz = .004 if face == "top" else -.004
    zw = (z0, z1 - dz) if face == "top" else (z0 - dz, z1)
    for r, s in enumerate(WING): row(s, -.16, r + 1, "wing", zw); row(s[::-1], .08, r + 1, "wing", zw)

def rim(kind): return dict(left=kind, right=kind, tip=kind, hinge=kind)

def barrel(part, x0, x1, side, cap):
    """Восьмигранный цилиндр шарнира вдоль X."""
    p = [(HY + HR * math.cos(a), HZ + HR * math.sin(a)) for a in (math.pi / 8 + k * math.pi / 4 for k in range(8))]
    for k in range(8):
        (ya, za), (yb, zb) = p[k], p[(k + 1) % 8]
        a = (k + 1) * math.pi / 4
        quad(part, [(x0, yb, zb), (x1, yb, zb), (x1, ya, za), (x0, ya, za)], (0, math.cos(a), math.sin(a)), side, x1 - x0, 2 * HR * math.sin(math.pi / 8))
    for x, nx in ((x0, -1), (x1, 1)):
        for q in ((0, 1, 2, 3), (0, 3, 4, 7), (4, 5, 6, 7)):
            quad(part, [(x, *p[i]) for i in q], (nx, 0, 0), cap, PX, PX)

# --- корпус с клавиатурой
cbox("Base", -.28, .28, -.47, .47, -.113, -.003, corner="bcorner", top="deck", under="plate", left="side_l", right="side_r", tip="tip", hinge="tail")
cbox("Base", -.24, .24, -.43, .43, -.133, -.113, under="belly", **rim("step"))
# кнопки: (x0, x1, y0, y1, высота, рисунок)
def key(x0, x1, y0, y1, top, kind): box("Base", x0, x1, y0, y1, -.003, top, top=kind, **rim(kind + "_side"))
key(-.08, .08, .18, .34, .015, "pad"); key(-.04, .04, .22, .30, .025, "ok")           # крестовина и «ОК»
key(-.22, -.12, .28, .34, .015, "mod"); key(.12, .22, .28, .34, .015, "mod")          # софт-клавиши
key(-.22, -.12, .18, .24, .015, "call"); key(.12, .22, .18, .24, .015, "end")         # трубки
for r in range(4):
    for c in range(3): key(-.22 + c * .16, -.10 + c * .16, .06 - r * .12, .14 - r * .12, .017, "mod" if r == 3 and c != 1 else "key")
box("Base", .28, .30, -.17, -.03, -.09, -.03, **{**rim("knob_side"), "top": "knob_side", "under": "knob_side", "right": "knob_v"})
barrel("Base", -.26, -.16, "barrel", "cap"); barrel("Base", .16, .26, "barrel", "cap")
# --- крышка: лицевая ступенька снаружи (как кинескоп у монитора), внутри — «передняя панель монитора»
cbox("Lid", -.28, .28, -.47, .47, .009, .109, corner="lcorner", under="face", top="lplate", left="lside", right="lside", tip="ltip", hinge="ltail")
cbox("Lid", -.24, .24, -.43, .43, .109, .129, corner="lstep", top="shell", **rim("lstep"))
winged(.05, 1, .129, .145, "top")
cbox("Lid", -.22, .22, .11, .35, .129, .139, corner="lstep", top="porthole", **rim("lstep"))             # наружное окошко в рамке
F = .06                                                                               # рамка вокруг дисплея, 3 px
def bar(x0, x1, y0, y1, kind, **inner): box("Lid", x0, x1, y0, y1, -.011, .009, under=kind, **{**rim("lstep"), **inner})
bar(-SX - F, SX + F, SY0 - F, SY0, "fr_t", hinge="lip_dark")
bar(-SX - F, SX + F, SY1, SY1 + F, "fr_b", tip="lip_lit")
bar(-SX - F, -SX, SY0, SY1, "fr_s", right="lip_dark"); bar(SX, SX + F, SY0, SY1, "fr_s", left="lip_dark")
winged(.27, -1, -.008, .009, "under")                                                 # «Домой» — сердечко
box("Lid", .28, .30, -.12, 0, .04, .08, **{**rim("knob_side"), "top": "knob_side", "under": "knob_side", "right": "knob_v"})
barrel("Lid", -.15, .15, "barrel_mid", "cap")
quad("Screen", [(-SX, SY0, SZ), (SX, SY0, SZ), (SX, SY1, SZ), (-SX, SY1, SZ)], (0, 0, -1), "glass", 2 * SX, SY1 - SY0)

# ------------------------------------------------------------------ рисунки (цвета и приёмы — как у компьютера)
GREEN, RED, PORT = (120, 190, 130), (214, 112, 104), (150, 150, 154)
def plain(k=1.0, rim=True): return lambda t, x, y, w, h, V: soft(t, x, y, w, h, tone(V["base"], k), rim=rim)
def flat(k): return lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(V["base"], k))
def lidly(f):
    """Тот же рисунок, но цветом крышки."""
    return lambda t, x, y, w, h, V: f(t, x, y, w, h, {**V, "base": V["lid"]})
def spark(t, x, y, c):
    for a, b in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)): t.p(x + a, y + b, c)
def deck(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, .03, -.03)
    for sx in (3, w - 4): spark(t, x + sx, y + h - 4, lit(V.get("low", V["b2"]), .35 if "low" not in V else .8))
    for i in range(2, w - 2): t.p(x + i, y + 15, tone(b, .86)); t.p(x + i, y + 16, lit(b, .4))      # шов между крестовиной и цифрами
    for i in range(10, 18): t.p(x + i, y + h - 3, tone(b, .8))
    t.p(x + 13, y + h - 3, (60, 56, 64)); t.p(x + 14, y + h - 3, (60, 56, 64))                      # микрофон
    t.p(x + 13, y + 4, GREEN); t.p(x + 15, y + 4, tone(b, .74))                                     # огоньки, как на клавиатуре
def keytop(col):
    def f(t, x, y, w, h, V):
        c = col(V)
        for j in range(h):
            for i in range(w): t.p(x + i, y + j, lit(c, .45) if j == 0 else tone(c, .92) if j == h - 1 else c)
        t.p(x + w - 1, y + h - 1, tone(c, .84))
    return f
def keyside(col): return lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(col(V), .74))
K = {"key": lambda V: mix(KEY, V["b1"], .38), "mod": lambda V: mix(KEY, V.get("low", V["b2"]), .75), "ok": lambda V: V["b1"],
     "pad": lambda V: mix(KEY, V["base"], .3), "call": lambda V: mix(GREEN, V["base"], .25), "end": lambda V: mix(RED, V["base"], .25)}
def pad(t, x, y, w, h, V):
    keytop(K["pad"])(t, x, y, w, h, V); d = tone(K["pad"](V), .6)
    for a in ((3, 1), (4, 1), (3, 6), (4, 6), (1, 3), (1, 4), (6, 3), (6, 4)): t.p(x + a[0], y + a[1], d)
def side(ports):
    def f(t, x, y, w, h, V):
        b = V["base"]; soft(t, x, y, w, h, tone(b, .97))
        for r in range(4, 13, 2):
            for i in range(1, w - 1): t.p(x + i, y + r, tone(b, .72)); t.p(x + i, y + r + 1, lit(b, .35))
        if ports:
            t.rect(x + 1, y + h - 14, 3, 5, PORT); t.rect(x + 2, y + h - 13, 1, 3, (40, 40, 46))
            t.rect(x + 1, y + h - 7, 3, 3, PORT); t.p(x + 2, y + h - 6, (40, 40, 46))
    return f
def lside(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, tone(b, .97))
    for r in (5, 7, 9):
        for i in range(1, w - 1): t.p(x + i, y + r, tone(b, .72))
def tip(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, tone(b, .96)); t.rect(x + w // 2 - 4, y + 2, 8, 2, tone(b, .82))
    for i in range(6): t.p(x + w // 2 - 3 + i, y + 2, (60, 56, 64))                                  # щель, как у дисковода
def belly(t, x, y, w, h, V):
    """Низ корпуса: крышка батареи с защёлкой и наклейка, как сзади у монитора. Верх рисунка — дальний от шарнира край."""
    b = tone(V["base"], .96); soft(t, x, y, w, h, b)
    for i in range(3, w - 3): t.p(x + i, y + 6, tone(b, .76)); t.p(x + i, y + 7, lit(b, .3)); t.p(x + i, y + 26, tone(b, .76))
    for j in range(6, 27): t.p(x + 3, y + j, tone(b, .76)); t.p(x + w - 4, y + j, tone(b, .8))
    for r in (9, 11): slit(t, x + w // 2 - 3, y + r, 6, b, .72)
    t.rect(x + 6, y + 16, 12, 7, (244, 242, 236)); t.rect(x + 7, y + 17, 3, 2, V["accent"])
    for i in range(11, 17): t.p(x + i, y + 17, (150, 150, 150))
    for i in range(7, 17): t.p(x + i, y + 20 + (i % 3 == 0), (150, 150, 150))
    for r in range(31, 39, 2): slit(t, x + 6, y + r, 12, b, .72)
def shell(t, x, y, w, h, V):
    """Крышка снаружи: окошко (своя деталь), ниже прорези динамика и значок."""
    b = V["base"]; soft(t, x, y, w, h, b)
    for j in range(1, h - 1):                                                                        # мягкие косые полоски
        for i in range(1, w - 1):
            if (i + j) % 8 < 3: t.p(x + i, y + j, lit(t.g(x + i, y + j), .4))
    for (i, j) in ((3, 29), (w - 4, 29)): spark(t, x + i, y + j, (255, 255, 255))
    for r in (31, 33): slit(t, x + 7, y + r, 10, b, .72)
    t.rect(x + 9, y + 37, 6, 2, tone(b, .84)); t.p(x + 7, y + 37, V["accent"]); t.p(x + 7, y + 38, lit(V["accent"], .4))
    t.p(x + w - 5, y + 38, GREEN)
def porthole(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, tone(b, 1.02))
    t.rect(x + 1, y + 1, w - 2, h - 2, tone(b, .8)); p_glass(t, x + 2, y + 2, w - 4, h - 4, V)
    g = V["b2"]                                                                                     # часы 12:47
    font = {"1": (".#.", "##.", ".#.", ".#.", "###"), "2": ("##.", "..#", ".#.", "#..", "###"), "4": ("#.#", "#.#", "###", "..#", "..#"),
            "7": ("###", "..#", ".#.", ".#.", ".#."), ":": (".", "#", ".", "#", ".")}
    cx = x + (w - 17) // 2 + 1
    for ch in "12:47":
        for j, row in enumerate(font[ch]):
            for i, c in enumerate(row):
                if c == "#": t.p(cx + i, y + 4 + j, g)
        cx += len(font[ch][0]) + 1
def face(t, x, y, w, h, V):
    """Внутренняя сторона крышки: динамик сверху, под рамкой — значок и лампочка, как на подбородке монитора."""
    b = V["base"]; soft(t, x, y, w, h, b)
    for i in range(9, 19):
        t.p(x + i, y + 4, tone(b, .68) if i % 2 else tone(b, .86)); t.p(x + i, y + 5, lit(b, .3))
    for sx in (3, w - 4): spark(t, x + sx, y + 4, (255, 255, 255))
    t.p(x + w - 4, y + 42, GREEN); t.p(x + 3, y + 42, V["b1"])
def knob_v(t, x, y, w, h, V):
    c = tone(V["base"], .88); t.rect(x, y, w, h, c)
    for j in range(1, h - 1, 2):
        for i in range(w): t.p(x + i, y + j, tone(c, .8))
def barrel_p(t, x, y, w, h, V):
    b = tone(V["base"], .9)
    for i in range(w):
        for j in range(h): t.p(x + i, y + j, tone(b, .82) if i in (0, w - 1) else lit(b, .25) if j == 0 else b)
def barrel_mid(t, x, y, w, h, V):
    for i in range(w):
        for j in range(h): t.p(x + i, y + j, tone(V["base"], .74 if i % 3 == 1 else .86))
def heart_row(r):
    def f(t, x, y, w, h, V):
        for i in range(w): t.p(x + i, y, tone(V["b1"], .88) if r > 3 or i == w - 1 else V["b1"])
        if r == 0: t.p(x, y, lit(V["b1"], .5))
        if r == 1: t.p(x + 1, y, (255, 255, 255))
        if r == 2:
            for i in (2, 4): t.p(x + i, y, (84, 44, 84))                                             # глазки
        if r == 3: t.p(x + 2, y, tone(V["b1"], .7))
    return f
def wing_row(r): return lambda t, x, y, w, h, V: t.rect(x, y, w, h, lit(V["b2"], (0, .6, .35, .1, 0)[r]))
PH = {"plate": plain(.93), "bcorner": flat(.92), "lplate": lidly(plain(.93)), "lcorner": lidly(flat(.92)), "lstep": lidly(flat(.84)), "ltip": lidly(tip),
      "ltail": lidly(plain(.88, False)), "heart_side": lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(V["b1"], .74)),
      "wing_side": lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(V["b2"], .78)),
      **{f"heart{r}": heart_row(r) for r in range(6)}, **{f"wing{r}": wing_row(r) for r in range(5)},
      "deck": deck, "side_l": side(True), "side_r": side(False), "lside": lidly(lside), "tip": tip, "tail": plain(.88, False), "step": flat(.84), "belly": belly,
      "shell": lidly(shell), "porthole": lidly(porthole), "face": lidly(face), "fr_t": lidly(plain(1.04)), "fr_b": lidly(plain(1.04)), "fr_s": lidly(plain(1.04)), "lip_dark": lidly(flat(.62)),
      "lip_lit": lambda t, x, y, w, h, V: t.rect(x, y, w, h, lit(V["lid"], .3)), "glass": p_glass, "knob_v": knob_v, "knob_side": flat(.76), "barrel": barrel_p,
      "barrel_mid": lidly(barrel_mid), "cap": flat(.7), "pad": pad}
for k, col in K.items():
    PH.setdefault(k, keytop(col)); PH[k + "_side"] = keyside(col)

# ------------------------------------------------------------------ укладка в атлас и запись
slots = sorted({q[3:6] for q in QUADS}, key=lambda s: (-s[2], -s[1], s[0]))
sky, pos = [0] * S, {}
for (k, w, h) in slots:
    y, x = min((max(sky[x:x + w]), x) for x in range(S - w + 1))
    assert y + h <= S, "атлас переполнен"
    pos[(k, w, h)] = (x, y)
    for i in range(x, x + w): sky[i] = y + h
A = f"{sys.argv[1]}/src/main/resources/assets/retrotech"
for var, V in VARIANTS.items():
    V = {"base": PHONE[var]["body"], "accent": V["accent"], **PHONE[var]}
    set_theme(V); t = Tex(1); t.rect(0, 0, S, S, shade(V["base"], .9))
    for (k, w, h), (x, y) in pos.items(): PH[k](t, x, y, w, h, V)
    t.save(f"{A}/textures/item/phone_{var}.png")
with open(f"{A}/models/phone/phone.mesh", "wb") as f:
    f.write(b"RTPH" + struct.pack("<i", 1))
    for part in ("Base", "Lid", "Screen"):
        qs = [q for q in QUADS if q[0] == part]
        f.write(struct.pack("<i", len(qs) * 2))
        for _, pts, n, k, w, h, fu, fv in qs:
            x, y = pos[(k, w, h)]
            uv = [(x + a, y + b) for a, b in fu] if fv is None else [(x, y), (x + w * fu, y), (x + w * fu, y + h * fv), (x, y + h * fv)]
            for i in (0, 1, 2, 0, 2, 3): f.write(struct.pack("<8f", *pts[i], uv[i][0] / S, uv[i][1] / S, *n))
print("phone:", len(QUADS), "quads, atlas", max(sky), "of", S)
