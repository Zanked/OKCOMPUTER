"""Мастерская вывесок: шрифты (fonts.bin), значки (icons.bin + studio_icons.png).
Значки рисует tools/studio_art.py, фактуры досок и букв — tools/studio_tex.py.

usage: python3 tools/gen_studio.py . <папка node_modules/@fontsource>
"""
import io, struct, sys, zlib
import numpy as np
from scipy.ndimage import distance_transform_edt
from PIL import Image, ImageDraw, ImageFont
from fontTools.ttLib import TTFont

root, fonts_dir = sys.argv[1], sys.argv[2]
RES = f"{root}/src/main/resources/assets/neon_and_wood"
import os
os.makedirs(f"{RES}/studio", exist_ok=True)

# ===================================================================== шрифты
CAP = 72                              # высота заглавной в крупном знаке, px
CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789&!?.,-+'@#%$:/() "
FACES = [("bebas", "bebas-neue", 400), ("lobster", "lobster", 400), ("abril", "abril-fatface", 400), ("limelight", "limelight", 400),
         ("fredoka", "fredoka", 600), ("rye", "rye", 400), ("comfortaa", "comfortaa", 700)]

out = io.BytesIO()
out.write(struct.pack(">B", len(FACES)))
def utf(s):
    b = s.encode(); return struct.pack(">H", len(b)) + b
for name, pkg, wt in FACES:
    f = TTFont(f"{fonts_dir}/{pkg}/files/{pkg}-latin-{wt}-normal.woff2"); f.flavor = None
    buf = io.BytesIO(); f.save(buf); data = buf.getvalue()
    probe = ImageFont.truetype(io.BytesIO(data), 1000)
    cap1000 = -probe.getbbox("H", anchor="ls")[1]
    font = ImageFont.truetype(io.BytesIO(data), round(1000 * CAP / cap1000))
    cmap = f.getBestCmap()
    cs = [c for c in CHARS if ord(c) in cmap]
    out.write(utf(name) + struct.pack(">HH", CAP, len(cs)))
    for c in cs:
        l, t, r, b = font.getbbox(c, anchor="ls") if c != " " else (0, 0, 0, 0)
        w, h = max(0, r - l), max(0, b - t)
        bits = b""
        if w and h:
            im = Image.new("L", (w, h), 0)
            ImageDraw.Draw(im).text((-l, -t), c, fill=255, font=font, anchor="ls")
            bits = np.packbits((np.asarray(im) > 127).ravel(), bitorder="little").tobytes()
        else: w = h = 0
        out.write(struct.pack(">HhHHhh", ord(c), round(font.getlength(c)), w, h, l, -t) + bits)
    print(name, len(cs), "знаков")
blob = zlib.compress(out.getvalue(), 9)
open(f"{RES}/studio/fonts.bin", "wb").write(blob)
print("fonts.bin", len(blob) // 1024, "КБ")

# ===================================================================== значки и фактуры
from studio_art import ICONS, draw
from studio_tex import TEXTURES
PER_ROW = 8
sheet = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
assert len(ICONS) <= 64
b = struct.pack(">B", len(ICONS))
for i, name in enumerate(ICONS):
    px = draw(name)
    full = px.copy(); on = px[..., 3] > 0                       # пустые точки заливаем цветом ближайшей: вдали края не темнеют
    iy, ix = distance_transform_edt(~on, return_distances=False, return_indices=True); full = px[iy, ix]; full[..., 3] = 255
    sheet.paste(Image.fromarray(full), (i % PER_ROW * 32, i // PER_ROW * 32))
    b += utf(name)
    for y in range(32): b += struct.pack(">I", sum(1 << x for x in range(32) if px[y, x, 3]))
open(f"{RES}/studio/icons.bin", "wb").write(b)
sheet.save(f"{RES}/textures/block/studio_icons.png", optimize=True)
for name, fn in TEXTURES.items(): Image.fromarray(fn()).save(f"{RES}/textures/block/studio_{name}.png", optimize=True)

# ===================================================================== мастерская: модели, переводы, кирка
import json
def put(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True); json.dump(obj, open(path, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
put(f"{RES}/blockstates/sign_panel.json", {"variants": {"": {"model": "neon_and_wood:block/sign_panel"}}})
put(f"{RES}/models/block/sign_panel.json", {"textures": {"particle": "neon_and_wood:block/studio_wood"}})
put(f"{RES}/models/item/sign_studio.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "neon_and_wood:item/sign_studio"}})
Image.fromarray(draw("cafe")).save(f"{RES}/textures/item/sign_studio.png")
from studio_lang import LANG
for i, lg in enumerate(("en_us", "ru_ru")):
    p = f"{RES}/lang/{lg}.json"; d = json.load(open(p, encoding="utf-8"))
    d = {k: v for k, v in d.items() if ".studio" not in k and not k.startswith(("item.neon_and_wood.sign_studio", "block.neon_and_wood.sign_panel"))}
    d.update({k: v[i] for k, v in LANG.items()}); put(p, d)
p = f"{root}/src/main/resources/data/minecraft/tags/block/mineable/axe.json"
put(p, {"values": ["neon_and_wood:sign_panel"]})
print(len(ICONS), "значков,", len(TEXTURES), "фактур")
