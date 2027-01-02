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
MOD = "neon_and_wood"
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
    if spec["frame"] == "paper":
        art = spec["draw"](W, H)
        for (x, y) in ((3, 3), (W - 4, 3)):                                     # кнопки
            art[y - 1:y + 2, x - 1:x + 2] = (150, 50, 46); art[y - 1, x - 1] = (230, 120, 110)
        art[:, 0] *= 0.86; art[0, :] *= 0.9; art[:, -1] *= 0.8; art[-1, :] *= 0.78        # край листа
        return Image.fromarray(np.clip(art, 0, 255).astype(np.uint8), "RGB")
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
        art = spec["draw"](ix1 - ix0, iy1 - iy0)
    else:
        art = painterly(load(spec["src"], spec["crop"]), ix1 - ix0, iy1 - iy0, spec["seed"], spec.get("warm", 1.0), spec.get("k", 56))
    img[iy0:iy1, ix0:ix1] = inner_shadow(art, 3 if not m else 2, 0.42 if not m else 0.25)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB")



# ------------------------------------------------------------------ свои картины в духе уютных паков
# Рисуются кодом: живые неровные края, мазки кисти, акварельная кромка, приглушённая винтажная палитра,
# затем уменьшаются до 64 px на блок, собираются в свою палитру и получают бумагу/холст и лёгкое старение.
SS = 6

def _smooth_noise(n, seed, amp, oct_=3):
    t = np.linspace(0, 2 * np.pi, n, endpoint=False)
    v = np.zeros(n)
    for o in range(1, oct_ + 1):
        v += np.sin(t * (o * 2 + 1) + h(o, seed, 9) * 6.28) / o
    return v * amp

class Canvas:
    def __init__(self, w, h_, bg, seed, angle=0.6):
        self.W, self.H, self.seed = w * SS, h_ * SS, seed
        self.C = np.empty((self.H, self.W, 3), np.float32); self.C[:] = bg
        rng = np.random.default_rng(seed)
        f = np.zeros((self.H, self.W), np.float32)                          # поле мазков кисти
        L = max(SS * 3, int(0.05 * min(self.W, self.H)))
        for _ in range(int(self.W * self.H / (L * SS * 1.2))):
            x, y = rng.integers(0, self.W), rng.integers(0, self.H)
            a = angle + rng.normal(0, 0.35)
            cv2.line(f, (int(x), int(y)), (int(x + L * math.cos(a)), int(y + L * math.sin(a))), float(rng.uniform(-1, 1)), max(1, SS - 1), cv2.LINE_AA)
        f = cv2.GaussianBlur(f, (0, 0), SS * 0.6)
        self.tex = f / (f.std() + 1e-6)
        yy, xx = np.mgrid[0:self.H, 0:self.W]
        self.diag = (0.5 - (xx / self.W + yy / self.H) / 2).astype(np.float32)  # свет сверху-слева

    def P(self, x, y): return (x * self.W, y * self.H)

    texts = None

    def text(self, t, cx, cy, size, font, col, spacing=0.0, anchor="mm"):
        """Надпись: size — высота заглавной в долях высоты картины. Рисуется отдельно и кладётся после уменьшения,
        поэтому буквы получаются чёткими пикселями, а не мылом."""
        from PIL import ImageDraw, ImageFont
        if self.texts is None: self.texts = []
        probe = ImageFont.truetype(font, 200)
        cap = -probe.getbbox("H", anchor="ls")[1]
        f = ImageFont.truetype(font, max(4, int(200 * size * self.H / cap)))
        im = Image.new("L", (self.W, self.H), 0)
        d = ImageDraw.Draw(im)
        if spacing:
            widths = [d.textlength(ch, font=f) for ch in t]
            sp = spacing * self.W
            total = sum(widths) + sp * (len(t) - 1)
            x = cx * self.W - total / 2
            for ch, wd in zip(t, widths):
                d.text((x, cy * self.H), ch, font=f, fill=255, anchor="lm")
                x += wd + sp
        else:
            d.text((cx * self.W, cy * self.H), t, font=f, fill=255, anchor=anchor)
        self.texts.append((np.asarray(im, np.float32) / 255, col))

    def poly(self, pts, wob=0.002, close=True, seed=0):
        pts = [self.P(x, y) for x, y in pts]
        dense = []
        for i in range(len(pts) if close else len(pts) - 1):
            a, b = pts[i], pts[(i + 1) % len(pts)]
            n = max(2, int(math.hypot(b[0] - a[0], b[1] - a[1]) / SS))
            dense += [(a[0] + (b[0] - a[0]) * k / n, a[1] + (b[1] - a[1]) * k / n) for k in range(n)]
        d = np.array(dense, np.float64)
        if wob:
            nz = _smooth_noise(len(d), self.seed + seed, wob * min(self.W, self.H))
            c = d.mean(axis=0); v = d - c; v /= (np.linalg.norm(v, axis=1, keepdims=True) + 1e-6)
            d = d + v * nz[:, None]
        m = np.zeros((self.H, self.W), np.uint8)
        cv2.fillPoly(m, [np.round(d).astype(np.int32)], 255, cv2.LINE_AA)
        return m.astype(np.float32) / 255

    def ellipse(self, cx, cy, rx, ry, a0=0, a1=360, rot=0, wob=0.0015, seed=0, ring=None):
        n = 72
        ang = np.radians(np.linspace(a0, a1, n))
        r = np.radians(rot)
        pts = []
        for t in ang:
            x, y = rx * math.cos(t), ry * math.sin(t)
            pts.append((cx + x * math.cos(r) - y * math.sin(r) * self.H / self.W, cy + x * math.sin(r) * self.W / self.H + y * math.cos(r)))
        if a1 - a0 < 360: pts.append((cx, cy))
        m = self.poly(pts, wob, seed=seed)
        if ring:
            m = np.clip(m - self.ellipse(cx, cy, rx * ring, ry * ring, a0, a1, rot, wob, seed + 1), 0, 1)
        return m

    def circle(self, cx, cy, r, **kw):                                      # r — доля ширины
        return self.ellipse(cx, cy, r, r * self.W / self.H, **kw)

    def paint(self, m, col, tex=0.07, edge=0.0, shade=0.0, grad=None):
        col = np.array(col, np.float32)
        c = np.ones((self.H, self.W, 1), np.float32) * col
        tex *= 0.12                                                         # чистые заливки: фактура едва заметна
        edge *= 0.45
        c = c * (1 + tex * self.tex[..., None])
        if shade: c = c * (1 + shade * self.diag[..., None])
        if grad is not None:                                                # вертикальный градиент к цвету grad
            t = (np.arange(self.H, dtype=np.float32) / self.H)[:, None, None]
            c = c * (1 - t) + np.array(grad, np.float32) * (1 + tex * self.tex[..., None]) * t
        if edge:                                                            # акварельная кромка: темнее у края
            er = cv2.erode(m, np.ones((SS * 2 + 1, SS * 2 + 1), np.uint8))
            e = cv2.GaussianBlur(np.clip(m - er, 0, 1), (0, 0), SS * 0.6)
            c = c * (1 - edge * e[..., None])
        a = m[..., None]
        self.C = self.C * (1 - a) + c * a

    def line(self, pts, width, col, wob=0.0, alpha=1.0):
        m = np.zeros((self.H, self.W), np.uint8)
        p = np.array([self.P(x, y) for x, y in pts], np.float64)
        if wob: p += _smooth_noise(len(p), self.seed + 5, wob * self.W)[:, None] * 0.5
        cv2.polylines(m, [np.round(p).astype(np.int32)], False, 255, max(1, int(width * SS)), cv2.LINE_AA)
        self.paint(m.astype(np.float32) / 255 * alpha, col, tex=0.04)

    def finish(self, w, h_, seed, k=40, veil=(240, 230, 210)):
        small = cv2.resize(self.C, (w, h_), interpolation=cv2.INTER_AREA)
        small = small * 0.97 + np.array(veil, np.float32) * 0.03               # чуть тёплый тон
        g = small.mean(axis=2, keepdims=True); small = g + (small - g) * 0.96
        Z = np.clip(small, 0, 255).reshape(-1, 3).astype(np.float32)
        cv2.setRNGSeed(seed)
        _, lab, cen = cv2.kmeans(Z, k, None, (cv2.TERM_CRITERIA_EPS + cv2.TERM_CRITERIA_MAX_ITER, 30, 0.5), 3, cv2.KMEANS_PP_CENTERS)
        small = cen[lab.flatten()].reshape(small.shape)
        yy, xx = np.mgrid[0:h_, 0:w]
        grain = (np.vectorize(lambda a, b: h(a, b, seed))(xx, yy) - 0.5) * 2.5
        r2 = ((xx / w - 0.5) ** 2 + (yy / h_ - 0.5) ** 2) * 2
        small = small * (1 - 0.035 * r2[..., None]) + grain[..., None]
        for m, col in (self.texts or []):
            a = cv2.resize(m, (w, h_), interpolation=cv2.INTER_AREA)
            a = np.clip((a - 0.28) / 0.3, 0, 1)[..., None]
            small = small * (1 - a) + np.array(col, np.float32) * a
        return np.clip(small, 0, 255)

# палитра уютных паков: приглушённые, тёплые
CREAM, PAPER, TERRA, RUST, SAND, MUSTARD, SAGE, OLIVE, DUSTY, NAVY, BLUSH, INK = \
    (236, 226, 206), (232, 220, 196), (190, 102, 70), (160, 78, 52), (222, 186, 140), (210, 158, 72), (146, 160, 124), (104, 112, 72), \
    (122, 146, 160), (54, 66, 88), (220, 168, 152), (58, 46, 40)

def o_arches(c):
    c.paint(np.ones((c.H, c.W), np.float32), CREAM, tex=0.05, grad=(226, 212, 188))
    c.paint(c.circle(0.70, 0.22, 0.13), MUSTARD, edge=0.25, shade=0.25)
    for k, col in enumerate((TERRA, SAND, SAGE, DUSTY, CREAM)):
        r = 0.44 - k * 0.085
        c.paint(c.ellipse(0.5, 0.86, r, r * c.W / c.H, 180, 360, seed=k), col, edge=0.2, shade=0.2)
    c.paint(c.poly([(0, 0.86), (1, 0.86), (1, 1), (0, 1)], wob=0), (214, 196, 168), tex=0.06)
    for i in range(7):
        c.paint(c.circle(0.16 + i * 0.045, 0.13, 0.008, wob=0), RUST)

def o_shapes(c):
    c.paint(np.ones((c.H, c.W), np.float32), (234, 222, 200), tex=0.05)
    c.paint(c.ellipse(0.0, 1.0, 0.62, 0.40, 270, 360, seed=1), TERRA, edge=0.22, shade=0.2)
    c.paint(c.poly([(0.55, 0.10), (0.95, 0.10), (0.95, 0.52), (0.55, 0.52)], wob=0.004, seed=2), DUSTY, edge=0.18, shade=0.2)
    c.paint(c.ellipse(0.75, 0.52, 0.20, 0.12, 180, 360, seed=3), NAVY, edge=0.2)
    c.paint(c.circle(0.30, 0.30, 0.17, seed=4), MUSTARD, edge=0.25, shade=0.3)
    c.paint(c.ellipse(0.72, 0.76, 0.09, 0.20, rot=28, seed=5), SAGE, edge=0.25, shade=0.25)
    c.line([(0.72 - 0.06, 0.62), (0.72 + 0.06, 0.90)], 0.5, OLIVE)
    c.paint(c.circle(0.24, 0.62, 0.05, seed=6), INK, edge=0.1)
    for i in range(9):
        c.paint(c.circle(0.10 + i * 0.04, 0.08, 0.007, wob=0), RUST)

def o_mountains(c):
    c.paint(np.ones((c.H, c.W), np.float32), (240, 196, 160), tex=0.05, grad=(214, 160, 150))
    c.paint(c.circle(0.66, 0.30, 0.09), (246, 226, 190), edge=0.08)
    layers = [((150, 150, 168), [0.50, 0.40, 0.47, 0.32, 0.44, 0.36, 0.48]),
              ((112, 126, 146), [0.60, 0.52, 0.42, 0.55, 0.48, 0.58, 0.50]),
              ((80, 98, 116), [0.70, 0.60, 0.68, 0.56, 0.66, 0.62, 0.72]),
              ((52, 66, 80), [0.82, 0.74, 0.80, 0.70, 0.78, 0.72, 0.80])]
    for k, (col, ys) in enumerate(layers):
        n = len(ys)
        pts = [(i / (n - 1), ys[i] + (0.04 if i % 2 else 0)) for i in range(n)]
        c.paint(c.poly([(0, 1)] + pts + [(1, 1)], wob=0.004, seed=k), col, tex=0.09, shade=0.15)
    for (x, y) in ((0.22, 0.20), (0.27, 0.17), (0.31, 0.22)):
        c.line([(x - 0.012, y - 0.01), (x, y), (x + 0.012, y - 0.01)], 0.35, INK)

def _leaf(c, x, y, L, ang, col, seed):
    a = math.radians(ang)
    ex, ey = x + L * math.cos(a), y + L * math.sin(a) * c.W / c.H
    nx, ny = -math.sin(a) * L * 0.28, math.cos(a) * L * 0.28 * c.W / c.H
    mx, my = (x + ex) / 2, (y + ey) / 2
    c.paint(c.poly([(x, y), (mx + nx, my + ny), (ex, ey), (mx - nx, my - ny)], wob=0.003, seed=seed), col, edge=0.35, shade=0.2)
    c.line([(x, y), (ex, ey)], 0.25, (np.array(col) * 0.7).tolist())

def _fruit(c, x, y, r, col, seed, hl=(255, 240, 200)):
    c.paint(c.circle(x, y, r, seed=seed), col, edge=0.3, shade=0.45)
    c.paint(c.circle(x - r * 0.35, y - r * 0.35 * c.W / c.H, r * 0.22, seed=seed + 1) * 0.5, hl, tex=0.02)

def o_botanical(kind):
    def d(c):
        c.paint(np.ones((c.H, c.W), np.float32), PAPER, tex=0.04, grad=(224, 208, 180))
        br = (110, 82, 60)
        c.line([(0.50, 0.08), (0.48, 0.30), (0.52, 0.55), (0.50, 0.78)], 0.6, br, wob=0.002)
        if kind == "lemon":
            for k, (y, side) in enumerate(((0.12, 1), (0.20, -1), (0.30, 1), (0.40, -1), (0.56, 1), (0.66, -1))):
                _leaf(c, 0.50, y, 0.40, -32 if side > 0 else 212, (92, 128, 84) if k % 2 else (112, 146, 96), k)
            _fruit(c, 0.33, 0.48, 0.22, (240, 204, 80), 20)
            _fruit(c, 0.66, 0.70, 0.20, (236, 196, 72), 21)
        elif kind == "peach":
            for k, (y, side) in enumerate(((0.12, 1), (0.22, -1), (0.32, 1), (0.66, -1))):
                _leaf(c, 0.50, y, 0.40, -28 if side > 0 else 208, (104, 136, 86) if k % 2 else (124, 152, 96), k)
            _fruit(c, 0.34, 0.48, 0.24, (240, 162, 112), 22, (255, 222, 184))
            c.paint(c.circle(0.40, 0.46, 0.12, seed=24) * 0.45, (220, 104, 92), tex=0.02)
            _fruit(c, 0.66, 0.68, 0.21, (236, 170, 104), 23, (255, 222, 184))
        else:                                                                # олива
            for k in range(9):
                y = 0.10 + k * 0.075; side = 1 if k % 2 else -1
                _leaf(c, 0.50, y, 0.36, -38 if side > 0 else 218, (124, 140, 100) if k % 2 else (146, 158, 114), k)
            for (x, y) in ((0.36, 0.34), (0.64, 0.48), (0.38, 0.60), (0.62, 0.22)):
                c.paint(c.ellipse(x, y, 0.08, 0.045, rot=60, seed=int(x * 100)), (88, 98, 64), edge=0.3, shade=0.5)
        c.line([(0.30, 0.90), (0.70, 0.90)], 0.35, (150, 132, 110))              # подпись-штрих, как в гравюре
        c.line([(0.38, 0.93), (0.62, 0.93)], 0.25, (170, 152, 130))
    return d

def o_still_life(c):
    c.paint(np.ones((c.H, c.W), np.float32), (92, 76, 62), tex=0.1, grad=(60, 48, 40))
    c.paint(c.poly([(0, 0.70), (1, 0.66), (1, 1), (0, 1)], wob=0.002), (132, 98, 70), tex=0.1, shade=0.2)
    c.paint(c.poly([(0, 0.70), (1, 0.66), (1, 0.69), (0, 0.73)], wob=0.001), (160, 124, 92), tex=0.05)
    jug = [(0.30, 0.68), (0.25, 0.52), (0.30, 0.38), (0.36, 0.30), (0.34, 0.22), (0.50, 0.22), (0.48, 0.30), (0.55, 0.40), (0.58, 0.54), (0.52, 0.68)]
    c.paint(c.poly(jug, wob=0.003), (196, 170, 128), edge=0.25, shade=0.6)
    c.paint(c.ellipse(0.62, 0.40, 0.05, 0.08, wob=0.0, ring=0.55), (176, 150, 110), shade=0.3)
    c.paint(c.poly([(0.28, 0.50), (0.56, 0.50), (0.56, 0.54), (0.28, 0.54)], wob=0.002), (112, 130, 150), tex=0.05)
    _fruit(c, 0.70, 0.62, 0.08, (180, 160, 70), 31)
    _fruit(c, 0.80, 0.64, 0.07, (196, 110, 70), 32)
    _fruit(c, 0.18, 0.66, 0.06, (200, 150, 80), 33)

def o_sea(c):
    c.paint(np.ones((c.H, c.W), np.float32), (226, 214, 196), tex=0.05, grad=(206, 200, 190))
    c.paint(c.circle(0.28, 0.32, 0.07), (238, 200, 150), edge=0.1)
    c.paint(c.poly([(0, 0.55), (1, 0.55), (1, 1), (0, 1)], wob=0), (120, 150, 160), tex=0.1, grad=(84, 112, 128))
    for k in range(6):
        y = 0.6 + k * 0.065
        c.line([(0.05 + 0.1 * (k % 2), y), (0.35 + 0.1 * (k % 3), y)], 0.3, (186, 204, 206), alpha=0.6)
    c.line([(0.22, 0.58), (0.34, 0.58)], 0.6, (238, 210, 160), alpha=0.7)
    c.paint(c.poly([(0.58, 0.52), (0.80, 0.52), (0.76, 0.57), (0.62, 0.57)], wob=0.001), RUST, shade=0.2)
    c.paint(c.poly([(0.69, 0.20), (0.69, 0.50), (0.56, 0.50)], wob=0.001), (240, 232, 214), edge=0.15, shade=0.3)
    c.paint(c.poly([(0.705, 0.26), (0.705, 0.50), (0.79, 0.50)], wob=0.001), (226, 214, 192), edge=0.15, shade=0.3)
    c.line([(0.70, 0.18), (0.70, 0.53)], 0.35, INK)

def o_cherries(c):
    c.paint(np.ones((c.H, c.W), np.float32), (238, 228, 210), tex=0.04)
    n = 8
    for i in range(n):                                                       # клетка, как скатерть
        a = c.poly([(i / n, 0), ((i + 0.5) / n, 0), ((i + 0.5) / n, 1), (i / n, 1)], wob=0)
        b = c.poly([(0, i / n), (1, i / n), (1, (i + 0.5) / n), (0, (i + 0.5) / n)], wob=0)
        c.paint(a * 0.22, (200, 120, 110), tex=0.03); c.paint(b * 0.22, (200, 120, 110), tex=0.03)
    c.line([(0.38, 0.64), (0.52, 0.26), (0.62, 0.62)], 0.5, (96, 86, 50), wob=0.001)
    _leaf(c, 0.52, 0.26, 0.22, -20, (108, 130, 78), 3)
    _fruit(c, 0.38, 0.68, 0.13, (176, 44, 52), 41)
    _fruit(c, 0.62, 0.66, 0.13, (186, 52, 58), 42)

def own(draw, seed, angle=0.6, k=40):
    def f(w, h_):
        c = Canvas(w, h_, CREAM, seed, angle)
        draw(c)
        return c.finish(w, h_, seed, k)
    return f


# ------------------------------------------------------------------ постеры и афиши (названия выдуманные)
FD = "/usr/share/fonts/truetype/google-fonts/ofl"
ANTON, ARCHIVO, SERIF_B, SERIF_I, SLAB = f"{FD}/anton/Anton-Regular.ttf", f"{FD}/archivoblack/ArchivoBlack-Regular.ttf", \
    f"{FD}/crimsontext/CrimsonText-Bold.ttf", f"{FD}/crimsontext/CrimsonText-Italic.ttf", f"{FD}/cardo/Cardo-Bold.ttf"

def full(c, col, grad=None): c.paint(np.ones((c.H, c.W), np.float32), col, tex=0.04, grad=grad)

def p_jazz(c):
    full(c, (40, 52, 78), (28, 36, 56))
    c.paint(c.circle(0.5, 0.40, 0.30), (214, 158, 72), edge=0.1)
    c.paint(c.circle(0.5, 0.40, 0.24, wob=0), (30, 28, 32), shade=0.4)                    # пластинка
    for r in (0.21, 0.18, 0.15, 0.12):
        c.paint(c.circle(0.5, 0.40, r, wob=0, ring=0.97), (54, 52, 58))
    c.paint(c.circle(0.5, 0.40, 0.08, wob=0), (196, 70, 60))
    c.paint(c.circle(0.5, 0.40, 0.012, wob=0), (238, 226, 200))
    c.paint(c.ellipse(0.42, 0.30, 0.10, 0.03, 200, 250, wob=0, ring=0.8), (120, 118, 130))
    c.text("JAZZ", 0.5, 0.76, 0.12, ANTON, (240, 226, 196), spacing=0.02)
    c.text("NIGHT", 0.5, 0.86, 0.045, ARCHIVO, (214, 158, 72), spacing=0.03)
    c.text("Cafe Lumiere 21:00", 0.5, 0.93, 0.028, SERIF_B, (200, 190, 170))

def p_circus(c):
    full(c, (238, 226, 204))
    for i in range(9):
        x0, x1 = i / 9, (i + 1) / 9
        if i % 2 == 0: c.paint(c.poly([(0.5, 0.10), (x0, 0.46), (x1, 0.46)], wob=0), (196, 70, 60))
    c.paint(c.poly([(0, 0.46), (1, 0.46), (1, 0.50), (0, 0.50)], wob=0), (214, 168, 70))
    c.line([(0.5, 0.10), (0.5, 0.04)], 0.6, (80, 60, 50)); c.paint(c.poly([(0.5, 0.04), (0.6, 0.06), (0.5, 0.08)], wob=0), (196, 70, 60))
    c.text("CIRCUS", 0.5, 0.62, 0.09, ANTON, (196, 70, 60), spacing=0.015)
    c.text("ROYAL", 0.5, 0.74, 0.06, ARCHIVO, (54, 66, 88), spacing=0.04)
    for x in (0.18, 0.82): c.text("*", x, 0.74, 0.06, ARCHIVO, (214, 168, 70))
    c.text("every evening", 0.5, 0.86, 0.035, SERIF_I, (90, 70, 60))

def p_seaside(c):
    full(c, (240, 214, 170), (236, 190, 150))
    c.paint(c.circle(0.5, 0.36, 0.20), (240, 168, 96), edge=0.08)
    c.paint(c.poly([(0, 0.46), (1, 0.46), (1, 1), (0, 1)], wob=0), (88, 140, 156), grad=(56, 96, 120))
    for k in range(5): c.line([(0.2 + 0.05 * k, 0.50 + k * 0.035), (0.8 - 0.05 * k, 0.50 + k * 0.035)], 0.35, (236, 190, 130), alpha=0.7)
    c.paint(c.poly([(0.20, 0.52), (0.34, 0.52), (0.31, 0.55), (0.23, 0.55)], wob=0), (180, 80, 60))
    c.paint(c.poly([(0.27, 0.36), (0.27, 0.515), (0.20, 0.515)], wob=0), (246, 238, 220))
    c.text("LUNA BAY", 0.5, 0.74, 0.08, ANTON, (246, 232, 200), spacing=0.012)
    c.text("SUMMER EXPRESS", 0.5, 0.84, 0.032, ARCHIVO, (240, 200, 140), spacing=0.012)
    c.text("by sea and rail", 0.5, 0.91, 0.03, SERIF_I, (220, 226, 220))

def p_cinema(c):
    full(c, (30, 30, 44), (20, 20, 30))
    for (x, y) in ((0.15, 0.10), (0.80, 0.16), (0.30, 0.30), (0.88, 0.40), (0.10, 0.44), (0.66, 0.08)):
        c.paint(c.circle(x, y, 0.008, wob=0), (240, 230, 200))
    c.paint(c.circle(0.62, 0.30, 0.17), (232, 222, 196), edge=0.1, shade=0.3)
    for (x, y, r) in ((0.58, 0.26, 0.03), (0.68, 0.34, 0.02), (0.62, 0.38, 0.015)):
        c.paint(c.circle(x, y, r), (206, 196, 172))
    rk = [(0.30, 0.62), (0.36, 0.42), (0.42, 0.62)]
    c.paint(c.poly(rk, wob=0), (200, 80, 64))
    c.paint(c.poly([(0.33, 0.62), (0.39, 0.62), (0.36, 0.70)], wob=0), (240, 170, 70))
    c.paint(c.circle(0.36, 0.52, 0.02, wob=0), (150, 196, 210))
    c.text("THE MOON", 0.5, 0.78, 0.07, ANTON, (240, 200, 90), spacing=0.012)
    c.text("PILOT", 0.5, 0.87, 0.05, ARCHIVO, (240, 226, 196), spacing=0.05)
    c.text("now showing", 0.5, 0.94, 0.028, SERIF_I, (180, 176, 170))

def p_opera(c):
    full(c, (120, 34, 44), (86, 22, 34))
    c.paint(c.poly([(0.06, 0.04), (0.94, 0.04), (0.94, 0.96), (0.06, 0.96)], wob=0) - c.poly([(0.08, 0.05), (0.92, 0.05), (0.92, 0.95), (0.08, 0.95)], wob=0), (214, 168, 90))
    for k, (dx, dy, r) in enumerate(((0, 0, 0.12), (-0.06, 0.03, 0.08), (0.06, 0.03, 0.08), (0, -0.04, 0.07))):
        c.paint(c.circle(0.5 + dx, 0.32 + dy, r, seed=k), (206, 70, 78) if k else (176, 44, 56), edge=0.2, shade=0.3)
    c.line([(0.5, 0.42), (0.5, 0.62)], 0.6, (80, 110, 60))
    _leaf(c, 0.5, 0.52, 0.16, -20, (96, 130, 70), 7); _leaf(c, 0.5, 0.56, 0.14, 200, (96, 130, 70), 8)
    c.text("LA ROSA", 0.5, 0.72, 0.075, SERIF_B, (240, 214, 160), spacing=0.02)
    c.text("opera in three acts", 0.5, 0.81, 0.03, SERIF_I, (230, 200, 180))
    c.text("TEATRO AURORA", 0.5, 0.89, 0.03, ARCHIVO, (214, 168, 90), spacing=0.01)

def p_expo(c):
    full(c, (236, 222, 196))
    for k in range(12):                                                      # лучи ар-деко
        a0, a1 = 180 + k * 15, 180 + k * 15 + 7.5
        c.paint(c.ellipse(0.5, 0.56, 0.9, 0.9 * c.W / c.H, a0, a1, wob=0), (226, 196, 130))
    c.paint(c.circle(0.5, 0.56, 0.22, wob=0), (54, 76, 96))
    c.paint(c.circle(0.5, 0.56, 0.16, wob=0), (214, 168, 80))
    c.paint(c.poly([(0, 0.56), (1, 0.56), (1, 1), (0, 1)], wob=0), (54, 76, 96))
    c.text("GRAND", 0.5, 0.14, 0.05, ARCHIVO, (54, 76, 96), spacing=0.05)
    c.text("EXPO", 0.5, 0.26, 0.085, ANTON, (176, 74, 56), spacing=0.03)
    c.text("1925", 0.5, 0.72, 0.075, ANTON, (236, 210, 150), spacing=0.03)
    c.text("arts - crafts - design", 0.5, 0.84, 0.03, SERIF_I, (220, 214, 200))

def p_market(c):
    full(c, (238, 228, 206))
    c.paint(c.poly([(0.06, 0.06), (0.94, 0.06), (0.94, 0.94), (0.06, 0.94)], wob=0) - c.poly([(0.08, 0.08), (0.92, 0.08), (0.92, 0.92), (0.08, 0.92)], wob=0), (90, 70, 56))
    c.text("FLEA", 0.5, 0.24, 0.13, ANTON, (60, 48, 42), spacing=0.02)
    c.text("MARKET", 0.5, 0.42, 0.1, ANTON, (176, 74, 56), spacing=0.02)
    c.text("Saturdays", 0.5, 0.58, 0.06, SERIF_I, (60, 48, 42))
    c.text("9:00 - 15:00", 0.5, 0.70, 0.06, SERIF_B, (60, 48, 42))
    c.text("old books - lamps - records", 0.5, 0.83, 0.035, SERIF_I, (110, 90, 74))

def p_bakery(c):
    full(c, (240, 230, 208))
    c.paint(c.ellipse(0.5, 0.40, 0.34, 0.11, rot=-8), (206, 150, 84), edge=0.2, shade=0.5)
    for k in range(3): c.line([(0.36 + k * 0.12, 0.36), (0.42 + k * 0.12, 0.43)], 0.6, (240, 210, 150))
    c.text("FRESH", 0.5, 0.64, 0.07, ANTON, (130, 74, 46), spacing=0.02)
    c.text("BREAD", 0.5, 0.76, 0.07, ANTON, (130, 74, 46), spacing=0.02)
    c.text("daily", 0.5, 0.87, 0.045, SERIF_I, (150, 110, 80))

def p_lost_cat(c):
    full(c, (240, 232, 214))
    c.text("LOST", 0.5, 0.11, 0.075, ANTON, (60, 48, 42), spacing=0.03)
    c.text("CAT", 0.5, 0.21, 0.075, ANTON, (176, 74, 56), spacing=0.03)
    c.paint(c.poly([(0.22, 0.30), (0.78, 0.30), (0.78, 0.66), (0.22, 0.66)], wob=0), (222, 210, 190))
    head = [(0.32, 0.50), (0.34, 0.36), (0.42, 0.44), (0.58, 0.44), (0.66, 0.36), (0.68, 0.50), (0.64, 0.60), (0.50, 0.63), (0.36, 0.60)]
    c.paint(c.poly(head, wob=0.002), (226, 150, 84), edge=0.15, shade=0.3)
    for x in (0.44, 0.56): c.paint(c.circle(x, 0.51, 0.018, wob=0), (40, 34, 30))
    c.paint(c.poly([(0.48, 0.55), (0.52, 0.55), (0.50, 0.57)], wob=0), (200, 100, 100))
    c.text("ginger, very fluffy", 0.5, 0.74, 0.035, SERIF_I, (80, 66, 56))
    c.text("reward: fish", 0.5, 0.83, 0.04, SERIF_B, (176, 74, 56))
    for k in range(6): c.line([(0.10 + k * 0.14, 0.92), (0.10 + k * 0.14, 0.99)], 0.3, (150, 136, 116))

def p_coffee(c):
    full(c, (64, 44, 36), (46, 32, 26))
    c.paint(c.ellipse(0.5, 0.52, 0.22, 0.05, wob=0), (230, 220, 200))
    c.paint(c.poly([(0.32, 0.30), (0.68, 0.30), (0.64, 0.50), (0.36, 0.50)], wob=0), (232, 222, 204), shade=0.3)
    c.paint(c.ellipse(0.69, 0.38, 0.05, 0.05, ring=0.5, wob=0), (232, 222, 204))
    c.paint(c.ellipse(0.5, 0.30, 0.18, 0.025, wob=0), (120, 74, 50))
    for x in (0.44, 0.52): c.line([(x, 0.24), (x + 0.02, 0.18), (x, 0.12)], 0.4, (200, 186, 170), alpha=0.8)
    c.text("COFFEE", 0.5, 0.70, 0.1, ANTON, (230, 196, 130), spacing=0.02)
    c.text("hot & fresh", 0.5, 0.84, 0.05, SERIF_I, (220, 206, 186))

# ------------------------------------------------------------------ картины
RAPHAEL, MICHELANGELO, CRETAN = ("Raphael", "Рафаэль"), ("Michelangelo", "Микеланджело"), ("Cretan school", "Критская школа")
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
    "vangogh_starry_night": dict(src="starry.jpg", crop=(0, 0, 1280, 1014), size=(4, 3), frame="gold", seed=41, warm=0.4, k=60,
                                 ru="Звёздная ночь", en="The Starry Night", author=("Vincent van Gogh", "Винсент ван Гог")),
    "munch_scream": dict(src="scream.jpg", crop=(0, 0, 1168, 1528), size=(3, 4), frame="walnut", seed=42, warm=0.4, k=60,
                         ru="Крик", en="The Scream", author=("Edvard Munch", "Эдвард Мунк")),
    "turner_shipwreck": dict(src="shipwreck.jpg", crop=(0, 0, 960, 662), size=(3, 2), frame="gold", seed=43, warm=0.5, k=60,
                             ru="Кораблекрушение «Минотавра»", en="The Wreck of the Minotaur", author=("J. M. W. Turner", "Уильям Тёрнер")),
    "hokusai_great_wave": dict(src="wave2.jpg", crop=(0, 0, 928, 514), size=(4, 2), frame="walnut_thin", mat=6, seed=44, warm=0.3, k=56,
                               ru="Большая волна в Канагаве", en="The Great Wave off Kanagawa", author=("Katsushika Hokusai", "Кацусика Хокусай")),
    "monet_water_lilies": dict(src="lilies.jpg", crop=(0, 0, 1600, 1052), size=(3, 2), frame="gold_thin", seed=45, warm=0.4, k=60,
                               ru="Кувшинки", en="Water Lilies", author=("Claude Monet", "Клод Моне")),
    "hoitsu_cherry_blossom": dict(src="hoitsu.jpg", crop=(0, 0, 750, 343), size=(4, 2), frame="walnut_thin", seed=46, warm=0.3, k=48,
                                  ru="Цветущая вишня", en="Cherry Blossoms", author=("Sakai Hōitsu", "Сакаи Хоицу")),
    "matisse_woman_hat": dict(src="matisse.jpg", crop=(0, 0, 591, 800), size=(2, 3), frame="walnut", seed=47, warm=0.4, k=60,
                              ru="Женщина в шляпе", en="Woman with a Hat", author=("Henri Matisse", "Анри Матисс")),
    "kandinsky_composition_vii": dict(src="kandinsky.jpg", crop=(0, 0, 1071, 712), size=(3, 2), frame="gold_thin", seed=48, warm=0.4, k=64,
                                      ru="Композиция VII", en="Composition VII", author=("Wassily Kandinsky", "Василий Кандинский")),
    "mondrian_tableau": dict(src="mondrian.jpg", crop=(0, 0, 902, 825), size=(2, 2), frame="walnut_thin", mat=5, seed=49, warm=0.4, k=48,
                             ru="Картина № II", en="Tableau No. 2", author=("Piet Mondrian", "Пит Мондриан")),
    "leger_contrast": dict(src="leger.jpg", crop=(0, 0, 984, 1242), size=(2, 3), frame="gold_thin", seed=50, warm=0.4, k=60,
                           ru="Контраст форм", en="Contrast of Forms", author=("Fernand Léger", "Фернан Леже")),
    "picabia_udnie": dict(src="udnie.jpg", crop=(0, 0, 1259, 1260), size=(2, 2), frame="walnut", seed=51, warm=0.4, k=60,
                          ru="Удни", en="Udnie", author=("Francis Picabia", "Франсис Пикабиа")),
    "delaunay_portrait": dict(src="delaunay.jpg", crop=(0, 0, 884, 1181), size=(2, 3), frame="walnut_thin", mat=6, seed=52, warm=0.4, k=60,
                              ru="Портрет Жана Метценже", en="Portrait of Jean Metzinger", author=("Robert Delaunay", "Робер Делоне")),
    # святые — религиозная живопись старых мастеров (общественное достояние)
    "sacred_sistine_madonna": dict(src="sistine.png", crop=(0, 0, 1200, 1645), size=(3, 4), frame="gold", seed=81, warm=0.5, k=64,
                                   ru="Сикстинская мадонна", en="The Sistine Madonna", author=RAPHAEL),
    "sacred_madonna_child": dict(src="sistine.png", crop=(330, 110, 860, 900), size=(2, 3), frame="walnut", seed=82, warm=0.5, k=60,
                                 ru="Мадонна с Младенцем", en="Madonna and Child", author=RAPHAEL),
    "sacred_cherubs": dict(src="sistine.png", crop=(330, 1360, 920, 1645), size=(2, 1), frame="gold_thin", seed=83, warm=0.5, k=48,
                           ru="Ангелы", en="Cherubs", author=RAPHAEL),
    "sacred_madonna_face": dict(src="sistine.png", crop=(440, 130, 720, 410), size=(1, 1), frame="gold_thin", seed=84, warm=0.5, k=40,
                                ru="Лик Мадонны", en="Face of the Madonna", author=RAPHAEL),
    "sacred_creation_of_adam": dict(src="adam.png", crop=(0, 0, 783, 391), size=(4, 2), frame="gold", seed=85, warm=0.5, k=60,
                                    ru="Сотворение Адама", en="The Creation of Adam", author=MICHELANGELO),
    "sacred_hands": dict(src="adam.png", crop=(230, 110, 550, 270), size=(2, 1), frame="walnut_thin", seed=86, warm=0.5, k=48,
                         ru="Сотворение Адама (руки)", en="The Creation of Adam (hands)", author=MICHELANGELO),
    "sacred_perpetual_help": dict(src="perpetual.png", crop=(34, 38, 454, 566), size=(3, 4), frame="gold", seed=87, warm=0.4, k=60,
                                  ru="Богоматерь Неустанной Помощи", en="Our Mother of Perpetual Help", author=CRETAN),
    "sacred_perpetual_face": dict(src="perpetual.png", crop=(150, 95, 330, 275), size=(1, 1), frame="gold_thin", seed=88, warm=0.4, k=40,
                                  ru="Богоматерь (фрагмент)", en="Our Lady (detail)", author=CRETAN),
    # 2×1 — длинные над диваном, кроватью, дверью
    "sacred_god_angels": dict(src="adam.png", crop=(300, 0, 783, 242), size=(2, 1), frame="gold", seed=89, warm=0.5, k=48,
                              ru="Бог-Отец с ангелами", en="God with Angels", author=MICHELANGELO),
    "sacred_sistine_curtain": dict(src="sistine.png", crop=(0, 0, 1200, 600), size=(2, 1), frame="walnut", seed=90, warm=0.5, k=48,
                                   ru="Сикстинская мадонна (занавес)", en="The Sistine Madonna (curtain)", author=RAPHAEL),
    "sacred_perpetual_angels": dict(src="perpetual.png", crop=(34, 38, 454, 248), size=(2, 1), frame="gold_thin", seed=91, warm=0.4, k=48,
                                    ru="Ангелы Страстей", en="Angels of the Passion", author=CRETAN),
    "vangogh_starry_village": dict(src="starry.jpg", crop=(0, 300, 1280, 940), size=(2, 1), frame="gold_thin", seed=92, warm=0.4, k=52,
                                   ru="Звёздная ночь (деревня)", en="The Starry Night (village)", author=("Vincent van Gogh", "Винсент ван Гог")),
    "monet_lilies_strip": dict(src="lilies.jpg", crop=(0, 226, 1600, 826), size=(2, 1), frame="walnut_thin", seed=93, warm=0.4, k=52,
                               ru="Кувшинки (пруд)", en="Water Lilies (pond)", author=("Claude Monet", "Клод Моне")),
    "turner_storm": dict(src="shipwreck.jpg", crop=(0, 150, 960, 630), size=(2, 1), frame="walnut", seed=94, warm=0.5, k=52,
                         ru="Шторм", en="The Storm", author=("J. M. W. Turner", "Уильям Тёрнер")),
    "kandinsky_strip": dict(src="kandinsky.jpg", crop=(0, 100, 1071, 636), size=(2, 1), frame="black", seed=95, warm=0.4, k=52,
                            ru="Композиция VII (фрагмент)", en="Composition VII (detail)", author=("Wassily Kandinsky", "Василий Кандинский")),
    "klimt_garda_shore": dict(src=MALC, crop=(0, 560, 820, 970), size=(2, 1), frame="oak", seed=96, k=52,
                              ru="Берег озера Гарда", en="Shore of Lake Garda"),
    # 1×2 — узкие высокие, между окнами и в простенках
    "sacred_madonna_tall": dict(src="sistine.png", crop=(330, 80, 870, 1160), size=(1, 2), frame="gold", seed=97, warm=0.5, k=48,
                                ru="Мадонна в облаках", en="Madonna in the Clouds", author=RAPHAEL),
    "sacred_saint_barbara": dict(src="sistine.png", crop=(780, 560, 1200, 1400), size=(1, 2), frame="walnut", seed=98, warm=0.5, k=48,
                                 ru="Святая Варвара", en="Saint Barbara", author=RAPHAEL),
    "sacred_saint_sixtus": dict(src="sistine.png", crop=(0, 490, 480, 1450), size=(1, 2), frame="walnut", seed=99, warm=0.5, k=48,
                                ru="Святой Сикст", en="Saint Sixtus", author=RAPHAEL),
    "sacred_christ_child": dict(src="perpetual.png", crop=(240, 150, 450, 566), size=(1, 2), frame="gold_thin", seed=100, warm=0.4, k=48,
                                ru="Младенец Христос", en="The Christ Child", author=CRETAN),
    "vangogh_cypress": dict(src="starry.jpg", crop=(100, 0, 560, 920), size=(1, 2), frame="gold_thin", seed=101, warm=0.4, k=48,
                            ru="Кипарис под звёздами", en="Cypress under the Stars", author=("Vincent van Gogh", "Винсент ван Гог")),
    "munch_scream_tall": dict(src="scream.jpg", crop=(330, 228, 980, 1528), size=(1, 2), frame="walnut_thin", seed=102, warm=0.4, k=48,
                              ru="Крик (мост)", en="The Scream (bridge)", author=("Edvard Munch", "Эдвард Мунк")),
    "leonardo_mona_lisa_tall": dict(src="475ee16f-image.png", crop=(52, 4, 352, 595), size=(1, 2), frame="walnut", seed=103, warm=0.4, k=48,
                                    ru="Мона Лиза (узкая)", en="Mona Lisa (narrow)", author=("Leonardo da Vinci", "Леонардо да Винчи")),
    "klimt_kiss_tall": dict(src=KISS, crop=(160, 90, 370, 510), size=(1, 2), frame="gold", seed=104, warm=0.6, k=48,
                            ru="Поцелуй (влюблённые)", en="The Kiss (lovers)"),
    # свои — в духе уютных паков
    "own_arches": dict(draw=own(o_arches, 61), size=(2, 3), frame="oak", mat=7, seed=61, ru="Арки", en="Arches"),
    "own_shapes": dict(draw=own(o_shapes, 62), size=(2, 3), frame="walnut_thin", seed=62, ru="Формы", en="Shapes"),
    "own_mountains": dict(draw=own(o_mountains, 63, 0.1), size=(4, 3), frame="walnut", seed=63, ru="Горы на закате", en="Mountains at Dusk"),
    "own_lemon": dict(draw=own(o_botanical("lemon"), 64, 1.2), size=(1, 2), frame="walnut_thin", mat=4, seed=64, ru="Лимонная ветка", en="Lemon Branch"),
    "own_peach": dict(draw=own(o_botanical("peach"), 65, 1.2), size=(1, 2), frame="walnut_thin", mat=4, seed=65, ru="Персики", en="Peaches"),
    "own_olive": dict(draw=own(o_botanical("olive"), 66, 1.2), size=(1, 2), frame="walnut_thin", mat=4, seed=66, ru="Оливковая ветвь", en="Olive Branch"),
    "own_still_life": dict(draw=own(o_still_life, 67), size=(2, 2), frame="gold", seed=67, ru="Кувшин и фрукты", en="Jug and Fruit"),
    "own_sea": dict(draw=own(o_sea, 68, 0.05), size=(3, 2), frame="oak", mat=6, seed=68, ru="Парус", en="Sail"),
    "own_cherries": dict(draw=own(o_cherries, 69), size=(1, 1), frame="oak", mat=3, seed=69, ru="Вишни", en="Cherries"),
    # постеры и афиши
    "poster_jazz": dict(draw=own(p_jazz, 71, k=48), size=(2, 3), frame="black", seed=71, ru="Афиша «Джазовая ночь»", en="Poster: Jazz Night"),
    "poster_circus": dict(draw=own(p_circus, 72, k=48), size=(2, 3), frame="paper", seed=72, ru="Афиша «Цирк»", en="Poster: Circus"),
    "poster_seaside": dict(draw=own(p_seaside, 73, k=48), size=(2, 3), frame="oak", seed=73, ru="Постер «Лунная бухта»", en="Poster: Luna Bay"),
    "poster_cinema": dict(draw=own(p_cinema, 74, k=48), size=(2, 3), frame="black", seed=74, ru="Афиша кино «Лунный пилот»", en="Poster: The Moon Pilot"),
    "poster_opera": dict(draw=own(p_opera, 75, k=48), size=(2, 3), frame="gold_thin", seed=75, ru="Афиша оперы «Ла Роза»", en="Poster: La Rosa"),
    "poster_expo": dict(draw=own(p_expo, 76, k=48), size=(2, 3), frame="walnut_thin", seed=76, ru="Постер «Большая выставка»", en="Poster: Grand Expo"),
    "poster_market": dict(draw=own(p_market, 77, k=40), size=(2, 2), frame="paper", seed=77, ru="Объявление «Блошиный рынок»", en="Notice: Flea Market"),
    "poster_bakery": dict(draw=own(p_bakery, 78, k=40), size=(1, 2), frame="paper", seed=78, ru="Объявление «Свежий хлеб»", en="Notice: Fresh Bread"),
    "poster_lost_cat": dict(draw=own(p_lost_cat, 79, k=40), size=(1, 2), frame="paper", seed=79, ru="Объявление «Пропал кот»", en="Notice: Lost Cat"),
    "poster_coffee": dict(draw=own(p_coffee, 80, k=40), size=(2, 2), frame="oak", seed=80, ru="Постер «Кофе»", en="Poster: Coffee"),
}
AUTHOR = ("Gustav Klimt", "Густав Климт")
BOX_LANG = ({
    "item.neon_and_wood.artist_box": "Artist's Box", "item.neon_and_wood.artist_box.desc": "Pick any painting and hang it",
    "item.neon_and_wood.artist_box.use": "Right-click a wall: hang · Shift+right-click / air: choose",
    "gui.neon_and_wood.box.title": "Artist's Box", "gui.neon_and_wood.box.all": "All", "gui.neon_and_wood.box.masters": "Masters",
    "gui.neon_and_wood.box.sacred": "Sacred", "gui.neon_and_wood.box.design": "Design", "gui.neon_and_wood.box.posters": "Posters", "gui.neon_and_wood.box.vanilla": "Classic",
    "gui.neon_and_wood.box.done": "Done", "gui.neon_and_wood.box.size": "%s×%s blocks", "gui.neon_and_wood.box.count": "%s paintings",
    "gui.neon_and_wood.box.noroom": "The painting doesn't fit here", "gui.neon_and_wood.box.need": "You need a plain painting in your inventory",
    "gui.neon_and_wood.box.hint": "Wheel: scroll · click: choose",
}, {
    "item.neon_and_wood.artist_box": "Ящик художника", "item.neon_and_wood.artist_box.desc": "Выбери любую картину и повесь её",
    "item.neon_and_wood.artist_box.use": "ПКМ по стене — повесить · Shift+ПКМ или в воздух — выбрать",
    "gui.neon_and_wood.box.title": "Ящик художника", "gui.neon_and_wood.box.all": "Все", "gui.neon_and_wood.box.masters": "Мастера",
    "gui.neon_and_wood.box.sacred": "Святые", "gui.neon_and_wood.box.design": "Дизайн", "gui.neon_and_wood.box.posters": "Афиши", "gui.neon_and_wood.box.vanilla": "Обычные",
    "gui.neon_and_wood.box.done": "Готово", "gui.neon_and_wood.box.size": "%s×%s блоков", "gui.neon_and_wood.box.count": "картин: %s",
    "gui.neon_and_wood.box.noroom": "Картина здесь не помещается", "gui.neon_and_wood.box.need": "Нужна обычная картина в инвентаре",
    "gui.neon_and_wood.box.hint": "Колёсико — листать · клик — выбрать",
})
OWN = ("NeonAndWood", "Вывески")

os.makedirs(f"{A_}/textures/painting", exist_ok=True)
os.makedirs(f"{D_}/painting_variant", exist_ok=True)
for d in (f"{A_}/textures/painting", f"{D_}/painting_variant"):
    for f_ in os.listdir(d):
        os.remove(f"{d}/{f_}")                                               # папки только для картин мода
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
    d = {k: v for k, v in d.items() if not k.startswith((f"painting.{MOD}.", f"gui.{MOD}.box", f"item.{MOD}.artist_box"))}
    d.update(BOX_LANG[idx])
    for name, sp in PAINTINGS.items():
        d[f"painting.{MOD}.{name}.title"] = sp["en"] if idx == 0 else sp["ru"]
        d[f"painting.{MOD}.{name}.author"] = sp.get("author", OWN if "draw" in sp else AUTHOR)[idx]
    d["itemGroup.neon_and_wood.paintings"] = "Neon Signs · Paintings" if idx == 0 else "Вывески · Картины"
    json.dump(d, open(lp, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
# иконка ящика художника 32x32: деревянный этюдник, на крышке палитра с красками, кисть
def box_icon():
    C = np.zeros((32 * SS, 32 * SS, 4), np.uint8)
    def R(x0, y0, x1, y1, c): cv2.rectangle(C, (int(x0 * SS), int(y0 * SS)), (int(x1 * SS) - 1, int(y1 * SS) - 1), c + (255,), -1)
    R(3, 13, 29, 29, (92, 56, 34)); R(4, 14, 28, 28, (150, 98, 58)); R(4, 14, 28, 16, (178, 122, 74))
    R(4, 21, 28, 22, (112, 70, 42)); R(14, 19, 18, 23, (214, 178, 96)); R(15, 20, 17, 22, (250, 222, 140))
    cv2.ellipse(C, (16 * SS, 9 * SS), (12 * SS, 6 * SS), -8, 0, 360, (226, 196, 150, 255), -1, cv2.LINE_AA)
    cv2.ellipse(C, (16 * SS, 9 * SS), (12 * SS, 6 * SS), -8, 0, 360, (120, 84, 52, 255), SS, cv2.LINE_AA)
    cv2.circle(C, (22 * SS, 11 * SS), int(1.6 * SS), (120, 84, 52, 255), -1, cv2.LINE_AA)
    for (x, y, c) in ((9, 8, (210, 70, 70)), (13, 6, (240, 200, 70)), (18, 6, (80, 140, 210)), (11, 11, (90, 170, 100)), (16, 11, (240, 160, 190))):
        cv2.circle(C, (x * SS, y * SS), int(1.7 * SS), c + (255,), -1, cv2.LINE_AA)
    cv2.line(C, (24 * SS, 2 * SS), (29 * SS, 12 * SS), (110, 72, 44, 255), int(1.4 * SS), cv2.LINE_AA)
    cv2.line(C, (23 * SS, 0), (24 * SS, 3 * SS), (60, 50, 50, 255), int(1.8 * SS), cv2.LINE_AA)
    small = cv2.resize(C, (32, 32), interpolation=cv2.INTER_AREA)
    small[..., 3] = np.where(small[..., 3] > 110, 255, 0)
    return Image.fromarray(small, "RGBA")
os.makedirs(f"{A_}/textures/item", exist_ok=True)
os.makedirs(f"{A_}/models/item", exist_ok=True)
box_icon().save(f"{A_}/textures/item/artist_box.png")
json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/artist_box"}}, open(f"{A_}/models/item/artist_box.json", "w"), indent=2)

J = f"{root}/src/main/java/com/neonandwood/gen/PaintingList.java"
with open(J, "w") as f:
    f.write("// GENERATED by neon_and_wood/tools/gen_paintings.py — do not edit by hand.\npackage com.neonandwood.gen;\n\nimport java.util.List;\n\n")
    f.write("public final class PaintingList {\n    private PaintingList() {}\n\n    /** Картины мода (painting_variant neon_and_wood:<имя>), в порядке вкладки. */\n")
    f.write("    public static final List<String> NAMES = List.of(" + ", ".join(f'"{n}"' for n in PAINTINGS) + ");\n")
    def lst(name, pred):
        f.write(f"    public static final List<String> {name} = List.of(" + ", ".join(f'"{n}"' for n, sp in PAINTINGS.items() if pred(n, sp)) + ");\n")
    lst("MASTERS", lambda n, sp: "draw" not in sp and not n.startswith("sacred_"))
    lst("SACRED", lambda n, sp: n.startswith("sacred_"))
    lst("DESIGN", lambda n, sp: "draw" in sp and not n.startswith("poster_"))
    lst("POSTERS", lambda n, sp: n.startswith("poster_"))
    f.write("}\n")
print("paintings:", len(PAINTINGS))
