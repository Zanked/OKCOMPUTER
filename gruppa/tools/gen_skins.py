"""Скины музыкантов и зрителей: собираются из слоёв «Жителей» (ветка npc), той же краской, что и в самом моде.
Запуск: gen_skins.py <папка npc>."""
import os, re, sys
import numpy as np
from PIL import Image

SRC = sys.argv[1] if len(sys.argv) > 1 and os.path.isdir(sys.argv[1]) else "/home/claude/npcsrc/npc"
LAY = SRC + "/src/main/resources/assets/zhiteli/skins/"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/gruppa/textures/entity/people/")
parts = open(SRC + "/src/main/java/com/zhiteli/look/Parts.java").read()
blk = parts[parts.index("EYE = {"):parts.index("public record Preset")]
rows = re.findall(r'"([.a-z]{6})"', blk)
EYES = ["calm", "soft", "round", "star", "lash", "sleepy", "sharp", "old"]
EYE = np.array(rows).reshape(8, 7, 7)
BROW = dict(thin=[(6, 2, 3, 4)], thick=[(6, 1, 2, 3, 4), (5, 2, 3, 4)], high=[(5, 2, 3, 4), (6, 1)], flat=[(6, 1, 2, 3, 4)], none=[])
rgb = lambda c: np.array([c >> 16 & 255, c >> 8 & 255, c & 255], float)


def ramp(col, v):
    c = rgb(col) if isinstance(col, int) else col
    v = np.asarray(v, float)
    t = ((v - 128) / 128)[..., None]
    dk, lt = c * [.62, .52, .58], 255 - (255 - c) * [.42, .46, .52]
    return np.clip(np.where(t < 0, c + (dk - c) * -t * 1.25, c + (lt - c) * t * 1.1), 0, 255).astype(int).astype(float)


def put(o, name, c1, c2):
    l = np.asarray(Image.open(LAY + name + ".png").convert("RGBA")).astype(int)
    al, v = l[..., 3], l[..., 2]
    grey = (l[..., 0] == v) & (l[..., 1] == v)
    a, b = ramp(c1, v), ramp(c2, v)
    col = np.where((al == 254)[..., None], b, a)
    col = np.where(grey[..., None], col, l[..., :3])
    m = al > 0
    o[m, :3] = col[m]
    o[m, 3] = 255


mix = lambda a, ka, b, kb, *add: np.clip(rgb(a) * ka + rgb(b) * kb + add, 0, 255) if isinstance(a, int) and isinstance(b, int) else np.clip(np.asarray(a) * ka + (rgb(b) if isinstance(b, int) else b) * kb + add, 0, 255)


def eyes(o, eye, brow, iris, skin, hair, face):
    def dot(x, y, c):
        for q in (x, 15 - x):
            o[16 + y, 16 + q] = [*np.asarray(c, float), 255]
    br = mix(hair, .52, skin, .36, 0, 0, 0)
    pal = dict(w=(250, 248, 244), h=(255, 255, 255), d=mix(br, .42, 0, 0, 30, 14, 18), i=ramp(iris, 60), m=ramp(iris, 120), l=ramp(iris, 205),
               p=mix(iris, .22, 0, 0, 22, 16, 26), s=ramp(skin, 84), r=mix(skin, .72, 0xFF7878, .28, 0, 0, 0))
    for j, row in enumerate(EYE[EYES.index(eye)][face]):
        for i, ch in enumerate(row):
            if ch in pal:
                dot(i, 6 + j, pal[ch])
    for r in BROW[brow]:
        for x in r[1:]:
            dot(x, r[0] - 1 - (face == 1), br)
    if face == 1:
        mouth = mix(ramp(skin, 40), .6, 0x963C3C, .4, 0, 0, 0)
        dot(7, 13, mouth)
        dot(6, 12, mouth)


def person(name, eye, brow, hair, top, bot, shoe, hat, ext, c):
    skin, iris, hc = c[:3]
    for face, tag in ((0, ""), (1, "_joy"), (6, "_blink")):
        o = np.zeros((128, 128, 4))
        put(o, "base", skin, skin)
        eyes(o, eye, brow, iris, skin, hc, face)
        if "freckles" in ext: put(o, "ext/freckles", 0, 0)
        put(o, "bot/" + bot, c[5], c[6])
        put(o, "shoe/" + shoe, c[7], c[8])
        put(o, "top/" + top, c[3], c[4])
        if name.startswith("orch") and top != "suit":                 # в оркестре у всех длинные рукава
            s = np.zeros((128, 128, 4))
            put(s, "top/suit", c[3], W)
            for x, y in ((40, 16), (40, 32), (32, 48), (48, 48)):
                k = (slice(y * 2, y * 2 + 32), slice(x * 2, x * 2 + 32))
                m = s[k][..., 3] > 0
                o[k][m] = s[k][m]
        for x, y, w_ in ((4, 16, 4), (20, 48, 4), (28, 16, 8)):           # верх ног и низ туловища: когда сидит, их видно
            o[y * 2:y * 2 + 8, x * 2:(x + w_) * 2] = [*ramp(c[5], 96), 255]
        w = int("%02x%02x%02x" % tuple(int(v) for v in rgb(hc) * .94), 16)
        for e in ext:
            if e in ("beard", "mustache"): put(o, "ext/" + e, w, w)
        if hair: put(o, "hair/" + hair, hc, hc)
        for e in ext:
            if e not in ("beard", "mustache", "freckles"): put(o, "ext/" + e, c[11], c[12])
        if hat: put(o, "hat/" + hat, c[9], c[10])
        os.makedirs(OUT, exist_ok=True)
        Image.fromarray(o.astype(np.uint8), "RGBA").save(OUT + name + tag + ".png", optimize=True)


W, K, R, B, D = 0xF8F3E8, 0x46404A, 0xC4504E, 0x425076, 0xDEB058
P = [
    # музыканты
    ("rock0", "sharp", "thick", "mop", "leather", "jeans", "boots", "", ["shades"], [0xF6D2B4, 0x848EA0, 0x423A44, K, W, K, W, K, W, R, W, K, W]),
    ("rock1", "lash", "thin", "wavy", "denim", "plaid", "high", "", [], [0xFCE2CC, 0x509C9C, 0xC4504E, 0x6884AC, W, K, R, K, R, R, W, R, W]),
    ("rock2", "sleepy", "flat", "spiky", "tee", "cargo", "sneakers", "", ["badge"], [0xE6B892, 0xD6964A, 0x96C4B0, K, R, 0x70685C, W, W, K, R, W, D, W]),
    ("rock3", "calm", "thick", "curly", "vest", "trousers", "loafers", "", ["shades"], [0x6E4C3E, 0xA87042, 0x423A44, 0x8A424E, D, K, W, K, W, R, W, K, W]),
    ("rock4", "star", "thin", "side", "leather", "shorts", "boots", "beanie", [], [0xFCE2CC, 0x8C74BA, 0xE8A0B0, 0x865E44, W, K, W, K, W, R, W, R, W]),
    ("rock5", "old", "thick", "long", "flannel", "jeans", "boots", "", ["beard"], [0xF6D2B4, 0x6896C4, 0xBAB6BC, R, K, 0x6884AC, W, 0x865E44, W, R, W, R, W]),
    ("rock6", "soft", "thin", "bob", "stripes", "sweat", "high", "phones", [], [0xFCE2CC, 0x68966C, 0x423A44, W, K, K, W, R, W, R, W, R, W]),
    ("rock7", "calm", "flat", "crop", "hoodie", "cargo", "sneakers", "cap", ["glasses"], [0xC28E6A, 0xA87042, 0x423A44, 0x548C90, W, 0x70685C, W, W, 0x548C90, 0x548C90, W, K, W]),
    # зрители
    ("fan0", "soft", "thin", "tail", "hoodie", "jeans", "sneakers", "", [], [0xFCE2CC, 0x68966C, 0x8E5C3C, 0xE29A96, W, 0x6884AC, W, W, R, R, W, R, W]),
    ("fan1", "calm", "thick", "short", "tee", "shorts", "high", "cap", [], [0xE6B892, 0xA87042, 0x684838, D, W, B, W, W, R, D, W, D, W]),
    ("fan2", "round", "thin", "braids", "overall", "jeans", "boots", "", ["freckles"], [0xF6D2B4, 0x6896C4, 0xCC7042, 0x6884AC, D, 0x6884AC, W, 0x865E44, W, R, W, R, W]),
    ("fan3", "sleepy", "flat", "parted", "sweater", "trousers", "loafers", "", ["glasses"], [0xFCE2CC, 0x848EA0, 0xE2BA76, 0x86A482, W, 0x865E44, W, 0x865E44, W, R, W, K, W]),
    ("fan4", "lash", "thin", "long", "dress", "skirt", "sandals", "ribbon", [], [0xC28E6A, 0xD6964A, 0x423A44, 0xE08852, 0xEEDEBE, 0xE08852, 0xEEDEBE, 0x865E44, W, D, W, R, W]),
    ("fan5", "sharp", "thin", "crop", "track", "sweat", "sneakers", "", [], [0x94664E, 0xA87042, 0x423A44, 0x5C8668, W, K, 0x5C8668, W, K, R, W, R, W]),
    ("fan6", "star", "thin", "bob", "stripes", "plaid", "high", "beret", [], [0xFCE2CC, 0x8C74BA, 0x865C80, W, R, 0x8A424E, 0xEEDEBE, K, W, R, W, R, W]),
    ("fan7", "old", "thick", "bald", "cardigan", "trousers", "loafers", "", ["mustache", "glasses"], [0xF6D2B4, 0x6896C4, 0xBAB6BC, 0x8A424E, W, 0x70685C, W, 0x865E44, W, R, W, R, W]),
    ("fan8", "round", "thin", "wavy", "parka", "jeans", "boots", "beanie", ["scarf"], [0xF6D2B4, 0x509C9C, 0xF0DAB0, 0x548C90, W, 0x6884AC, W, 0x865E44, W, R, W, R, W]),
    ("fan9", "soft", "thick", "curly", "shirt", "jeans", "sneakers", "", ["pack"], [0x6E4C3E, 0xA87042, 0x423A44, 0x96BAD8, W, B, W, W, D, D, W, D, W]),
    ("fan10", "calm", "thin", "bun", "sweater", "long", "loafers", "", ["scarf"], [0xFCE2CC, 0x68966C, 0xECE6E0, 0xB2A4CE, W, 0x8A424E, W, 0x865E44, W, R, W, 0x548C90, W]),
    # оркестр: чётные — дамы, нечётные — господа; звёзды — оперные певцы
    ("orch0", "lash", "thin", "bun", "dress", "long", "loafers", "", [], [0xFCE2CC, 0x509C9C, 0x684838, 0x34303A, 0x4A4452, 0x34303A, W, 0x2A262E, W, R, W, R, W]),
    ("orch1", "calm", "thick", "side", "suit", "trousers", "loafers", "", ["glasses"], [0xF6D2B4, 0x6896C4, 0x8E5C3C, 0x34303A, W, 0x34303A, W, 0x2A262E, W, R, W, K, W]),
    ("orch2", "soft", "thin", "long", "dress", "long", "loafers", "", ["glasses"], [0xE6B892, 0xA87042, 0x423A44, 0x34303A, 0x4A4452, 0x34303A, W, 0x2A262E, W, R, W, D, W]),
    ("orch3", "old", "thick", "bald", "suit", "trousers", "loafers", "", ["mustache"], [0xFCE2CC, 0x848EA0, 0xBAB6BC, 0x34303A, W, 0x34303A, W, 0x2A262E, W, R, W, K, W]),
    ("orch4", "round", "thin", "bob", "dress", "long", "loafers", "", [], [0x6E4C3E, 0xA87042, 0x2E2830, 0x34303A, 0x4A4452, 0x34303A, W, 0x2A262E, W, R, W, R, W]),
    ("orch5", "sharp", "flat", "parted", "suit", "trousers", "loafers", "", [], [0xC28E6A, 0xD6964A, 0x2E2830, 0x34303A, W, 0x34303A, W, 0x2A262E, W, R, W, K, W]),
    ("orch6", "star", "thin", "tail", "dress", "long", "loafers", "", ["freckles"], [0xF6D2B4, 0x68966C, 0xCC7042, 0x34303A, 0x4A4452, 0x34303A, W, 0x2A262E, W, R, W, R, W]),
    ("orch7", "sleepy", "thick", "curly", "suit", "trousers", "loafers", "", ["beard"], [0x94664E, 0xA87042, 0x423A44, 0x34303A, W, 0x34303A, W, 0x2A262E, W, R, W, K, W]),
    ("orch8", "calm", "thin", "parted", "dress", "long", "loafers", "", [], [0xFCE2CC, 0x6896C4, 0xE2BA76, 0x34303A, 0x4A4452, 0x34303A, W, 0x2A262E, W, R, W, R, W]),
    ("orch9", "soft", "thin", "wavy", "suit", "trousers", "loafers", "", [], [0xFCE2CC, 0x8C74BA, 0xBAB6BC, 0x34303A, W, 0x34303A, W, 0x2A262E, W, R, W, K, W]),
    ("star0", "star", "thin", "bun", "dress", "long", "loafers", "ribbon", [], [0xFCE2CC, 0x68966C, 0x8E3C34, 0xB8383E, D, 0xB8383E, D, 0x8A2A30, W, D, W, R, W]),
    ("star1", "sharp", "thick", "short", "suit", "trousers", "loafers", "", ["beard", "scarf"], [0xF6D2B4, 0x6896C4, 0x423A44, 0x34303A, W, 0x34303A, W, 0x2A262E, W, R, W, R, W]),
    ("star2", "lash", "thin", "long", "dress", "long", "loafers", "", [], [0x94664E, 0xA87042, 0x2E2830, 0x3E5E9C, D, 0x3E5E9C, D, 0x2C4470, W, D, W, R, W]),
    ("star3", "calm", "thick", "side", "suit", "trousers", "loafers", "", ["mustache", "scarf"], [0xFCE2CC, 0x509C9C, 0xBAB6BC, 0x7A2A34, W, 0x34303A, W, 0x2A262E, W, R, W, W, W]),
    ("fan11", "sleepy", "flat", "spiky", "hoodie", "shorts", "high", "phones", [], [0xE6B892, 0x6896C4, 0x8294C4, K, W, 0x70685C, W, R, W, R, W, R, W]),
]


def sing(name):
    """Открытый рот поверх готового лица: поёт и кричит. Глаза прикрыты — так поют всерьёз."""
    base = Image.open(OUT + name + ".png").convert("RGBA")
    dark, lip, tongue = (74, 26, 34, 255), (150, 66, 66, 255), (206, 104, 104, 255)
    for tag, rows, src in (("_sing", {12: (7,), 13: (7,)}, ""), ("_shout", {11: (7,), 12: (6, 7), 13: (6, 7), 14: (7,)}, "_blink")):
        im = Image.open(OUT + name + src + ".png").convert("RGBA")
        for y, xs in rows.items():
            for x in xs:
                for q in (x, 15 - x):
                    im.putpixel((16 + q, 16 + y), tongue if y == max(rows) - (tag == "_shout") and x == 7 and tag == "_shout" else dark if x == 7 or tag == "_shout" else lip)
        im.save(OUT + name + tag + ".png", optimize=True)


if __name__ == "__main__":
    for p in P:
        person(*p)
    for p in P:
        if p[0].startswith(("rock", "star", "orch")):
            sing(p[0])
    sheet = Image.new("RGBA", (10 * 100, 4 * 200), (150, 176, 214, 255))
    for i, p in enumerate(P):                                     # проверка глазами: вид спереди
        s = Image.open(OUT + p[0] + "_joy.png" if i % 2 else OUT + p[0] + ".png")
        f = Image.new("RGBA", (32, 64))
        for (u, v, w, h), (x, y) in {(8, 8, 8, 8): (4, 0), (20, 20, 8, 12): (4, 8), (44, 20, 4, 12): (0, 8), (36, 52, 4, 12): (12, 8), (4, 20, 4, 12): (4, 20), (20, 52, 4, 12): (8, 20),
                                     }.items():
            f.alpha_composite(s.crop((u * 2, v * 2, (u + w) * 2, (v + h) * 2)), (x * 2, y * 2))
        for (u, v, w, h), (x, y) in {(40, 8, 8, 8): (4, 0), (20, 36, 8, 12): (4, 8), (44, 36, 4, 12): (0, 8), (52, 52, 4, 12): (12, 8), (4, 36, 4, 12): (4, 20), (4, 52, 4, 12): (8, 20)}.items():
            f.alpha_composite(s.crop((u * 2, v * 2, (u + w) * 2, (v + h) * 2)), (x * 2, y * 2))
        f = f.resize((96, 192), Image.NEAREST)
        sheet.alpha_composite(f, (i % 10 * 100, i // 10 * 200))
    sheet.save("/home/claude/preview/people.png")
    print(len(P), "человек")
