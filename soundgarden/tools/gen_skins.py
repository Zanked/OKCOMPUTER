"""Общее для всех скинов: тело и глаза из слоёв «Жителей» (ветка npc), краска и поющий рот. Сами люди — в gen_punks.py и gen_crew.py."""
import os, re, sys
import numpy as np
from PIL import Image

SRC = sys.argv[1] if len(sys.argv) > 1 and os.path.isdir(sys.argv[1]) else "/home/claude/npcsrc/npc"
LAY = SRC + "/src/main/resources/assets/npc_live/skins/"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/soundgarden/textures/entity/people/")
parts = open(SRC + "/src/main/java/com/npclive/look/Parts.java").read()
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
