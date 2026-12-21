"""НЕ ЗАПУСКАТЬ: прежний вид телефона, перезапишет новый (его делает tools/gen_phone_model.py).
Расцветки телефона (как у компьютеров): перекраска атласа по тону, яркость и узор текстур сохраняются."""
import colorsys, os
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "retrotech", "textures", "item")
TEXS = ["BodyLilac", "BaseInner", "LidInner", "LidOuter", "BtnPink", "BtnCyan", "MetalPearl", "Screen"]
# цвет -> {текстура: (новый тон, множитель насыщенности)}; чего нет — без изменений
VARIANTS = {
    "sakura": {},
    "sky": {"BodyLilac": (0.57, 1.15), "BaseInner": (0.57, 1.1), "LidInner": (0.55, 1.5), "LidOuter": (0.55, 1.6),
            "BtnPink": (0.60, 1.2), "BtnCyan": (0.93, 1.0)},
    "honey": {"BodyLilac": (0.115, 1.6), "BaseInner": (0.12, 1.5), "LidInner": (0.13, 2.0), "LidOuter": (0.13, 2.2),
              "BtnPink": (0.03, 1.3), "BtnCyan": (0.53, 1.0)},
    "cream": {"BodyLilac": (0.09, 0.75), "BaseInner": (0.09, 0.7), "LidInner": (0.08, 1.0), "LidOuter": (0.08, 1.1),
              "BtnPink": (0.025, 0.9), "BtnCyan": (0.40, 0.9)},
}

def recolor(im, hue, sat):
    px = im.load()
    w, h = im.size
    hs = [colorsys.rgb_to_hsv(*(c / 255 for c in px[x, y][:3]))[0] for y in range(h) for x in range(w) if px[x, y][3]]
    # средний тон по кругу
    import math
    mx = sum(math.cos(2 * math.pi * t) for t in hs); my = sum(math.sin(2 * math.pi * t) for t in hs)
    mean = (math.atan2(my, mx) / (2 * math.pi)) % 1
    out = im.copy(); po = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if not a: continue
            hh, ss, vv = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            nh = (hue + (hh - mean)) % 1
            nr, ng, nb = colorsys.hsv_to_rgb(nh, min(1, ss * sat), vv)
            po[x, y] = (round(nr * 255), round(ng * 255), round(nb * 255), a)
    return out

for name, spec in VARIANTS.items():
    atlas = Image.new("RGBA", (128, 64))
    for i, t in enumerate(TEXS):
        im = Image.open(os.path.join(HERE, "tex", f"Tex_{t}_32x32.png")).convert("RGBA")
        if t in spec: im = recolor(im, *spec[t])
        atlas.paste(im, ((i % 4) * 32, (i // 4) * 32))
    atlas.save(os.path.join(OUT, f"phone_{name}.png"))
print("phone colors:", ", ".join(VARIANTS))
