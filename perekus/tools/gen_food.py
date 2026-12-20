"""Перекус · еда: low-poly миниатюры с ручной пиксельной росписью 32x — на том же наборе инструментов, что десерты
в моде кафе (tools/lowpoly: восьмигранники из 3+4 коробок, кольца, клин куска торта; краски — функции от места
пикселя, поэтому рисунок идёт без швов через все грани; общий свет и мягкая палитра из style.py).

Тако, шаурма, бургер, рамен, ведёрко курочки, картошка фри, наггетсы, сэндвич, хот-дог, сет суши и три пиццы в коробке
(открывается, берёшь по куску). Названия и упаковка — свои.

usage: python3 tools/gen_food.py .
"""
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "lowpoly"))
import smooth  # noqa: E402
import style  # noqa: E402
import lowpoly_desserts as lp  # noqa: E402
from lowpoly_desserts import box, disc, ring, tones, solid, gloss, sprinkled, rnd, wedge, leaf  # noqa: E402
from voxel_food import display  # noqa: E402

root = sys.argv[1] if len(sys.argv) > 1 else "."
MOD = "perekus"
A_ = f"{root}/src/main/resources/assets/{MOD}"
D_ = f"{root}/src/main/resources/data/{MOD}"

# ------------------------------------------------------------------------------------------------ материалы
BUN = tones("DE9A4C", "EEB666", "C47F36", 101)
BUN_IN = tones("F6DCA8", "FFEBC4", "E8C68C", 102)
PATTY = tones("6A3E2A", "82503A", "52301F", 103, 0.2)
CHEESE, CHEESE_L, CHEESE_D = "F6C447", "FFDB74", "DEA42E"
LETTUCE, LETTUCE_L, LETTUCE_D = "78B84E", "9CD46C", "5A9438"
TOMATO, TOMATO_L, TOMATO_D = "DC4A3C", "F07A64", "B03428"
LAVASH = tones("F0D29C", "FBE3B6", "D9B074", 104, 0.18)
TOAST = "C98A44"
MEAT = tones("9A5A36", "B5734A", "7A4428", 105, 0.22)
SHELL = tones("EAB44E", "F8CE70", "CC9032", 106, 0.18)
CRISPY = tones("D49040", "ECB460", "B06E2C", 107, 0.26, 1)
FRY, FRY_L, FRY_D = "F6CE60", "FFE48C", "DCAA3C"
SAUSAGE, SAUSAGE_L, SAUSAGE_D = "C25A3E", "DE7C5C", "9A4230"
MUSTARD = "F4C52E"
RICE = tones("FFFBF2", "FFFFFF", "ECE6DA", 108, 0.2, 1)
NORI = tones("2E3A30", "3E4C3E", "232C24", 109, 0.14)
WOOD = tones("E6C48E", "F2D6A4", "D2AC72", 110, 0.12)
KRAFT = tones("CFA36C", "DDB680", "B98C56", 111, 0.12)
CARD = tones("FBF6EC", "FFFFFF", "EDE4D4", 112, 0.08)
STICK = tones("C08A52", "D6A066", "A87240", 113, 0.12)
EGG_W = "FFF8EE"


def gl(c, l=None):
    return gloss(c, l or style.shade(lp.rgb(c), 1.0, 0.35))


# ------------------------------------------------------------------------------------------------ живопись (стиль Cocricot)
# Текстура — как маленькая картинка маслом: мягкие переходы между 4–6 оттенками, пятна по 2–3 пикселя, поджаристая
# середина и светлые края. Без «шума» по одному пикселю.
def mixc(a, b, t):
    a, b = lp.rgb(a), lp.rgb(b)
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def grad(cols, t):
    t = max(0.0, min(0.999, t))
    k = t * (len(cols) - 1)
    i = int(k)
    return mixc(cols[i], cols[i + 1], k - i)


def soft(p, salt, cell=3):
    return style.soft(p.x & 255, p.y & 255, p.z & 255, salt & 255, cell)


def painted(cols, salt, cell=2, base=0.5, amp=1.1):
    """Мягкий материал: оттенок из списка (светлый → тёмный) по плавному «мазку» плюс редкие пятнышки по 2 px."""
    def p_(p):
        t = base + (soft(p, salt, cell) - 0.5) * amp * 1.3
        k = rnd(p.x // 2, p.y // 2, p.z // 2, salt)
        if k < 0.08: t -= 0.22
        elif k > 0.93: t += 0.2
        return grad(cols, t)
    return p_


def toasted(cols, salt, edge=0.25, center=0.75):
    """Поджаристый верх: светлее к краям, темнее в середине (булка, корочка пиццы)."""
    def paint(p):
        d = min(1.0, math.hypot((p.u or 0.5) - 0.5, (p.v or 0.5) - 0.5) * 2.2) if p.face == "up" else 0.6
        return grad(cols, center + (edge - center) * d + (soft(p, salt, 2) - 0.5) * 0.45)
    return paint


def dots(paint, color, salt, density=0.05):
    """Редкие точки (кунжут, специи) по одной клетке 1 px."""
    def p_(p):
        return lp.rgb(color) if p.face == "up" and rnd(p.x, p.z, p.y, salt) < density else paint(p)
    return p_


BUN_C = ("FFD27A", "F2A848", "DC8430", "B86222", "8A4416")
LETTUCE_C = ("B4E06A", "86C640", "5EA02A", "3A761A")
TOMATO_C = ("F2725A", "DC3C2C", "B4261C", "861A14")
PATTY_C = ("7E4C30", "5E3420", "442414", "2C180C")
CHEESE_C = ("FFD858", "F8B42A", "DC9018")
WOOD_C = ("F2DCAE", "E6C690", "D4AC74", "BC9058")
DARK_WOOD_C = ("8A5A3C", "6E4430", "573424", "40261A")
PLATE_C = ("FFFFFF", "F8F5F0", "ECE7E0", "DAD3CB")
RICE_C = ("FFFFFF", "F8F6F0", "ECE8DE")
SALMON_C = ("FFC8A8", "F88E5E", "E66A38", "C24E24")
CRISP_C = ("F6C25C", "DE9430", "BA6E1E", "8A4A12")


def check(p, a="E24C48", b="FFF4EC", size=2):
    """Бумага в клетку."""
    k = ((p.x // size) + (p.z // size if p.face in ("up", "down") else p.y // size)) % 2
    return lp.rgb(a) if k else lp.rgb(b)



# ------------------------------------------------------------------------------------------------ 2D-спрайты
def plane(f, t, sprite, rot=None, xz=None, salt=0):
    """Плоскость (одна из сторон нулевой толщины) с рисунком sprite(u, v) -> цвет или None (прозрачно).
    u — вдоль плоскости слева направо, v — сверху вниз; рисунок виден с обеих сторон."""
    if abs(t[2] - f[2]) < 1e-6: faces, ua, va = ("north", "south"), 0, 1
    elif abs(t[0] - f[0]) < 1e-6: faces, ua, va = ("east", "west"), 2, 1
    else: faces, ua, va = ("up", "down"), 0, 2

    def shader(x, y, z, face):
        q = (x, y, z)
        if rot: q = (*smooth.turn(x, z, -rot[0], rot[1], rot[2]),)[:1] + (y,) + (smooth.turn(x, z, -rot[0], rot[1], rot[2])[1],)
        u = (q[ua] - f[ua]) / (t[ua] - f[ua])
        v = (t[va] - q[va]) / (t[va] - f[va]) if va == 1 else (q[va] - f[va]) / (t[va] - f[va])
        c = sprite(max(0.0, min(0.999, u)), max(0.0, min(0.999, v)), int(x * 2), int(y * 2), int(z * 2))
        return (0, 0, 0, 0) if c is None else tuple(lp.rgb(c)) + (255,)
    part = smooth.box(f, t, shader, faces, rot)
    if xz: part["xz"] = xz
    return [part]


def leaf_sprite(u, v, x, y, z):
    """Лист салата: волнистый край, светлая жилка, тень к краям."""
    w = math.sin(math.pi * min(1, u * 1.05)) * 0.48 + (rnd(int(u * 14), 0, 0, 501) - 0.5) * 0.12
    d = abs(v - 0.5)
    if d > w: return None
    if abs(v - 0.5) < 0.04 and 0.1 < u < 0.9: return "D2F08C"
    k = d / max(0.01, w)
    return grad(LETTUCE_C, 0.15 + k * 0.7 + (rnd(x, y, z, 502) - 0.5) * 0.2)


def fries_sprite(u, v, x, y, z):
    """Пучок картошки веером: 6 палочек, светлый левый край, подрумяненные кончики."""
    for i, (base, lean, top) in enumerate(((0.18, -0.10, 0.10), (0.32, -0.04, 0.0), (0.46, 0.0, 0.06), (0.58, 0.04, 0.02), (0.72, 0.09, 0.12), (0.86, 0.14, 0.2))):
        cx = base + lean * (1 - v)
        if v >= top and abs(u - cx) < 0.065:
            edge = (u - cx) / 0.065
            t = 0.15 if edge < -0.4 else 0.55 if edge > 0.45 else 0.35
            if v < top + 0.06: t = 0.6                                         # подрумяненный кончик
            return grad(FRY_C, t + (rnd(x, y, z, 503) - 0.5) * 0.15)
    return None


def leaves_around(cx, y, cz, r, n=4, salt=510):
    """Листья салата торчат из-под блюда в стороны (плоские, наклонены)."""
    parts = []
    for i in range(n):
        ang = (45, -45, 45, -45, 0, 0)[i]
        if i % 2 == 0:
            x0, x1 = cx - r - 1.2, cx - r + 2.2
            z = cz - r * 0.5 + i * r * 0.5
            parts += plane([x0, y, z], [x1, y + 2.2, z], leaf_sprite, xz=("z", 22.5, [x1, y, z]))
        else:
            x0, x1 = cx + r - 2.2, cx + r + 1.2
            z = cz - r * 0.4 + i * r * 0.4
            parts += plane([x0, y, z], [x1, y + 2.2, z], leaf_sprite, xz=("z", -22.5, [x0, y, z]))
    return parts

# ------------------------------------------------------------------------------------------------ посуда
def square_plate(x0=2.5, z0=2.5, x1=13.5, z1=13.5, sauce=None):
    """Квадратная белая тарелка с бортиком; на дне можно нарисовать соус (цвет)."""
    def top(p):
        u, v = p.u, p.v
        rim = min(u, v, 1 - u, 1 - v)
        if rim < 0.09: return grad(PLATE_C, 0.05 + soft(p, 201, 3) * 0.2)
        if rim < 0.13: return grad(PLATE_C, 0.75)                                 # тень у бортика
        if sauce and math.hypot(u - 0.66, v - 0.68) < 0.17 + soft(p, 202, 2) * 0.08:
            return grad(sauce, soft(p, 203, 2))
        return grad(PLATE_C, 0.25 + soft(p, 204, 4) * 0.25)
    side = lambda p: grad(PLATE_C, 0.15 if p.top else 0.55)
    return box(x0 + 0.5, 0, z0 + 0.5, x1 - 0.5, 0.25, z1 - 0.5, side, foot=False) + box(x0, 0.25, z0, x1, 0.75, z1, side, top, foot=False)


def checker_basket(x0=3.0, z0=3.0, x1=13.0, z1=13.0):
    """Корзинка: тёмно-красное плетение, внутри бумага в клетку, уголки бумаги торчат."""
    weave = lambda p: grad(("B03A34", "8E2A26", "6E1E1C"), 0.2 + ((p.x + p.z + p.y) % 3) * 0.3)
    parts = box(x0, 0, z0, x1, 0.5, z1, weave, lambda p: check(p))
    for f, t in (((x0, 0.5, z0), (x1, 2.0, z0 + 0.5)), ((x0, 0.5, z1 - 0.5), (x1, 2.0, z1)),
                 ((x0, 0.5, z0 + 0.5), (x0 + 0.5, 2.0, z1 - 0.5)), ((x1 - 0.5, 0.5, z0 + 0.5), (x1, 2.0, z1 - 0.5))):
        parts += box(*f, *t, weave, weave, foot=False)
    for cx, cz, rot in ((x0 + 0.5, z0 + 0.5, 45), (x1 - 0.5, z1 - 0.5, 45), (x1 - 0.5, z0 + 0.5, -45), (x0 + 0.5, z1 - 0.5, -45)):
        parts += box(cx - 1.25, 1.75, cz - 0.1, cx + 1.25, 2.75, cz + 0.1, lambda p: check(p, size=1), rot=rot, foot=False)
    return parts


def geta(x0=2.5, z0=4.5, x1=13.5, z1=11.5):
    """Подставка для суши: доска на двух брусках."""
    wood = painted(WOOD_C, 210, 4, 0.35, 0.6)
    grain = lambda p: grad(WOOD_C, 0.7) if (p.z + int(math.sin(p.x / 3) * 1.4)) % 5 == 0 else wood(p)
    return (box(x0 + 0.75, 0, z0, x0 + 2.25, 1.5, z1, wood) + box(x1 - 2.25, 0, z0, x1 - 0.75, 1.5, z1, wood)
            + box(x0, 1.5, z0, x1, 2.5, z1, wood, grain))


def wood_board(x0=2.0, z0=2.0, x1=14.0, z1=14.0, h=1.0):
    dark = painted(DARK_WOOD_C, 211, 3, 0.4, 0.7)
    return box(x0, 0, z0, x1, h, z1, lambda p: grad(DARK_WOOD_C, 0.8) if p.bottom else dark(p), dark, foot=False)


# ------------------------------------------------------------------------------------------------ блюда
def burger_core(x0, y0, z0, w, h, salt=1):
    """Бургер-кубик: полосы булки, котлеты, сыра, салата и помидора на боках; поджаристый верх с кунжутом."""
    x1, z1 = x0 + w, z0 + w
    bun = painted(BUN_C, 220 + salt, 3, 0.3, 0.6)

    def side(p):
        ly = (p.y - y0 * 2) / (h * 2)                                        # 0 — низ, 1 — верх
        j = (rnd(p.x, p.z, 0, 221) - 0.5) * 0.08                              # неровный край слоя
        if ly < 0.22: return grad(BUN_C, 0.35 + ly + soft(p, 222, 2) * 0.3)
        if ly < 0.40 + j: return grad(PATTY_C, soft(p, 223, 2))
        if ly < 0.47 + j: return grad(CHEESE_C, soft(p, 224, 2) * 0.8)
        if ly < 0.56 + j: return grad(LETTUCE_C, 0.2 + soft(p, 225, 2) * 0.7)
        if ly < 0.63 + j: return grad(TOMATO_C, 0.2 + soft(p, 226, 2) * 0.6)
        return grad(BUN_C, 0.15 + (1 - ly) * 0.9 + soft(p, 227, 2) * 0.3)
    top = dots(toasted(BUN_C, 228, 0.2, 0.7), "FFF4D8", 229, 0.07)
    parts = box(x0, y0, z0, x1, y0 + h, z1, side, top)
    parts += box(x0 - 0.5, y0 + h * 0.48, z0 - 0.5, x1 + 0.5, y0 + h * 0.48 + 0.25, z1 + 0.5,
                 lambda p: grad(LETTUCE_C, 0.3 + soft(p, 230, 2) * 0.6), lambda p: grad(LETTUCE_C, soft(p, 231, 2)), 22.5, foot=False)
    return parts


def toothpick(x, y, z, flag="E24C48"):
    return (box(x - 0.12, y, z - 0.12, x + 0.12, y + 2.5, z + 0.12, solid("E8D2A8"), foot=False)
            + box(x + 0.12, y + 1.6, z - 0.05, x + 1.4, y + 2.4, z + 0.05, solid(flag), foot=False))


FRY_C = ("FFF0A0", "FFD858", "F8B82C", "DE961A", "B07014")


def fry(x, y, z, length, axis, angle, salt):
    """Один ломтик: 1x1, светлый торец, тёплый бок с подрумяненным низом."""
    side = lambda p: grad(FRY_C, 0.15 + (1 - (p.y - y * 2) / max(1, length * 2)) * 0.55 + soft(p, salt, 2) * 0.25)
    end = lambda p: grad(FRY_C, 0.05)
    parts = box(x - 0.5, y, z - 0.5, x + 0.5, y + length, z + 0.5, side, end, foot=False)
    return tilted(parts, axis, angle, [x, y, z]) if angle else parts


def fries_bunch(x0, z0, n=7, y0=0.5, h=3.5, salt=240):
    """Пучок ломтиков веером (для корзинки с бургером)."""
    parts = []
    for i in range(n):
        x = x0 + (i % 4) * 0.9
        z = z0 + (i // 4) * 1.1
        ang = (-22.5, 0, 22.5, -22.5, 22.5, 0, -22.5)[i % 7]
        parts += fry(x, y0, z, h * (0.85 + rnd(i, 3, 0, salt) * 0.3), "z" if i % 2 else "x", ang, salt + i)
    return parts


def crossed_fries(cx, y, cz, w=4.0, h=6.0):
    """Картошка — два скрещённых спрайта, как в Cocricot."""
    return (plane([cx - w / 2, y, cz], [cx + w / 2, y + h, cz], fries_sprite, rot=(45, cx, cz))
            + plane([cx - w / 2, y, cz], [cx + w / 2, y + h, cz], fries_sprite, rot=(-45, cx, cz)))


def nugget_pile(x0, z0, salt=520):
    parts = []
    for i, (dx, dz, dy) in enumerate(((0, 0, 0), (2.0, 0.3, 0), (0.8, 1.8, 0), (2.4, 2.0, 0), (1.3, 0.9, 0.8))):
        x, z, y = x0 + dx, z0 + dz, 0.5 + dy
        parts += box(x, y, z, x + 2.0, y + 0.9, z + 1.6, painted(CRISP_C, salt + i, 2, 0.45, 1.0), painted(CRISP_C, salt + 10 + i, 2, 0.3, 1.0),
                     22.5 if i % 2 else -22.5)
    return parts


def burger():
    """Бургер с картошкой фри в корзинке."""
    return (checker_basket(3.0, 3.5, 13.0, 12.5) + leaves_around(6.75, 1.4, 7.75, 2.6, 2) + burger_core(4.0, 0.5, 5.0, 5.5, 5.0)
            + crossed_fries(10.75, 0.5, 6.5, 4.0, 6.5) + toothpick(6.75, 5.5, 7.75))


def burger_nuggets():
    """Бургер с наггетсами и соусом в корзинке."""
    sauce = box(10.25, 0.5, 9.5, 12.25, 1.75, 11.5, solid("F4F0E8"), lambda p: grad(TOMATO_C, 0.3 + soft(p, 530, 2) * 0.4))
    return (checker_basket(3.0, 3.5, 13.0, 12.5) + leaves_around(6.25, 1.4, 8.0, 2.6, 2) + burger_core(3.75, 0.5, 5.25, 5.0, 4.75, 2)
            + nugget_pile(8.75, 4.5) + sauce + toothpick(6.25, 5.25, 7.75, "F2C440"))


def sandwich():
    bread_top = dots(toasted(("FBD88E", "F0B860", "DC9640", "B87428"), 240, 0.2, 0.6), "A86424", 241, 0.05)

    def side(p):
        ly = p.y / 2.0
        j = (rnd(p.x, p.z, 0, 242) - 0.5) * 0.3
        if ly < 1.0: return grad(("D8B070", "BC9254", "9C7440"), 0.2 + soft(p, 243, 2) * 0.6)
        if ly < 1.6 + j: return grad(LETTUCE_C, soft(p, 244, 2))
        if ly < 2.2 + j: return grad(("FBD0C4", "F2B0A4", "E0907E"), soft(p, 245, 2))              # ветчина
        if ly < 2.7 + j: return grad(TOMATO_C, soft(p, 246, 2) * 0.8)
        if ly < 3.1 + j: return grad(CHEESE_C, soft(p, 247, 2))
        return grad(("D8B070", "BC9254", "9C7440"), 0.1 + soft(p, 248, 2) * 0.6)
    plate = square_plate(sauce=("FFC27A", "F49A48", "E2783A"))
    return (plate + moved(box(4.5, 0, 5.5, 10.5, 4.25, 10.0, side, bread_top), 0, 0.75, 0)
            + box(4.0, 2.4, 5.0, 11.0, 2.65, 10.5, lambda p: grad(LETTUCE_C, 0.2 + soft(p, 249, 2) * 0.7), lambda p: grad(LETTUCE_C, soft(p, 250, 2)), 22.5, foot=False)
            + toothpick(7.5, 5.0, 7.75, "F2C440") + leaves_around(7.5, 1.6, 7.75, 3.0, 2))


def moved(parts, dx, dy, dz):
    return lp.moved(parts, dx, dy, dz)


def taco():
    shell = painted(("FBE3A0", "F2C66E", "E2A84C", "C88A36"), 260, 3, 0.35, 0.7)
    parts = square_plate(sauce=("C8E8A0", "9CCC6C", "78A850"))
    for z0, z1 in ((5.75, 6.5), (9.5, 10.25)):
        for y0, y1, inset in ((0.75, 1.75, 1.5), (1.75, 3.25, 0.75), (3.25, 4.75, 0.5), (4.75, 5.75, 1.25)):
            parts += box(3.5 + inset, y0, z0, 12.5 - inset, y1, z1, shell, foot=False)
    parts += box(4.5, 0.75, 6.5, 11.5, 1.5, 9.5, shell)
    parts += box(4.25, 1.5, 6.5, 11.75, 3.75, 9.5, lambda p: grad(PATTY_C, 0.2 + soft(p, 261, 2) * 0.7), lambda p: grad(PATTY_C, soft(p, 262, 2)))
    parts += plane([4.5, 4.0, 8.0], [11.5, 6.75, 8.0], leaf_sprite) + plane([5.5, 4.0, 7.2], [10.5, 6.0, 7.2], leaf_sprite)
    parts += box(4.0, 3.75, 6.25, 12.0, 5.0, 9.75, lambda p: grad(LETTUCE_C, soft(p, 263, 2)),
                 lambda p: grad(TOMATO_C, 0.3) if rnd(p.x // 2, p.z // 2, 0, 264) < 0.25 else grad(CHEESE_C, 0.4) if rnd(p.x, p.z, 1, 265) < 0.15 else grad(LETTUCE_C, soft(p, 266, 2) * 0.8))
    return parts


def shawarma():
    lavash = painted(("FBEBC4", "F2D6A0", "E2BA7C", "C8965A"), 270, 3, 0.3, 0.75)

    def end(p):
        if p.face != "east": return lavash(p)
        n = soft(p, 271, 2)
        return grad(PATTY_C, 0.2) if n < 0.35 else grad(LETTUCE_C, 0.3) if n < 0.5 else grad(TOMATO_C, 0.3) if n < 0.6 else (250, 244, 230)
    paper = lambda p: (90, 140, 200) if (p.x + p.y + p.z) % 7 == 0 else grad(PLATE_C, 0.2 + soft(p, 272, 3) * 0.3)
    parts = square_plate()
    parts += box(3.5, 0.75, 6.5, 12.0, 4.25, 9.5, end) + box(3.5, 1.25, 6.0, 12.0, 3.75, 10.0, end)
    parts += box(3.25, 0.75, 6.25, 7.5, 4.5, 9.75, paper) + box(3.25, 1.0, 5.75, 7.5, 4.0, 10.25, paper)
    parts += plane([11.5, 2.0, 8.0], [13.75, 5.25, 8.0], leaf_sprite, xz=("z", -22.5, [11.5, 2.0, 8.0]))
    return parts


def hotdog():
    bun = painted(BUN_C, 280, 3, 0.3, 0.6)
    tray = lambda p: check(p, "E24C48", "FFF4EC", 2)
    parts = box(3.0, 0, 5.25, 13.0, 1.25, 10.75, tray, tray)
    parts += box(3.5, 1.25, 6.0, 12.5, 2.75, 10.0, bun, toasted(BUN_C, 281, 0.2, 0.5))

    def sausage_top(p):
        zc = 16 + int(round(1.8 * math.sin(p.x / 1.6)))
        if abs(p.z - zc) <= 0: return lp.rgb("F8CC3A")
        return grad(("E88A6A", "CC5A3E", "A8402C"), 0.3 + soft(p, 282, 2) * 0.4)
    parts += box(3.0, 2.25, 7.0, 13.0, 3.75, 9.0, lambda p: grad(("E88A6A", "CC5A3E", "A8402C"), 0.15 if p.top else 0.6), sausage_top)
    return parts


def ramen():
    def bowl(p):
        ly = p.y - 2
        if ly in (1, 8): return lp.rgb("C8443E")
        if 3 <= ly <= 6:
            k = (p.x + p.z) % 6
            if (ly == 3 and k < 4) or (ly == 6 and 2 <= k) or (k == 0 and ly in (4, 5)) or (k == 3 and ly in (4, 5)): return lp.rgb("C8443E")
        return grad(PLATE_C, 0.1 if p.top else 0.35 + soft(p, 290, 3) * 0.2)

    def broth(p):
        egg = math.hypot(p.u - 0.4, p.v + 0.3)
        if egg < 0.16: return lp.rgb("F8B83A")
        if egg < 0.3: return grad(PLATE_C, 0.15)
        nar = math.hypot(p.u + 0.38, p.v - 0.35)
        if nar < 0.22: return lp.rgb("EE90A8") if int(nar * 20) % 2 else lp.rgb("FFF4F4")
        if rnd(p.x // 2, p.z // 2, 0, 291) < 0.08: return grad(LETTUCE_C, 0.4)
        w = int(round(math.sin(p.x / 1.6) * 1.2))
        return grad(("FBE4A0", "F0C46C", "D89A48", "B87632"), ((p.z + w) % 3) / 3.0 + soft(p, 292, 3) * 0.15)
    mat = lambda p: grad(("9E3C34", "862E28", "6A2420"), 0.3 + soft(p, 293, 4) * 0.4)
    chashu = lambda p: grad(("FBD8C8", "E8A890", "C47A60"), 0.0 if p.top else 0.6 + soft(p, 294, 2) * 0.3)
    stick = painted(("E2B278", "C8905A", "A87040"), 295, 3)
    return (box(2.0, 0, 2.0, 14.0, 0.5, 14.0, mat, mat, foot=False)
            + disc(3.0, 0.5, 1.25, solid("E8E2D8"), foot=False) + ring(5.25, 0.5, 1.25, 5.25, bowl, solid("FFFFFF"))
            + disc(4.75, 1.25, 4.5, solid("C88A44"), broth, bottom=False)
            + box(5.0, 4.5, 8.5, 7.5, 5.0, 10.5, chashu, rot=22.5)
            + box(3.0, 5.25, 4.5, 13.5, 5.6, 4.85, stick, rot=-22.5) + box(3.0, 5.25, 5.5, 13.5, 5.6, 5.85, stick, rot=-22.5))


def bucket():
    def print_(p):
        ly = p.y / 2.0
        if 2.5 <= ly <= 5.0: return grad(("F49A48", "E87A2C", "C45E1E"), 0.1 if ly < 2.75 or ly > 4.75 else 0.45 + soft(p, 300, 3) * 0.2)
        return grad(PLATE_C, 0.15 if p.top else 0.3 + soft(p, 301, 4) * 0.2)
    legs = []
    for i, (x, z, y, rot) in enumerate(((5.25, 5.25, 6.75, 22.5), (8.25, 5.0, 7.0, -22.5), (5.5, 8.25, 7.0, -22.5), (8.5, 8.0, 6.75, 22.5), (6.75, 6.5, 7.75, 0))):
        legs += box(x, y, z, x + 2.5, y + 1.75, z + 2.0, painted(CRISP_C, 302 + i, 2, 0.4, 0.9), painted(CRISP_C, 310 + i, 2, 0.3, 0.9), rot)
    for x, z, y in ((10.25, 6.0, 7.5), (4.5, 6.5, 7.75)):
        legs += box(x, y, z, x + 1.25, y + 0.6, z + 0.6, solid("FFF4E2"))
    return box(5.0, 0, 5.0, 11.0, 3.5, 11.0, print_, solid("FFF8EC")) + box(4.5, 3.5, 4.5, 11.5, 7.25, 11.5, print_, solid("FFF8EC")) + legs


def fries():
    """Красный кармашек с жёлтой полосой и пышный пучок длинных ломтиков веером (3 ряда по 3)."""
    def carton(p):
        ly = p.y
        if p.face in ("north", "south") and ly in (6, 7): return lp.rgb("FFD45C")
        if p.face in ("north", "south") and ly == 8: return lp.rgb("F6B83C")
        if ly <= 0: return lp.rgb("A82A28")
        return grad(("F2604E", "E2443A", "C83430", "A82A28"), 0.1 if p.top else 0.3 + (1 - ly / 13) * 0.4 + soft(p, 320, 3) * 0.2)
    parts = box(5.25, 0, 6.25, 10.75, 6.5, 9.75, carton, solid("C83430"))
    i = 0
    for row, (z, ax_ang) in enumerate(((7.0, -22.5), (8.0, 0.0), (9.0, 22.5))):
        for col, (x, z_ang) in enumerate(((6.5, -22.5), (8.0, 0.0), (9.5, 22.5))):
            ln = 7.0 + rnd(row, col, 0, 333) * 1.2 - (0.8 if row == 1 and col == 1 else 0)
            if z_ang and not ax_ang: parts += fry(x, 2.5, z, ln, "z", z_ang, 340 + i)
            elif ax_ang: parts += fry(x, 2.5, z, ln, "x", ax_ang, 340 + i)
            else: parts += fry(x, 2.5, z, ln + 0.6, "x", 0, 340 + i)
            i += 1
    return parts


def nuggets():
    side = lambda p: grad(("F49A48", "E87A2C"), 0.4) if 6 <= (p.x if p.face in ("north", "south") else p.z) % 18 <= 11 else grad(PLATE_C, 0.25 + soft(p, 330, 4) * 0.2)
    parts = box(3.5, 0, 5.0, 11.5, 2.5, 10.5, side, painted(CRISP_C, 331, 2, 0.5, 0.9)) + box(3.5, 2.5, 10.0, 11.5, 6.5, 10.5, side, side)
    for i, (x, z) in enumerate(((4.25, 5.75), (6.75, 5.5), (9.0, 6.0), (5.0, 8.0), (7.75, 8.0))):
        parts += box(x, 2.5, z, x + 2.0, 3.25, z + 1.5, painted(CRISP_C, 332 + i, 2, 0.4, 0.9), painted(CRISP_C, 340 + i, 2, 0.25, 0.8), 22.5 if i % 2 else -22.5)
    parts += box(12.0, 0, 6.0, 14.0, 1.25, 8.0, solid("F4F0E8"), lambda p: grad(("E8604A", "C83E30"), 0.3 + soft(p, 350, 2) * 0.4))   # соус
    return parts


def sushi():
    parts = geta()
    rice = lambda p: grad(RICE_C, 0.1 if p.top else 0.3 + soft(p, 360, 2) * 0.6)
    salmon = lambda p: grad(SALMON_C, 0.05) if (p.x + p.z + (p.y if p.face not in ("up", "down") else 0)) % 4 == 0 else grad(SALMON_C, 0.45 + soft(p, 361, 2) * 0.4)
    tuna = lambda p: grad(("F48A9A", "E06478", "C44A60"), 0.3 + soft(p, 362, 3) * 0.5)
    tamago = lambda p: grad(("FFF0A8", "FFDC6A", "F2C048"), 0.1 if p.top else 0.5 + soft(p, 363, 3) * 0.3)
    shrimp = lambda p: grad(("FFF0E6", "FFC4A8"), 0.2) if (p.x + p.z) % 3 else grad(("F4885C", "E26A44"), 0.4)
    nori = lambda p: grad(("3E4C3E", "2E3A30", "222A22"), 0.3 + soft(p, 364, 2) * 0.5)
    for i, (x, fish) in enumerate(((3.25, salmon), (5.5, tuna), (7.75, shrimp), (10.0, tamago))):
        parts += box(x, 2.5, 5.75, x + 1.75, 3.75, 9.25, rice, rice)
        parts += box(x - 0.15, 3.75, 5.5, x + 1.9, 4.5, 9.5, fish, fish)
        if fish is tamago:
            parts += box(x - 0.3, 2.5, 7.25, x + 2.05, 4.75, 7.75, nori, nori)
    parts += plane([12.4, 2.5, 5.5], [12.4, 5.5, 9.5], lambda u, v, x, y, z: None if v < 0.15 + 0.6 * abs(math.sin(u * 9.4)) * 0.6 else grad(LETTUCE_C, 0.3 + v * 0.5))   # травка-баран
    parts += box(12.5, 2.5, 6.5, 13.25, 3.25, 7.5, lambda p: grad(("FFD8D0", "F4B0A8"), 0.4))                         # имбирь
    return parts


# ------------------------------------------------------------------------------------------------ пицца
def _spots(p, step, salt):
    """Центр ближайшей «начинки» на сетке пикселей (ряды со сдвигом) -> (dx, dy) от него."""
    gy = round(p.z / step)
    gx = round((p.x - (gy % 2) * step / 2) / step)
    cx = gx * step + (gy % 2) * step / 2 + int(rnd(gx & 255, gy & 255, 0, salt) * 3) - 1
    cy = gy * step + int(rnd(gx & 255, gy & 255, 1, salt) * 3) - 1
    return p.x - cx, p.z - cy


def _pepperoni(p, u, v):
    dx, dy = _spots(p, 6, 170)
    d = math.hypot(dx, dy)
    if d <= 1.2: return "E8705C" if dx < 0 and dy < 0 else "C8403A"
    if d <= 2.7: return "B4342E" if d > 2.1 else "C8403A"
    return None


def _basil(p, u, v):
    dx, dy = _spots(p, 7, 171)
    if abs(dx) + abs(dy) <= 1: return "86C462" if dx <= 0 else "5E9C44"
    dx, dy = _spots(lp.P(p.x + 3, p.y, p.z + 3, p.face, 0, 0, 0, u, v), 8, 172)
    if math.hypot(dx, dy) <= 1.6: return "FFF6E2"                                  # моцарелла
    return None


def _mushroom(p, u, v):
    dx, dy = _spots(p, 6, 173)
    if dy == -1 and abs(dx) <= 1: return "A07A5C"                                  # шляпка
    if dy == 0 and abs(dx) <= 1: return "E6D2B6" if dx < 1 else "C8AE8E"
    if dy == 1 and dx == 0: return "D8C4A8"                                         # ножка
    return None


TOPPING = {"pepperoni": _pepperoni, "margherita": _basil, "mushroom": _mushroom}
LOGO = {"pepperoni": "D24C3E", "margherita": "5E9C44", "mushroom": "9A7254"}


def pizza_parts_oct(kind, slices, y0=1.25):
    """Пицца-восьмигранник: убранные четверти прозрачны (сначала передние)."""
    gone = [(-1, -1), (1, -1), (-1, 1), (1, 1)][:4 - slices]
    cx = cz = 8.0
    r = 6.0

    def missing(x, z):
        return (1 if x >= cx else -1, 1 if z >= cz else -1) in gone

    def side(x, y, z, face):
        if missing(x, z): return (0, 0, 0, 0)
        return lp.rgb("D8964C")

    def top(x, y, z, face):
        if missing(x, z): return (0, 0, 0, 0)
        u, v = (x - cx) / r, (z - cz) / r
        d = max(abs(u), abs(v), (abs(u) + abs(v)) / (1 + smooth.K))
        px, pz = int(x * 2), int(z * 2)
        if d > 0.84: return lp.rgb("E4A858" if z < cz else "D08E44")              # корочка
        if d > 0.78: return lp.rgb("D8563E")                                       # соус по краю
        t = TOPPING[kind](lp.P(px, int(y * 2), pz, face, False, False, False, u, v), u, v)
        if t: return lp.rgb(t)
        return lp.rgb("FFE08A" if (px * 3 + pz * 5) % 11 else "FFEFB8")
    return smooth.octagon(cx, cz, r, y0, y0 + 0.75, side, top, bottom=False)


PX0, PX1 = 3.5, 12.5                                                          # квадратная пицца в коробке


def pizza_top(kind):
    """Верх квадратной пиццы (по месту в коробке): поджаристый бортик, соус, сыр и начинка мягкими пятнами."""
    def paint(p):
        x, z = (p.x + 0.5) / 2.0, (p.z + 0.5) / 2.0
        u, v = (x - PX0) / (PX1 - PX0), (z - PX0) / (PX1 - PX0)
        e = min(u, v, 1 - u, 1 - v)
        if p.face != "up" or e < 0.07: return grad(("F8D48A", "E8AE5C", "CC8A3E", "A86A2C"), 0.25 + (0.07 - max(0, e)) * 6 + soft(p, 400, 2) * 0.35)
        if e < 0.1: return grad(("F08050", "D85A38"), soft(p, 401, 2))
        t = TOPPING[kind](lp.P(p.x, p.y, p.z, "up", False, False, False, u * 2 - 1, v * 2 - 1), u, v)
        if t: return lp.rgb(t)
        n = soft(p, 402, 2)
        return grad(("FFF2C0", "FFDE86", "F6C05C", "E8843E"), n * 0.9 if n < 0.85 else 0.95)
    return paint


def pizza_parts(kind, slices, y0=1.0):
    """Четыре четверти; берутся сначала передние."""
    cx = (PX0 + PX1) / 2
    quads = [(PX0, PX0, cx, cx), (cx, PX0, PX1, cx), (PX0, cx, cx, PX1), (cx, cx, PX1, PX1)]
    parts = []
    crust = lambda p: grad(("F2C676", "DCA050", "B87A36"), 0.2 if p.top else 0.6)
    for i in range(4 - slices, 4):
        x0, z0, x1, z1 = quads[i]
        parts += box(x0, y0, z0, x1, y0 + 0.75, z1, crust, pizza_top(kind), foot=False)
    return parts


def pizza_box(kind, state):
    kraft = painted(("E2C08A", "D2AA72", "C0965E", "A87E4A"), 410, 4, 0.4, 0.6)

    def lid_top(p):
        d = math.hypot(p.u - 0.5, p.v - 0.5)
        if 0.30 < d < 0.37: return lp.rgb(LOGO[kind])
        if d < 0.24 and abs(p.v - 0.5) < 0.06: return lp.rgb("FFF6E8")
        return kraft(p)
    if state == "closed":
        return box(2.5, 0, 2.5, 13.5, 2.0, 13.5, kraft, lid_top)
    n = int(state)
    parts = box(2.5, 0, 2.5, 13.5, 1.0, 13.5, kraft, lambda p: grad(PLATE_C, 0.3 + soft(p, 411, 4) * 0.2))
    parts += box(2.5, 1.0, 13.0, 13.5, 11.75, 13.5, lambda p: grad(PLATE_C, 0.35 + soft(p, 412, 4) * 0.2) if p.face == "north" else kraft(p),
                 faces=("north", "south", "east", "west", "up"))
    if n > 0:
        parts += pizza_parts(kind, n)
    return parts


# ------------------------------------------------------------------------------------------------ запись
FOODS = {
    "taco": (taco, "Taco", "Тако", 6, 0.6, "none"),
    "shawarma": (shawarma, "Shawarma", "Шаурма", 8, 0.8, "none"),
    "burger": (burger, "Burger & Fries", "Бургер с картошкой фри", 10, 0.8, "none"),
    "burger_nuggets": (burger_nuggets, "Burger & Nuggets", "Бургер с наггетсами", 11, 0.8, "none"),
    "ramen": (ramen, "Ramen", "Рамен", 7, 0.7, "bowl"),
    "chicken_bucket": (bucket, "Crispy Hen Bucket", "Ведёрко «Хрусть-курочка»", 10, 0.8, "none"),
    "sandwich": (sandwich, "Sandwich", "Сэндвич", 6, 0.6, "none"),
    "hotdog": (hotdog, "Hot Dog", "Хот-дог", 6, 0.6, "none"),
    "sushi_set": (sushi, "Sushi Set", "Сет суши", 8, 0.8, "none"),
}
PIZZA_NAMES = {"pepperoni": ("Pepperoni", "пепперони"), "margherita": ("Margherita", "маргарита"), "mushroom": ("Mushroom", "грибная")}
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def cocricot(im, salt=7):
    """Отделка как в Cocricot: сочнее цвета и у каждого пикселя свой оттенок (на шаг светлее/темнее соседей)."""
    import numpy as np
    a = im.astype(np.float64)
    h, w = a.shape[:2]
    c = a[..., :3]
    lum = (c * (0.299, 0.587, 0.114)).sum(axis=-1, keepdims=True)
    c = lum + (c - lum) * 1.3                                                # насыщеннее
    c = (c - 128) * 1.1 + 128                                                # контрастнее
    c = c * 0.97
    jit = np.zeros((h, w, 1))
    for y in range(h):
        for x in range(w):
            r = rnd(x, y, salt, 91)
            jit[y, x, 0] = -1 if r < 0.24 else 1 if r > 0.8 else 0
    white = (lum > 236).astype(np.float64)                                    # белая посуда — почти ровная
    c = c * (1 + jit * (0.075 - 0.05 * white))
    a[..., :3] = np.clip(c, 0, 255)
    return a.astype(np.uint8)


def build(parts):
    """Как lp.build, но без общей «приглушённой» палитры: отделка cocricot(); части с ключом xz — поворот вокруг x или z."""
    import numpy as np
    from PIL import Image
    patches, index, jobs = [], {}, []
    for part in parts:
        ids = {}
        for face, im, w, h in smooth.patches_of(part):
            key = (w, h, im.tobytes())
            if key not in index:
                index[key] = len(patches)
                patches.append(im)
            ids[face] = index[key]
        jobs.append((part, ids))
    patches = [cocricot(p_, i) for i, p_ in enumerate(patches)]
    atlas, place = smooth.pack(patches)
    k = 16.0 / atlas.shape[0]
    elements = []
    for part, ids in jobs:
        uvs = {}
        for face, i in ids.items():
            px, py = place[i]
            h, w = patches[i].shape[:2]
            uvs[face] = [px * k, py * k, (px + w) * k, (py + h) * k]
        e = smooth.element(part["f"], part["t"], uvs, part["rot"])
        if part.get("xz"):
            axis, angle, origin = part["xz"]
            e["rotation"] = {"angle": angle, "axis": axis, "origin": [round(v, 4) for v in origin]}
        elements.append(e)
    lp.settle(elements)
    return elements, Image.fromarray(atlas, "RGBA")


def tilted(parts, axis, angle, origin):
    """Наклон вокруг x или z (картошка фри веером). Роспись — по исходному месту."""
    for part in parts:
        part["xz"] = (axis, angle, origin)
    return parts


def write_model(name, parts, with_display=True):
    elements, atlas = build(parts)
    atlas.save(f"{A_}/textures/block/{name}.png")
    j = {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": "minecraft:cutout", "gui_light": "side",
         "texture_size": [atlas.width, atlas.height], "textures": {"t": f"{MOD}:block/{name}", "particle": f"{MOD}:block/{name}"},
         "elements": elements}
    if with_display:
        j["display"] = display(lp.Shape(parts), False)
    json.dump(j, open(f"{A_}/models/block/{name}.json", "w"), separators=(",", ":"))
    bb_lo = [min(e["from"][i] for e in elements) for i in range(3)]
    bb_hi = [max(e["to"][i] for e in elements) for i in range(3)]
    return sum(len(e["faces"]) for e in elements), [round(max(0, v), 2) for v in bb_lo] + [round(min(16, v), 2) for v in bb_hi]


def main():
    for d in ("textures/block", "textures/item", "models/block", "models/item", "blockstates"):
        os.makedirs(f"{A_}/{d}", exist_ok=True)
    os.makedirs(f"{D_}/loot_table/blocks", exist_ok=True)
    lang = {"en_us": {}, "ru_ru": {}}
    specs, quads = [], 0
    for name, (fn, en, ru, nut, sat, leaves) in FOODS.items():
        q, bb = write_model(name, fn())
        quads += q
        json.dump({"variants": {f"facing={f}": ({"model": f"{MOD}:block/{name}", "y": r} if r else {"model": f"{MOD}:block/{name}"})
                                for f, r in ROT.items()}}, open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
        json.dump({"parent": f"{MOD}:block/{name}"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
        json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}]}]},
                  open(f"{D_}/loot_table/blocks/{name}.json", "w"), indent=2)
        lang["en_us"][f"block.{MOD}.{name}"] = en
        lang["ru_ru"][f"block.{MOD}.{name}"] = ru
        specs.append((name, "food", nut, sat, leaves, bb))
    for kind, (en, ru) in PIZZA_NAMES.items():
        name = f"pizza_{kind}"
        variants = {}
        for state in ("closed", "0", "1", "2", "3", "4"):
            q, _ = write_model(f"{name}_{state}", pizza_box(kind, state), state == "closed")
            quads += q
        for f, r in ROT.items():
            for key, model in [("open=false", "closed")] + [(f"open=true,slices={n}", str(n)) for n in range(5)]:
                v = {"model": f"{MOD}:block/{name}_{model}"}
                if r: v["y"] = r
                variants[f"facing={f},{key}"] = v
        json.dump({"variants": variants}, open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
        json.dump({"parent": f"{MOD}:block/{name}_closed"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
        slice_icon(kind).save(f"{A_}/textures/item/{name}_slice.png")
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{name}_slice"}},
                  open(f"{A_}/models/item/{name}_slice.json", "w"), indent=2)
        json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}],
                   "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{name}", "properties": {"open": "false"}}]}]},
                  open(f"{D_}/loot_table/blocks/{name}.json", "w"), indent=2)
        lang["en_us"][f"block.{MOD}.{name}"] = f"{en} Pizza Box"
        lang["ru_ru"][f"block.{MOD}.{name}"] = f"Пицца {ru} в коробке"
        lang["en_us"][f"item.{MOD}.{name}_slice"] = f"{en} Pizza Slice"
        lang["ru_ru"][f"item.{MOD}.{name}_slice"] = f"Кусок пиццы ({ru})"
        specs.append((name, "pizza", 4, 0.5, "none", [2.5, 0, 2.5, 13.5, 2.0, 13.5]))
    lang["en_us"].update({"tooltip.perekus.food": "Right-click: eat · Shift+right-click a block: put down · empty hand: pick up",
                          "tooltip.perekus.pizza": "Place it · right-click: open, then take slices · Shift: close a full box"})
    lang["ru_ru"].update({"tooltip.perekus.food": "ПКМ — съесть · Shift+ПКМ по блоку — поставить · пустой рукой — забрать",
                          "tooltip.perekus.pizza": "Поставь · ПКМ — открыть, дальше брать по куску · Shift — закрыть полную"})
    for lg, d in lang.items():
        lp_ = f"{A_}/lang/{lg}.json"
        cur = json.load(open(lp_, encoding="utf-8")) if os.path.exists(lp_) else {}
        cur.update(d)
        json.dump(cur, open(lp_, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
    J = f"{root}/src/main/java/com/perekus/gen"
    os.makedirs(J, exist_ok=True)
    with open(f"{J}/FoodList.java", "w") as f:
        f.write("// GENERATED by perekus/tools/gen_food.py — do not edit by hand.\npackage com.perekus.gen;\n\nimport java.util.List;\n\n")
        f.write("public final class FoodList {\n    private FoodList() {}\n\n")
        f.write("    /** kind: food или pizza; leaves: none, bowl; box: хитбокс для стороны north (x0 y0 z0 x1 y1 z1). */\n")
        f.write("    public record Food(String name, String kind, int nutrition, float saturation, String leaves, double[] box) {}\n\n")
        f.write("    public static final List<Food> FOODS = List.of(\n")
        f.write(",\n".join(f'            new Food("{n}", "{k}", {nu}, {sa}F, "{lv}", new double[] {{{", ".join(str(v) for v in bb)}}})'
                           for n, k, nu, sa, lv, bb in specs))
        f.write(");\n}\n")
    print("foods:", len(specs), "quads:", quads)


def slice_icon(kind):
    """Плоская иконка куска пиццы 32x: треугольник остриём вниз, корочка сверху, начинка по сетке."""
    import numpy as np
    from PIL import Image
    a = np.zeros((32, 32, 4), np.uint8)
    for y in range(3, 30):
        half = (30 - y) * 0.48
        for x in range(32):
            if abs(x - 15.5) > half: continue
            if y <= 5: c = "C8843E" if y == 3 else "E4A858"
            else:
                u, v = (x - 15.5) / 12, (y - 16) / 12
                t = TOPPING[kind](lp.P(x, 0, y, "up", False, False, False, u, v), u, v)
                c = t or ("FFE08A" if (x * 3 + y * 5) % 11 else "FFEFB8")
                if abs(abs(x - 15.5) - half) < 1: c = "E8B460"
            a[y, x] = lp.rgb(c) + (255,)
    a = style.grade(a)
    return Image.fromarray(a, "RGBA")


if __name__ == "__main__":
    main()
