"""Обои в стиле «жидкого стекла»: градиентный фон и несколько изогнутых стеклянных лент с преломлением,
бликом по верхней кромке, радужной каймой и мягкой тенью. 480x320, лёгкий упорядоченный дизеринг (как у пиксельных
обоев). Подключается из gen_os.py; можно запустить отдельно для просмотра."""
import math
import numpy as np
from PIL import Image

W, H = 480, 320
BAYER4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]], dtype=np.float32)


def _c(t):
    return np.array(t, dtype=np.float32) / 255.0


def render(bg_a, bg_b, glow, ribbons, seed=1):
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    # фон: диагональный градиент + мягкое свечение
    t = np.clip((xx / W) * 0.55 + (yy / H) * 0.45, 0, 1)[..., None]
    img = _c(bg_a) * (1 - t) + _c(bg_b) * t
    gx, gy, gr, gc = glow
    d = np.sqrt((xx - gx) ** 2 + (yy - gy) ** 2) / gr
    img = img + _c(gc) * np.clip(1 - d, 0, 1)[..., None] ** 2 * 0.4
    for (base, amp, period, phase, tilt, thick, color, strength) in ribbons:
        xs = np.arange(W, dtype=np.float32)
        center = base + amp * np.sin(2 * math.pi * xs / period + phase) + tilt * (xs - W / 2)
        th = thick * (1 + 0.28 * np.sin(2 * math.pi * xs / (period * 0.7) + phase * 1.7))
        top, bot = center - th / 2, center + th / 2
        top2, bot2 = top[None, :], bot[None, :]
        inside = (yy >= top2) & (yy < bot2)
        # тень под лентой — на то, что за ней
        sh = np.clip(1 - (yy - bot2) / 14, 0, 1) * (yy >= bot2)
        img = img * (1 - 0.22 * sh[..., None])
        # положение внутри ленты 0 (верх) .. 1 (низ)
        k = np.clip((yy - top2) / np.maximum(1, bot2 - top2), 0, 1)
        # преломление: фон внутри ленты сдвинут и чуть увеличен
        shift = ((k - 0.5) * th[None, :] * 0.45).astype(np.int32)
        sy = np.clip(yy.astype(np.int32) - shift, 0, H - 1)
        sx = np.clip(xx.astype(np.int32) + (shift // 2), 0, W - 1)
        refr = img[sy, sx]
        col = _c(color)
        body = refr * (1 - strength) + col * strength
        body = body + (1 - k[..., None]) * 0.18                        # светлее к верху
        body = body - (k[..., None] ** 3) * 0.12                       # тень у нижней кромки
        # блик у верхней кромки и светлая нижняя кромка
        dt = yy - top2
        db = bot2 - yy
        spec = np.exp(-(dt / 1.6) ** 2) * 0.9 + np.exp(-((dt - 5) / 3.5) ** 2) * 0.12
        rim_b = np.exp(-(db / 1.4) ** 2) * 0.35
        body = body + (spec + rim_b)[..., None]
        # радужная кайма (как у стекла macOS): розовый сверху, голубой снизу
        fr = np.exp(-((dt - 2.5) / 1.3) ** 2)[..., None] * _c((255, 120, 200)) * 0.25
        fb = np.exp(-((db - 2.5) / 1.3) ** 2)[..., None] * _c((90, 220, 255)) * 0.3
        body = body + fr + fb
        img = np.where(inside[..., None], body, img)
    img = np.clip(img, 0, 1) * 255
    # упорядоченный дизеринг с шагом 4
    tb = (BAYER4[(np.arange(H) & 3)[:, None], (np.arange(W) & 3)[None, :]] + 0.5) / 16.0
    q = np.floor(img / 4 + tb[..., None]) * 4
    return Image.fromarray(np.clip(q, 0, 255).astype(np.uint8), "RGB")


# name, ru, en, bg_a, bg_b, glow(x, y, r, color), ribbons(base, amp, period, phase, tilt, thick, color, strength)
GLASS_WALLS = [
    ("ice", "Лёд", "Ice", (24, 92, 214), (150, 210, 255), (360, 60, 260, (190, 235, 255)), [
        (210, 26, 560, 0.4, -0.12, 70, (120, 190, 255), 0.35),
        (150, 22, 480, 2.4, -0.08, 54, (170, 220, 255), 0.3),
        (270, 18, 420, 4.0, -0.15, 60, (60, 130, 240), 0.4)]),
    ("amethyst", "Аметист", "Amethyst", (60, 30, 150), (214, 150, 255), (110, 70, 260, (255, 190, 255)), [
        (190, 30, 600, 1.2, 0.1, 76, (170, 120, 255), 0.35),
        (120, 20, 500, 3.3, 0.06, 50, (230, 180, 255), 0.3),
        (270, 16, 430, 5.1, 0.12, 58, (120, 70, 220), 0.4)]),
    ("rose", "Роза", "Rose", (255, 110, 150), (255, 210, 180), (380, 80, 240, (255, 240, 220)), [
        (200, 28, 540, 0.8, -0.1, 72, (255, 150, 190), 0.35),
        (130, 18, 460, 2.9, -0.05, 50, (255, 200, 210), 0.28),
        (275, 18, 400, 4.6, -0.13, 58, (230, 80, 140), 0.4)]),
    ("mint", "Мята", "Mint", (14, 130, 120), (170, 240, 210), (120, 60, 250, (220, 255, 235)), [
        (205, 26, 580, 2.0, 0.09, 72, (110, 220, 190), 0.35),
        (140, 20, 470, 0.3, 0.05, 50, (180, 250, 225), 0.3),
        (272, 16, 410, 3.8, 0.12, 58, (30, 160, 140), 0.4)]),
    ("amber", "Янтарь", "Amber", (240, 110, 20), (255, 220, 130), (360, 70, 250, (255, 245, 200)), [
        (200, 28, 560, 1.6, -0.11, 72, (255, 180, 80), 0.35),
        (135, 18, 470, 3.6, -0.06, 50, (255, 220, 150), 0.3),
        (272, 18, 420, 0.6, -0.14, 60, (220, 100, 30), 0.4)]),
    ("graphite", "Графит", "Graphite", (12, 14, 22), (70, 76, 94), (130, 70, 260, (120, 130, 170)), [
        (205, 26, 560, 0.9, 0.1, 72, (110, 118, 140), 0.3),
        (135, 20, 480, 2.7, 0.05, 50, (150, 156, 176), 0.25),
        (272, 16, 420, 4.4, 0.13, 58, (50, 54, 70), 0.35)]),
]

if __name__ == "__main__":
    out = Image.new("RGB", (W * 3, H * 2))
    for i, (n, ru, en, a, b, glow, rib) in enumerate(GLASS_WALLS):
        out.paste(render(a, b, glow, rib), ((i % 3) * W, (i // 3) * H))
    out.save("/tmp/glass_walls.png")
