"""Фотоаппарат-лисичка в одном стиле с телефоном (tools/gen_phone_model.py): форма, прорези и экран в рамке — как у компьютеров,
пастель и рисунок лисички — от прежнего фотоаппарата (tools/camera/fox_art.png). Все кнопки — квадратные.
Пишет models/camera/camera.mesh и textures/item/camera_<цвет>.png. Заменяет tools/camera/export_camera.py.

usage: python3 tools/gen_camera_model.py <project-root>

Координаты — в пикселях (1/64 единицы модели), как ждёт CameraMesh.java: Y вверх, объектив смотрит на −Z, экран на +Z.
Спереди лево зрителя — это +X. Обход вершин — против часовой: у глаза фотоаппарат рисуется с отсечением задних граней.
"""
import math, os, struct, sys
HERE = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(HERE, "v6_lib.py"), encoding="utf-8").read())
exec(open(os.path.join(HERE, "style_soft32.py"), encoding="utf-8").read())
S = 256
ART = Image.open(os.path.join(HERE, "camera", "fox_art.png")).convert("RGB")
# те же цвета, что у телефона: body — корпус, lid — ручка, объектив и рамка, b1/b2 — кнопки
COL = {
    "sakura": {"body": (246, 190, 212), "lid": (250, 214, 230), "b1": (246, 134, 184), "b2": (240, 128, 176)},
    "sky": {"body": (166, 206, 244), "lid": (192, 226, 246), "b1": (112, 164, 242), "b2": (252, 156, 192)},
    "honey": {"body": (248, 212, 116), "lid": (252, 230, 158), "b1": (246, 142, 108), "b2": (130, 218, 238)},
    "cream": {"body": (246, 222, 192), "lid": (250, 232, 214), "b1": (246, 164, 146), "b2": (146, 226, 178)},
}
ORANGE, ORANGE_D, CREAM, DARK = (242, 174, 52), (198, 120, 20), (250, 243, 230), (40, 40, 48)

# ------------------------------------------------------------------ геометрия
QUADS = []      # (точки, нормаль, рисунок, w, h, uv точек внутри рисунка)
def poly(pts, n, kind, w, h, uv): QUADS.append((pts, n, kind, max(1, math.ceil(w - .02)), max(1, math.ceil(h - .02)), uv))
def quad(pts, n, kind, w, h): poly(pts, n, kind, w, h, [(0, 0), (w, 0), (w, h), (0, h)])      # лев-верх, прав-верх, прав-низ, лев-низ
def box(x0, x1, y0, y1, z0, z1, c=0, **f):
    """front (−Z), back (+Z), left/right (+X/−X — лево и право зрителя спереди), up, down, corner — срезанные углы (c px)."""
    w, h, d = x1 - x0, y1 - y0, z1 - z0
    ring = [(x0 + c, y1), (x1 - c, y1), (x1, y1 - c), (x1, y0 + c), (x1 - c, y0), (x0 + c, y0), (x0, y0 + c), (x0, y1 - c)]
    for name, z, nz in (("front", z0, -1), ("back", z1, 1)):
        if name not in f: continue
        uv = [((x1 - x) if nz < 0 else (x - x0), y1 - y) for x, y in ring]
        for q in (((0, 1, 2, 7), (7, 2, 3, 6), (6, 3, 4, 5)) if c else ((0, 1, 3, 5),)):
            poly([(*ring[i], z) for i in q], (0, 0, nz), f[name], w, h, [uv[i] for i in q])
    a, b = y1 - c, y0 + c
    if "left" in f: quad([(x1, a, z1), (x1, a, z0), (x1, b, z0), (x1, b, z1)], (1, 0, 0), f["left"], d, a - b)
    if "right" in f: quad([(x0, a, z0), (x0, a, z1), (x0, b, z1), (x0, b, z0)], (-1, 0, 0), f["right"], d, a - b)
    if "up" in f: quad([(x1 - c, y1, z1), (x0 + c, y1, z1), (x0 + c, y1, z0), (x1 - c, y1, z0)], (0, 1, 0), f["up"], w - 2 * c, d)
    if "down" in f: quad([(x1 - c, y0, z0), (x0 + c, y0, z0), (x0 + c, y0, z1), (x1 - c, y0, z1)], (0, -1, 0), f["down"], w - 2 * c, d)
    if c:
        r = math.sqrt(.5)
        for i, j, n in ((1, 2, (r, r, 0)), (3, 4, (r, -r, 0)), (5, 6, (-r, -r, 0)), (7, 0, (-r, r, 0))):
            (xa, ya), (xb, yb) = ring[i], ring[j]
            quad([(xa, ya, z0), (xb, yb, z0), (xb, yb, z1), (xa, ya, z1)], n, f.get("corner", "step"), c * math.sqrt(2), d)
def rim(k): return dict(left=k, right=k, up=k, down=k)
def drum(cx, cy, R, z0, z1, face, side):
    """Восьмигранник объектива: сторона к стороне — 2R."""
    k = R * math.tan(math.pi / 8)
    box(cx - R, cx + R, cy - R, cy + R, z0, z1, c=R - k, front=face, **rim(side), corner=side)

FZ, BZ = -5, 13
box(-32, 32, -25, 19, FZ, BZ, c=4, front="front", back="plain_b", up="roof", down="floor", left="side_l", right="side_r", corner="corner")
box(-30, 30, -23, 17, BZ, BZ + 1, c=4, back="rear", **rim("step"))
box(17, 31, -24, 18, FZ - 3, FZ, c=3, front="grip", **rim("lstep"), corner="lstep")                      # ручка с надписью
for i in range(3): box(21, 28, -21 + i * 5, -17 + i * 5, FZ - 5, FZ - 3, front="pill", **rim("orange_d"))  # три кнопки на ручке
LX, LY = -7, -5
drum(LX, LY, 15, FZ - 8, FZ, "ring", "rib"); drum(LX, LY, 11, FZ - 10.5, FZ - 8, "lens", "white")
for x in (-1, -20): box(x, x + 6, -25, -21, FZ - 3, FZ, front="paw", **rim("paw_side"))                   # лапки
def body_px(c):                                                    # голубые пиксели рисунка — корпус, их не берём
    hh, ss, vv = __import__("colorsys").rgb_to_hsv(*(k / 255 for k in c))
    return .47 <= hh <= .64 and ss >= .12 and vv >= .3
AV = 212                                                           # строка рисунка у верхней кромки корпуса
EARS = []
for v in range(AV - 8, AV):                                        # ушки — из кубиков, по пикселям рисунка
    u = 0
    while u < 64:
        e = u
        while e < 64 and not body_px(ART.getpixel((e, v))): e += 1
        if e > u and 20 < u < 60:
            y = 19 + AV - v; EARS.append((v, u, e))
            box(32 - e, 32 - u, y - 1, y, FZ, 0, front=f"ear{len(EARS) - 1}", back="orange_d", **rim("orange"))
        u = max(e, u + 1)
box(17, 26, 19, 21, -3, 5, front="btn1_side", back="btn1_side", left="btn1_side", right="btn1_side", up="btn1")        # спуск
box(11, 14, 19, 20, -1, 2, front="orange_d", back="orange_d", left="orange_d", right="orange_d", up="power")         # питание
# сзади: экран 32x24 в рамке, как у монитора; крестовина и две кнопки
X0, X1, Y0, Y1, SZ = -23, 9, -16, 8, BZ + 2.25
quad([(X0, Y1, SZ), (X1, Y1, SZ), (X1, Y0, SZ), (X0, Y0, SZ)], (0, 0, 1), "screen", 32, 24)
def bar(x0, x1, y0, y1, k, **inner): box(x0, x1, y0, y1, BZ + 1, BZ + 2.75, back=k, **{**rim("lstep"), **inner})
bar(X0 - 3, X1 + 3, Y1, Y1 + 3, "fr_h", down="lip"); bar(X0 - 3, X1 + 3, Y0 - 3, Y0, "fr_h", up="lip_lit")
bar(X0 - 3, X0, Y0, Y1, "fr_v", left="lip"); bar(X1, X1 + 3, Y0, Y1, "fr_v", right="lip")
def btn(cx, cy, k, r=2, h=1.5): box(cx - r, cx + r, cy - r, cy + r, BZ + 1, BZ + 1 + h, back=k, **rim(k + "_side"))
CX, CY = 21, 0
for dx, dy, k in ((0, 5, "up"), (0, -5, "dn"), (5, 0, "rt"), (-5, 0, "lt")): btn(CX + dx, CY + dy, "key_" + k)
btn(CX, CY, "ok"); btn(CX - 4, CY - 13, "btn2"); btn(CX + 4, CY - 13, "btn2")

# ------------------------------------------------------------------ рисунки
def lidly(f): return lambda t, x, y, w, h, V: f(t, x, y, w, h, {**V, "base": V["lid"]})
def flat(k): return lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(V["base"], k))
def plain(k=1.0, r=True): return lambda t, x, y, w, h, V: soft(t, x, y, w, h, tone(V["base"], k), rim=r)
def const(c): return lambda t, x, y, w, h, V: t.rect(x, y, w, h, c)
def spark(t, x, y, c):
    for a, b in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)): t.p(x + a, y + b, c)
def stamp(t, x, y, w, h, u0, v0):
    for j in range(h):
        for i in range(w):
            c = ART.getpixel((u0 + i, v0 + j))
            if not body_px(c): t.p(x + i, y + j, c)
def front(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b); stamp(t, x, y, w, h, 0, AV)
    for i, j in ((60, 21), (18, 5)): spark(t, x + i, y + j, (255, 255, 255))
    for r in (33, 35): slit(t, x + 55, y + r, 6, b, .72)
def grip(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    for j in range(1, h - 1):
        for i in range(1, w - 1):
            if (i + j) % 8 < 3: t.p(x + i, y + j, lit(t.g(x + i, y + j), .4))
    for v in range(AV + 1, AV + 28):                              # буквы FOX: сначала тень, потом сами
        for u in range(1, 15):
            if not body_px(ART.getpixel((u, v))):
                if 0 <= u < 14 and u < w and v - AV < h: t.p(x + u, y + v - AV, tone(b, .8))
    stamp(t, x, y, w, 27, 1, AV + 1)
def rear(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b)
    for i in range(4): t.p(x + 47 + i, y + 4, tone(b, .72)); t.p(x + 47 + i, y + 5, lit(b, .3))
    t.p(x + 53, y + 4, (120, 190, 130))
    t.p(x + 19, y + h - 3, V["b1"]); t.p(x + 20, y + h - 3, lit(V["b1"], .4))
def roof(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, .02, -.02)
    for r in (3, 5):
        for k in range(36, 50, 4): t.p(x + k, y + r, tone(b, .72)); t.p(x + k + 1, y + r, tone(b, .72))
def floor(t, x, y, w, h, V):
    b = tone(V["base"], .94); soft(t, x, y, w, h, b)
    for i in range(34, 52): t.p(x + i, y + 4, tone(b, .78)); t.p(x + i, y + 13, tone(b, .78))
    for j in range(4, 14): t.p(x + 34, y + j, tone(b, .78)); t.p(x + 51, y + j, tone(b, .78))
    t.rect(x + 10, y + 6, 12, 6, (244, 242, 236)); t.rect(x + 11, y + 7, 3, 2, V["b1"])
    for i in range(15, 21): t.p(x + i, y + 7, (150, 150, 150)); t.p(x + i - 3, y + 10, (150, 150, 150))
def side(ports):
    def f(t, x, y, w, h, V):
        b = V["base"]; soft(t, x, y, w, h, tone(b, .97))
        for r in (4, 6, 8): slit(t, x + 5, y + r, 8, b, .72)
        if ports:
            t.rect(x + 6, y + 15, 5, 8, (150, 150, 154)); t.rect(x + 7, y + 16, 3, 6, DARK)
            t.rect(x + 6, y + 26, 5, 5, (150, 150, 154)); t.rect(x + 7, y + 27, 3, 3, DARK)
        else:
            t.rect(x + 7, y + 16, 4, 9, tone(b, .8)); t.rect(x + 8, y + 17, 2, 7, tone(b, .6))
    return f
def rib(t, x, y, w, h, V):
    b = V["base"]
    for j in range(h):
        for i in range(w):
            q = (i if w >= h else j) % 3
            t.p(x + i, y + j, tone(b, .76) if q == 0 else lit(b, .3) if q == 1 else b)
def ring(t, x, y, w, h, V):
    b = V["base"]; soft(t, x, y, w, h, b, .05, -.08)
    for a in range(8):
        k = a * math.pi / 4; t.p(x + round(14.5 + 13 * math.cos(k)), y + round(14.5 + 13 * math.sin(k)), V["b1"] if a % 2 else tone(b, .75))
def lens(t, x, y, w, h, V):
    t.rect(x, y, w, h, (240, 244, 248))
    for j in range(h):
        for i in range(w):
            if (i - 10.5) ** 2 + (j - 10.5) ** 2 < 118: t.p(x + i, y + j, ART.getpixel((28 + i, 225 + j)) if not (body_px(ART.getpixel((28 + i, 225 + j))) and (i - 10.5) ** 2 + (j - 10.5) ** 2 > 80) else (240, 244, 248))
def keytop(col, marks=()):
    def f(t, x, y, w, h, V):
        c = col(V)
        for j in range(h):
            for i in range(w): t.p(x + i, y + j, lit(c, .5) if j == 0 else tone(c, .88) if j == h - 1 else c)
        for a, b in marks: t.p(x + a, y + b, tone(c, .55))
    return f
def keyside(col, k=.74): return lambda t, x, y, w, h, V: t.rect(x, y, w, h, tone(col(V), k))
cream = lambda V: mix(CREAM, V["base"], .12)
def shutter(t, x, y, w, h, V):
    keytop(lambda V: V["b1"])(t, x, y, w, h, V); c = V["b1"]
    for i in range(3, 6):
        for j in range(3, 5): t.p(x + i, y + j, lit(c, .6))
def pill(t, x, y, w, h, V):
    t.rect(x, y, w, h, (226, 148, 36)); t.rect(x + 1, y + 1, w - 2, h - 2, CREAM); t.p(x + w - 2, y + h - 2, (226, 214, 196))
def ear(k):
    v, u, e = EARS[k]
    return lambda t, x, y, w, h, V: [t.p(x + i, y, ART.getpixel((u + i, v))) for i in range(w)]
def screen(t, x, y, w, h, V):
    for j in range(h):
        for i in range(w): t.p(x + i, y + j, ART.getpixel((81 + i, 223 + j)))
PH = {"front": front, "plain_b": plain(.95), "corner": flat(.92), "step": flat(.84), "lstep": lidly(flat(.82)), "roof": roof, "floor": floor, "side_l": side(False),
      "side_r": side(True), "rear": rear, "grip": lidly(grip), "ring": lidly(ring), "rib": lidly(rib), "lens": lens, "white": const((204, 212, 226)),
      "pill": pill, "orange": const((226, 148, 36)), "orange_d": const(ORANGE_D), "power": keytop(lambda V: (246, 126, 48)),
      "paw": keytop(lambda V: DARK), "paw_side": const((24, 24, 30)), "screen": screen, "fr_h": lidly(plain(1.04)), "fr_v": lidly(plain(1.04)),
      "lip": lidly(flat(.6)), "lip_lit": lidly(lambda t, x, y, w, h, V: t.rect(x, y, w, h, lit(V["base"], .3))), "btn1": shutter,
      "btn1_side": keyside(lambda V: V["b1"]), "btn2": keytop(lambda V: V["b2"]), "btn2_side": keyside(lambda V: V["b2"]),
      "ok": keytop(lambda V: ORANGE), "ok_side": keyside(lambda V: ORANGE_D, .95), **{f"ear{i}": ear(i) for i in range(len(EARS))}}
for k, m in {"up": ((1, 1), (2, 1)), "dn": ((1, 2), (2, 2)), "lt": ((1, 1), (1, 2)), "rt": ((2, 1), (2, 2))}.items():
    PH["key_" + k] = keytop(cream, m); PH["key_" + k + "_side"] = keyside(cream)

# ------------------------------------------------------------------ атлас и запись
slots = sorted({q[2:5] for q in QUADS}, key=lambda s: (-s[2], -s[1], s[0]))
sky, pos = [0] * S, {}
for (k, w, h) in slots:
    y, x = min((max(sky[x:x + w]), x) for x in range(S - w + 1))
    assert y + h <= S, "атлас переполнен"
    pos[(k, w, h)] = (x, y)
    for i in range(x, x + w): sky[i] = y + h
A = f"{sys.argv[1]}/src/main/resources/assets/retrotech"
for var, V in VARIANTS.items():
    V = {"base": COL[var]["body"], "accent": V["accent"], **COL[var]}
    set_theme(V); t = Tex(1); t.rect(0, 0, S, S, shade(V["base"], .9))
    for (k, w, h), (x, y) in pos.items(): PH[k](t, x, y, w, h, V)
    t.save(f"{A}/textures/item/camera_{var}.png")
def cross(a, b, c):
    u = [b[i] - a[i] for i in range(3)]; v = [c[i] - a[i] for i in range(3)]
    return (u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
with open(f"{A}/models/camera/camera.mesh", "wb") as f:
    f.write(b"RTCM" + struct.pack("<i", 1) + struct.pack("<6f", X0 / 64, Y0 / 64, X1 / 64, Y1 / 64, SZ / 64, 0) + struct.pack("<i", len(QUADS) * 2))
    for pts, n, k, w, h, uv in QUADS:
        x, y = pos[(k, w, h)]
        for tri in ((0, 1, 2), (0, 2, 3)):
            if sum(a * b for a, b in zip(cross(*(pts[i] for i in tri)), n)) < 0: tri = tri[::-1]
            for i in tri: f.write(struct.pack("<8f", *(c / 64 for c in pts[i]), (x + uv[i][0]) / S, (y + uv[i][1]) / S, *n))
print("camera:", len(QUADS), "quads, atlas", max(sky), "of", S)
