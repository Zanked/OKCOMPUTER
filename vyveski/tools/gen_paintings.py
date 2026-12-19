"""Вывески · Картины: картины Густава Климта в духе миниатюрных паков (MiniaTuria, Cocricot) — 64 px на блок,
мягкая живописная пиксельная фактура, рама нарисована прямо в текстуре (золото с бусинами, орех с золотой вставкой,
паспарту). Картины — обычные ванильные (painting_variant), поэтому ничего не стоят для игры.

usage: python3 tools/gen_paintings.py <папка мода> <папка с исходниками>
Исходники (фото картин) в репозиторий не кладутся — только готовые текстуры.
"""
import json, math, os, sys
import numpy as np
import cv2
from PIL import Image

root, src_dir = sys.argv[1], sys.argv[2]
MOD = "vyveski"
A_ = f"{root}/src/main/resources/assets/{MOD}"
D_ = f"{root}/src/main/resources/data/{MOD}"
PPB = 64                                   # px на блок, как в паках-образцах (атлас 1024 / 16)

def h(x, y, s):                            # детерминированный шум 0..1
    v = (x * 374761393 + y * 668265263 + s * 2147483647) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((v ^ (v >> 16)) & 0xFFFF) / 65535.0

# ------------------------------------------------------------------ живопись
def load(name, crop):
    im = np.asarray(Image.open(f"{src_dir}/{name}").convert("RGB")).astype(np.float32)
    x0, y0, x1, y1 = crop
    return im[y0:y1, x0:x1]

def fit(im, w, h_):
    """Обрезать по центру под пропорцию w:h_."""
    H, W = im.shape[:2]
    r = w / h_
    if W / H > r:
        nw = int(H * r); x = (W - nw) // 2
        return im[:, x:x + nw]
    nh = int(W / r); y = (H - nh) // 2
    return im[y:y + nh]

def painterly(im, w, h_, seed, warm=1.0, k=56):
    """Фото → маленькая «живопись»: сглаживание без потери краёв, уменьшение, винтажный тон, палитра, фактура холста."""
    im = fit(im, w, h_)
    src = im.astype(np.uint8)
    scale = max(1, src.shape[1] // (w * 3))
    src = cv2.bilateralFilter(src, 9, 40, 9)                                 # снять шум фото и бликов
    small = cv2.resize(src, (w, h_), interpolation=cv2.INTER_AREA).astype(np.float32)
    blur = cv2.GaussianBlur(small, (0, 0), 1.0)
    small = np.clip(small + (small - blur) * 0.55, 0, 255)                   # чёткость мазков
    # винтажный тон: чуть меньше насыщенности, тёплые тени, мягкий контраст
    g = small.mean(axis=2, keepdims=True)
    small = g + (small - g) * 0.9
    small = small * np.array([1.02, 1.0, 0.93]) ** warm
    small = 14 + small * 0.92
    small += np.array([6, 3, -2]) * (1 - small.mean(axis=2, keepdims=True) / 255)
    small = np.clip(small, 0, 255)
    # своя палитра на картину — чистые пиксели, как в паках
    Z = small.reshape(-1, 3).astype(np.float32)
    crit = (cv2.TERM_CRITERIA_EPS + cv2.TERM_CRITERIA_MAX_ITER, 30, 0.5)
    cv2.setRNGSeed(seed)
    _, lab, cen = cv2.kmeans(Z, k, None, crit, 4, cv2.KMEANS_PP_CENTERS)
    small = cen[lab.flatten()].reshape(small.shape)
    # холст: лёгкое плетение
    yy, xx = np.mgrid[0:h_, 0:w]
    weave = ((xx + yy) % 2) * 3.0 - 1.5 + (np.vectorize(lambda a, b: h(a, b, seed))(xx, yy) - 0.5) * 6
    small = np.clip(small + weave[..., None], 0, 255)
    return small

def inner_shadow(img, depth=3, strength=0.42):
    """Тень от рамы на холсте: сверху и слева сильнее (свет сверху-слева)."""
    H, W = img.shape[:2]
    out = img.copy()
    for d in range(depth):
        k = strength * (1 - d / depth)
        out[d, :] *= 1 - k
        out[:, d] *= 1 - k * 0.85
        out[H - 1 - d, :] *= 1 - k * 0.35
        out[:, W - 1 - d] *= 1 - k * 0.45
    return out

# ------------------------------------------------------------------ рамы
GOLD = [(64, 40, 14), (146, 102, 38), (222, 178, 88), "bead", (190, 142, 58), (124, 86, 30), (236, 200, 116), (98, 64, 22), (58, 36, 12)]
GOLD_THIN = [(70, 46, 16), (206, 162, 74), (242, 206, 124), (172, 126, 48), (110, 74, 26)]
WALNUT = [(32, 20, 12), (88, 56, 34), (124, 84, 52), "grain", (72, 46, 28), (52, 32, 18), (208, 168, 88), (40, 26, 14)]
WALNUT_THIN = [(36, 22, 12), (112, 74, 46), "grain", (196, 156, 80), (44, 28, 16)]

def frame_color(prof, i, t, side, x, y, seed):
    """Цвет пикселя рамы: полоса i профиля, t — координата вдоль стороны, side — 0 верх, 1 лево, 2 низ, 3 право."""
    c = prof[i]
    if c == "bead":                                                           # бусины: светлая точка через пиксель
        c = (246, 214, 132) if t % 3 == 0 else (200, 152, 64) if t % 3 == 1 else (150, 106, 40)
    elif c == "grain":                                                        # волокна ореха вдоль стороны
        n = math.sin(t * 0.35 + 3 * h(t // 7, i, seed)) * 0.5 + 0.5
        k = 0.82 + 0.22 * n + 0.08 * (h(x, y, seed) - 0.5)
        c = (int(104 * k), int(68 * k), int(42 * k))
    light = (1.18, 1.10, 0.80, 0.90)[side]                                   # свет сверху-слева
    n = 1 + (h(x, y, seed + 1) - 0.5) * 0.08
    return tuple(int(max(0, min(255, v * light * n))) for v in c)

def draw_frame(W, H, prof, seed):
    """Рама на всю текстуру W x H (без прозрачности: ванильная картина рисуется непрозрачной). Углы — на ус."""
    img = np.zeros((H, W, 3), np.float32)
    f = len(prof)
    for y in range(H):
        for x in range(W):
            d = {0: y, 1: x, 2: H - 1 - y, 3: W - 1 - x}
            side = min(d, key=lambda s: (d[s], s))
            i = d[side]
            if i >= f: continue
            t = x if side in (0, 2) else y
            img[y, x] = frame_color(prof, i, t, side, x, y, seed)
    # уголки-розетки (у золота): светлый ромбик на уголке
    if "bead" in prof:
        bi = prof.index("bead")
        for (cx, cy) in ((bi, bi), (W - 1 - bi, bi), (bi, H - 1 - bi), (W - 1 - bi, H - 1 - bi)):
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    if abs(dx) + abs(dy) <= 1 and 0 <= cx + dx < W and 0 <= cy + dy < H:
                        img[cy + dy, cx + dx] = (255, 226, 150) if dx == dy == 0 else (226, 182, 92)
    return img, f

def mat(img, x0, y0, x1, y1, seed):
    """Паспарту: кремовый картон с фактурой и светлым срезом по краю окна."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            n = (h(x, y, seed) - 0.5) * 7 + (h(x // 3, y, seed + 2) - 0.5) * 4
            img[y, x] = (238 + n, 230 + n, 214 + n)
    return img

def compose(spec):
    w, hb = spec["size"]
    W, H = w * PPB, hb * PPB
    prof = {"gold": GOLD, "gold_thin": GOLD_THIN, "walnut": WALNUT, "walnut_thin": WALNUT_THIN}[spec["frame"]]
    img, f = draw_frame(W, H, prof, spec["seed"])
    m = spec.get("mat", 0)
    mb = spec.get("mat_bottom", m)
    ix0, iy0, ix1, iy1 = f + m, f + m, W - f - m, H - f - mb
    if m:
        img = mat(img, f, f, W - f, H - f, spec["seed"])
        for x in range(f, W - f): img[f, x] *= 0.78; img[f + 1, x] *= 0.9                  # тень рамы на паспарту
        for y in range(f, H - f): img[y, f] *= 0.82
        for x in range(ix0 - 1, ix1 + 1):                                                  # срез окна
            img[iy0 - 1, x] = (196, 186, 166); img[iy1, x] = (252, 248, 238)
        for y in range(iy0 - 1, iy1 + 1):
            img[y, ix0 - 1] = (204, 194, 174); img[y, ix1] = (250, 246, 236)
        if spec.get("plate"):                                                              # латунная табличка
            pw, ph = 18, 4
            px0, py0 = (W - pw) // 2, iy1 + (mb - ph) // 2 + 1
            for y in range(py0, py0 + ph):
                for x in range(px0, px0 + pw):
                    edge = y in (py0, py0 + ph - 1) or x in (px0, px0 + pw - 1)
                    img[y, x] = (150, 112, 50) if edge else (214, 176, 96) if (x + y) % 5 else (236, 204, 130)
    art = painterly(load(spec["src"], spec["crop"]), ix1 - ix0, iy1 - iy0, spec["seed"], spec.get("warm", 1.0), spec.get("k", 56))
    img[iy0:iy1, ix0:ix1] = inner_shadow(art, 3 if not m else 2, 0.42 if not m else 0.25)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB")

# ------------------------------------------------------------------ картины
KISS, LIFE, MALC, FULF = "4c554865-image.png", "632b7d67-image.png", "02c193a0-image.png", "58ae1496-image.png"
PAINTINGS = {
    "klimt_kiss": dict(src=KISS, crop=(98, 90, 410, 515), size=(3, 4), frame="gold", seed=11, warm=0.6,
                       ru="Поцелуй", en="The Kiss"),
    "klimt_life": dict(src=LIFE, crop=(212, 136, 782, 893), size=(3, 4), frame="gold_thin", mat=14, mat_bottom=24, plate=True, seed=12,
                       ru="Смерть и жизнь (фрагмент)", en="Death and Life (detail)"),
    "klimt_malcesine": dict(src=MALC, crop=(0, 40, 820, 1142), size=(3, 4), frame="walnut", seed=13,
                            ru="Мальчезине на озере Гарда", en="Malcesine on Lake Garda"),
    "klimt_fulfillment": dict(src=FULF, crop=(8, 8, 1112, 1792), size=(2, 3), frame="gold", seed=14, warm=0.7,
                              ru="Свершение", en="Fulfillment"),
    "klimt_kiss_detail": dict(src=KISS, crop=(210, 98, 338, 226), size=(1, 1), frame="gold_thin", seed=15, warm=0.6, k=40,
                              ru="Поцелуй (фрагмент)", en="The Kiss (detail)"),
    "klimt_mother": dict(src=LIFE, crop=(412, 136, 640, 364), size=(1, 1), frame="walnut_thin", mat=4, seed=16, k=40,
                         ru="Мать и дитя", en="Mother and Child"),
}
AUTHOR = ("Gustav Klimt", "Густав Климт")

os.makedirs(f"{A_}/textures/painting", exist_ok=True)
os.makedirs(f"{D_}/painting_variant", exist_ok=True)
for d in (f"{A_}/textures/painting", f"{D_}/painting_variant"):
    for f_ in os.listdir(d):
        if f_.startswith("klimt_"): os.remove(f"{d}/{f_}")
for name, sp in PAINTINGS.items():
    compose(sp).save(f"{A_}/textures/painting/{name}.png")
    json.dump({"asset_id": f"{MOD}:{name}", "width": sp["size"][0], "height": sp["size"][1]},
              open(f"{D_}/painting_variant/{name}.json", "w"), indent=2)
# в случайный выбор обычной картины
tp = f"{root}/src/main/resources/data/minecraft/tags/painting_variant/placeable.json"
os.makedirs(os.path.dirname(tp), exist_ok=True)
json.dump({"replace": False, "values": [f"{MOD}:{n}" for n in PAINTINGS]}, open(tp, "w"), indent=2)
for lg, idx in (("en_us", 0), ("ru_ru", 1)):
    lp = f"{A_}/lang/{lg}.json"
    d = json.load(open(lp, encoding="utf-8")) if os.path.exists(lp) else {}
    d = {k: v for k, v in d.items() if not k.startswith(f"painting.{MOD}.")}
    for name, sp in PAINTINGS.items():
        d[f"painting.{MOD}.{name}.title"] = sp["en"] if idx == 0 else sp["ru"]
        d[f"painting.{MOD}.{name}.author"] = AUTHOR[idx]
    d["itemGroup.vyveski.paintings"] = "Neon Signs · Paintings" if idx == 0 else "Вывески · Картины"
    json.dump(d, open(lp, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
J = f"{root}/src/main/java/com/vyveski/gen/PaintingList.java"
with open(J, "w") as f:
    f.write("// GENERATED by vyveski/tools/gen_paintings.py — do not edit by hand.\npackage com.vyveski.gen;\n\nimport java.util.List;\n\n")
    f.write("public final class PaintingList {\n    private PaintingList() {}\n\n    /** Картины мода (painting_variant vyveski:<имя>), в порядке вкладки. */\n")
    f.write("    public static final List<String> NAMES = List.of(" + ", ".join(f'"{n}"' for n in PAINTINGS) + ");\n}\n")
print("paintings:", len(PAINTINGS))
