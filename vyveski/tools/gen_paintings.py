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
OAK_THIN = [(122, 88, 54), "oak", "oak", (234, 204, 160), (138, 102, 64)]
BLACK_THIN = [(14, 14, 16), (46, 46, 50), (74, 74, 80), (36, 36, 40), (10, 10, 12)]

def frame_color(prof, i, t, side, x, y, seed):
    """Цвет пикселя рамы: полоса i профиля, t — координата вдоль стороны, side — 0 верх, 1 лево, 2 низ, 3 право."""
    c = prof[i]
    if c == "bead":                                                           # бусины: светлая точка через пиксель
        c = (246, 214, 132) if t % 3 == 0 else (200, 152, 64) if t % 3 == 1 else (150, 106, 40)
    elif c == "grain":                                                        # волокна ореха вдоль стороны
        n = math.sin(t * 0.35 + 3 * h(t // 7, i, seed)) * 0.5 + 0.5
        k = 0.82 + 0.22 * n + 0.08 * (h(x, y, seed) - 0.5)
        c = (int(104 * k), int(68 * k), int(42 * k))
    elif c == "oak":                                                          # светлый дуб
        n = math.sin(t * 0.5 + 4 * h(t // 5, i, seed)) * 0.5 + 0.5
        k = 0.9 + 0.12 * n + 0.06 * (h(x, y, seed) - 0.5)
        c = (int(206 * k), int(166 * k), int(116 * k))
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

def mat(img, x0, y0, x1, y1, seed, col=(238, 230, 214)):
    """Паспарту: картон с фактурой и светлым срезом по краю окна."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            n = (h(x, y, seed) - 0.5) * 7 + (h(x // 3, y, seed + 2) - 0.5) * 4
            img[y, x] = (col[0] + n, col[1] + n, col[2] + n)
    return img

def compose(spec):
    w, hb = spec["size"]
    W, H = w * PPB, hb * PPB
    prof = {"gold": GOLD, "gold_thin": GOLD_THIN, "walnut": WALNUT, "walnut_thin": WALNUT_THIN, "oak": OAK_THIN, "black": BLACK_THIN}[spec["frame"]]
    img, f = draw_frame(W, H, prof, spec["seed"])
    m = spec.get("mat", 0)
    mb = spec.get("mat_bottom", m)
    ix0, iy0, ix1, iy1 = f + m, f + m, W - f - m, H - f - mb
    if m:
        img = mat(img, f, f, W - f, H - f, spec["seed"], spec.get("mat_col", (238, 230, 214)))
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
    if "draw" in spec:
        art = poster(spec["draw"], ix1 - ix0, iy1 - iy0, spec["seed"])
    else:
        art = painterly(load(spec["src"], spec["crop"]), ix1 - ix0, iy1 - iy0, spec["seed"], spec.get("warm", 1.0), spec.get("k", 56))
    img[iy0:iy1, ix0:ix1] = inner_shadow(art, 3 if not m else 2, 0.42 if not m else 0.25)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB")


# ------------------------------------------------------------------ свои картины (рисуются кодом)
SS = 6                                     # сглаживание при рисовании

def poster(draw, w, h_, seed):
    """Своя картина: рисуется в SS раз крупнее, уменьшается, сверху — фактура бумаги/холста."""
    C = np.zeros((h_ * SS, w * SS, 3), np.uint8)
    draw(C, w * SS, h_ * SS)
    small = cv2.resize(C, (w, h_), interpolation=cv2.INTER_AREA).astype(np.float32)
    yy, xx = np.mgrid[0:h_, 0:w]
    grain = (np.vectorize(lambda a, b: h(a, b, seed))(xx, yy) - 0.5) * 7 + ((xx + yy) % 2) * 2 - 1
    return np.clip(small + grain[..., None], 0, 255)

def P(W, H, pts): return np.array([[int(x * W), int(y * H)] for x, y in pts], np.int32)
def bgr(c): return tuple(int(v) for v in c)

def chaikin(pts, it=3):
    for _ in range(it):
        q = []
        for i in range(len(pts)):
            a, b = pts[i], pts[(i + 1) % len(pts)]
            q += [(0.75 * a[0] + 0.25 * b[0], 0.75 * a[1] + 0.25 * b[1]), (0.25 * a[0] + 0.75 * b[0], 0.25 * a[1] + 0.75 * b[1])]
        pts = q
    return pts

def blob(C, W, H, cx, cy, rx, ry, col, seed, wob=0.32, n=7, alpha=1.0, rot=0.0):
    pts = []
    for i in range(n):
        a = rot + i * 2 * math.pi / n
        k = 1 + wob * (h(i, seed, 3) - 0.5) * 2
        pts.append((cx + rx * k * math.cos(a), cy + ry * k * math.sin(a)))
    poly = P(W, H, chaikin(pts))
    if alpha >= 1:
        cv2.fillPoly(C, [poly], bgr(col), cv2.LINE_AA)
    else:
        o = C.copy(); cv2.fillPoly(o, [poly], bgr(col), cv2.LINE_AA)
        C[:] = cv2.addWeighted(o, alpha, C, 1 - alpha, 0)

def d_abstract_warm(C, W, H):
    C[:] = (170, 186, 150)
    blob(C, W, H, 0.22, 0.18, 0.30, 0.22, (96, 110, 148), 1)
    blob(C, W, H, 0.80, 0.30, 0.20, 0.34, (28, 120, 66), 2, rot=0.6)
    blob(C, W, H, 0.45, 0.55, 0.34, 0.30, (244, 150, 66), 3)
    blob(C, W, H, 0.30, 0.86, 0.32, 0.20, (214, 52, 36), 4, alpha=0.92)
    blob(C, W, H, 0.82, 0.86, 0.26, 0.20, (40, 112, 140), 5, alpha=0.9)
    blob(C, W, H, 0.62, 0.42, 0.16, 0.18, (250, 200, 64), 6, alpha=0.8)
    blob(C, W, H, 0.16, 0.48, 0.12, 0.16, (222, 150, 170), 7, alpha=0.85)

def d_abstract_cool(C, W, H):
    C[:] = (222, 206, 180)
    blob(C, W, H, 0.74, 0.16, 0.30, 0.18, (120, 92, 40), 11)
    blob(C, W, H, 0.20, 0.36, 0.22, 0.26, (34, 132, 74), 12)
    blob(C, W, H, 0.62, 0.62, 0.32, 0.30, (236, 70, 40), 13, alpha=0.93)
    blob(C, W, H, 0.28, 0.80, 0.30, 0.20, (30, 104, 124), 14, alpha=0.92)
    blob(C, W, H, 0.55, 0.40, 0.20, 0.13, (252, 196, 70), 15, alpha=0.85)
    blob(C, W, H, 0.84, 0.40, 0.12, 0.16, (226, 140, 168), 16, alpha=0.9)
    blob(C, W, H, 0.12, 0.62, 0.10, 0.08, (150, 214, 222), 17)

def d_mountains(C, W, H):
    for y in range(H):                                                       # закатное небо
        t = y / H
        C[y, :] = (250 - 20 * t, 176 - 70 * t, 92 - 30 * t)
    cv2.circle(C, (int(0.62 * W), int(0.2 * H)), int(0.12 * H), (246, 236, 214), -1, cv2.LINE_AA)
    cv2.circle(C, (int(0.16 * W), int(0.26 * H)), int(0.13 * H), (210, 66, 52), -1, cv2.LINE_AA)
    layers = [((70, 120, 150), [(0, .75), (.14, .38), (.30, .70), (.46, .30), (.62, .68), (.80, .34), (1, .66), (1, 1), (0, 1)]),
              ((40, 72, 104), [(0, .86), (.22, .52), (.40, .84), (.58, .50), (.76, .86), (.92, .58), (1, .7), (1, 1), (0, 1)]),
              ((232, 112, 58), [(.06, 1), (.20, .70), (.34, 1)]),
              ((24, 44, 70), [(0, .95), (.30, .78), (.55, .96), (.82, .76), (1, .92), (1, 1), (0, 1)])]
    for col, pts in layers:
        cv2.fillPoly(C, [P(W, H, pts)], bgr(col), cv2.LINE_AA)
    for r, col in ((0.16, (232, 112, 58)), (0.12, (246, 236, 214)), (0.08, (40, 112, 140))):  # арка-радуга
        cv2.ellipse(C, (int(0.78 * W), int(0.96 * H)), (int(r * W), int(r * W)), 0, 180, 360, bgr(col), int(0.035 * W), cv2.LINE_AA)
    for i in range(5):                                                       # полоски на горе
        y = 0.56 + i * 0.04
        cv2.line(C, (int(0.44 * W), int(y * H)), (int(0.50 * W), int((y - 0.02) * H)), (120, 170, 190), max(1, SS), cv2.LINE_AA)

def d_sun_arch(C, W, H):
    C[:] = (236, 222, 204)
    x0, x1, top, bot = int(.14 * W), int(.86 * W), int(.18 * H), int(.88 * H)
    r = (x1 - x0) // 2
    cv2.rectangle(C, (x0, top + r), (x1, bot), (222, 200, 172), -1)
    cv2.ellipse(C, ((x0 + x1) // 2, top + r), (r, r), 0, 180, 360, (222, 200, 172), -1, cv2.LINE_AA)
    cv2.ellipse(C, ((x0 + x1) // 2 + int(.04 * W), top + r - int(.02 * H)), (r, r), 0, 180, 360, (176, 112, 60), max(1, SS // 2), cv2.LINE_AA)
    sx, sy, sr = int(.62 * W), int(.36 * H), int(.1 * W)
    for k in range(14):
        a = k * 2 * math.pi / 14
        cv2.line(C, (sx, sy), (int(sx + 1.45 * sr * math.cos(a)), int(sy + 1.45 * sr * math.sin(a))), (200, 120, 50), SS, cv2.LINE_AA)
    cv2.circle(C, (sx, sy), sr, (206, 128, 54), -1, cv2.LINE_AA)
    cv2.fillPoly(C, [P(W, H, [(.14, .78), (.32, .66), (.52, .74), (.70, .62), (.86, .70), (.86, .88), (.14, .88)])], (196, 150, 108), cv2.LINE_AA)
    cv2.fillPoly(C, [P(W, H, [(.14, .84), (.40, .76), (.62, .82), (.86, .78), (.86, .88), (.14, .88)])], (150, 84, 50), cv2.LINE_AA)
    g = (58, 72, 52)                                                         # кактус
    cv2.rectangle(C, (int(.30 * W), int(.50 * H)), (int(.36 * W), int(.80 * H)), g, -1)
    cv2.circle(C, (int(.33 * W), int(.50 * H)), int(.03 * W), g, -1, cv2.LINE_AA)
    cv2.rectangle(C, (int(.22 * W), int(.60 * H)), (int(.26 * W), int(.68 * H)), g, -1)
    cv2.rectangle(C, (int(.22 * W), int(.66 * H)), (int(.31 * W), int(.70 * H)), g, -1)
    cv2.circle(C, (int(.24 * W), int(.60 * H)), int(.02 * W), g, -1, cv2.LINE_AA)
    cv2.rectangle(C, (int(.35 * W), int(.56 * H)), (int(.44 * W), int(.60 * H)), g, -1)
    cv2.rectangle(C, (int(.40 * W), int(.50 * H)), (int(.44 * W), int(.58 * H)), g, -1)
    cv2.circle(C, (int(.42 * W), int(.50 * H)), int(.02 * W), g, -1, cv2.LINE_AA)
    cv2.rectangle(C, (0, bot), (W, H), (236, 222, 204), -1)

def _dots(C, W, H, cx, cy, col, n=9, sp=0.035):
    for i in range(n):
        x = cx + (i % 3) * sp; y = cy + (i // 3) * sp * 0.8
        cv2.circle(C, (int(x * W), int(y * H)), max(1, SS // 2 + 1), bgr(col), -1, cv2.LINE_AA)

def _leaf(C, W, H, cx, cy, L, ang, col):
    a = math.radians(ang)
    pts = [(cx, cy), (cx + L * math.cos(a - .5) * .55, cy + L * math.sin(a - .5) * .55 * W / H),
           (cx + L * math.cos(a), cy + L * math.sin(a) * W / H), (cx + L * math.cos(a + .5) * .55, cy + L * math.sin(a + .5) * .55 * W / H)]
    cv2.fillPoly(C, [P(W, H, chaikin(pts, 2))], bgr(col), cv2.LINE_AA)

def d_lemon(C, W, H):
    C[:] = (244, 240, 232)
    cv2.ellipse(C, (int(.50 * W), int(.56 * H)), (int(.30 * W), int(.17 * H)), -18, 0, 360, (246, 216, 52), -1, cv2.LINE_AA)
    cv2.ellipse(C, (int(.42 * W), int(.60 * H)), (int(.18 * W), int(.11 * H)), -18, 0, 360, (232, 192, 40), -1, cv2.LINE_AA)
    cv2.ellipse(C, (int(.54 * W), int(.54 * H)), (int(.31 * W), int(.18 * H)), -10, 20, 330, (180, 40, 40), max(1, SS // 2), cv2.LINE_AA)
    cv2.line(C, (int(.62 * W), int(.40 * H)), (int(.68 * W), int(.30 * H)), (110, 110, 50), SS, cv2.LINE_AA)
    _leaf(C, W, H, .68, .32, .30, -20, (30, 60, 66))
    _leaf(C, W, H, .62, .34, .22, 200, (230, 170, 170))

def d_watermelon(C, W, H):
    C[:] = (244, 240, 232)
    c = (int(.50 * W), int(.46 * H)); r = int(.36 * W)
    cv2.ellipse(C, c, (r, r), 0, 0, 180, (34, 70, 58), -1, cv2.LINE_AA)
    cv2.ellipse(C, c, (int(r * .9), int(r * .9)), 0, 0, 180, (244, 236, 214), -1, cv2.LINE_AA)
    cv2.ellipse(C, c, (int(r * .82), int(r * .82)), 0, 0, 180, (232, 100, 96), -1, cv2.LINE_AA)
    cv2.ellipse(C, (c[0] + int(.04 * W), c[1] + int(.02 * H)), (int(r * .5), int(r * .5)), 0, 0, 180, (220, 40, 40), -1, cv2.LINE_AA)
    for (x, y) in ((.36, .52), (.46, .56), (.56, .55), (.64, .51), (.42, .61), (.52, .62), (.60, .60)):
        cv2.ellipse(C, (int(x * W), int(y * H)), (SS, int(SS * 1.6)), 20, 0, 360, (30, 30, 30), -1, cv2.LINE_AA)

def d_peach(C, W, H):
    C[:] = (244, 240, 232)
    cv2.circle(C, (int(.50 * W), int(.58 * H)), int(.27 * W), (244, 150, 60), -1, cv2.LINE_AA)
    cv2.ellipse(C, (int(.60 * W), int(.56 * H)), (int(.18 * W), int(.13 * H)), 30, 0, 360, (244, 196, 140), -1, cv2.LINE_AA)
    cv2.circle(C, (int(.52 * W), int(.56 * H)), int(.28 * W), (40, 40, 40), max(1, SS // 2), cv2.LINE_AA)
    cv2.line(C, (int(.52 * W), int(.42 * H)), (int(.56 * W), int(.34 * H)), (110, 90, 50), SS, cv2.LINE_AA)
    _leaf(C, W, H, .56, .35, .26, -30, (120, 170, 80))
    _leaf(C, W, H, .56, .36, .20, -150, (226, 164, 160))

def d_pop_cherry(C, W, H):
    tiles = [((60, 200, 200), (236, 40, 90)), ((250, 214, 40), (60, 60, 200)), ((246, 120, 180), (250, 230, 60)), ((120, 90, 220), (250, 120, 40))]
    for k, (bg, fg) in enumerate(tiles):
        x0, y0 = (k % 2) * W // 2, (k // 2) * H // 2
        w2, h2 = W // 2, H // 2
        C[y0:y0 + h2, x0:x0 + w2] = bg
        for yy in range(y0 + SS, y0 + h2, SS * 3):                           # полутоновые точки
            for xx in range(x0 + SS + ((yy // (SS * 3)) % 2) * SS, x0 + w2, SS * 3):
                cv2.circle(C, (xx, yy), max(1, SS // 3), tuple(max(0, v - 30) for v in bg), -1)
        for (cx, cy) in ((.36, .68), (.62, .72)):
            px_, py_ = x0 + int(cx * w2), y0 + int(cy * h2)
            cv2.line(C, (px_, py_), (x0 + int(.55 * w2), y0 + int(.22 * h2)), (30, 30, 30), SS, cv2.LINE_AA)
            cv2.circle(C, (px_, py_), int(.16 * w2), fg, -1, cv2.LINE_AA)
            cv2.circle(C, (px_ - int(.05 * w2), py_ - int(.05 * h2)), int(.04 * w2), (255, 255, 255), -1, cv2.LINE_AA)
            cv2.circle(C, (px_, py_), int(.16 * w2), (20, 20, 20), max(1, SS // 2), cv2.LINE_AA)
        _leaf(C, W, H, (x0 + .55 * w2) / W, (y0 + .22 * h2) / H, .16, -10, (40, 150, 60))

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
    "vangogh_cafe": dict(src="bff1e771-image.png", crop=(0, 0, 1061, 1061), size=(3, 3), frame="gold", seed=21, warm=0.5, k=60,
                         ru="Ночная терраса кафе", en="Café Terrace at Night", author=("Vincent van Gogh", "Винсент ван Гог")),
    "leonardo_mona_lisa": dict(src="475ee16f-image.png", crop=(4, 4, 398, 595), size=(2, 3), frame="walnut", seed=22, warm=0.4, k=60,
                               ru="Мона Лиза", en="Mona Lisa", author=("Leonardo da Vinci", "Леонардо да Винчи")),
    "wood_american_gothic": dict(src="949dcacf-image.png", crop=(20, 0, 410, 517), size=(3, 4), frame="walnut_thin", seed=23, warm=0.5, k=60,
                                 ru="Американская готика", en="American Gothic", author=("Grant Wood", "Грант Вуд")),
    # свои работы в духе современных постеров
    "own_abstract_warm": dict(draw=d_abstract_warm, size=(2, 3), frame="oak", seed=31, ru="Тёплые формы", en="Warm Shapes"),
    "own_abstract_cool": dict(draw=d_abstract_cool, size=(2, 3), frame="oak", seed=32, ru="Летние формы", en="Summer Shapes"),
    "own_mountains": dict(draw=d_mountains, size=(4, 3), frame="black", seed=33, ru="Закат в горах", en="Mountain Sunset"),
    "own_sun_arch": dict(draw=d_sun_arch, size=(2, 3), frame="oak", mat=8, mat_col=(248, 246, 242), seed=34, ru="Пустынное солнце", en="Desert Sun"),
    "own_lemon": dict(draw=d_lemon, size=(1, 1), frame="oak", mat=4, mat_col=(248, 246, 242), seed=35, ru="Лимон", en="Lemon"),
    "own_watermelon": dict(draw=d_watermelon, size=(1, 1), frame="oak", mat=4, mat_col=(248, 246, 242), seed=36, ru="Арбуз", en="Watermelon"),
    "own_peach": dict(draw=d_peach, size=(1, 1), frame="oak", mat=4, mat_col=(248, 246, 242), seed=37, ru="Персик", en="Peach"),
    "own_pop_cherry": dict(draw=d_pop_cherry, size=(2, 2), frame="black", seed=38, ru="Поп-вишни", en="Pop Cherries"),
}
AUTHOR = ("Gustav Klimt", "Густав Климт")
OWN = ("Vyveski", "Вывески")

os.makedirs(f"{A_}/textures/painting", exist_ok=True)
os.makedirs(f"{D_}/painting_variant", exist_ok=True)
for d in (f"{A_}/textures/painting", f"{D_}/painting_variant"):
    for f_ in os.listdir(d):
        if f_.startswith(tuple(n.split("_")[0] + "_" for n in PAINTINGS)): os.remove(f"{d}/{f_}")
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
        d[f"painting.{MOD}.{name}.author"] = sp.get("author", OWN if "draw" in sp else AUTHOR)[idx]
    d["itemGroup.vyveski.paintings"] = "Neon Signs · Paintings" if idx == 0 else "Вывески · Картины"
    json.dump(d, open(lp, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
J = f"{root}/src/main/java/com/vyveski/gen/PaintingList.java"
with open(J, "w") as f:
    f.write("// GENERATED by vyveski/tools/gen_paintings.py — do not edit by hand.\npackage com.vyveski.gen;\n\nimport java.util.List;\n\n")
    f.write("public final class PaintingList {\n    private PaintingList() {}\n\n    /** Картины мода (painting_variant vyveski:<имя>), в порядке вкладки. */\n")
    f.write("    public static final List<String> NAMES = List.of(" + ", ".join(f'"{n}"' for n in PAINTINGS) + ");\n}\n")
print("paintings:", len(PAINTINGS))
