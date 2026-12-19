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


# ------------------------------------------------------------------------------------------------ блюда
def burger():
    bun_side = lambda p: "F8D9A0" if p.y == 0 else BUN(p)
    sesame = sprinkled(gloss(BUN, "F2C47C", -0.45, -0.45, 0.45), 120, 0.22, ("FFF1D2", "F4E0B4"))

    def patty(p):
        return "4A2A1C" if p.face != "up" and p.y % 3 == 0 and rnd(p.x // 2, p.y, p.z // 2, 121) < 0.6 else PATTY(p)

    def lettuce(p):
        wave = int(rnd(p.x // 2, 0, p.z // 2, 122) * 2.4)
        if p.face != "up": return LETTUCE_L if p.y == 7 + (wave > 0) else LETTUCE_D if wave == 2 and p.y == 6 else LETTUCE
        return LETTUCE_L if (p.x + p.z) % 4 == 0 else LETTUCE
    tomato = lambda p: TOMATO_L if p.face == "up" and (p.x * 3 + p.z) % 7 == 0 else TOMATO
    return (disc(4.5, 0, 1.5, bun_side, BUN_IN) + disc(4.9, 1.5, 2.75, patty)
            + box(3.4, 2.75, 3.4, 12.6, 3.25, 12.6, solid(CHEESE), gl(CHEESE, CHEESE_L), 45)
            + disc(5.0, 3.25, 3.75, lettuce) + disc(4.25, 3.75, 4.25, tomato)
            + disc(4.75, 4.25, 6.0, BUN, sesame) + disc(4.0, 6.0, 7.25, BUN, sesame) + disc(2.75, 7.25, 8.0, BUN, sesame))


def _semicircle(z0, z1, paint, x0=2.5, x1=13.5):
    """Стенка тако: полукруг из ступеней (каждая ступень короче)."""
    parts = []
    steps = ((0.0, 1.0, 1.5), (1.0, 2.5, 0.75), (2.5, 4.5, 0.25), (4.5, 5.75, 0.75), (5.75, 6.5, 2.0))
    for y0, y1, inset in steps:
        parts += box(x0 + inset, y0, z0, x1 - inset, y1, z1, paint, foot=False)
    return parts


def taco():
    shell = lambda p: "D8963A" if p.face != "up" and (p.x * 5 + p.y * 3) % 11 == 0 else SHELL(p)

    def meat(p):
        return "5E3420" if rnd(p.x // 2, p.y, p.z // 2, 130) < 0.25 else MEAT(p)
    parts = _semicircle(5.75, 6.75, shell) + _semicircle(9.25, 10.25, shell) + box(4.0, 0, 6.75, 12.0, 1.0, 9.25, shell)
    parts += box(3.5, 1.0, 6.75, 12.5, 3.75, 9.25, meat, faces=("north", "south", "east", "west", "up"))
    for i, (x, z, h) in enumerate(((3.25, 6.5, 2.0), (5.25, 7.5, 2.5), (7.5, 6.5, 2.25), (9.75, 7.25, 2.5), (11.0, 6.75, 1.75))):
        parts += box(x, 3.5, z, x + 2.5, 3.5 + h, z + 2.5,
                     lambda p: LETTUCE_L if p.top or (p.x + p.y) % 3 == 0 else LETTUCE, lambda p: LETTUCE_L if (p.x + p.z) % 3 else LETTUCE, 22.5 if i % 2 else 0)
    for x, z in ((4.5, 7.25), (7.25, 8.25), (10.0, 7.0), (11.75, 8.0)):
        parts += box(x, 5.5, z, x + 1.25, 6.75, z + 1.25, solid(TOMATO), gl(TOMATO, TOMATO_L))
    for x, z in ((6.0, 7.0), (8.75, 8.25), (10.5, 7.5)):
        parts += box(x, 6.0, z, x + 2.0, 6.5, z + 0.5, solid(CHEESE), solid(CHEESE_L), 22.5)
    return parts


def shawarma():
    def filling(p):
        n = rnd(p.y // 2, p.z // 2, p.x, 140)
        if p.y <= 1 or p.y >= 9 or p.z <= 12 or p.z >= 19: return "E8C48A"           # кромка лаваша
        return "9A5A36" if n < 0.4 else LETTUCE if n < 0.58 else TOMATO if n < 0.7 else "F4ECDC" if n < 0.82 else "B8608E"

    def lavash(p):
        if p.face == "east": return filling(p)
        return TOAST if rnd(p.x // 2, p.y // 2, p.z // 2, 141) < 0.12 else LAVASH(p)

    def paper(p):
        if p.face == "west": return "F4EEE2"
        return "5B8EC6" if (p.x + p.y + p.z) % 6 == 0 else CARD(p)
    profile = ((0.0, 1.0, 1.5), (1.0, 4.0, 0.5), (4.0, 5.0, 1.5))
    parts = []
    for y0, y1, inset in profile:
        parts += box(2.5, y0, 5.5 + inset, 13.0, y1, 10.5 - inset, lavash, foot=False)
    for y0, y1, inset in profile:
        parts += box(2.0, y0, 5.25 + inset, 7.25, y1 + 0.25, 10.75 - inset, paper, foot=False)
    parts += box(13.0, 3.0, 6.75, 14.0, 4.5, 8.25, solid(LETTUCE), solid(LETTUCE_L)) + box(13.0, 1.5, 8.25, 13.75, 2.75, 9.25, solid(TOMATO))
    return parts


def hotdog():
    bun = lambda p: "F8D9A0" if p.bottom and p.face != "up" else BUN(p)

    def sausage_top(p):
        zc = 16 + int(round(2.2 * math.sin(p.x / 2.2)))                           # зигзаг горчицы
        if abs(p.z - zc) <= 0: return MUSTARD
        return SAUSAGE_L if p.face == "up" and (p.x + p.z) % 5 == 0 else SAUSAGE
    side = lambda p: SAUSAGE_L if p.top else SAUSAGE_D if p.bottom else SAUSAGE
    return (box(2.5, 0, 5.5, 13.5, 1.75, 10.5, bun) + box(2.75, 1.75, 5.5, 13.25, 3.25, 6.75, bun)
            + box(2.75, 1.75, 9.25, 13.25, 3.25, 10.5, bun)
            + box(1.5, 1.75, 6.75, 14.5, 3.75, 9.25, side, sausage_top)
            + box(1.0, 2.25, 7.25, 1.5, 3.25, 8.75, solid(SAUSAGE_D)) + box(14.5, 2.25, 7.25, 15.0, 3.25, 8.75, solid(SAUSAGE_D)))


def ramen():
    def bowl(p):
        ly = p.y - 2                                                           # строка от низа миски (миска — 10 px)
        if ly in (1, 8): return "D24A46"                                       # красные полосы
        if 3 <= ly <= 6:                                                       # меандр
            k = (p.x + p.z) % 6
            if (ly == 3 and k < 4) or (ly == 6 and 2 <= k) or (k == 0 and ly in (4, 5)) or (k == 3 and ly in (4, 5)): return "D24A46"
        return "FFFBF4" if p.top else "F6F0E6"

    def broth(p):
        d = math.hypot(p.u, p.v)
        egg = math.hypot(p.u - 0.4, p.v + 0.3)
        if egg < 0.16: return "F6B83A"
        if egg < 0.3: return EGG_W
        nar = math.hypot(p.u + 0.38, p.v - 0.35)
        if nar < 0.22: return "EC8CA6" if int(nar * 20) % 2 else "FFF4F4"
        if (p.x // 2 + p.z // 2 * 3) % 7 == 0 and d < 0.7: return "7CBC52"
        w = int(round(math.sin(p.x / 1.6) * 1.2))
        return "F4D48C" if (p.z + w) % 3 == 0 else "E0B064" if (p.z + w) % 3 == 1 else "C88A44"
    chashu = lambda p: "F2C4B0" if p.top or (p.x + p.z) % 4 == 0 else "B66A4E"
    return (disc(3.75, 0, 1.0, solid("E8E2D8"), foot=False) + ring(6.75, 0.75, 1.0, 6.0, bowl, solid("FFFFFF"))
            + disc(6.0, 1.0, 5.25, solid("C88A44"), broth, bottom=False)
            + box(4.0, 5.25, 8.75, 7.25, 5.75, 11.25, chashu, rot=22.5)
            + box(2.0, 6.0, 4.0, 14.5, 6.5, 4.5, STICK, rot=-22.5) + box(2.0, 6.0, 5.25, 14.5, 6.5, 5.75, STICK, rot=-22.5))


def bucket():
    rooster = {(0, 0): "D23C3C", (1, 0): "D23C3C", (-1, 1): "FFF8EC", (0, 1): "FFF8EC", (1, 1): "FFF8EC", (2, 1): "FFF8EC",
               (-1, 2): "FFF8EC", (0, 2): "FFF8EC", (1, 2): "FFF8EC", (2, 2): "FFF8EC", (0, 3): "F4C340", (1, 3): "F4C340"}

    def print_(p):
        band = 4 <= p.y <= 9
        if p.face == "north" and band:
            key = (int((p.u) * 7.0) , 8 - p.y)
            if key in rooster: return rooster[key]
        if band: return "E87A2C" if p.y not in (4, 9) else "C45E1E"
        return "FFF8EC" if p.top else CARD(p)
    legs = []
    for i, (x, z, y, rot) in enumerate(((5.0, 5.0, 8.75, 22.5), (8.5, 4.75, 9.0, -22.5), (5.25, 8.5, 9.0, -22.5), (8.75, 8.25, 8.75, 22.5), (6.75, 6.5, 10.0, 0))):
        legs += box(x, y - 0.5, z, x + 3.0, y + 2.0, z + 2.5, CRISPY, CRISPY, rot)
    for x, z, y in ((10.75, 5.75, 9.5), (4.25, 6.0, 9.75)):
        legs += box(x, y, z, x + 1.5, y + 0.75, z + 0.75, solid("FFF4E2"))
    return (disc(3.25, 0, 2.0, print_, CARD) + disc(3.5, 2.0, 4.5, print_, CARD) + disc(3.75, 4.5, 7.0, print_, CARD)
            + ring(4.0, 0.5, 7.0, 9.0, print_, solid("FFF8EC")) + legs)


def fries():
    def carton(p):
        if p.face in ("north", "south") and 4 <= p.y <= 9:
            dx = int(p.u * 12) - 6 if p.u is not None else 0
            pic = (p.y in (5, 6, 7) and (p.x % 3 == 0)) or (p.y == 4 and p.x % 2 == 0)
            if pic: return "F8D060"
        if p.y in (1, 11): return "F8D060"
        return "E2473C" if not p.top else "F06A58"
    parts = box(5.0, 0, 6.25, 11.0, 6.0, 9.75, carton) + box(5.0, 6.0, 6.25, 11.0, 7.25, 6.75, carton, faces=("north", "south", "east", "west", "up"))
    parts += box(5.0, 6.0, 9.25, 11.0, 6.75, 9.75, carton, faces=("north", "south", "east", "west", "up"))
    fry_side = lambda p: FRY_L if p.top else FRY_D if (p.x + p.z) % 2 == 0 and p.y < 12 else FRY
    for i in range(14):
        x = 5.25 + (i % 7) * 0.8
        z = 6.9 + (i // 7) * 1.25
        h = 9.0 + rnd(i, 1, 0, 150) * 2.8
        parts += box(x, 4.5, z, x + 0.75, h, z + 0.75, fry_side, solid(FRY_L), 0, faces=("north", "south", "east", "west", "up"), foot=False)
    return parts


def nuggets():
    def boxp(p):
        if 0.34 < (p.u if p.face in ("north", "south", "up") else 0.5) < 0.66 and p.face != "up": return "EC8434"
        return CARD(p)
    side = lambda p: "EC8434" if 7 <= p.x % 18 <= 10 else CARD(p)
    parts = box(3.5, 0, 5.0, 12.5, 3.0, 11.0, side, CRISPY) + box(3.5, 3.0, 10.5, 12.5, 8.0, 11.0, side, CARD)
    for i, (x, z) in enumerate(((4.25, 5.75), (7.0, 5.5), (9.75, 6.0), (5.25, 8.25), (8.25, 8.25))):
        parts += box(x, 3.0, z, x + 2.25, 3.75, z + 1.75, CRISPY, CRISPY, 22.5 if i % 2 else -22.5)
    return parts


def sandwich():
    def side(p):
        if p.y <= 2 or p.y >= 7: return "C88C4A" if p.y in (0, 8) else tones("F2D7A4", "FBE7C0", "E4C188", 160, 0.25, 1)(p)
        if p.y == 3: return LETTUCE_L if (p.x + p.z) % 3 else LETTUCE
        if p.y == 4: return "F2B4A8"                                              # ветчина
        if p.y == 5: return TOMATO if (p.x + p.z) % 4 else TOMATO_L
        return CHEESE
    top = lambda p: "B8763A" if (p.x - p.z) % 5 == 0 else "E8C48C" if (p.x + p.z) % 3 else "F0D2A0"
    return wedge(0, 4.5, side, top)


def sushi():
    parts = box(1.5, 0, 3.5, 14.5, 1.25, 12.5, WOOD)
    maki_top = lambda p: "8CC86A" if math.hypot(p.u, p.v) < 0.35 else "FFFBF2" if (p.x + p.z) % 3 else "EDE6DA"
    for x, z in ((3.75, 5.75), (6.75, 5.75), (3.75, 8.75), (6.75, 8.75)):
        parts += disc(1.4, 1.25, 3.5, NORI, maki_top, cx=x, cz=z)
    salmon = lambda p: "FFE2D0" if (p.x + p.z) % 4 == 0 else "F69A64"
    tuna = lambda p: "E06478" if (p.x * 2 + p.z) % 7 else "F28A9A"
    tamago = lambda p: "FFE28A" if p.top else "F6CC56"
    for i, (x, z, fish) in enumerate(((9.25, 4.5, salmon), (11.75, 4.5, tuna), (9.25, 8.5, salmon), (11.75, 8.5, tamago))):
        parts += box(x, 1.25, z, x + 2.0, 2.5, z + 3.0, RICE, RICE)
        parts += box(x - 0.25, 2.5, z - 0.25, x + 2.25, 3.25, z + 3.25, fish, fish)
        if fish is tamago:
            parts += box(x - 0.5, 1.25, z + 1.25, x + 2.5, 3.5, z + 1.75, NORI)
    return parts


# ------------------------------------------------------------------------------------------------ подача в духе Cocricot
def scaled(parts, k, dy=0.0, cx=8.0, cz=8.0):
    """Блюдо поменьше: геометрия сжимается вокруг середины, роспись берётся с исходного места — пиксели крупнее."""
    out = []
    for part in parts:
        q = dict(part)
        q["f"] = [cx + (part["f"][0] - cx) * k, part["f"][1] * k + dy, cz + (part["f"][2] - cz) * k]
        q["t"] = [cx + (part["t"][0] - cx) * k, part["t"][1] * k + dy, cz + (part["t"][2] - cz) * k]
        if part["rot"]:
            q["rot"] = (part["rot"][0], cx + (part["rot"][1] - cx) * k, cz + (part["rot"][2] - cz) * k)
        q["faces"] = {f: (lambda x, y, z, face, s=sh: s(cx + (x - cx) / k, (y - dy) / k, cz + (z - cz) / k, face))
                      for f, sh in part["faces"].items()}
        out.append(q)
    return out


def plate(r=5.5):
    """Простая белая восьмигранная тарелка: светлый ободок, чуть серее донышко."""
    def top(p):
        d = max(abs(p.u), abs(p.v), (abs(p.u) + abs(p.v)) / (1 + smooth.K))
        return "FFFDF8" if d > 0.86 else "EFEAE2" if d > 0.80 else "F8F5EF"
    return disc(r * 0.7, 0, 0.25, solid("D8D2CC"), foot=False) + disc(r, 0.25, 0.75, lambda p: "FFFDF8" if p.top else "E6E0DA", top, lift=0.3, foot=False)


def board(x0=3.0, z0=4.0, x1=13.0, z1=12.0, h=0.75, handle=True):
    """Деревянная доска с ручкой."""
    grain = lambda p: "B07A48" if (p.z + int(math.sin(p.x / 3.0) * 1.5)) % 4 == 0 else WOOD(p)
    parts = box(x0, 0, z0, x1, h, z1, lambda p: "A8743F" if p.bottom else grain(p), grain, foot=False)
    if handle:
        parts += box(x1, 0, (z0 + z1) / 2 - 0.75, x1 + 2.0, h, (z0 + z1) / 2 + 0.75, grain, grain, foot=False)
    return parts


def tray():
    """Тёмно-красный поднос, как в кафе."""
    rim = lambda p: "8E2E2A" if p.top else "742420"
    return box(2.0, 0, 3.0, 14.0, 0.5, 13.0, rim, lambda p: "9C3A32" if (p.x + p.z) % 7 else "A8463C", foot=False)


def served(name):
    """Как блюдо стоит на столе: размер и посуда."""
    raw = FOODS[name][0]()
    if name == "burger":
        return board(3.5, 4.0, 12.5, 12.0) + scaled(raw, 0.62, 0.75)
    if name == "taco":
        return plate() + scaled(raw, 0.62, 0.75)
    if name == "shawarma":
        return plate() + scaled(raw, 0.6, 0.75)
    if name == "sandwich":
        return plate() + scaled(raw, 0.7, 0.75, 8.0, 8.5)
    if name == "hotdog":
        return plate(6.0) + scaled(raw, 0.62, 0.75)
    if name == "ramen":
        return tray() + scaled(raw, 0.72, 0.5)
    if name == "sushi_set":
        return scaled(raw, 0.78)
    if name in ("chicken_bucket", "fries", "nuggets"):
        return scaled(raw, 0.72)
    return raw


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
    if d <= 1.0: return "E8705C" if dx < 0 and dy < 0 else "C8403A"
    if d <= 2.2: return "A8302C"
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


def pizza_parts(kind, slices, y0=1.25):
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


def pizza_box(kind, state):
    def lid_top(p):
        d = math.hypot(p.u - 0.5, p.v - 0.5)
        if 0.30 < d < 0.38: return LOGO[kind]
        if d < 0.30 and abs(p.v - 0.5) < 0.06: return "FFF6E8"                     # полоска-надпись
        if d < 0.30 and abs(p.v - 0.36) < 0.03 and abs(p.u - 0.5) < 0.12: return LOGO[kind]
        return KRAFT(p)
    if state == "closed":
        return scaled(box(1.0, 0, 1.0, 15.0, 2.5, 15.0, KRAFT, lid_top), 0.78)
    n = int(state)
    parts = box(1.0, 0, 1.0, 15.0, 1.25, 15.0, KRAFT, CARD)
    parts += box(1.0, 1.25, 14.5, 15.0, 15.0, 15.0, KRAFT, faces=("north", "south", "east", "west", "up"))
    if n > 0:
        parts += pizza_parts(kind, n)
    return scaled(parts, 0.78)


# ------------------------------------------------------------------------------------------------ запись
FOODS = {
    "taco": (taco, "Taco", "Тако", 6, 0.6, "none"),
    "shawarma": (shawarma, "Shawarma", "Шаурма", 8, 0.8, "none"),
    "burger": (burger, "Burger", "Бургер", 8, 0.8, "none"),
    "ramen": (ramen, "Ramen", "Рамен", 7, 0.7, "bowl"),
    "chicken_bucket": (bucket, "Crispy Hen Bucket", "Ведёрко «Хрусть-курочка»", 10, 0.8, "none"),
    "fries": (fries, "Fries", "Картошка фри", 4, 0.4, "none"),
    "nuggets": (nuggets, "Nuggets", "Наггетсы", 5, 0.5, "none"),
    "sandwich": (sandwich, "Sandwich", "Сэндвич", 6, 0.6, "none"),
    "hotdog": (hotdog, "Hot Dog", "Хот-дог", 6, 0.6, "none"),
    "sushi_set": (sushi, "Sushi Set", "Сет суши", 8, 0.8, "none"),
}
PIZZA_NAMES = {"pepperoni": ("Pepperoni", "пепперони"), "margherita": ("Margherita", "маргарита"), "mushroom": ("Mushroom", "грибная")}
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def write_model(name, parts, with_display=True):
    elements, atlas = lp.build(parts)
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
        q, bb = write_model(name, served(name))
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
