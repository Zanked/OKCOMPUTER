"""Перекус · напитки: банки газировки своих (выдуманных) марок. Текстуры 32x (2 px на единицу модели).

Банка — восьмигранник из четырёх элементов (два прямые, два повёрнуты на 45°): у каждого видны только две
торцевые грани, внутренние не рисуются, поэтому восьмигранная банка — это 8 боковых граней + крышка и дно.
Этикетка — полоса 40x20 px, обёрнутая вокруг (8 граней по 5 px), логотип спереди и сзади.

usage: python3 tools/gen_drinks.py .
"""
import json, math, os, sys
import numpy as np
from PIL import Image

root = sys.argv[1] if len(sys.argv) > 1 else "."
MOD = "perekus"
A_ = f"{root}/src/main/resources/assets/{MOD}"
D_ = f"{root}/src/main/resources/data/{MOD}"
SW, SH = 64, 32                      # лист текстуры банки
S = 2.5                              # ширина грани восьмигранника, единиц модели (5 px)
W = S / math.tan(math.radians(22.5)) # поперечник банки ≈ 6.04
Y0, Y1, YN = 0.6, 10.6, 11.3         # низ корпуса, верх корпуса, верх горлышка

def h(x, y, s):
    v = (x * 374761393 + y * 668265263 + s * 2147483647) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((v ^ (v >> 16)) & 0xFFFF) / 65535.0

# ------------------------------------------------------------------ пиксельный шрифт 3x5
FONT = {
    "A": ["010", "101", "111", "101", "101"], "B": ["110", "101", "110", "101", "110"], "C": ["011", "100", "100", "100", "011"],
    "D": ["110", "101", "101", "101", "110"], "E": ["111", "100", "110", "100", "111"], "G": ["011", "100", "101", "101", "011"],
    "I": ["111", "010", "010", "010", "111"], "L": ["100", "100", "100", "100", "111"], "M": ["101", "111", "111", "101", "101"],
    "N": ["101", "111", "111", "111", "101"], "O": ["010", "101", "101", "101", "010"], "P": ["110", "101", "110", "100", "100"],
    "R": ["110", "101", "110", "101", "101"], "S": ["011", "100", "010", "001", "110"], "U": ["101", "101", "101", "101", "011"],
    "Y": ["101", "101", "010", "010", "010"], "H": ["101", "101", "111", "101", "101"], "K": ["101", "101", "110", "101", "101"],
    "F": ["111", "100", "110", "100", "100"], "W": ["101", "101", "111", "111", "101"], "Q": ["010", "101", "101", "110", "011"],
    "T": ["111", "010", "010", "010", "010"], "V": ["101", "101", "101", "101", "010"], "X": ["101", "101", "010", "101", "101"], "Z": ["111", "001", "010", "100", "111"], " ": ["000"] * 5,
}

class Label:
    """Этикетка 40x20, по горизонтали бесшовная (x берётся по модулю 40)."""
    def __init__(self, bg):
        self.a = np.zeros((20, 40, 3), np.float32); self.a[:] = bg
    def px(self, x, y, c):
        if 0 <= y < 20: self.a[y, int(x) % 40] = c
    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1):
            for x in range(x0, x1): self.px(x, y, c)
    def text(self, t, cx, y, c, shadow=None):
        w = len(t) * 4 - 1
        x = int(round(cx - w / 2))
        for ch in t:
            g = FONT[ch]
            for j, row in enumerate(g):
                for i, b in enumerate(row):
                    if b == "1":
                        if shadow: self.px(x + i + 1, y + j + 1, shadow)
            for j, row in enumerate(g):
                for i, b in enumerate(row):
                    if b == "1": self.px(x + i, y + j, c)
            x += 4
    def sprite(self, rows, cx, cy, pal):
        hh, ww = len(rows), len(rows[0])
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != ".": self.px(cx - ww // 2 + i, cy - hh // 2 + j, pal[ch])
    def shade(self):
        """Лёгкий блик по высоте и шум металла."""
        for y in range(20):
            for x in range(40):
                k = 1 + 0.07 * (h(x, y, 3) - 0.5)
                k *= 1.10 if x % 5 == 1 else 0.86 if x % 5 == 4 else 1.0          # каждая грань — с бликом и тенью
                k *= 1.06 - 0.10 * (y / 19)
                if y == 1: k *= 1.08
                self.a[y, x] *= k
        return self.a

FRONT, BACK, GAP1, GAP2 = 12.5, 32.5, 2.5, 22.5          # центры: перед (грань 2), зад (6), между ними

def label_rubi():
    L = Label((196, 30, 42))
    L.rect(0, 0, 40, 2, (132, 14, 24)); L.rect(0, 17, 40, 18, (230, 184, 74)); L.rect(0, 18, 40, 20, (132, 14, 24))
    for k in range(28):
        L.px(int(h(k, 1, 9) * 40), 3 + int(h(k, 2, 9) * 13), (226, 92, 104))
    gem = [".aaa.", "abbba", ".bcb.", "..b.."]
    for cx in (FRONT, BACK):
        L.text("RUBI", cx, 5, (255, 250, 244))
        L.text("COLA", cx, 11, (240, 196, 86))
    for cx in (GAP1, GAP2):
        L.sprite(gem, cx, 9, {"a": (255, 190, 200), "b": (240, 90, 110), "c": (255, 255, 255)})
    return L.shade()

def label_polar():
    L = Label((30, 70, 156))
    for x in range(40):                                                     # снежная шапка с подтёками
        d = 3 + (1 if h(x, 0, 4) > 0.6 else 0) + (1 if h(x, 1, 4) > 0.85 else 0)
        L.rect(x, 0, x + 1, d, (236, 244, 252))
    L.rect(0, 18, 40, 20, (18, 40, 96))
    for k in range(18):
        L.px(int(h(k, 5, 7) * 40), 6 + int(h(k, 6, 7) * 11), (120, 160, 220))
    flake = ["..a..", "a.a.a", ".aaa.", "a.a.a", "..a.."]
    for cx in (FRONT, BACK):
        L.text("POLAR", cx, 7, (255, 255, 255))
        L.text("COLA", cx, 13, (140, 200, 255))
    return L.shade()

def label_sunny():
    L = Label((244, 138, 32))
    for y in range(20):
        for x in range(40):
            t = y / 19
            L.a[y, x] = (244 - 14 * t, 150 - 50 * t, 36 - 16 * t)
    L.rect(0, 0, 40, 1, (255, 214, 90)); L.rect(0, 18, 40, 20, (170, 60, 10))
    sun = ["a.a.a", ".bbb.", "abbba", ".bbb.", "a.a.a"]
    for cx in (GAP1, GAP2):
        L.sprite(sun, cx, 9, {"a": (255, 236, 120), "b": (255, 210, 60)})
    for cx in (FRONT, BACK):
        L.text("SUNNY", cx, 5, (255, 252, 236))
        L.text("SODA", cx, 11, (255, 226, 96))
    return L.shade()

def label_lime():
    L = Label((90, 170, 60))
    for y in range(20):
        for x in range(40):
            t = y / 19
            L.a[y, x] = (150 - 70 * t, 212 - 60 * t, 84 - 30 * t)
    L.rect(0, 0, 40, 1, (222, 246, 150)); L.rect(0, 18, 40, 20, (40, 96, 34))
    lime = [".aaa.", "abcba", "acbca", "abcba", ".aaa."]
    for cx in (GAP1, GAP2):
        L.sprite(lime, cx, 9, {"a": (60, 130, 40), "b": (190, 236, 110), "c": (240, 255, 200)})
    for cx in (FRONT, BACK):
        L.text("LIME", cx, 5, (255, 255, 255))
        L.text("POP", cx, 11, (250, 246, 130))
    return L.shade()


# ------------------------------------------------------------------ пиво, бутылки, молоко, виски
def label_beer():
    L = Label((120, 200, 230))
    for y in range(20):
        for x in range(40):
            t = y / 19
            L.a[y, x] = (130 + 96 * t, 206 - 40 * t, 232 - 150 * t)          # небесный → золотой
    L.rect(0, 0, 40, 1, (230, 244, 250)); L.rect(0, 18, 40, 20, (150, 104, 40))
    hop = ["..a..", ".aba.", "abbba", ".aba.", "..a.."]
    for cx in (GAP1, GAP2):
        L.sprite(hop, cx, 9, {"a": (60, 120, 50), "b": (130, 190, 80)})
    for cx in (FRONT, BACK):
        L.text("HOP", cx, 4, (255, 255, 255))
        L.text("BEER", cx, 11, (255, 250, 236))
    return L.shade()

def bottle_body(base, alpha, band, band_rows, logo, logo_col, sub, sub_col, icon, icon_pal):
    """Пластиковая бутылка: полупрозрачный корпус с рёбрами и непрозрачная этикетка-лента."""
    a = np.zeros((16, 40, 4), np.float32)
    for y in range(16):
        for x in range(40):
            k = 1.12 if x % 5 == 1 else 0.92 if x % 5 == 4 else 1.0             # блик и тень на гранях
            rib = 0.9 if y in (2, 13) else 1.0
            a[y, x] = (base[0] * k * rib, base[1] * k * rib, base[2] * k * rib, alpha)
    L = Label(band); L.a = np.zeros((20, 40, 3), np.float32); L.a[:] = band
    y0, y1 = band_rows
    ty = (y1 - y0 - 5) // 2
    for cx in (FRONT, BACK):
        L.text(logo, cx, ty, logo_col)
    for cx in (GAP1, GAP2):
        L.sprite(icon, cx, (y1 - y0) // 2, icon_pal)
    a[y0:y1, :, :3] = L.a[0:y1 - y0]; a[y0:y1, :, 3] = 255
    a[y0, :, :3] *= 0.85; a[y1 - 1, :, :3] *= 0.85
    return a

def bottle_sheet(body, plastic, cap):
    t = np.zeros((64, 64, 4), np.float32)
    t[0:16, 0:40] = body
    for y in range(16, 24):                                                 # плечи и горлышко — тот же пластик
        for x in range(0, 40):
            k = 1.1 if x % 4 == 1 else 0.94
            t[y, x] = (plastic[0] * k, plastic[1] * k, plastic[2] * k, plastic[3])
    for y in range(24, 40):                                                 # крышка
        for x in range(0, 16):
            k = 0.9 if x % 3 == 0 else 1.0
            if y < 26: k *= 1.15
            t[y, x] = (cap[0] * k, cap[1] * k, cap[2] * k, 255)
    for y in range(40, 56):                                                 # дно
        for x in range(0, 16):
            t[y, x] = (plastic[0] * 0.85, plastic[1] * 0.85, plastic[2] * 0.85, plastic[3])
    return Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGBA")

def uvb(x0, y0, x1, y1): return [round(x0 / 4, 4), round(y0 / 4, 4), round(x1 / 4, 4), round(y1 / 4, 4)]   # лист 64x64

def plastic_bottle(cx, cz):
    els = []
    els += octagon(cx, cz, W * 0.9, 0, 0.6, lambda k: uvb(5 * k, 16, 5 * k + 5, 17), cap_down=uvb(0, 40, 16, 56), name="base")
    els += octagon(cx, cz, W, 0.6, 8.6, lambda k: uvb(5 * k, 0, 5 * k + 5, 16), cap_up=uvb(0, 40, 16, 56), name="body")
    els += octagon(cx, cz, W * 0.78, 8.6, 9.8, lambda k: uvb(4 * k, 17, 4 * k + 4, 20), cap_up=uvb(0, 40, 16, 56), name="shoulder")
    els += octagon(cx, cz, W * 0.46, 9.8, 11.4, lambda k: uvb(2 * k, 20, 2 * k + 2, 23), name="neck")
    els.append({"name": "collar", "from": [cx - 1.7, 11.0, cz - 1.7], "to": [cx + 1.7, 11.3, cz + 1.7],
                "faces": {d: face(uvb(0, 24, 16, 26)) for d in ("north", "south", "east", "west", "up", "down")}})
    els.append({"name": "cap", "from": [cx - 1.5, 11.3, cz - 1.5], "to": [cx + 1.5, 12.9, cz + 1.5],
                "faces": {d: face(uvb(0, 26, 12, 32) if d != "up" else uvb(0, 32, 12, 38)) for d in ("north", "south", "east", "west", "up")}})
    return els

def label_whiskey():
    t = np.zeros((32, 64, 4), np.float32)
    for y in range(32):
        for x in range(64):
            t[y, x] = (176, 92, 26, 205)                                     # янтарное стекло
    for y in range(0, 16):                                                  # бока корпуса: стекло с бликом
        for x in range(0, 44):
            k = 1.25 if x % 11 == 2 else 1.0
            t[y, x] = (186 * k, 98 * k, 30 * k, 205)
    for face_x in (0, 22):                                                  # этикетка спереди и сзади (11 px)
        for y in range(3, 13):
            for x in range(face_x + 1, face_x + 10):
                edge = y in (3, 12) or x in (face_x + 1, face_x + 9)
                t[y, x] = (110, 70, 34, 255) if edge else (238, 224, 190, 255)
        leaf = ["..a..", ".aaa.", "aabaa", ".aba.", "..b.."]                  # дубовый лист и строчки «текста»
        for j, row in enumerate(leaf):
            for q, ch in enumerate(row):
                if ch != ".": t[4 + j, face_x + 3 + q] = ((96, 120, 50, 255) if ch == "a" else (110, 70, 34, 255))
        for x in range(face_x + 3, face_x + 8): t[10, x] = (110, 70, 34, 255)
        for x in range(face_x + 3, face_x + 8): t[11, x] = (180, 120, 50, 255)
    for y in range(16, 32):                                                 # пробка — чёрная с золотой полосой
        for x in range(44, 56):
            t[y, x] = (30, 26, 24, 255) if y != 20 else (200, 160, 70, 255)
    return Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGBA")

def uvw(x0, y0, x1, y1): return [round(x0 / 4, 4), round(y0 / 2, 4), round(x1 / 4, 4), round(y1 / 2, 4)]   # лист 64x32

def whiskey_bottle(cx, cz):
    w = 5.5 / 2
    body = {"north": uvw(0, 0, 11, 16), "east": uvw(11, 0, 22, 16), "south": uvw(22, 0, 33, 16), "west": uvw(33, 0, 44, 16),
            "up": uvw(44, 0, 55, 11), "down": uvw(44, 0, 55, 11)}
    els = [{"name": "body", "from": [cx - w, 0, cz - w], "to": [cx + w, 8, cz + w], "faces": {d: face(u, "down" if d == "down" else None) for d, u in body.items()}}]
    els.append({"name": "shoulder", "from": [cx - 2.1, 8, cz - 2.1], "to": [cx + 2.1, 9, cz + 2.1],
                "faces": {d: face(uvw(0, 16, 8, 18)) for d in ("north", "south", "east", "west", "up")}})
    els.append({"name": "neck", "from": [cx - 0.9, 9, cz - 0.9], "to": [cx + 0.9, 12, cz + 0.9],
                "faces": {d: face(uvw(8, 16, 12, 22)) for d in ("north", "south", "east", "west")}})
    els.append({"name": "cork", "from": [cx - 1.05, 11.6, cz - 1.05], "to": [cx + 1.05, 13.6, cz + 1.05],
                "faces": {d: face(uvw(44, 16, 48, 20) if d != "up" else uvw(48, 22, 52, 26)) for d in ("north", "south", "east", "west", "up")}})
    return els

def milk_sheet():
    t = np.zeros((32, 64, 4), np.float32); t[..., 3] = 255
    blue, blue_d, white = (60, 150, 222), (40, 120, 196), (246, 244, 236)
    for fx in (0, 12, 24, 36):                                              # 4 стенки по 12x20
        for y in range(20):
            for x in range(fx, fx + 12):
                wave = 15 + int(1.6 * math.sin((x - fx) * 0.9 + fx)) - (2 if (x - fx) in (3, 8) else 0)
                t[y, x, :3] = blue if y >= wave else white
        if fx in (0, 24):                                                   # перед и зад: надпись и корова
            for i, ch in enumerate("MILK"):
                pass
    def text(t, s, x0, y0, c):
        for i, ch in enumerate(s):
            g = FONT.get(ch, FONT[" "])
            for j, row in enumerate(g):
                for q, b in enumerate(row):
                    if b == "1": t[y0 + j, x0 + i * 3 + q - (0 if i == 0 else 0), :3] = c
    for fx in (0, 24):
        cow = ["aa......aa",
               ".abbbbbba.",
               "..bbbbbb..",
               "..bcbbcb..",
               "..bbbbbb..",
               "..bddddb..",
               "..bdedeb..",
               "...bddb..."]
        pal = {"a": (196, 150, 110), "b": (255, 255, 255), "c": (30, 30, 40), "d": (240, 176, 186), "e": (180, 100, 120)}
        for j, row in enumerate(cow):
            for q, ch in enumerate(row):
                if ch != ".": t[3 + j, fx + 1 + q, :3] = pal[ch]
        for j, row in enumerate(cow):                                        # контур синим
            for q, ch in enumerate(row):
                if ch == "b":
                    nb = [(j + dj, q + dq) for dj, dq in ((0, 1), (0, -1), (1, 0), (-1, 0))]
                    if any(not (0 <= y_ < len(cow) and 0 <= x_ < len(row)) or cow[y_][x_] in ".a" for y_, x_ in nb):
                        t[3 + j, fx + 1 + q, :3] = blue_d
        for x in range(fx + 3, fx + 9, 2): t[1, x, :3] = blue                   # точечки-капли
    for y in range(0, 9):                                                   # скаты крыши
        for x in range(48, 60):
            t[y, x, :3] = blue if y > 0 else (120, 190, 240)
    for y in range(9, 18):                                                  # торцы крыши
        for x in range(48, 57):
            t[y, x, :3] = blue_d
    for y in range(20, 22):                                                 # гребень
        for x in range(48, 60):
            t[y, x, :3] = (236, 236, 236) if y == 20 else (210, 210, 214)
    # объём и фактура картона: светлее сверху/слева, темнее снизу/справа, обводка снизу, шум
    for (fx, fy, fw, fh) in ((0, 0, 12, 20), (12, 0, 12, 20), (24, 0, 12, 20), (36, 0, 12, 20), (48, 0, 12, 9), (48, 9, 9, 9)):
        for y in range(fh):
            for x in range(fw):
                k = (1.08 - 0.16 * y / max(1, fh - 1)) * (1.08 if x == 0 else 0.84 if x == fw - 1 else 1.0)
                if y == fh - 1: k *= 0.82
                k *= 1 + (h(fx + x, fy + y, 17) - 0.5) * 0.08
                t[fy + y, fx + x, :3] *= k
    for x in range(48, 60): t[4, x, :3] *= 0.86                             # сгиб на скате
    return Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGBA")

def milk_carton(cx, cz):
    w = 3.0
    a = 6 / math.sqrt(2)
    body = {"north": uvw(0, 0, 12, 20), "east": uvw(12, 0, 24, 20), "south": uvw(24, 0, 36, 20), "west": uvw(36, 0, 48, 20)}
    els = [{"name": "body", "from": [cx - w, 0, cz - w], "to": [cx + w, 10, cz + w],
            "faces": {**{d: face(u) for d, u in body.items()}, "down": face(uvw(48, 9, 57, 18), "down")}}]
    els.append({"name": "roof", "from": [cx - w + 0.05, 10 - a / 2, cz - a / 2], "to": [cx + w - 0.05, 10 + a / 2, cz + a / 2],
                "rotation": {"origin": [cx, 10, cz], "axis": "x", "angle": 45},
                "faces": {"up": face(uvw(48, 0, 60, 9)), "north": face(uvw(48, 0, 60, 9)),
                          "east": face(uvw(48, 9, 57, 18)), "west": face(uvw(48, 9, 57, 18))}})
    els.append({"name": "fin", "from": [cx - w, 12.9, cz - 0.3], "to": [cx + w, 13.8, cz + 0.3],
                "faces": {d: face(uvw(48, 20, 60, 22)) for d in ("north", "south", "east", "west", "up")}})
    return els


# ------------------------------------------------------------------ стиль уютных паков: ступенчатые бутылки-коробки, живые текстуры
def shade_face(a, x0, y0, w, h_, base, alpha=255, seed=1, light=1.0, outline=True):
    """Грань с объёмом: светлее сверху и слева, темнее к низу и правому краю, обводка, лёгкий шум."""
    for y in range(h_):
        for x in range(w):
            t = y / max(1, h_ - 1)
            k = (1.10 - 0.18 * t) * light
            if x == 0: k *= 1.12
            elif x == w - 1: k *= 0.80
            if outline and (y == h_ - 1): k *= 0.78
            if outline and y == 0: k *= 1.08
            k *= 1 + (h(x0 + x, y0 + y, seed) - 0.5) * 0.10
            a[y0 + y, x0 + x] = (base[0] * k, base[1] * k, base[2] * k, alpha)

def put(a, x0, y0, rows, pal):
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != ".": a[y0 + j, x0 + i] = pal[ch] + ((255,) if len(pal[ch]) == 3 else ())

class Sheet:
    """Лист 64x64 с автоматической раскладкой граней по строкам."""
    def __init__(self):
        self.a = np.zeros((64, 64, 4), np.float32); self.x = 0; self.y = 0; self.row = 0
    def alloc(self, w, h_):
        if self.x + w > 64: self.x = 0; self.y += self.row; self.row = 0
        r = (self.x, self.y); self.x += w; self.row = max(self.row, h_)
        return r
    def uv(self, x0, y0, w, h_): return [x0 / 4, y0 / 4, (x0 + w) / 4, (y0 + h_) / 4]
    def img(self): return Image.fromarray(np.clip(self.a, 0, 255).astype(np.uint8), "RGBA")

def tiered(cx, cz, tiers):
    """Бутылка из ступеней: tiers = [(ширина x, ширина z, y0, y1, {грань: uv}, имя)]."""
    els = []
    for (wx, wz, y0, y1, faces, name) in tiers:
        els.append({"name": name, "from": [round(cx - wx / 2, 4), y0, round(cz - wz / 2, 4)], "to": [round(cx + wx / 2, 4), y1, round(cz + wz / 2, 4)],
                    "faces": {d: face(u, "down" if d == "down" and y0 == 0 else None) for d, u in faces.items()}})
    return els

def make_bottle(spec):
    """spec: список ступеней (wx, wz, высота, painter(sheet, w_px, h_px, грань) -> (x, y)), снизу вверх."""
    sh = Sheet(); tiers = []; y = 0.0
    for (wx, wz, hh, paint, name) in spec:
        faces = {}
        for d in ("north", "south", "east", "west", "up", "down"):
            if d == "down" and y > 0: continue
            if d in ("up", "down"): pw, ph = int(round(wx * 2)), int(round(wz * 2))
            else: pw, ph = int(round((wx if d in ("north", "south") else wz) * 2)), int(round(hh * 2))
            x0, y0 = sh.alloc(pw, ph)
            paint(sh.a, x0, y0, pw, ph, d)
            faces[d] = sh.uv(x0, y0, pw, ph)
        tiers.append((wx, wz, round(y, 4), round(y + hh, 4), faces, name)); y += hh
    return sh, tiers, y

def glass(base, alpha, seed, label=None):
    """Покраска стекла/пластика; label(a, x0, y0, w, h, грань) рисует этикетку поверх на нужных гранях."""
    def p(a, x0, y0, w, h_, d):
        light = {"north": 1.0, "south": 0.92, "east": 0.86, "west": 0.95, "up": 1.12, "down": 0.7}[d]
        shade_face(a, x0, y0, w, h_, base, alpha, seed, light)
        if d not in ("up", "down") and w > 2:                               # блик стекла
            for yy in range(1, h_ - 1): a[y0 + yy, x0 + 1, :3] = np.minimum(255, a[y0 + yy, x0 + 1, :3] * 1.28)
        if label: label(a, x0, y0, w, h_, d)
    return p

def solid(base, seed, detail=None):
    def p(a, x0, y0, w, h_, d):
        light = {"north": 1.0, "south": 0.92, "east": 0.86, "west": 0.95, "up": 1.12, "down": 0.7}[d]
        shade_face(a, x0, y0, w, h_, base, 255, seed, light)
        if detail: detail(a, x0, y0, w, h_, d)
    return p

def band_label(c_band, c_edge, art, rows=(0.30, 0.78)):
    """Этикетка-лента на всех боковых гранях, рисунок art на передней и задней."""
    def lab(a, x0, y0, w, h_, d):
        if d in ("up", "down"): return
        r0, r1 = int(h_ * rows[0]), int(h_ * rows[1])
        for yy in range(r0, r1):
            for xx in range(w):
                k = (1.06 if xx == 0 else 0.82 if xx == w - 1 else 1.0) * (1 + (h(x0 + xx, y0 + yy, 5) - 0.5) * 0.08)
                c = c_edge if yy in (r0, r1 - 1) else c_band
                a[y0 + yy, x0 + xx] = (c[0] * k, c[1] * k, c[2] * k, 255)
        if d in ("north", "south") and art: art(a, x0, y0 + r0, w, r1 - r0)
    return lab

def art_drop(a, x0, y0, w, h_):
    put(a, x0 + w // 2 - 2, y0 + max(1, h_ // 2 - 2), ["..a..", ".aba.", "abbba", ".aaa."], {"a": (40, 110, 196), "b": (150, 206, 250)})

def art_kiwi(a, x0, y0, w, h_):
    put(a, x0 + w // 2 - 2, y0 + max(1, h_ // 2 - 2), [".aaa.", "abcba", "acdca", "abcba", ".aaa."],
        {"a": (110, 80, 40), "b": (130, 200, 70), "c": (30, 30, 20), "d": (236, 250, 206)})

def art_oak(a, x0, y0, w, h_):
    for xx in range(1, w - 1):                                              # рамочка этикетки
        a[y0 + 1, x0 + xx, :3] = (150, 110, 60); a[y0 + h_ - 2, x0 + xx, :3] = (150, 110, 60)
    put(a, x0 + w // 2 - 2, y0 + 2, ["..a..", ".aaa.", "aabaa", ".aba.", "..b.."], {"a": (100, 124, 52), "b": (110, 72, 36)})
    for xx in range(2, w - 2): a[y0 + h_ - 3, x0 + xx, :3] = (120, 80, 40) if xx % 2 else (170, 130, 80)

def bottle_water():
    return make_bottle([
        (4.6, 4.6, 7.0, glass((150, 198, 236), 150, 21, band_label((244, 248, 252), (90, 150, 210), art_drop)), "body"),
        (3.6, 3.6, 1.0, glass((150, 198, 236), 150, 22), "shoulder"),
        (2.0, 2.0, 1.6, glass((160, 206, 240), 150, 23), "neck"),
        (2.4, 2.4, 1.2, solid((50, 110, 200), 24), "cap")])

def bottle_kiwi():
    return make_bottle([
        (4.6, 4.6, 7.0, glass((106, 186, 60), 200, 31, band_label((252, 236, 130), (200, 120, 40), art_kiwi)), "body"),
        (3.6, 3.6, 1.0, glass((106, 186, 60), 200, 32), "shoulder"),
        (2.0, 2.0, 1.6, glass((116, 196, 70), 200, 33), "neck"),
        (2.4, 2.4, 1.2, solid((44, 90, 34), 34), "cap")])

def bottle_whiskey():
    return make_bottle([
        (4.6, 3.2, 7.5, glass((186, 100, 34), 215, 41, band_label((238, 222, 186), (120, 80, 40), art_oak, (0.26, 0.80))), "body"),
        (3.4, 2.4, 1.0, glass((186, 100, 34), 215, 42), "shoulder"),
        (1.6, 1.6, 2.6, glass((176, 96, 34), 215, 43), "neck"),
        (2.0, 2.0, 1.2, solid((40, 32, 28), 44, lambda a, x0, y0, w, h_, d: None if d in ("up", "down") else
                              [a.__setitem__((y0, x0 + xx), (196, 156, 70, 255)) for xx in range(w)]), "cork")])

def sheet(label):
    t = np.zeros((SH, SW, 4), np.float32)
    t[0:20, 0:40, :3] = label; t[0:20, 0:40, 3] = 255
    for y in range(32):                                                     # металл: крышка, дно, горлышко, ключ
        for x in range(40, 64):
            n = (h(x, y, 11) - 0.5) * 10
            t[y, x] = (196 + n, 198 + n, 204 + n, 255) if y < 16 else (150 + n, 152 + n, 158 + n, 255)
    for y in range(20, 24):
        for x in range(0, 40):
            k = (1.15, 1.0, 0.86, 0.78)[y - 20]
            t[y, x] = (186 * k, 188 * k, 194 * k, 255)
    for y in range(0, 8):
        for x in range(56, 64):
            edge = x in (56, 63) or y in (0, 7)
            hole = 58 <= x <= 61 and 2 <= y <= 3
            c = (120, 122, 128) if hole else (226, 228, 232) if not edge else (160, 162, 168)
            t[y, x] = c + (255,)
    return Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGBA")

def uv(x0, y0, x1, y1): return [round(x0 * 16 / SW, 4), round(y0 * 16 / SH, 4), round(x1 * 16 / SW, 4), round(y1 * 16 / SH, 4)]
def face(u, cull=None):
    f = {"uv": u, "texture": "#t"}
    if cull: f["cullface"] = cull
    return f

def octagon(cx, cz, w, y0, y1, side, cap_up=None, cap_down=None, name="can"):
    """Восьмигранник из 4 элементов; side(k) — uv грани k (k=0 — восток, дальше по часовой, если смотреть сверху)."""
    s = w * math.tan(math.radians(22.5))
    els = []
    for i, (dx, dz, rot, faces) in enumerate((
            (w, s, 0, {"east": 0, "west": 4}), (s, w, 0, {"north": 2, "south": 6}),
            (w, s, 45, {"east": 1, "west": 5}), (s, w, 45, {"south": 7, "north": 3}))):
        st = i * 0.003                                                      # крышки чуть разной высоты — без мерцания
        fs = {d: face(side(k)) for d, k in faces.items()}
        if cap_up: fs["up"] = face(cap_up)
        if cap_down: fs["down"] = face(cap_down, "down" if y0 <= 0.001 else None)
        e = {"name": name, "from": [round(cx - dx / 2, 4), round(y0 - st, 4), round(cz - dz / 2, 4)],
             "to": [round(cx + dx / 2, 4), round(y1 + st, 4), round(cz + dz / 2, 4)], "faces": fs}
        if rot: e["rotation"] = {"origin": [cx, (y0 + y1) / 2, cz], "axis": "y", "angle": rot}
        els.append(e)
    return els

def can(cx, cz):
    lid, bot, tab = uv(40, 0, 56, 16), uv(40, 16, 56, 32), uv(56, 0, 64, 8)
    els = []
    els += octagon(cx, cz, W * 0.86, 0, Y0, lambda k: uv(5 * k, 21, 5 * k + 5, 23), cap_down=bot, name="bottom")
    els += octagon(cx, cz, W, Y0, Y1, lambda k: uv(5 * k, 0, 5 * k + 5, 20), cap_up=lid, cap_down=bot, name="body")
    els += octagon(cx, cz, W * 0.84, Y1, YN, lambda k: uv(5 * k, 20, 5 * k + 5, 22), cap_up=lid, name="neck")
    t0 = YN + 0.01
    els.append({"name": "tab", "from": [cx - 0.75, t0, cz - 1.7], "to": [cx + 0.75, t0 + 0.2, cz + 0.3],
                "faces": {d: face(tab) for d in ("up", "north", "south", "east", "west")}})
    return els

POS = {1: [(8, 8)], 2: [(4.75, 8), (11.25, 8)], 3: [(4.75, 5), (11.25, 5), (8, 11.25)],
       4: [(4.75, 4.75), (11.25, 4.75), (4.75, 11.25), (11.25, 11.25)]}

DISPLAY = {
    "gui": {"rotation": [22, 200, 0], "translation": [0, 1.6, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 1, 0], "scale": [0.9, 0.9, 0.9]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 6, 0], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [5, 200, 0], "translation": [0, 2.2, 1.6], "scale": [0.55, 0.55, 0.55]},
    "thirdperson_lefthand": {"rotation": [5, 160, 0], "translation": [0, 2.2, 1.6], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, 160, 8], "translation": [1.2, 3.2, 1.0], "scale": [0.68, 0.68, 0.68]},
    "firstperson_lefthand": {"rotation": [0, 200, -8], "translation": [1.2, 3.2, 1.0], "scale": [0.68, 0.68, 0.68]},
}

DRINKS = {
    # имя: (вид, текстура, en, ru, эффекты, остаётся, высота хитбокса)
    "rubi_cola": ("can", label_rubi, "Rubi Cola", "Руби-кола", "speed:400", "can", 11.5),
    "polar_cola": ("can", label_polar, "Polar Cola", "Полар-кола", "haste:400", "can", 11.5),
    "sunny_soda": ("can", label_sunny, "Sunny Soda", "Санни апельсиновая", "regeneration:100", "can", 11.5),
    "lime_pop": ("can", label_lime, "Lime Pop", "Лайм-поп", "jump:400", "can", 11.5),
    "hop_beer": ("can", label_beer, "Hop Beer", "Пиво «Хмель»", "strength:300,nausea:100", "can", 11.5),
    "spring_water": ("bottle", lambda: bottle_sheet(
        bottle_body((150, 200, 240), 140, (240, 248, 255), (5, 11), "AQUA", (40, 120, 200), None, None,
                    ["..a..", ".aba.", "abbba", ".aaa."], {"a": (40, 120, 200), "b": (140, 200, 250)}),
        (160, 206, 242, 130), (40, 110, 200)), "Spring Water", "Родниковая вода", "", "bottle", 13.0),
    "kiwi_fizz": ("bottle", lambda: bottle_sheet(
        bottle_body((110, 200, 60), 190, (250, 236, 120), (4, 12), "KIWI", (60, 110, 30), "FIZZ", (200, 80, 40),
                    [".aaa.", "abcba", "acdca", "abcba", ".aaa."], {"a": (110, 80, 40), "b": (120, 200, 60), "c": (30, 30, 20), "d": (230, 250, 200)}),
        (110, 200, 60, 180), (40, 90, 30)), "Kiwi Fizz", "Киви-физз", "night_vision:600", "bottle", 13.0),
    "old_oak": ("whiskey", label_whiskey, "Old Oak Whiskey", "Виски «Старый дуб»", "resistance:400,nausea:160", "glass", 13.6),
    "milk_carton": ("carton", milk_sheet, "Milk", "Молоко", "cure", "none", 13.8),
}

def empty_can_icon():
    im = np.zeros((32, 32, 4), np.uint8)
    pts = [(10, 9), (22, 7), (24, 12), (21, 16), (24, 21), (21, 26), (9, 25), (11, 20), (8, 15), (11, 12)]
    from PIL import ImageDraw
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    d.polygon(pts, fill=(176, 178, 186, 255), outline=(96, 98, 106, 255))
    d.line([(11, 12), (21, 16)], fill=(130, 132, 140, 255)); d.line([(11, 20), (21, 21)], fill=(130, 132, 140, 255))
    d.line([(12, 10), (20, 9)], fill=(226, 228, 234, 255)); d.line([(10, 17), (16, 18)], fill=(214, 216, 222, 255))
    d.rectangle([13, 13, 18, 15], fill=(196, 40, 52, 255))
    return img

for d in ("textures/block", "textures/item", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
os.makedirs(f"{D_}/loot_table/blocks", exist_ok=True)
lang = {"en_us": {}, "ru_ru": {}}
quads = 0
BOTTLES = {"spring_water": bottle_water, "kiwi_fizz": bottle_kiwi, "old_oak": bottle_whiskey}
MODEL = {"can": can, "carton": milk_carton}
RENDER = {"can": "minecraft:cutout", "carton": "minecraft:cutout", "bottle": "minecraft:translucent", "whiskey": "minecraft:translucent"}
def display_for(kind):
    d = json.loads(json.dumps(DISPLAY))
    if kind != "can":                                                       # высокие — чуть мельче и ниже
        d["gui"] = {"rotation": [22, 200, 0], "translation": [0, 0.6, 0], "scale": [0.82, 0.82, 0.82]}
        for k in ("firstperson_righthand", "firstperson_lefthand"): d[k]["scale"] = [0.6, 0.6, 0.6]
    return d
for name, (kind, lab, en, ru, eff, conv, height) in DRINKS.items():
    if name in BOTTLES:
        sh, tiers, top = BOTTLES[name]()
        sh.img().save(f"{A_}/textures/block/{name}.png")
        MODEL[name] = (lambda tiers_: lambda x, z: tiered(x, z, tiers_))(tiers)
    else:
        img = lab()
        (img if isinstance(img, Image.Image) else sheet(img)).save(f"{A_}/textures/block/{name}.png")
    variants = {}
    for n, pos in POS.items():
        els = [e for (x, z) in pos for e in MODEL.get(name, MODEL.get(kind))(x, z)]
        quads += sum(len(e["faces"]) for e in els)
        m = {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": RENDER[kind],
             "textures": {"t": f"{MOD}:block/{name}", "particle": f"{MOD}:block/{name}"}, "elements": els}
        if n == 1: m["display"] = display_for(kind)
        json.dump(m, open(f"{A_}/models/block/{name}_{n}.json", "w"), separators=(",", ":"))
        for f, r in {"north": 0, "east": 90, "south": 180, "west": 270}.items():
            v = {"model": f"{MOD}:block/{name}_{n}"}
            if r: v["y"] = r
            variants[f"count={n},facing={f}"] = v
    json.dump({"variants": variants}, open(f"{A_}/blockstates/{name}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/{name}_1"}, open(f"{A_}/models/item/{name}.json", "w"), indent=2)
    lang["en_us"][f"block.{MOD}.{name}"] = en; lang["ru_ru"][f"block.{MOD}.{name}"] = ru
    entries = [{"type": "minecraft:item", "name": f"{MOD}:{name}", "functions": [
        {"function": "minecraft:set_count", "count": c, "conditions": [{"condition": "minecraft:block_state_property", "block": f"{MOD}:{name}", "properties": {"count": str(c)}}]}
        for c in (2, 3, 4)]}]
    json.dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": entries}]}, open(f"{D_}/loot_table/blocks/{name}.json", "w"), indent=2)
empty_can_icon().save(f"{A_}/textures/item/empty_can.png")
def empty_bottle_icon():
    from PIL import ImageDraw
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    d.rectangle([11, 10, 20, 27], fill=(200, 226, 246, 170), outline=(120, 160, 200, 255))
    d.polygon([(11, 10), (13, 7), (18, 7), (20, 10)], fill=(200, 226, 246, 170), outline=(120, 160, 200, 255))
    d.rectangle([14, 3, 17, 6], fill=(60, 120, 200, 255))
    d.line([(13, 12), (13, 25)], fill=(240, 250, 255, 220))
    return img
empty_bottle_icon().save(f"{A_}/textures/item/empty_bottle.png")
json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/empty_bottle"}}, open(f"{A_}/models/item/empty_bottle.json", "w"), indent=2)
json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/empty_can"}}, open(f"{A_}/models/item/empty_can.json", "w"), indent=2)
lang["en_us"].update({"item.perekus.empty_bottle": "Empty Plastic Bottle", "tooltip.perekus.effect.cure": "Clears all effects, like milk",
                      "tooltip.perekus.effect.water": "Simply refreshing", "tooltip.perekus.effect.strength": "Strength (and a little dizzy)",
                      "tooltip.perekus.effect.resistance": "Resistance (and very dizzy)", "tooltip.perekus.effect.night_vision": "Night Vision",
                      "item.perekus.empty_can": "Empty Can", "itemGroup.perekus.food": "Snacks",
                      "tooltip.perekus.can": "Right-click: drink · Shift+right-click a block: put down · empty hand on a can: pick up",
                      "tooltip.perekus.effect.speed": "Fizzy boost: Speed", "tooltip.perekus.effect.haste": "Ice cold: Haste",
                      "tooltip.perekus.effect.regeneration": "Vitamin sun: Regeneration", "tooltip.perekus.effect.jump": "Bouncy bubbles: Jump Boost"})
lang["ru_ru"].update({"item.perekus.empty_bottle": "Пустая бутылка", "tooltip.perekus.effect.cure": "Снимает все эффекты, как молоко",
                      "tooltip.perekus.effect.water": "Просто освежает", "tooltip.perekus.effect.strength": "Сила (и немного кружится голова)",
                      "tooltip.perekus.effect.resistance": "Сопротивление (и сильно кружится голова)", "tooltip.perekus.effect.night_vision": "Ночное зрение",
                      "item.perekus.empty_can": "Пустая банка", "itemGroup.perekus.food": "Перекус",
                      "tooltip.perekus.can": "ПКМ — выпить · Shift+ПКМ по блоку — поставить · пустой рукой по банке — забрать",
                      "tooltip.perekus.effect.speed": "Бодрые пузырьки: скорость", "tooltip.perekus.effect.haste": "Ледяная: спешка",
                      "tooltip.perekus.effect.regeneration": "Солнечные витамины: регенерация", "tooltip.perekus.effect.jump": "Прыгучие пузырьки: прыгучесть"})
os.makedirs(f"{A_}/lang", exist_ok=True)
for lg, d in lang.items():
    lp = f"{A_}/lang/{lg}.json"
    cur = json.load(open(lp, encoding="utf-8")) if os.path.exists(lp) else {}
    cur.update(d)
    json.dump(cur, open(lp, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
J = f"{root}/src/main/java/com/perekus/gen"
os.makedirs(J, exist_ok=True)
with open(f"{J}/DrinkList.java", "w") as f:
    f.write("// GENERATED by perekus/tools/gen_drinks.py — do not edit by hand.\npackage com.perekus.gen;\n\nimport java.util.List;\n\n")
    f.write("public final class DrinkList {\n    private DrinkList() {}\n\n    /** Имя; эффекты «эффект:тики,…» или cure; тара, что остаётся (can, bottle, glass, none); высота хитбокса. */\n    public record Drink(String name, String effects, String leaves, double height) {}\n\n")
    f.write("    public static final List<Drink> DRINKS = List.of(" + ", ".join(f'new Drink("{n}", "{v[4]}", "{v[5]}", {v[6]})' for n, v in DRINKS.items()) + ");\n}\n")
print("drinks:", len(DRINKS), "quads:", quads, "per can:", sum(len(e["faces"]) for e in can(8, 8)))
