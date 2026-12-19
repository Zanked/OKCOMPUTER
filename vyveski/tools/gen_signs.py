"""Вывески: объёмные цветные буквы, неоновые буквы и картинки, лампочные буквы «как на Бродвее»,
набор вывесок, который пишет слово целиком. Текстуры 32x (2 px на единицу модели), модели — точная «выдавленная» форма знака
(видимые грани слиты в прямоугольники, внутренних граней нет). Цвет букв задаётся красителем в мире: текстуры
серые, цвет накладывается кодом (tintindex 0), поэтому на знак — одна текстура, а не шестнадцать.

usage: python3 vyveski/tools/gen_signs.py vyveski
"""
import json, math, os, sys, zlib
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
from skimage.morphology import skeletonize

MOD = "vyveski"
root = sys.argv[1]
A_ = f"{root}/src/main/resources/assets/{MOD}"
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
LIGHT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-ExtraLight.ttf"
SW, SH = 96, 64                 # лист текстуры знака: 96x64 px
PX = 2                          # px на единицу модели (32x)
ROWS, MAXW = 14, 14             # высота знака в клетках (= единицах модели), наибольшая ширина

# ===================================================================== знаки
CHARS = [(c.lower(), c) for c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ"] + [(c, c) for c in "0123456789"] + [
    ("amp", "&"), ("excl", "!"), ("quest", "?"), ("dot", "."), ("comma", ","), ("dash", "-"), ("plus", "+"),
    ("heart", "♥"), ("star", "★"), ("at", "@"), ("hash", "#"), ("percent", "%")]
NAMES_RU = {"amp": "амперсанд", "excl": "восклицательный знак", "quest": "вопросительный знак", "dot": "точка", "comma": "запятая",
            "dash": "дефис", "plus": "плюс", "heart": "сердце", "star": "звезда", "at": "собака", "hash": "решётка", "percent": "процент"}
NAMES_EN = {"amp": "Ampersand", "excl": "Exclamation Mark", "quest": "Question Mark", "dot": "Dot", "comma": "Comma", "dash": "Dash",
            "plus": "Plus", "heart": "Heart", "star": "Star", "at": "At Sign", "hash": "Hash", "percent": "Percent"}

def neon_cells(ch, bold):
    """Трубка неона: тонкое начертание шрифта (одна клетка), у сердца и звезды — контур жирного знака."""
    from scipy.ndimage import binary_erosion
    if ch in "♥★":
        return bold & ~binary_erosion(bold)
    thin = glyph_cells(ch, LIGHT, 0.22)
    if thin.sum() == 0: return bold & ~binary_erosion(bold)
    return skeletonize(thin) | (thin & ~binary_erosion(thin, iterations=1) & False)

def glyph_cells(ch, face=None, thr=0.42):
    """Знак шрифтом DejaVu Sans Bold → булева сетка ROWS x w (w ≤ MAXW): верх — высота заглавной, низ — базовая линия.
    Знаки с хвостиком ниже строки (J, Q, запятая) целиком уменьшаются, чтобы хвостик не обрезался."""
    big = 20                                    # px на клетку при отрисовке
    face = face or FONT
    probe = ImageFont.truetype(face, 400)
    cap_px = -probe.getbbox("H", anchor="ls")[1]
    size = int(400 * ROWS * big / cap_px)
    font = ImageFont.truetype(face, size)
    W_, H_ = big * 40, big * 34
    im = Image.new("L", (W_, H_), 0)
    base = big * 24
    ImageDraw.Draw(im).text((big * 4, base), ch, fill=255, font=font, anchor="ls")
    bb = im.getbbox()
    top = min(bb[1], base - ROWS * big)
    bottom = max(bb[3], base)
    if ch in ",.": top = base - ROWS * big                        # точка и запятая остаются внизу строки
    scale = ROWS * big / (bottom - top)                          # < 1, если знак выше строки (хвостик)
    x0, x1 = bb[0], bb[2]
    wcells = max(1, round((x1 - x0) / big * scale))
    wfit = min(MAXW, wcells)
    crop = im.crop((x0, top, x1, bottom))
    small = np.asarray(crop.resize((wfit, ROWS), Image.BOX)) / 255.0
    return small > thr

def art(rows):
    """Рисунок «#» → булева сетка (для неоновых картинок: каждая # — клетка трубки)."""
    w = max(len(r) for r in rows)
    return np.array([[c == "#" for c in r.ljust(w, ".")] for r in rows], dtype=bool)

# неоновые картинки 14 x 14: линии в одну клетку
ICONS = {
    "heart": ("Сердце", "Heart", [
        "..............", "..###....###..", ".#...#..#...#.", "#.....##.....#", "#............#", "#............#", ".#..........#.",
        "..#........#..", "...#......#...", "....#....#....", ".....#..#.....", "......##......", "..............", ".............."]),
    "star": ("Звезда", "Star", [
        "......##......", "......##......", ".....#..#.....", ".....#..#.....", "######..######", "#............#", ".##........##.",
        "...#......#...", "...#......#...", "..#...##...#..", "..#..#..#..#..", ".#..#....#..#.", ".###......###.", ".............."]),
    "coffee": ("Кофе", "Coffee", [
        "...#..#..#....", "....#..#..#...", "...#..#..#....", "..............", "##########....", "#........#....", "#........####.",
        "#........#..#.", "#........#..#.", "#........####.", ".#......#.....", "..######......", "############..", ".............."]),
    "note": ("Нота", "Music Note", [
        "......#######.", "......#.....#.", "......#######.", "......#.....#.", "......#.....#.", "......#.....#.", "......#.....#.",
        "......#.....#.", "..#####.....#.", ".#....#..####.", ".#....#.#...#.", "..####..#...#.", "........#####.", ".............."]),
    "moon": ("Месяц", "Moon", [
        ".....####.....", "...##..#......", "..#...#.......", ".#...#........", ".#..#.........", "#...#.........", "#...#.........",
        "#...#.........", "#....#........", ".#....#.....#.", ".#.....##..##.", "..#......##...", "...###...#....", "......###....."]),
    "arrow": ("Стрелка", "Arrow", [
        "..............", "..............", "........#.....", "........##....", "........#.#...", "#########..#..", "#...........#.",
        "#...........#.", "#########..#..", "........#.#...", "........##....", "........#.....", "..............", ".............."]),
    "icecream": ("Мороженое", "Ice Cream", [
        "....######....", "...#......#...", "..#........#..", ".#..........#.", ".#..........#.", ".############.", "..#........#..",
        "..#.#..#..#...", "...#..#..#....", "...#.#..#.#...", "....#..#.#....", ".....#..#.....", "......##......", ".............."]),
    "cat": ("Котик", "Cat", [
        ".#..........#.", ".##........##.", ".#.#......#.#.", ".#..######..#.", "#............#", "#...#....#...#", "#............#",
        "#.....##.....#", "#....#..#....#", ".#..........#.", "..#........#..", "...########...", "..............", ".............."]),
    "flower": ("Цветок", "Flower", [
        ".....####.....", "....#....#....", ".####....####.", "#...#....#...#", "#....####....#", ".#..#.##.#..#.", "..###.##.###..",
        ".#..#....#..#.", "#....####....#", "#...#.##.#...#", ".####.##.####.", "......##......", "....#.##.#....", ".....####....."]),
    "open": ("OPEN", "OPEN", [
        "..............", "..............", "..............", "..............",
        "###.###.###.#..#", "#.#.#.#.#...##.#", "#.#.###.##..#.##", "#.#.#...#...#..#", "###.#...###.#..#"]),
    "cafe": ("CAFE", "CAFE", [
        "..............", "..............", "..............", "..............",
        "###.###.###.###", "#...#.#.#...#..", "#...###.##..##.", "#...#.#.#...#..", "###.#.#.#...###"]),
    "bar": ("BAR", "BAR", [
        "..............", "..............", "..............", "..............",
        "##..###.##.", "#.#.#.#.#.#", "##..###.##.", "#.#.#.#.#.#", "##..#.#.#.#"]),
}

# ===================================================================== палитры (как в Java: LetterPalette)
DYES = ["white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue",
        "brown", "green", "red", "black"]
PASTEL = [0xF6F2EA, 0xF7B27A, 0xE59ACB, 0x9FD0F0, 0xF6DC7C, 0xB9E08A, 0xF6AFC3, 0xA9A5AC, 0xD6D2D6, 0x8FD6D0, 0xBBA2E6, 0x8FA8EA,
          0xC79C7C, 0x86C590, 0xEE8C88, 0x4B4850]
NEON = [0xFFF4E6, 0xFF9A3C, 0xFF52D9, 0x52D8FF, 0xFFE34C, 0x9CFF4C, 0xFF70A8, 0xC9C9D2, 0xECECF4, 0x3CFFEA, 0xB66BFF, 0x4C7CFF,
        0xFFB070, 0x3CFF7C, 0xFF3C4C, 0x8A5CFF]
MARQUEE = [0xF3EEE6, 0xF29A4E, 0xD96FB8, 0x6FB6E0, 0xF2CB52, 0x9CCB62, 0xF08FAE, 0x8E8A92, 0xC6C2C6, 0x5EC2BB, 0x9C7AD6, 0x6684D6,
           0xA9784F, 0x5DA86A, 0xD9534F, 0x34323A]
RAINBOW = [6, 1, 4, 5, 9, 3, 10, 2]           # цвета по умолчанию во вкладке — радугой

# ===================================================================== шум и мелочи
def _h(ix, iy, seed):
    n = (ix * 374761393 + iy * 668265263 + seed * 982451653) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0
def clamp(v): return max(0, min(255, int(round(v))))
def gray(v, a=255): return (clamp(v), clamp(v), clamp(v), clamp(a))

# ===================================================================== геометрия: выдавливание сетки
def rects(mask):
    """Жадное покрытие булевой сетки прямоугольниками: [(i0, j0, i1, j1)] (i — столбец, j — строка, концы не включены)."""
    m = mask.copy(); out = []
    H, W = m.shape
    for j in range(H):
        i = 0
        while i < W:
            if not m[j, i]: i += 1; continue
            i1 = i
            while i1 < W and m[j, i1]: i1 += 1
            j1 = j + 1
            while j1 < H and m[j1, i:i1].all(): j1 += 1
            m[j:j1, i:i1] = False
            out.append((i, j, i1, j1)); i = i1
    return out

def runs(flags):
    """Отрезки подряд идущих True: [(a, b)]."""
    out, a = [], None
    for k, f in enumerate(list(flags) + [False]):
        if f and a is None: a = k
        if not f and a is not None: out.append((a, k)); a = None
    return out

U = 16 / SW; V = 16 / SH       # uv-единицы на px листа
def uv(x0, y0, x1, y1): return [round(x0 * U, 4), round(y0 * V, 4), round(x1 * U, 4), round(y1 * V, 4)]

def extrude(mask, ox, oy, zf, zb, front, side_v, side_h, tint=True, glow=False, back=True, name="g", cell=1.0):
    """Выдавленная форма: лицо (north, z=zf) со своей картинкой front=(x,y) на листе, тыл (south, z=zb) — зеркально,
    торцы — полосами side_v (для east/west) и side_h (для up/down). ox, oy — где левый верх сетки в единицах блока (слева, сверху)."""
    H, W = mask.shape
    els = []
    def face(tex_uv, extra=None):
        f = {"uv": tex_uv, "texture": "#t"}
        if tint: f["tintindex"] = 0
        if glow: f["shade"] = False
        return f
    def el(fr, to, faces):
        e = {"name": name, "from": [round(v, 4) for v in fr], "to": [round(v, 4) for v in to], "faces": faces}
        if glow: e["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
        els.append(e)
    fx, fy = front
    for (i0, j0, i1, j1) in rects(mask):
        u0, u1, v0, v1 = ox + i0 * cell, ox + i1 * cell, oy + j0 * cell, oy + j1 * cell
        x0, x1, y0, y1 = 16 - u1, 16 - u0, 16 - v1, 16 - v0
        el([x0, y0, zf], [x1, y1, zf], {"north": face(uv(fx + u0 * PX, fy + v0 * PX, fx + u1 * PX, fy + v1 * PX))})
        if back:
            el([x0, y0, zb], [x1, y1, zb], {"south": face(uv(fx + u1 * PX, fy + v0 * PX, fx + u0 * PX, fy + v1 * PX))})
    d = zb - zf
    sx, sy, sw, sh = side_v
    hx, hy, hw, hh = side_h
    # торцы слева/справа (east — левый край для смотрящего спереди)
    for i in range(W + 1):
        left = [(mask[j, i] if i < W else False) and not (mask[j, i - 1] if i > 0 else False) for j in range(H)]
        right = [(mask[j, i - 1] if i > 0 else False) and not (mask[j, i] if i < W else False) for j in range(H)]
        x = 16 - (ox + i * cell)
        for (a, b) in runs(left):
            el([x, 16 - (oy + b * cell), zf], [x, 16 - (oy + a * cell), zb], {"east": face(uv(sx, sy + a * sh / H, sx + sw, sy + b * sh / H))})
        for (a, b) in runs(right):
            el([x, 16 - (oy + b * cell), zf], [x, 16 - (oy + a * cell), zb], {"west": face(uv(sx, sy + a * sh / H, sx + sw, sy + b * sh / H))})
    for j in range(H + 1):
        top = [(mask[j, i] if j < H else False) and not (mask[j - 1, i] if j > 0 else False) for i in range(W)]
        bot = [(mask[j - 1, i] if j > 0 else False) and not (mask[j, i] if j < H else False) for i in range(W)]
        y = 16 - (oy + j * cell)
        for (a, b) in runs(top):
            el([16 - (ox + b * cell), y, zf], [16 - (ox + a * cell), y, zb], {"up": face(uv(hx + a * hw / W, hy, hx + b * hw / W, hy + hh))})
        for (a, b) in runs(bot):
            el([16 - (ox + b * cell), y, zf], [16 - (ox + a * cell), y, zb], {"down": face(uv(hx + a * hw / W, hy, hx + b * hw / W, hy + hh))})
    return els

def box(fr, to, faces, name="box", glow=False):
    e = {"name": name, "from": [round(v, 4) for v in fr], "to": [round(v, 4) for v in to], "faces": faces}
    if glow: e["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
    return e
def fc(u, tint=False, cull=None, shade=True):
    f = {"uv": u, "texture": "#t"}
    if tint: f["tintindex"] = 0
    if cull: f["cullface"] = cull
    if not shade: f["shade"] = False
    return f

# ===================================================================== рисование листов
def paint_front(t, mask, ox, oy, fx, fy, style, lit=True):
    """Лицо знака на листе: пластик с фаской (цветные), крашеный металл с заклёпками (лампочные), стеклянная трубка (неон)."""
    H, W = mask.shape
    m2 = np.kron(mask, np.ones((PX, PX), dtype=bool))
    px = t.load()
    hh, ww = m2.shape
    for y in range(hh):
        for x in range(ww):
            if not m2[y, x]: continue
            up = y > 0 and m2[y - 1, x]; dn = y < hh - 1 and m2[y + 1, x]
            lf = x > 0 and m2[y, x - 1]; rt = x < ww - 1 and m2[y, x + 1]
            gx, gy = fx + int(ox * PX) + x, fy + int(oy * PX) + y
            n = _h(gx, gy, 7) - 0.5
            if style == "neon":
                if lit:
                    v = 252 if (x + y) % 2 == 0 else 244
                    if not up or not lf: v = 255
                else:
                    v = 112 + 10 * n
                    if not up or not lf: v = 150
                px[gx, gy] = gray(v)
                continue
            base = 236 - 18 * (y / hh) + 5 * n                       # мягкий градиент сверху вниз
            if style == "marquee":
                base = 226 - 14 * (y / hh) + 7 * n
                if (x + 2 * y) % 9 == 0 and up and dn and lf and rt: base -= 26          # заклёпочки
            if not up or not lf: base = 255                         # блик по верхней и левой фаске
            elif not dn or not rt: base = 178                        # тень по нижней и правой
            elif (y > 0 and x > 0 and not m2[y - 1, x - 1]): base = 248
            px[gx, gy] = gray(base)
    # мягкий блик-полоска по диагонали у цветных
    if style == "block":
        for y in range(hh):
            for x in range(ww):
                if m2[y, x] and abs((x + y) - ww * 0.55) < 1.0 and y < hh * 0.6:
                    gx, gy = fx + int(ox * PX) + x, fy + int(oy * PX) + y
                    r, g, b, a = px[gx, gy]
                    px[gx, gy] = gray(min(255, r + 14))

def paint_strip(t, x, y, w, h, k0, k1, axis_vertical=True, a=255):
    """Полоса торца: светлее у лица, темнее к стене (вдоль глубины)."""
    px = t.load()
    for j in range(h):
        for i in range(w):
            k = (i / max(1, w - 1)) if axis_vertical else (j / max(1, h - 1))
            px[x + i, y + j] = gray(k0 + (k1 - k0) * k + 4 * (_h(x + i, y + j, 3) - 0.5), a)

def paint_halo(t, mask, ox, oy, x0, y0):
    """Свечение вокруг трубки: размытая форма знака (через всю клетку блока 16x16 → 32x32 px)."""
    big = np.zeros((16 * PX, 16 * PX), dtype=np.float32)
    H, W = mask.shape
    for j in range(H):
        for i in range(W):
            if mask[j, i]:
                yy, xx = int((oy + j) * PX), int((ox + i) * PX)
                big[yy:yy + PX, xx:xx + PX] = 1
    im = Image.fromarray((big * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(2.6))
    im2 = Image.fromarray((big * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(5.5))
    a = np.maximum(np.asarray(im, dtype=np.float32) * 0.85, np.asarray(im2, dtype=np.float32) * 0.75)
    a = np.clip(a * 1.25, 0, 190)
    px = t.load()
    for y in range(16 * PX):
        for x in range(16 * PX):
            px[x0 + x, y0 + y] = (255, 255, 255, int(a[y, x]))

def paint_acrylic(t, x0, y0, w, h):
    px = t.load()
    for y in range(h):
        for x in range(w):
            edge = x == 0 or y == 0 or x == w - 1 or y == h - 1
            shine = abs((x - y * 0.6) - w * 0.3) < 1.2
            px[x0 + x, y0 + y] = (236, 244, 250, 150 if edge else (70 if shine else 38))
    for (cx, cy) in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)):          # винтики
        px[x0 + cx, y0 + cy] = (150, 154, 160, 255)
        px[x0 + cx + 1, y0 + cy] = (200, 204, 210, 255)

def paint_bulb(t, x0, y0, on):
    px = t.load()
    for y in range(4):
        for x in range(4):
            d = math.hypot(x - 1.2, y - 1.2)
            if on: c = (255, 250, 228) if d < 1.2 else (255, 222, 150) if d < 2.4 else (246, 192, 112)
            else: c = (226, 222, 214) if d < 1 else (176, 172, 166) if d < 2.4 else (140, 136, 132)
            px[x0 + x, y0 + y] = c + (255,)

def paint_material(t, x0, y0, w, h, kind):
    px = t.load()
    for y in range(h):
        for x in range(w):
            n = _h(x0 + x, y0 + y, 11) - 0.5
            if kind == "walnut":
                ring = 0.5 + 0.5 * math.sin((y * 1.3 + 3 * _h(x // 5, 0, 4)) * 1.6)
                k = 0.85 + 0.12 * ring + 0.06 * n
                c = (int(118 * k), int(80 * k), int(54 * k))
            else:                                                     # тёмный металл
                k = 1 + 0.12 * (0.5 - y / max(1, h)) + 0.05 * n
                c = (int(58 * k), int(58 * k), int(64 * k))
            px[x0 + x, y0 + y] = c + (255,)

# ===================================================================== сборка знака
LAYOUT = {"front": (0, 0), "halo": (32, 0), "front_off": (64, 0), "acrylic": (0, 32),
          "side_v": (32, 32, 6, 28), "side_v_off": (40, 32, 6, 28), "side_h": (48, 32, 28, 6), "side_h_off": (48, 40, 28, 6),
          "bulb_on": (48, 48), "bulb_off": (52, 48), "base": (56, 48, 16, 4), "base_top": (56, 52, 16, 8)}

def centered(mask):
    H, W = mask.shape
    return (16 - W) / 2, 1.0                                      # ox, oy (сверху 1 единица, снизу 1 — подставка)

def build(style, key, mask, icon=False):
    """Модели (стена/пол × горит/не горит) и лист текстуры знака."""
    tex = Image.new("RGBA", (SW, SH), (0, 0, 0, 0))
    ox, oy = centered(mask)
    L = LAYOUT
    fx, fy = L["front"]
    if style == "neon":
        tube = mask if icon else neon_cells(dict(CHARS)[key], mask)
        ox, oy = centered(tube)                                     # трубка своей ширины — по центру блока
        paint_front(tex, tube, ox, oy, *L["front"], "neon", True)
        paint_front(tex, tube, ox, oy, *L["front_off"], "neon", False)
        paint_halo(tex, tube, ox, oy, *L["halo"])
        paint_acrylic(tex, *L["acrylic"], 32, 32)
        paint_strip(tex, *L["side_v"], 250, 214, True)
        paint_strip(tex, *L["side_v_off"], 120, 96, True)
        paint_strip(tex, *L["side_h"], 250, 214, False)
        paint_strip(tex, *L["side_h_off"], 120, 96, False)
        shape = tube
    elif style == "marquee":
        paint_front(tex, mask, ox, oy, fx, fy, "marquee")
        paint_strip(tex, *L["side_v"], 196, 140, True)
        paint_strip(tex, *L["side_h"], 196, 140, False)
        paint_bulb(tex, *L["bulb_on"], True)
        paint_bulb(tex, *L["bulb_off"], False)
        shape = mask
    else:
        paint_front(tex, mask, ox, oy, fx, fy, "block")
        paint_strip(tex, *L["side_v"], 214, 150, True)
        paint_strip(tex, *L["side_h"], 222, 160, False)
        shape = mask
    paint_material(tex, *L["base"], "walnut" if style == "block" else "metal")
    paint_material(tex, *L["base_top"], "walnut" if style == "block" else "metal")

    models = {}
    for wall in (True, False):
        for lit in ((True, False) if style != "block" else (True,)):
            els = []
            if style == "block":
                depth = 3
                zb = 16 if wall else 8 + depth / 2
                zf = zb - depth
                els += extrude(shape, ox, oy, zf, zb, L["front"], L["side_v"], L["side_h"], back=not wall)
            elif style == "marquee":
                depth = 2.5
                zb = 16 if wall else 8 + depth / 2
                zf = zb - depth
                els += extrude(shape, ox, oy, zf, zb, L["front"], L["side_v"], L["side_h"], back=not wall)
                # лампочки по тонкой линии знака (та же, что у неона), через клетку
                from scipy.ndimage import binary_erosion
                ch = dict(CHARS)[key]
                if ch in "♥★":
                    inner = binary_erosion(shape)
                    skel = inner & ~binary_erosion(inner)
                else:
                    thin = neon_cells(ch, shape)
                    skel = np.zeros_like(shape)
                    off = (shape.shape[1] - thin.shape[1]) // 2           # тонкий знак — по центру жирного
                    for j in range(min(thin.shape[0], shape.shape[0])):
                        for i in range(thin.shape[1]):
                            if thin[j, i] and 0 <= i + off < shape.shape[1]: skel[j, i + off] = True
                    skel &= shape
                if skel.sum() == 0: skel = skeletonize(shape)
                pts, taken = [], []
                for j in range(skel.shape[0]):
                    for i in range(skel.shape[1]):
                        if skel[j, i] and all(max(abs(i - a), abs(j - b)) >= 2 for a, b in taken):
                            taken.append((i, j))
                bx, by = L["bulb_on"] if lit else L["bulb_off"]
                buv = uv(bx, by, bx + 4, by + 4)
                for (i, j) in taken:
                    cx, cy = ox + i + 0.5, oy + j + 0.5
                    x0, x1, y0, y1 = 16 - cx - 0.45, 16 - cx + 0.45, 16 - cy - 0.45, 16 - cy + 0.45
                    els.append(box([x0, y0, zf - 0.8], [x1, y1, zf], {f: fc(buv, shade=not lit) for f in ("north", "up")},
                                   "bulb", glow=lit))
            else:
                if wall:
                    plate_z, tube_zb = (15.5, 16), 15
                else:
                    plate_z, tube_zb = (7.75, 8.25), 7.75
                tube_zf = tube_zb - 1
                pw0, pw1 = max(0.5, ox - 1.5), min(15.5, ox + shape.shape[1] + 1.5)
                ax, ay = L["acrylic"]
                # подложка из прозрачного акрила
                els.append(box([16 - pw1, 0.5 if not wall else 0.5, plate_z[0]], [16 - pw0, 15.5, plate_z[1]],
                               {"north": fc(uv(ax, ay, ax + 32, ay + 32)), "south": fc(uv(ax + 32, ay, ax, ay + 32)),
                                "east": fc(uv(ax, ay, ax + 1, ay + 32)), "west": fc(uv(ax, ay, ax + 1, ay + 32)),
                                "up": fc(uv(ax, ay, ax + 32, ay + 1)), "down": fc(uv(ax, ay, ax + 32, ay + 1))}, "acrylic"))
                if lit:                                               # свечение между трубкой и подложкой
                    hx, hy = L["halo"]
                    zh = tube_zb + 0.2
                    e = box([0, 0, zh], [16, 16, zh], {"north": fc(uv(hx, hy, hx + 32, hy + 32), tint=True, shade=False)}, "halo", glow=True)
                    els.append(e)
                    if not wall:
                        e2 = box([0, 0, plate_z[1] + 0.2], [16, 16, plate_z[1] + 0.2], {"south": fc(uv(hx + 32, hy, hx, hy + 32), tint=True, shade=False)}, "halo_back", glow=True)
                        els.append(e2)
                fr = L["front"] if lit else L["front_off"]
                sv = L["side_v"] if lit else L["side_v_off"]
                shh = L["side_h"] if lit else L["side_h_off"]
                els += extrude(shape, ox, oy, tube_zf, tube_zb, fr, sv, shh, glow=lit, back=not wall)
            if not wall:                                              # подставка на полу
                bx0, bx1 = ox - 0.5, ox + mask.shape[1] + 0.5
                zc = 8
                bxu, byu, bw, bh = L["base"]
                tx_, ty_, tw_, th_ = L["base_top"]
                els.append(box([16 - bx1, 0, zc - 2], [16 - bx0, 1, zc + 2],
                               {"north": fc(uv(bxu, byu, bxu + bw, byu + 2)), "south": fc(uv(bxu, byu, bxu + bw, byu + 2)),
                                "east": fc(uv(bxu, byu, bxu + 4, byu + 2)), "west": fc(uv(bxu, byu, bxu + 4, byu + 2)),
                                "up": fc(uv(tx_, ty_, tx_ + tw_, ty_ + th_)), "down": fc(uv(tx_, ty_, tx_ + tw_, ty_ + th_), cull="down")}, "base"))
            models[(wall, lit)] = els
    return tex, models


# ===================================================================== неон v2: одноштриховой шрифт, сетка в полъединицы
import cv2
from HersheyFonts import HersheyFonts           # pip install Hershey-Fonts (только для генератора)
_HF = HersheyFonts(); _HF.load_default_font("futural")
SS = 8                                          # сглаживание при отрисовке трубки
TUBE = 2.0                                      # толщина трубки, px (= 1 единица модели)

def _canvas(): return np.zeros((32 * SS, 32 * SS), np.uint8)
def _thr(C): return cv2.resize(C, (32, 32), interpolation=cv2.INTER_AREA) >= 128

def tube_lines(polys, tw=TUBE):
    """Полилинии в px листа 32x32 → маска трубки: ровная, 2 px."""
    C = _canvas(); t = max(1, int(round(tw * SS)))
    for pl in polys:
        p = np.round(np.array(pl, np.float64) * SS).astype(np.int32)
        cv2.polylines(C, [p], False, 255, t, cv2.LINE_AA)
        for q in p: cv2.circle(C, (int(q[0]), int(q[1])), t // 2, 255, -1, cv2.LINE_AA)
    return _thr(C)

def tube_outline(fill_fn, tw=TUBE):
    """Контур залитой фигуры (облако, месяц): fill_fn(C, s) рисует заливку в масштабе s → кольцо в 2 px."""
    C = _canvas(); fill_fn(C, SS)
    k = int(round(tw * SS))
    inner = cv2.erode(C, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * k + 1, 2 * k + 1)))
    return _thr(cv2.subtract(C, inner))

def heart_poly(cx, cy, r, n=44):
    t = np.linspace(0, 2 * np.pi, n + 1)
    x = 16 * np.sin(t) ** 3; y = -(13 * np.cos(t) - 5 * np.cos(2 * t) - 2 * np.cos(3 * t) - np.cos(4 * t))
    return list(zip(cx + x * r / 16, cy + (y + 2.5) * r / 16))

def star_poly(cx, cy, r, ri=0.45):
    a = -np.pi / 2 + np.arange(11) * np.pi / 5
    rr = np.where(np.arange(11) % 2 == 0, r, r * ri)
    return list(zip(cx + rr * np.cos(a), cy + rr * np.sin(a)))

def neon_tube(ch):
    """Трубка буквы 32x32 px: Futura в одну линию, заглавная 24 px (12 единиц), по центру блока; хвостики (Q, запятая) влезают."""
    if ch == "♥": polys = [heart_poly(16, 15.5, 12.5)]
    elif ch == "★": polys = [star_poly(16, 16.5, 13.0)]
    else:
        ss = [list(q) for q in _HF.strokes_for_text(ch)]
        pts = np.array([q for s_ in ss for q in s_], float)
        lo, hi = min(-12, pts[:, 1].min()), max(9, pts[:, 1].max())       # у Hershey: верх заглавной −12, строка 9
        k = min(24 / 21, 24 / (hi - lo))
        w = (pts[:, 0].max() - pts[:, 0].min()) * k
        kx = k * min(1, 27 / max(w, 1e-6))
        ox = 16 - (pts[:, 0].max() - pts[:, 0].min()) * kx / 2
        x0 = pts[:, 0].min()
        polys = [[(ox + (x - x0) * kx, 3.5 + (y - lo) * k) for x, y in s_] for s_ in ss]
    polys = [[(round(x), round(y)) for x, y in pl] for pl in polys]       # вершины по сетке — прямые ровно в 2 px
    return tube_lines(polys)

def _arc(cx, cy, rx, ry, a0, a1, n=24):
    a = np.radians(np.linspace(a0, a1, n))
    return list(zip(cx + rx * np.cos(a), cy + ry * np.sin(a)))

def _wave(x, y0, y1, amp=1.3, n=12):
    ys = np.linspace(y0, y1, n)
    return list(zip(x + amp * np.sin((ys - y0) / (y1 - y0) * 2 * np.pi), ys))

def _moon(C, s):
    cv2.circle(C, (int(15 * s), int(16 * s)), int(12.5 * s), 255, -1, cv2.LINE_AA)
    cv2.circle(C, (int(21 * s), int(12 * s)), int(10.5 * s), 0, -1, cv2.LINE_AA)

def _cloud(C, s):
    for (x, y, r) in ((10, 19, 5.5), (17, 14, 7.5), (24, 19, 5.0)):
        cv2.circle(C, (int(x * s), int(y * s)), int(r * s), 255, -1, cv2.LINE_AA)
    cv2.rectangle(C, (int(10 * s), int(16 * s)), (int(24 * s), int(24.5 * s)), 255, -1)

NEON_ICONS = {
    "coffee": ("Кофе", "Coffee", lambda: tube_lines([
        [(6, 13), (6, 21), (9, 25), (19, 25), (22, 21), (22, 13), (6, 13)],
        _arc(23, 17, 3.5, 3.5, -90, 90), [(3, 28), (25, 28)],
        _wave(11, 3, 10), _wave(17, 3, 10)])),
    "cocktail": ("Коктейль", "Cocktail", lambda: tube_lines([
        [(5, 6), (27, 6), (16, 17), (5, 6)], [(16, 17), (16, 26)], [(10, 27), (22, 27)],
        [(19, 11), (25, 2)], _arc(12, 9, 1.6, 1.6, 0, 360, 10)])),
    "note": ("Нота", "Music Note", lambda: tube_lines([
        _arc(9, 24, 3.6, 2.6, 0, 360), _arc(22, 21, 3.6, 2.6, 0, 360),
        [(12, 24), (12, 7), (25, 4), (25, 21)], [(12, 11), (25, 8)]])),
    "moon": ("Месяц", "Moon", lambda: tube_outline(_moon) | tube_lines([[(25, 20), (25, 26)], [(22, 23), (28, 23)]])),
    "arrow": ("Стрелка", "Arrow", lambda: tube_lines([[(4, 13), (17, 13), (17, 7), (28, 16), (17, 25), (17, 19), (4, 19), (4, 13)]])),
    "icecream": ("Мороженое", "Ice Cream", lambda: tube_lines([
        _arc(16, 14, 8, 8, 180, 360), [(8, 14), (10, 16), (12, 14), (14, 16), (16, 14), (18, 16), (20, 14), (22, 16), (24, 14)],
        [(9, 17), (16, 29), (23, 17)], [(12, 20), (19, 24)], _arc(16, 4, 1.6, 1.6, 0, 360, 10)])),
    "cat": ("Котик", "Cat", lambda: tube_lines([
        [(7, 15), (8, 5), (13, 10), (19, 10), (24, 5), (25, 15), (25, 20), (22, 25), (16, 27), (10, 25), (7, 20), (7, 15)],
        [(12, 16), (12, 17)], [(20, 16), (20, 17)], [(14, 21), (16, 22), (18, 21)],
        [(2, 19), (7, 20)], [(2, 23), (7, 22)], [(30, 19), (25, 20)], [(30, 23), (25, 22)]])),
    "flower": ("Тюльпан", "Tulip", lambda: tube_lines([
        [(8, 5), (12, 10), (16, 4), (20, 10), (24, 5), (24, 13), (21, 18), (11, 18), (8, 13), (8, 5)],
        [(16, 18), (16, 29)], [(16, 27), (11, 24), (8, 20), (12, 21), (16, 25)], [(16, 26), (21, 23), (24, 19), (20, 20), (16, 24)]])),
    "cloud": ("Облачко", "Cloud", lambda: tube_outline(_cloud) | tube_lines([[(11, 27), (10, 29)], [(17, 27), (16, 29)], [(23, 27), (22, 29)]])),
    "heart": ("Сердце", "Heart", lambda: tube_lines([heart_poly(16, 15.5, 12.5)])),
}

def paint_tube(t, mask, x0, y0, lit):
    """Трубка на листе: горит — светлая с бликом по верхней/левой кромке; выключена — тёмное стекло."""
    px = t.load()
    for y in range(32):
        for x in range(32):
            if not mask[y, x]: continue
            edge = (y == 0 or not mask[y - 1, x]) or (x == 0 or not mask[y, x - 1])
            if lit: v = 255 if edge else 236
            else: v = 150 if edge else 112 + 8 * (_h(x, y, 5) - 0.5)
            px[x0 + x, y0 + y] = gray(v)

def paint_glow(t, mask, x0, y0):
    """Свечение на стене: размытая трубка, к краям блока гаснет (соседние буквы не дают ступенек)."""
    m = mask.astype(np.float32)
    a = np.maximum(cv2.GaussianBlur(m, (0, 0), 1.6) * 0.9, cv2.GaussianBlur(m, (0, 0), 4.0) * 1.6)
    ramp = np.clip(np.minimum(np.arange(32), 31 - np.arange(32)) / 3.5, 0, 1)
    a = a * ramp[None, :] * ramp[:, None]
    a = np.clip(a * 255 * 0.75, 0, 150)
    px = t.load()
    for y in range(32):
        for x in range(32):
            px[x0 + x, y0 + y] = (255, 255, 255, int(a[y, x]))

def paint_clear(t, x0, y0, w, h):
    px = t.load()
    for y in range(h):
        for x in range(w):
            edge = x == 0 or y == 0 or x == w - 1 or y == h - 1
            shine = abs((x - y * 0.6) - w * 0.35) < 0.8
            px[x0 + x, y0 + y] = (236, 244, 250, 110 if edge else (48 if shine else 22))

def standoff_points(mask):
    """Две стойки-держателя: у трубки слева сверху и справа снизу."""
    ys, xs = np.nonzero(mask)
    pts = list(zip(xs, ys))
    a = min(pts, key=lambda p: p[0] + p[1]); b = max(pts, key=lambda p: p[0] + p[1])
    return [a, b] if a != b else [a]

def build_neon(mask):
    """Неон: трубка (сетка 0,5 единицы) в 1 единице от стены на двух стойках, свечение ложится на стену.
    На полу — на прозрачной подложке с подставкой."""
    tex = Image.new("RGBA", (SW, SH), (0, 0, 0, 0))
    L = LAYOUT
    paint_tube(tex, mask, *L["front"], True)
    paint_tube(tex, mask, *L["front_off"], False)
    paint_glow(tex, mask, *L["halo"])
    paint_clear(tex, *L["acrylic"], 32, 32)
    paint_strip(tex, *L["side_v"], 246, 214, True)
    paint_strip(tex, *L["side_v_off"], 118, 96, True)
    paint_strip(tex, *L["side_h"], 246, 214, False)
    paint_strip(tex, *L["side_h_off"], 118, 96, False)
    paint_material(tex, *L["base"], "metal")
    paint_material(tex, *L["base_top"], "metal")
    xs = np.nonzero(mask.any(axis=0))[0]
    gx0, gx1 = xs.min() / 2, (xs.max() + 1) / 2                            # ширина трубки, единицы (слева для смотрящего)
    bxu, byu, bw, bh = L["base"]; tx_, ty_, tw_, th_ = L["base_top"]
    metal = uv(bxu, byu, bxu + 2, byu + 2)
    models = {}
    for wall in (True, False):
        for lit in (True, False):
            els = []
            fr = L["front"] if lit else L["front_off"]
            sv = L["side_v"] if lit else L["side_v_off"]
            shh = L["side_h"] if lit else L["side_h_off"]
            if wall:
                zf, zb = 14, 15
                for (i, j) in standoff_points(mask):                       # стойки к стене
                    cx, cy = 16 - (i + 0.5) / 2, 16 - (j + 0.5) / 2
                    els.append(box([cx - 0.3, cy - 0.3, zb], [cx + 0.3, cy + 0.3, 16],
                                   {f: fc(metal) for f in ("east", "west", "up", "down")}, "standoff"))
                if lit:
                    hx, hy = L["halo"]
                    els.append(box([0, 0, 15.9], [16, 16, 15.9], {"north": fc(uv(hx, hy, hx + 32, hy + 32), tint=True, shade=False)}, "glow", glow=True))
            else:
                zf, zb = 6.6, 7.6
                pw0, pw1 = max(0.5, gx0 - 1.0), min(15.5, gx1 + 1.0)
                ax, ay = L["acrylic"]
                els.append(box([16 - pw1, 1, 7.75], [16 - pw0, 15.5, 8.25],
                               {"north": fc(uv(ax, ay, ax + 32, ay + 32)), "south": fc(uv(ax + 32, ay, ax, ay + 32)),
                                "east": fc(uv(ax, ay, ax + 1, ay + 32)), "west": fc(uv(ax, ay, ax + 1, ay + 32)),
                                "up": fc(uv(ax, ay, ax + 32, ay + 1))}, "acrylic"))
                if lit:
                    hx, hy = L["halo"]
                    els.append(box([0, 1, 7.7], [16, 16, 7.7], {"north": fc(uv(hx, hy + 2, hx + 32, hy + 32), tint=True, shade=False)}, "glow", glow=True))
                    els.append(box([0, 1, 8.3], [16, 16, 8.3], {"south": fc(uv(hx + 32, hy + 2, hx, hy + 32), tint=True, shade=False)}, "glow_back", glow=True))
                els.append(box([16 - pw1 - 0.25, 0, 6], [16 - pw0 + 0.25, 1, 10],
                               {"north": fc(uv(bxu, byu, bxu + bw, byu + 2)), "south": fc(uv(bxu, byu, bxu + bw, byu + 2)),
                                "east": fc(uv(bxu, byu, bxu + 4, byu + 2)), "west": fc(uv(bxu, byu, bxu + 4, byu + 2)),
                                "up": fc(uv(tx_, ty_, tx_ + tw_, ty_ + th_)), "down": fc(uv(tx_, ty_, tx_ + tw_, ty_ + th_), cull="down")}, "base"))
            # трубка — три слоя-плоскости с прозрачностью вместо сотни граней: на вид объёмно, в памяти в 10 раз меньше
            fx_, fy_ = fr
            for z in (zf, (zf + zb) / 2, zb - 0.02):
                faces = {"north": fc(uv(fx_, fy_, fx_ + 32, fy_ + 32), tint=True, shade=not lit)}
                if not wall: faces["south"] = fc(uv(fx_ + 32, fy_, fx_, fy_ + 32), tint=True, shade=not lit)
                els.append(box([0, 0, z], [16, 16, z], faces, "tube", glow=lit))
            models[(wall, lit)] = els
    return tex, models

# ===================================================================== подвесные вывески
HANG = {
    "bread": ("Хлеб", "Bread"), "coffee": ("Кофе", "Coffee"), "cake": ("Торт", "Cake"), "scissors": ("Ножницы", "Scissors"),
    "key": ("Ключ", "Key"), "book": ("Книга", "Book"), "flower": ("Цветы", "Flowers"), "fish": ("Рыба", "Fish"),
}

def sd_circle(u, v, cx, cy, r): return math.hypot(u - cx, v - cy) - r
def sd_rrect(u, v, x0, y0, x1, y1, r):
    qx = abs(u - (x0 + x1) / 2) - ((x1 - x0) / 2 - r); qy = abs(v - (y0 + y1) / 2) - ((y1 - y0) / 2 - r)
    return math.hypot(max(qx, 0), max(qy, 0)) + min(max(qx, qy), 0) - r

def icon_color(kind, u, v):
    """Цвет значка в точке (u, v) доски 24x18 px или None (дерево)."""
    INK, CREAM = (54, 40, 34), (248, 236, 210)
    if kind == "bread":
        d = sd_rrect(u, v, 4, 5, 20, 13, 4)
        if d < 0:
            if abs(math.sin((u - v * 0.4) * 0.9)) < 0.25 and 7 < u < 17: return (250, 222, 160)
            return (214, 150, 80) if v > 8 else (232, 176, 100)
        if d < 1: return INK
    if kind == "coffee":
        if sd_rrect(u, v, 6, 6, 16, 15, 2) < 0: return (250, 248, 242) if v > 8 else (120, 74, 44)
        if sd_rrect(u, v, 5, 5, 17, 16, 2.5) < 0: return INK
        if abs(sd_circle(u, v, 17, 10, 2.4)) < 0.8 and u > 16: return INK
        if 8 < u < 15 and v < 5 and abs(math.sin(u * 1.5 + v)) < 0.3: return (200, 196, 190)
    if kind == "cake":
        if sd_rrect(u, v, 5, 8, 19, 15, 1.5) < 0: return (248, 200, 214) if v < 11 else (250, 240, 226)
        if sd_rrect(u, v, 4, 7, 20, 16, 2) < 0: return INK
        if sd_circle(u, v, 12, 5.5, 1.6) < 0: return (226, 70, 80)
        if abs(u - 12) < 0.5 and 2 < v < 4: return (90, 160, 90)
    if kind == "scissors":
        if abs(sd_circle(u, v, 7, 12, 2.6)) < 0.9 or abs(sd_circle(u, v, 13, 13, 2.6)) < 0.9: return (226, 96, 110)
        if abs((u - 8) - (5 - v) * -1.0) < 0.8 and 3 < v < 10 and 8 < u < 18: return (180, 184, 190)
        if abs((u - 6) - (v - 3) * 1.2) < 0.8 and 3 < v < 10 and 6 < u < 16 and abs(u - 6 - (v - 3) * 1.2) < 0.8: return (200, 204, 210)
    if kind == "key":
        if abs(sd_circle(u, v, 7, 9, 3)) < 1.1: return (230, 186, 80)
        if 10 < u < 20 and abs(v - 9) < 0.9: return (230, 186, 80)
        if (16 < u < 17.5 or 18.5 < u < 20) and 9 < v < 12: return (230, 186, 80)
    if kind == "book":
        if sd_rrect(u, v, 5, 4, 19, 15, 1) < 0:
            if abs(u - 12) < 0.6: return (130, 50, 60)
            return (120, 150, 210) if u < 12 else (110, 140, 200)
        if sd_rrect(u, v, 4, 3, 20, 16, 1.5) < 0: return INK
        if 6 < u < 18 and 15 < v < 16.5: return CREAM
    if kind == "flower":
        for k in range(5):
            a = k * 2 * math.pi / 5 - math.pi / 2
            if sd_circle(u, v, 12 + 3.2 * math.cos(a), 8 + 3.2 * math.sin(a), 2.2) < 0: return (240, 140, 170)
        if sd_circle(u, v, 12, 8, 1.8) < 0: return (250, 214, 90)
        if abs(u - 12) < 0.6 and 10 < v < 16: return (96, 160, 96)
        if sd_circle(u, v, 14.5, 13, 1.4) < 0: return (110, 176, 106)
    if kind == "fish":
        d = sd_rrect(u, v, 5, 6, 16, 12, 3)
        if d < 0: return (110, 170, 220) if v < 9 else (170, 210, 236)
        if 15 < u < 20 and abs(v - 9) < (u - 15) * 0.8: return (110, 170, 220)
        if d < 0.9: return INK
    return None

def build_hanging(kind):
    tex = Image.new("RGBA", (SW, SH), (0, 0, 0, 0))
    px = tex.load()
    # доска 24x18 px (12x9 единиц): тёплое дерево с волокнами, светлая рамка, значок
    for y in range(18):
        for x in range(24):
            ring = 0.5 + 0.5 * math.sin((y * 1.1 + 2.5 * _h(x // 6, y // 9, 5)) * 1.7)
            k = 0.88 + 0.1 * ring + 0.05 * (_h(x, y, 6) - 0.5)
            c = (int(196 * k), int(150 * k), int(102 * k))
            if x in (0, 23) or y in (0, 17): c = (int(120 * k), int(84 * k), int(56 * k))
            elif x in (1, 22) or y in (1, 16): c = (int(232 * k), int(196 * k), int(146 * k))
            ic = icon_color(kind, x + 0.5, y + 0.5)
            if ic: c = ic
            px[x, y] = c + (255,)
            ic2 = icon_color(kind, 24 - x - 0.5, y + 0.5)              # с обратной стороны — тот же значок, не зеркальный
            c2 = (int(196 * k), int(150 * k), int(102 * k)) if not (x in (0, 23) or y in (0, 17)) else (int(120 * k), int(84 * k), int(56 * k))
            if x in (1, 22) or y in (1, 16): c2 = (int(232 * k), int(196 * k), int(146 * k))
            if ic2 and not (x in (0, 23) or y in (0, 17)): c2 = ic2
            px[24 + x, y] = c2 + (255,)
    paint_material(tex, 0, 20, 32, 4, "metal")                          # кронштейн
    paint_material(tex, 48, 0, 24, 4, "walnut")                         # торцы доски
    for y in range(8):                                                  # цепочка
        for x in range(2):
            px[34 + x, 20 + y] = ((150, 150, 158) if (y + x) % 3 else (90, 90, 98)) + (255,)
    for y in range(4):                                                  # завиток кронштейна
        for x in range(4):
            px[40 + x, 20 + y] = ((80, 80, 88) if math.hypot(x - 1.5, y - 1.5) < 1.8 else (58, 58, 64)) + (255,)
    els = []
    # кронштейн от стены
    els.append(box([7.5, 13.5, 2.5], [8.5, 14.5, 16], {f: fc(uv(0, 20, 26, 22)) for f in ("north", "east", "west", "up", "down")} | {"south": fc(uv(0, 20, 2, 22), cull="south")}, "arm"))
    els.append(box([7.25, 12.5, 15], [8.75, 15.5, 16], {f: fc(uv(40, 20, 44, 24)) for f in ("north", "east", "west", "up", "down")}, "plate"))
    # цепочки
    for z in (4.5, 14.5):
        els.append(box([7.75, 11.5, z - 0.25], [8.25, 13.5, z + 0.25], {f: fc(uv(34, 20, 35, 24)) for f in ("north", "south", "east", "west")}, "chain"))
    # доска поперёк кронштейна (вдоль стены перпендикулярно): видна сбоку на улице — плоскости east/west
    els.append(box([7.5, 2.5, 3.5], [8.5, 11.5, 15.5], {
        "east": fc(uv(0, 0, 24, 18)), "west": fc(uv(24, 0, 48, 18)),
        "north": fc(uv(48, 0, 50, 4)), "south": fc(uv(48, 0, 50, 4)), "up": fc(uv(48, 0, 72, 2)), "down": fc(uv(48, 0, 72, 2))}, "board"))
    return tex, els

# ===================================================================== вывод
def model_json(name, els, render):
    return {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": render,
            "textures": {"t": f"{MOD}:block/{name}", "particle": f"{MOD}:block/{name}"}, "elements": els,
            "display": {"gui": {"rotation": [12, 200, 0], "translation": [0, 0, 0], "scale": [0.66, 0.66, 0.66]},
                        "fixed": {"rotation": [0, 180, 0], "scale": [0.6, 0.6, 0.6]},
                        "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
                        "head": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
                        "thirdperson_righthand": {"rotation": [75, 200, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
                        "firstperson_righthand": {"rotation": [0, 200, 0], "scale": [0.4, 0.4, 0.4]},
                        "firstperson_lefthand": {"rotation": [0, 200, 0], "scale": [0.4, 0.4, 0.4]}}}

PREFIXES = ("block_", "neon_", "marquee_", "hang_")
for d in ("textures/block", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
    for f_ in os.listdir(f"{A_}/{d}"):
        if f_.startswith(PREFIXES): os.remove(f"{A_}/{d}/{f_}")

ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
specs = []        # (set, style, key, name, default color)
lang = {"en_us": {}, "ru_ru": {}}
quads = 0
STYLES = [("block", "letters", "Цветная буква", "Color Letter"), ("marquee", "letters", "Лампочная буква", "Marquee Letter"),
          ("neon", "letters", "Неоновая буква", "Neon Letter")]
for style, set_, ru_t, en_t in STYLES:
    for k, (key, ch) in enumerate(CHARS):
        mask = glyph_cells(ch)
        name = f"{style}_{key}"
        tex, models = build_neon(neon_tube(ch)) if style == "neon" else build(style, key, mask)
        tex.save(f"{A_}/textures/block/{name}.png")
        render = "minecraft:translucent" if style == "neon" else "minecraft:solid"
        variants = {}
        for (wall, lit), els in models.items():
            mname = f"{name}_{'wall' if wall else 'floor'}" + ("" if style == "block" else ("_on" if lit else "_off"))
            json.dump(model_json(name, els, render) | {}, open(f"{A_}/models/block/{mname}.json", "w"), separators=(",", ":"))
            quads += sum(len(e["faces"]) for e in els)
            for f, r in ROT.items():
                key_ = f"facing={f},wall={'true' if wall else 'false'}" + ("" if style == "block" else f",lit={'true' if lit else 'false'}")
                v = {"model": f"{MOD}:block/{mname}"}
                if r: v["y"] = r
                variants[key_] = v
        json.dump({"variants": variants}, open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
        item_model = f"{name}_wall" + ("" if style == "block" else "_on")
        json.dump({"parent": f"{MOD}:block/{item_model}"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
        label_ru = ch if len(key) == 1 else NAMES_RU[key]
        label_en = ch if len(key) == 1 else NAMES_EN[key]
        lang["ru_ru"][f"block.{MOD}.{name}"] = f"{ru_t} «{ch}»" if len(key) == 1 else f"{ru_t}: {label_ru}"
        lang["en_us"][f"block.{MOD}.{name}"] = f"{en_t} {ch}" if len(key) == 1 else f"{en_t}: {label_en}"
        specs.append((set_, style, name, RAINBOW[k % len(RAINBOW)]))
# неоновые картинки
for k, (key, (ru, en, draw)) in enumerate(NEON_ICONS.items()):
    name = f"neon_icon_{key}"
    tex, models = build_neon(draw())
    tex.save(f"{A_}/textures/block/{name}.png")
    variants = {}
    for (wall, lit), els in models.items():
        mname = f"{name}_{'wall' if wall else 'floor'}_{'on' if lit else 'off'}"
        json.dump(model_json(name, els, "minecraft:translucent"), open(f"{A_}/models/block/{mname}.json", "w"), separators=(",", ":"))
        quads += sum(len(e["faces"]) for e in els)
        for f, r in ROT.items():
            v = {"model": f"{MOD}:block/{mname}"}
            if r: v["y"] = r
            variants[f"facing={f},wall={'true' if wall else 'false'},lit={'true' if lit else 'false'}"] = v
    json.dump({"variants": variants}, open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/{name}_wall_on"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
    lang["ru_ru"][f"block.{MOD}.{name}"] = f"Неоновая вывеска «{ru}»"
    lang["en_us"][f"block.{MOD}.{name}"] = f"Neon Sign: {en}"
    specs.append(("signs", "neon", name, RAINBOW[k % len(RAINBOW)]))
KIT_LANG = ({
    "item.vyveski.sign_kit": "Sign Kit",
    "item.vyveski.sign_kit.desc": "Type a word — it goes up letter by letter",
    "item.vyveski.sign_kit.use": "Right-click a wall or floor: place · Shift+right-click / air: edit",
    "gui.vyveski.kit.title": "Sign Kit", "gui.vyveski.kit.hint": "Letters, digits, & ! ? . , - + @ # %",
    "gui.vyveski.kit.placeholder": "Type a word…", "gui.vyveski.kit.style.block": "Color", "gui.vyveski.kit.style.marquee": "Bulbs",
    "gui.vyveski.kit.style.neon": "Neon", "gui.vyveski.kit.rainbow": "Rainbow", "gui.vyveski.kit.align.left": "From click",
    "gui.vyveski.kit.align.center": "Centered", "gui.vyveski.kit.done": "Done", "gui.vyveski.kit.empty": "Type a word first",
    "gui.vyveski.kit.noroom": "Not enough room for the word", "gui.vyveski.kit.placed": "Placed: %s",
    "gui.vyveski.kit.letters": "%s letters",
}, {
    "item.vyveski.sign_kit": "Набор вывесок",
    "item.vyveski.sign_kit.desc": "Напиши слово — встанет буква за буквой",
    "item.vyveski.sign_kit.use": "ПКМ по стене или полу — поставить · Shift+ПКМ или в воздух — изменить",
    "gui.vyveski.kit.title": "Набор вывесок", "gui.vyveski.kit.hint": "Буквы A–Z, цифры, & ! ? . , - + @ # %",
    "gui.vyveski.kit.placeholder": "Напиши слово…", "gui.vyveski.kit.style.block": "Цветные", "gui.vyveski.kit.style.marquee": "Лампочки",
    "gui.vyveski.kit.style.neon": "Неон", "gui.vyveski.kit.rainbow": "Радуга", "gui.vyveski.kit.align.left": "От клика",
    "gui.vyveski.kit.align.center": "По центру", "gui.vyveski.kit.done": "Готово", "gui.vyveski.kit.empty": "Сначала напиши слово",
    "gui.vyveski.kit.noroom": "Не хватает места для слова", "gui.vyveski.kit.placed": "Поставлено: %s",
    "gui.vyveski.kit.letters": "букв: %s",
})
TITLES = {"signs": ("Neon Signs", "Вывески")}
for lg, idx in (("en_us", 0), ("ru_ru", 1)):
    os.makedirs(f"{A_}/lang", exist_ok=True)
    lp = f"{A_}/lang/{lg}.json"
    d = json.load(open(lp, encoding="utf-8")) if os.path.exists(lp) else {}
    d = {k: v for k, v in d.items() if not any(k.startswith(f"block.{MOD}.{p}") for p in PREFIXES)
         and k not in ("itemGroup.vyveski.letters", "itemGroup.vyveski.neon") and not k.startswith(("gui.vyveski.kit", "item.vyveski.sign_kit"))}
    d.update(KIT_LANG[idx])
    d.update({f"itemGroup.vyveski.{k}": v[idx] for k, v in TITLES.items()})
    d.update(lang[lg])
    d["tooltip.vyveski.dye"] = ("Right-click with a dye to recolor" if idx == 0 else "ПКМ красителем — перекрасить")
    d["tooltip.vyveski.light"] = ("Lights up by itself when it gets dark · empty hand: on/off · Shift: auto again" if idx == 0
                                  else "Сам горит, когда темно · пустой рукой — вкл/выкл · Shift — снова авто")
    d["msg.vyveski.light.on"] = "Light on (manual)" if idx == 0 else "Свет включён (вручную)"
    d["msg.vyveski.light.off"] = "Light off (manual)" if idx == 0 else "Свет выключен (вручную)"
    d["msg.vyveski.light.auto"] = "Auto: lights up in the dark" if idx == 0 else "Авто: горит, когда темно"
    json.dump(d, open(lp, "w", encoding="utf-8"), indent=2, ensure_ascii=False)

# лут и кирка
L = f"{root}/src/main/resources/data/{MOD}/loot_table/blocks"
os.makedirs(L, exist_ok=True)
for f_ in os.listdir(L):
    if f_.startswith(PREFIXES): os.remove(f"{L}/{f_}")
for (_, _, name, _) in specs:
    json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}],
               "conditions": [{"condition": "minecraft:survives_explosion"}]}]}, open(f"{L}/{name}.json", "w"), indent=2)
tp = f"{root}/src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json"
os.makedirs(os.path.dirname(tp), exist_ok=True)
vals = json.load(open(tp))["values"] if os.path.exists(tp) else []
vals = [v for v in vals if not v.split(":")[1].startswith(PREFIXES)] + [f"{MOD}:{n}" for (_, _, n, _) in specs]
json.dump({"values": vals}, open(tp, "w"), indent=2)

# набор вывесок: иконка 32x32 — тёмная табличка с неоновой «A» и звёздочкой
def kit_icon():
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = im.load()
    def rr(x0, y0, x1, y1, c):
        for y in range(y0, y1):
            for x in range(x0, x1):
                cut = (x in (x0, x1 - 1)) + (y in (y0, y1 - 1))
                if cut == 2: continue
                px[x, y] = c
    rr(2, 4, 31, 31, (40, 26, 46, 255))                   # тень/обводка
    rr(1, 3, 30, 29, (59, 51, 70, 255))
    rr(2, 4, 29, 28, (40, 34, 50, 255))
    for x in range(4, 27): px[x, 5] = (62, 54, 74, 255)   # блик по верху
    a = neon_tube("A")
    a = a[2:30, :]                                        # 28 строк → вписать в табличку
    m = np.zeros((32, 32), bool)
    small = cv2.resize(a.astype(np.uint8) * 255, (22, 22), interpolation=cv2.INTER_AREA) >= 100
    m[5:27, 4:26] = small
    glow = cv2.GaussianBlur(m.astype(np.float32), (0, 0), 1.4)
    pink = np.array([255, 112, 168])
    for y in range(4, 28):
        for x in range(2, 29):
            r, g, b, al = px[x, y]
            k = min(1.0, glow[y, x] * 1.3) * 0.75
            if m[y, x]: px[x, y] = (255, 214, 232, 255) if (y > 0 and not m[y - 1, x]) else tuple(int(v) for v in pink) + (255,)
            elif k > 0.04: px[x, y] = tuple(int(c * (1 - k) + p * k) for c, p in zip((r, g, b), pink)) + (255,)
    for (x, y, c) in ((26, 1, (255, 227, 76)), (25, 2, (255, 227, 76)), (26, 2, (255, 250, 210)), (27, 2, (255, 227, 76)), (26, 3, (255, 227, 76)),
                      (24, 7, (82, 216, 255)), (21, 2, (255, 227, 76))):
        px[x, y] = c + (255,)
    return im
os.makedirs(f"{A_}/textures/item", exist_ok=True)
kit_icon().save(f"{A_}/textures/item/sign_kit.png")
json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/sign_kit"}}, open(f"{A_}/models/item/sign_kit.json", "w"), indent=2)

# список для Java
J = f"{root}/src/main/java/com/vyveski/gen"
with open(f"{J}/SignSpecs.java", "w") as f:
    f.write("// GENERATED by vyveski/tools/gen_signs.py — do not edit by hand.\npackage com.vyveski.gen;\n\nimport java.util.List;\n\n")
    f.write("public final class SignSpecs {\n    private SignSpecs() {}\n\n")
    f.write("    /** set (вкладка), style (block, marquee, neon, hang), имя блока, цвет по умолчанию (номер красителя). */\n")
    f.write("    public record Spec(String set, String style, String name, int color) {}\n\n")
    f.write("    public static final List<String> SETS = List.of(\"signs\");\n")
    def ints(a): return ", ".join(f"0x{c:06X}" for c in a)
    f.write(f"    public static final int[] PASTEL = {{{ints(PASTEL)}}};\n")
    f.write(f"    public static final int[] NEON = {{{ints(NEON)}}};\n")
    f.write(f"    public static final int[] MARQUEE = {{{ints(MARQUEE)}}};\n")
    f.write(f"    public static final int[] RAINBOW = {{{', '.join(map(str, RAINBOW))}}};\n")
    f.write("    /** Знаки набора и ключи блоков (block_<ключ>, marquee_<ключ>, neon_<ключ>). */\n")
    f.write('    public static final String CHARS = "' + "".join(c if ord(c) < 128 else f"\\u{ord(c):04X}" for _, c in CHARS) + '";\n')
    f.write("    public static final List<String> KEYS = List.of(" + ", ".join(f'"{k}"' for k, _ in CHARS) + ");\n")
    f.write("    public static final List<Spec> ITEMS = List.of(\n")
    f.write(",\n".join(f'            new Spec("{s}", "{st}", "{n}", {c})' for (s, st, n, c) in specs) + ");\n}\n")
print("signs:", len(specs), "blocks,", quads, "quads total")
