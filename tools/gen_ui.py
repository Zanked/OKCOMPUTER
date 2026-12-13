"""Lagoon OS UI generator.

Writes (into <project-root>):
  textures/gui/os/wall_*.png      6 wallpapers, 480x320 (2x of the 240x160 OS canvas)
  textures/gui/os/ov_*.png        static glass layers per app (transparent), 480x320
  textures/gui/os/atlas.png       dynamic sprites (buttons, icons, 9-slices), 256x256
  java .../client/os/gen/OsLayout.java + OsAtlas.java   coordinates used by the Java UI (single source of truth)
  lang strings for the OS (ru_ru / en_us), each checked against its box with Minecraft font advances

All coordinates are texture pixels of the 480x320 canvas (1 OS unit = 2 px). Text positions must be even
(text is drawn at OS-unit resolution), widths are checked as Minecraft's Font.width() would measure them.

usage: python3 tools/gen_ui.py <project-root>
"""
import json, math, os, random, sys
import cairocffi as cairo
from PIL import Image

ROOT = sys.argv[1]
HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = f"{ROOT}/src/main/resources/assets/retrotech"
TEX = f"{ASSETS}/textures/gui/os"
JAVA = f"{ROOT}/src/main/java/com/retrotech/client/os/gen"
os.makedirs(TEX, exist_ok=True); os.makedirs(JAVA, exist_ok=True)
W, H = 480, 320

# ===================================================================== text metrics (Minecraft default font)
ADV = json.load(open(f"{HERE}/mc_font_widths.json"))["advance"]
def mc_width_px(s, bold=False):
    """Font.width() in font px (= OS units), x2 for canvas px. Unknown glyphs count as 8 to stay safe."""
    return 2 * sum(ADV.get(c, 8) + (1 if bold else 0) for c in s)

STRINGS = {}   # key -> (ru, en, max_px, bold)
def S(key, ru, en, max_px, bold=False):
    for lang, s in (("ru", ru), ("en", en)):
        w = mc_width_px(s, bold)
        assert w <= max_px, f"[{lang}] '{s}' is {w}px, box is {max_px}px ({key})"
    STRINGS[key] = (ru, en, max_px, bold)
    return key

# ===================================================================== drawing helpers (cairo, px)
def surface(): s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H); return s, cairo.Context(s)
def to_image(s):
    import numpy as np
    s.flush()
    im = Image.frombuffer("RGBA", (s.get_width(), s.get_height()), bytes(s.get_data()), "raw", "BGRA", 0, 1)
    a = np.array(im).astype(np.float32); al = a[:, :, 3:4] / 255.0
    a[:, :, :3] = np.where(al > 0, a[:, :, :3] / np.maximum(al, 1e-6), 0)
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGBA")
def rr(c, x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    c.new_sub_path()
    c.arc(x + w - r, y + r, r, -math.pi / 2, 0); c.arc(x + w - r, y + h - r, r, 0, math.pi / 2)
    c.arc(x + r, y + h - r, r, math.pi / 2, math.pi); c.arc(x + r, y + r, r, math.pi, 1.5 * math.pi); c.close_path()
def glass(c, x, y, w, h, r=14, a=1.3):
    c.save()
    for i in range(5, 0, -1):
        rr(c, x + 1, y + 3, w, h, r); c.set_source_rgba(0.0, 0.2, 0.35, 0.03 * a); c.set_line_width(i * 2); c.stroke()
    rr(c, x, y, w, h, r)
    g = cairo.LinearGradient(0, y, 0, y + h)
    g.add_color_stop_rgba(0, 1, 1, 1, 0.42 * a); g.add_color_stop_rgba(0.45, 0.9, 0.97, 1, 0.20 * a); g.add_color_stop_rgba(1, 0.85, 0.95, 1, 0.28 * a)
    c.set_source(g); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.9); c.set_line_width(2); c.stroke()
    c.save(); rr(c, x, y, w, h, r); c.clip()
    c.new_path(); c.move_to(x, y); c.line_to(x + w, y); c.line_to(x + w, y + min(h * 0.35, 40))
    c.curve_to(x + w * 0.6, y + min(h * 0.45, 52), x + w * 0.3, y + min(h * 0.32, 38), x, y + min(h * 0.5, 60)); c.close_path()
    g2 = cairo.LinearGradient(0, y, 0, y + min(h * 0.5, 60)); g2.add_color_stop_rgba(0, 1, 1, 1, 0.40 * a); g2.add_color_stop_rgba(1, 1, 1, 1, 0.0)
    c.set_source(g2); c.fill(); c.restore(); c.restore()
def orb(c, cx, cy, r, c1, c2):
    g = cairo.LinearGradient(0, cy - r, 0, cy + r); g.add_color_stop_rgb(0, *c1); g.add_color_stop_rgb(1, *c2)
    c.arc(cx, cy, r, 0, 2 * math.pi); c.set_source(g); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.85); c.set_line_width(1.5); c.stroke()
    c.save(); c.translate(cx, cy - r * 0.45); c.scale(r * 0.75, r * 0.45); c.arc(0, 0, 1, 0, 2 * math.pi); c.restore()
    g2 = cairo.LinearGradient(0, cy - r, 0, cy); g2.add_color_stop_rgba(0, 1, 1, 1, 0.75); g2.add_color_stop_rgba(1, 1, 1, 1, 0.05)
    c.set_source(g2); c.fill()
BLUE = ((0.55, 0.85, 1), (0.1, 0.48, 0.95)); GREEN = ((0.75, 1.0, 0.5), (0.15, 0.68, 0.1)); WHITE = ((1, 1, 1), (0.72, 0.85, 0.98))
def green_orb(c, cx, cy, r):
    orb(c, cx, cy, r, *GREEN); c.arc(cx, cy, r + 1.5, 0, 2 * math.pi); c.set_source_rgba(0.6, 1, 0.5, 0.35); c.set_line_width(2.5); c.stroke()
def ring(c, cx, cy, r):
    c.arc(cx, cy, r, 0, 2 * math.pi)
    g = cairo.LinearGradient(0, cy - r, 0, cy + r); g.add_color_stop_rgba(0, 1, 1, 1, 0.45); g.add_color_stop_rgba(1, 0.8, 0.95, 1, 0.12)
    c.set_source(g); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(2); c.stroke()
def tile(c, x, y, s, c1, c2):
    rr(c, x, y, s, s, s * 0.26)
    g = cairo.LinearGradient(0, y, 0, y + s); g.add_color_stop_rgb(0, *c1); g.add_color_stop_rgb(1, *c2)
    c.set_source(g); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.9); c.set_line_width(1.5); c.stroke()
    c.save(); rr(c, x, y, s, s, s * 0.26); c.clip()
    c.translate(x + s / 2, y + s * 0.12); c.scale(s * 0.62, s * 0.36); c.arc(0, 0, 1, 0, 2 * math.pi); c.restore()
    g2 = cairo.LinearGradient(0, y, 0, y + s * 0.5); g2.add_color_stop_rgba(0, 1, 1, 1, 0.7); g2.add_color_stop_rgba(1, 1, 1, 1, 0.05)
    c.set_source(g2); c.fill()
def white(c, w=2):
    c.set_source_rgb(1, 1, 1); c.set_line_width(w); c.set_line_cap(cairo.LINE_CAP_ROUND); c.set_line_join(cairo.LINE_JOIN_ROUND); c.stroke()
def divider(c, x0, x1, y):
    c.move_to(x0, y + 0.5); c.line_to(x1, y + 0.5); c.set_source_rgba(1, 1, 1, 0.6); c.set_line_width(1); c.stroke()

# ---- glyphs (white), centred at cx, cy
def g_play(c, cx, cy, s, col=(1, 1, 1)):
    c.set_source_rgb(*col); c.move_to(cx - s * 0.28, cy - s * 0.4); c.line_to(cx + s * 0.42, cy); c.line_to(cx - s * 0.28, cy + s * 0.4); c.close_path(); c.fill()
def g_pause(c, cx, cy, s, col=(1, 1, 1)):
    c.set_source_rgb(*col); rr(c, cx - s * 0.35, cy - s * 0.4, s * 0.25, s * 0.8, 1.5); c.fill(); rr(c, cx + s * 0.1, cy - s * 0.4, s * 0.25, s * 0.8, 1.5); c.fill()
def g_skip(c, cx, cy, s, d):
    c.set_source_rgb(1, 1, 1)
    c.move_to(cx - d * s * 0.4, cy - s * 0.5); c.line_to(cx + d * s * 0.35, cy); c.line_to(cx - d * s * 0.4, cy + s * 0.5); c.close_path(); c.fill()
    c.rectangle(cx + d * s * 0.35 - (s * 0.16 if d > 0 else 0), cy - s * 0.5, s * 0.16, s); c.fill()
def g_note(c, cx, cy, s):
    u = s / 30; c.set_source_rgb(1, 1, 1); c.set_line_width(2.2 * u); c.set_line_cap(cairo.LINE_CAP_ROUND)
    c.move_to(cx - 3 * u, cy + 6 * u); c.line_to(cx - 3 * u, cy - 8 * u); c.line_to(cx + 7 * u, cy - 10 * u); c.line_to(cx + 7 * u, cy + 4 * u); c.stroke()
    for (ox, oy) in ((-6, 6), (4, 4)):
        c.save(); c.translate(cx + ox * u, cy + oy * u); c.scale(3.6 * u, 2.8 * u); c.arc(0, 0, 1, 0, 2 * math.pi); c.restore(); c.fill()
def g_gear(c, cx, cy, s, hole=(0.45, 0.52, 0.66)):
    u = s / 30; n, ro, ri = 8, 10 * u, 7.2 * u
    for k in range(n * 2):
        a0 = k * math.pi / n; c.arc(cx, cy, ro if k % 2 == 0 else ri, a0, a0 + math.pi / n)
    c.close_path(); c.set_source_rgb(1, 1, 1); c.fill()
    c.set_source_rgb(*hole); c.arc(cx, cy, 3.6 * u, 0, 2 * math.pi); c.fill()
def g_burger(c, cx, cy, s):
    u = s / 30; c.set_source_rgb(1, 1, 1)
    c.arc(cx + 1 * u, cy - 1 * u, 8 * u, math.pi, 2 * math.pi); c.close_path(); c.fill()
    rr(c, cx - 7 * u, cy + 1 * u, 16 * u, 2.6 * u, 1.3 * u); c.fill(); rr(c, cx - 7 * u, cy + 4.6 * u, 16 * u, 3.2 * u, 1.6 * u); c.fill()
    c.set_line_width(1.6 * u)
    for k, yy in enumerate((-3, 1, 5)): c.move_to(cx - 13 * u, cy + yy * u); c.line_to(cx - (10 - k) * u, cy + yy * u)
    c.stroke()
def g_wrench(c, cx, cy, s, cut=(0.1, 0.6, 0.6)):
    u = s / 30; c.set_source_rgb(1, 1, 1); c.set_line_cap(cairo.LINE_CAP_ROUND)
    c.set_line_width(4.2 * u); c.move_to(cx - 4 * u, cy + 8 * u); c.line_to(cx + 4 * u, cy - 2 * u); c.stroke()
    c.arc(cx + 6 * u, cy - 5 * u, 5.4 * u, 0, 2 * math.pi); c.fill()
    c.set_source_rgb(*cut); c.move_to(cx + 6 * u, cy - 5 * u); c.line_to(cx + 12 * u, cy - 9 * u); c.line_to(cx + 8 * u, cy - 13 * u); c.close_path(); c.fill()
    c.arc(cx + 6 * u, cy - 5 * u, 1.8 * u, 0, 2 * math.pi); c.fill()
    c.set_source_rgb(1, 1, 1); c.set_line_width(1.6 * u)
    for k, yy in enumerate((-1, 3, 7)): c.move_to(cx - 13 * u, cy + yy * u); c.line_to(cx - (10 - k) * u, cy + yy * u)
    c.stroke()
def g_house(c, cx, cy):
    c.set_source_rgb(1, 1, 1); c.move_to(cx - 8, cy); c.line_to(cx, cy - 7); c.line_to(cx + 8, cy); c.close_path(); c.fill(); c.rectangle(cx - 6, cy, 12, 7); c.fill()
def g_disc(c, cx, cy):
    c.arc(cx, cy, 7, 0, 2 * math.pi); c.set_source_rgb(1, 1, 1); c.fill(); c.arc(cx, cy, 2.2, 0, 2 * math.pi); c.set_source_rgb(0.3, 0.6, 0.9); c.fill()
def g_person(c, cx, cy):
    c.set_source_rgb(1, 1, 1); c.arc(cx, cy - 3, 3.6, 0, 2 * math.pi); c.fill(); c.arc(cx, cy + 7, 7, math.pi, 2 * math.pi); c.fill()
def g_folder(c, cx, cy):
    c.set_source_rgb(1, 1, 1); rr(c, cx - 8, cy - 4, 16, 11, 2); c.fill(); rr(c, cx - 8, cy - 7, 7, 5, 1.5); c.fill()
def g_plus(c, cx, cy, s, w=2.4): c.move_to(cx - s, cy); c.line_to(cx + s, cy); c.move_to(cx, cy - s); c.line_to(cx, cy + s); white(c, w)
def g_minus(c, cx, cy, s, w=1.8): c.move_to(cx - s, cy); c.line_to(cx + s, cy); white(c, w)
def g_x(c, cx, cy, s, w=1.6): c.move_to(cx - s, cy - s); c.line_to(cx + s, cy + s); c.move_to(cx + s, cy - s); c.line_to(cx - s, cy + s); white(c, w)
def g_dots(c, cx, cy):
    c.set_source_rgb(1, 1, 1)
    for k in (-1, 0, 1): c.arc(cx + k * 6, cy, 1.8, 0, 2 * math.pi); c.fill()
def g_shuffle(c, cx, cy, s):
    c.move_to(cx - s, cy + s * 0.6); c.curve_to(cx - s * 0.2, cy + s * 0.6, cx + s * 0.2, cy - s * 0.6, cx + s * 0.8, cy - s * 0.6)
    c.move_to(cx - s, cy - s * 0.6); c.curve_to(cx - s * 0.2, cy - s * 0.6, cx + s * 0.2, cy + s * 0.6, cx + s * 0.8, cy + s * 0.6); white(c, 2)
    for sy in (-1, 1): c.move_to(cx + s * 0.5, cy + sy * s * 0.6 - 3); c.line_to(cx + s * 0.9, cy + sy * s * 0.6); c.line_to(cx + s * 0.5, cy + sy * s * 0.6 + 3); white(c, 2)
def g_repeat(c, cx, cy, s):
    rr(c, cx - s, cy - s * 0.55, s * 2, s * 1.1, s * 0.5); white(c, 2)
    c.move_to(cx + s * 0.2, cy - s * 0.55 - 3); c.line_to(cx + s * 0.55, cy - s * 0.55); c.line_to(cx + s * 0.2, cy - s * 0.55 + 3); white(c, 2)
def g_speaker(c, cx, cy):
    c.set_source_rgb(1, 1, 1)
    c.move_to(cx - 6, cy - 3); c.line_to(cx - 2, cy - 3); c.line_to(cx + 3, cy - 7); c.line_to(cx + 3, cy + 7); c.line_to(cx - 2, cy + 3); c.line_to(cx - 6, cy + 3); c.close_path(); c.fill()
    c.arc(cx + 3, cy, 6, -0.7, 0.7); white(c, 1.6)
def g_signal(c, cx, cy):
    c.set_source_rgb(1, 1, 1)
    for k in range(3): hh = 4 + k * 3; c.rectangle(cx - 7 + k * 5, cy + 6 - hh, 3, hh); c.fill()
def g_eq(c, cx, cy):
    c.set_source_rgb(1, 1, 1)
    for k, hh in enumerate((6, 11, 8)): c.rectangle(cx - 6 + k * 4, cy + 6 - hh, 3, hh); c.fill()
def g_check(c, cx, cy, s=3): c.move_to(cx - s, cy); c.line_to(cx - s * 0.3, cy + s * 0.8); c.line_to(cx + s * 1.1, cy - s * 0.8); white(c, 2)
def g_cart(c, x, y):
    c.set_source_rgb(1, 1, 1); c.set_line_width(2); c.set_line_join(cairo.LINE_JOIN_ROUND)
    c.move_to(x, y + 2); c.line_to(x + 4, y + 2); c.line_to(x + 7, y + 11); c.line_to(x + 16, y + 11); c.line_to(x + 18, y + 4); c.line_to(x + 5, y + 4); c.stroke()
    c.arc(x + 8, y + 15, 1.8, 0, 2 * math.pi); c.fill(); c.arc(x + 15, y + 15, 1.8, 0, 2 * math.pi); c.fill()
def g_arrow(c, x, y): c.move_to(x, y); c.line_to(x + 8, y); c.move_to(x + 5, y - 3); c.line_to(x + 8, y); c.line_to(x + 5, y + 3); white(c, 1.8)
def g_chevron(c, x, y): c.move_to(x, y); c.line_to(x + 4, y + 5); c.line_to(x, y + 10); white(c, 1.8)
def g_image(c, cx, cy):
    rr(c, cx - 8, cy - 7, 16, 14, 2); white(c, 1.8)
    c.move_to(cx - 6, cy + 5); c.line_to(cx - 1, cy); c.line_to(cx + 2, cy + 3); c.line_to(cx + 6, cy - 1); white(c, 1.5)
def g_monitor(c, cx, cy):
    rr(c, cx - 8, cy - 7, 16, 11, 2); white(c, 1.8); c.move_to(cx - 4, cy + 7); c.line_to(cx + 4, cy + 7); white(c, 1.8)
def sun(c, cx, cy, r):
    for k in range(12):
        a = k * math.pi / 6; c.move_to(cx + math.cos(a) * r * 1.25, cy + math.sin(a) * r * 1.25); c.line_to(cx + math.cos(a) * r * 1.6, cy + math.sin(a) * r * 1.6)
    c.set_source_rgb(1, 0.78, 0.2); c.set_line_width(2); c.set_line_cap(cairo.LINE_CAP_ROUND); c.stroke()
    orb(c, cx, cy, r, (1, 0.9, 0.35), (1, 0.6, 0.1))
def cloud(c, cx, cy, s, dark=False):
    for (ox, oy, r) in ((0, 0, 0.45), (0.45, 0.1, 0.38), (-0.45, 0.15, 0.32)): c.arc(cx + ox * s, cy + oy * s, r * s, 0, 2 * math.pi); c.new_sub_path()
    g = cairo.LinearGradient(0, cy - s * 0.4, 0, cy + s * 0.5)
    if dark: g.add_color_stop_rgb(0, 0.82, 0.86, 0.92); g.add_color_stop_rgb(1, 0.6, 0.66, 0.76)
    else: g.add_color_stop_rgb(0, 1, 1, 1); g.add_color_stop_rgb(1, 0.82, 0.9, 0.98)
    c.set_source(g); c.fill()
def moon(c, cx, cy, r, bg=(0.42, 0.66, 0.92)):
    c.arc(cx, cy, r, 0, 2 * math.pi); c.set_source_rgb(1, 0.95, 0.75); c.fill()
    c.set_operator(cairo.OPERATOR_CLEAR); c.arc(cx + r * 0.45, cy - r * 0.2, r * 0.85, 0, 2 * math.pi); c.fill(); c.set_operator(cairo.OPERATOR_OVER)
def bubble(c, cx, cy, r):
    g = cairo.RadialGradient(cx - r * 0.3, cy - r * 0.35, r * 0.1, cx, cy, r)
    g.add_color_stop_rgba(0, 1, 1, 1, 0.35); g.add_color_stop_rgba(0.7, 0.75, 0.9, 1, 0.10); g.add_color_stop_rgba(1, 1, 1, 1, 0.55)
    c.arc(cx, cy, r, 0, 2 * math.pi); c.set_source(g); c.fill()
    c.arc(cx, cy, r, 0, 2 * math.pi); c.set_source_rgba(1, 1, 1, 0.6); c.set_line_width(1.2); c.stroke()
    c.save(); c.translate(cx - r * 0.38, cy - r * 0.42); c.scale(r * 0.32, r * 0.18); c.arc(0, 0, 1, 0, 2 * math.pi); c.restore(); c.set_source_rgba(1, 1, 1, 0.9); c.fill()

# ===================================================================== wallpapers
def mix(a, b, t): return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))
def pixel_wall(fn):
    im = Image.new("RGB", (W // 2, H // 2)); fn(im.load(), W // 2, H // 2); return im.resize((W, H), Image.NEAREST)
def _cloud(px, GW, GH, cx, cy, s, shade=(214, 236, 252)):
    for (ox, oy, r) in ((0, 0, 7), (9, -3, 8), (18, 0, 6), (-8, 2, 5), (26, 3, 4)):
        r *= s
        for j in range(-int(r), int(r) + 1):
            for i in range(-int(r * 1.3), int(r * 1.3) + 1):
                if (i / 1.3) ** 2 + j * j <= r * r:
                    X, Y = int(cx + ox * s + i), int(cy + oy * s + j)
                    if 0 <= X < GW and 0 <= Y < GH: px[X, Y] = (255, 255, 255) if j < r * 0.35 else shade
def w_ocean(px, GW, GH):
    R = random.Random(7)
    for y in range(GH):
        for x in range(GW): px[x, y] = mix((38, 140, 230), (150, 214, 255), min(1, y / (GH * 0.62)))
    for c_ in ((14, 92, 1.0), (60, 98, 0.8), (150, 86, 1.1), (210, 96, 0.9), (110, 104, 0.6), (232, 70, 0.7)): _cloud(px, GW, GH, *c_)
    for y in range(108, GH):
        for x in range(GW): px[x, y] = mix((70, 170, 240), (20, 110, 210), (y - 108) / (GH - 108))
    for (amp, ph, base, col) in ((5, 0.0, 104, (120, 200, 250)), (4, 1.7, 116, (60, 160, 236)), (3, 3.1, 132, (40, 130, 220))):
        for x in range(GW):
            top = int(base + amp * math.sin(x / 18 + ph) + 1.5 * math.sin(x / 6 + ph * 2))
            for y in range(top, GH): px[x, y] = mix(col, (20, 100, 200), (y - top) / 60)
            if 0 <= top < GH: px[x, top] = (230, 248, 255)
    for _ in range(70):
        x, y = R.randrange(GW), R.randrange(112, GH); px[x, y] = mix(px[x, y], (255, 255, 255), 0.6)
def w_meadow(px, GW, GH):
    for y in range(GH):
        for x in range(GW): px[x, y] = mix((30, 110, 220), (150, 205, 250), min(1, y / (GH * 0.6)))
    for c_ in ((30, 30, 1.0), (120, 20, 0.8), (200, 40, 1.1), (80, 55, 0.6)): _cloud(px, GW, GH, *c_)
    for (base, amp, ph, c1, c2) in ((96, 10, 0.4, (120, 196, 70), (80, 160, 40)), (118, 7, 2.2, (96, 180, 50), (60, 140, 30))):
        for x in range(GW):
            top = int(base - amp * math.cos((x - 120) / 70 + ph * 0.2) + 2 * math.sin(x / 9 + ph))
            for y in range(max(0, top), GH):
                cc = mix(c1, c2, min(1, (y - top) / 40))
                if (x * 3 + y * 7) % 11 == 0: cc = mix(cc, (190, 230, 90), 0.35)
                px[x, y] = cc
            if 0 <= top < GH: px[x, top] = mix(c1, (220, 250, 160), 0.6)
    tx, ty = 176, 86
    for y in range(ty, ty + 12): px[tx, y] = (96, 70, 46); px[tx + 1, y] = (80, 58, 38)
    for j in range(-12, 3):
        for i in range(-13, 14):
            if (i / 1.3) ** 2 + (j + 4) ** 2 < 70 + 6 * math.sin(i): px[tx + i, ty + j] = mix((70, 150, 60), (40, 110, 40), (j + 12) / 15) if (i + j) % 5 else (110, 180, 80)
def w_sunset(px, GW, GH):
    hz = int(GH * 0.62)
    for y in range(GH):
        for x in range(GW):
            if y < hz: px[x, y] = mix((80, 110, 210), (255, 190, 160), (y / hz) ** 1.3)
            else: px[x, y] = mix((60, 120, 220), (20, 60, 160), (y - hz) / (GH - hz))
    for j in range(-20, 1):
        for i in range(-20, 21):
            d = math.hypot(i, j)
            if d < 18: px[GW // 2 + i, hz + j] = mix((255, 244, 200), (255, 200, 140), d / 18)
    for y in range(hz, GH):
        half = max(1, int(18 - (y - hz) * 0.25))
        for x in range(GW // 2 - half, GW // 2 + half):
            if y % 2 == 0 and (x + y) % 3: px[x, y] = mix(px[x, y], (255, 220, 160), 0.55)
    for c_ in ((30, 40, 0.9), (190, 30, 1.0)): _cloud(px, GW, GH, *c_, shade=(250, 200, 200))
def w_night(px, GW, GH):
    R = random.Random(11)
    for y in range(GH):
        for x in range(GW): px[x, y] = mix((14, 22, 70), (70, 70, 160), y / GH)
    for _ in range(140):
        x, y = R.randrange(GW), R.randrange(int(GH * 0.75)); px[x, y] = (255, 250, 220) if R.random() < 0.3 else (190, 190, 240)
    cx, cy = 186, 40
    for j in range(-14, 15):
        for i in range(-14, 15):
            if i * i + j * j <= 160 and (i - 6) ** 2 + (j + 3) ** 2 > 120: px[cx + i, cy + j] = (255, 236, 170)
    for x in range(GW):
        top = int(GH * 0.8 - 6 * math.sin(x / 23) - 3 * math.sin(x / 7))
        for y in range(top, GH): px[x, y] = (24, 34, 70)
def w_lagoon(px, GW, GH):
    R = random.Random(5)
    for y in range(GH):
        for x in range(GW):
            px[x, y] = mix((70, 200, 245), (10, 70, 160), y / GH)
            if (x - y // 2) % 26 < 4 and y < GH * 0.7: px[x, y] = mix(px[x, y], (200, 245, 255), 0.18)
    for _ in range(40):
        x, y, r = R.randrange(GW), R.randrange(GH), R.choice((1, 2))
        for j in range(-r, r + 1):
            for i in range(-r, r + 1):
                if i * i + j * j <= r * r and 0 <= x + i < GW and 0 <= y + j < GH: px[x + i, y + j] = mix(px[x + i, y + j], (230, 250, 255), 0.6)
    for x in range(GW):
        top = int(GH * 0.86 - 3 * math.sin(x / 11))
        for y in range(top, GH): px[x, y] = mix((240, 220, 160), (210, 186, 130), (y - top) / 20)
def w_sky():
    s, c = surface(); R = random.Random(3)
    g = cairo.LinearGradient(0, 0, 0, H); g.add_color_stop_rgb(0, 0.02, 0.36, 0.82); g.add_color_stop_rgb(0.55, 0.22, 0.66, 0.98); g.add_color_stop_rgb(1, 0.62, 0.9, 1)
    c.rectangle(0, 0, W, H); c.set_source(g); c.fill()
    rg = cairo.RadialGradient(90, 40, 0, 90, 40, 260); rg.add_color_stop_rgba(0, 1, 1, 1, 0.35); rg.add_color_stop_rgba(1, 1, 1, 1, 0); c.rectangle(0, 0, W, H); c.set_source(rg); c.fill()
    for k, (y0, amp, a) in enumerate(((210, 60, 0.22), (240, 50, 0.16), (180, 70, 0.10))):
        c.new_path(); c.move_to(-20, y0); c.curve_to(120, y0 - amp, 300, y0 + amp, W + 20, y0 - amp * 0.6)
        c.line_to(W + 20, y0 - amp * 0.6 + 26 - k * 6); c.curve_to(300, y0 + amp + 30, 120, y0 - amp + 34, -20, y0 + 30); c.close_path()
        lg = cairo.LinearGradient(0, y0 - amp, 0, y0 + amp + 30); lg.add_color_stop_rgba(0, 1, 1, 1, a); lg.add_color_stop_rgba(1, 0.7, 0.95, 1, 0); c.set_source(lg); c.fill()
    for (y0, amp) in ((206, 58), (236, 48)):
        c.new_path(); c.move_to(-20, y0); c.curve_to(120, y0 - amp, 300, y0 + amp, W + 20, y0 - amp * 0.6); c.set_source_rgba(1, 1, 1, 0.55); c.set_line_width(1.2); c.stroke()
    for _ in range(26):
        x, y, r = R.uniform(0, W), R.uniform(0, H), R.uniform(3, 14)
        rg = cairo.RadialGradient(x, y, 0, x, y, r); rg.add_color_stop_rgba(0, 1, 1, 1, 0.18); rg.add_color_stop_rgba(1, 1, 1, 1, 0); c.arc(x, y, r, 0, 2 * math.pi); c.set_source(rg); c.fill()
    return to_image(s).convert("RGB")
WALLS = [("sky", w_sky), ("ocean", lambda: pixel_wall(w_ocean)), ("meadow", lambda: pixel_wall(w_meadow)),
         ("sunset", lambda: pixel_wall(w_sunset)), ("night", lambda: pixel_wall(w_night)), ("lagoon", lambda: pixel_wall(w_lagoon))]
WALL_NAMES = {"sky": ("Небо", "Sky"), "ocean": ("Океан", "Ocean"), "meadow": ("Холм", "Meadow"),
              "sunset": ("Закат", "Sunset"), "night": ("Ночь", "Night"), "lagoon": ("Лагуна", "Lagoon")}

def bubbles(c, layout):
    for (x, y, r) in layout: bubble(c, x, y, r)

# ===================================================================== layout (px on the 480x320 canvas)
L = {}
def R_(name, x, y, w, h): L[name] = (x, y, w, h); return (x, y, w, h)
def P_(name, x, y): L[name] = (x, y); return (x, y)
def T_(name, x, y):   # text anchor: must be even so it lands on whole OS units
    assert x % 2 == 0 and y % 2 == 0, f"text anchor {name} must be even, got {x},{y}"
    L[name] = (x, y); return (x, y)

# ---- desktop
R_("D_STATUS", 12, 6, 456, 22); R_("D_POWER", 17, 9, 16, 16); T_("D_OSNAME", 38, 10); T_("D_CLOCK_R", 458, 10)
R_("D_W_MUSIC", 12, 38, 188, 72); R_("D_MW_COVER", 20, 46, 56, 56); T_("D_MW_TITLE", 84, 46); L["D_MW_TITLE_MAX"] = 108
R_("D_MW_PROG", 84, 68, 106, 4); R_("D_MW_PREV", 94, 82, 16, 16); R_("D_MW_PLAY", 126, 79, 22, 22); R_("D_MW_NEXT", 164, 82, 16, 16)
R_("D_W_CLOCK", 208, 38, 128, 72); T_("D_CLOCK_C", 272, 46); T_("D_DAY_C", 272, 90)
R_("D_W_WEATHER", 344, 38, 124, 72); R_("D_WX_ICON", 350, 46, 44, 36); T_("D_WX_L1", 396, 48); T_("D_WX_L2", 396, 68); T_("D_WX_L3", 356, 90)
L["D_WX_L12_MAX"] = 64; L["D_WX_L3_MAX"] = 104
R_("D_DOCK", 155, 272, 170, 42)
for k in range(4): R_(f"D_APP_{k}", 165 + 40 * k, 278, 30, 30)
# ---- music
R_("M_SIDE", 8, 8, 166, 228); T_("M_TITLE", 44, 20); P_("M_CLOSE", 156, 26)
for k in range(4): R_(f"M_NAV_{k}", 14, 42 + 24 * k, 154, 22); T_(f"M_NAV_T_{k}", 38, 46 + 24 * k)
L["M_NAV_MAX"] = 134
T_("M_PL_HEAD", 20, 148); P_("M_PL_PLUS", 160, 155); L["M_PL_Y0"] = 168; L["M_PL_STEP"] = 28; L["M_PL_ROWS"] = 2
L["M_PL_THUMB_X"] = 18; L["M_PL_TEXT_X"] = 48; L["M_PL_MAX"] = 116
R_("M_MAIN", 182, 8, 290, 228); R_("M_COVER", 194, 20, 72, 72)
T_("M_KICKER", 278, 22); T_("M_HTITLE", 278, 40); T_("M_INFO", 278, 60); L["M_HEAD_MAX"] = 182
P_("M_BTN_PLAY", 212, 112); P_("M_BTN_SHUFFLE", 248, 112); P_("M_BTN_REPEAT", 278, 112); P_("M_BTN_FOLDER", 308, 112)
T_("M_BTN_INFO_R", 458, 104)
L["M_LIST_X"] = 190; L["M_LIST_Y"] = 136; L["M_LIST_W"] = 264; L["M_ROW_H"] = 24; L["M_ROWS"] = 4
T_("M_GRID_TITLE", 196, 16); T_("M_GRID_COUNT_R", 458, 22); L["M_GRID_Y0"] = 44; L["M_GROUP_H"] = 94; L["M_COV"] = 52; L["M_CELL"] = 92
R_("M_PLAYER", 8, 244, 464, 68); R_("M_P_COVER", 16, 252, 52, 52); T_("M_P_TITLE", 76, 250); T_("M_P_ARTIST", 76, 268)
T_("M_P_TIME_L", 76, 290); T_("M_P_TIME_R", 352, 290); L["M_P_TEXT_MAX"] = 276; L["M_P_BAR_Y"] = 295
P_("M_P_PREV", 378, 278); P_("M_P_PLAY", 416, 278); P_("M_P_NEXT", 454, 278)
# ---- shop (food / tools)
R_("A_TITLE", 8, 6, 464, 24); R_("A_TITLE_ICON", 16, 10, 16, 16); T_("A_TITLE_T", 38, 12)
P_("A_MIN", 436, 18); P_("A_CLOSE", 458, 18)
R_("S_BANNER", 8, 36, 306, 80); T_("S_B_L1", 22, 44); T_("S_B_L2", 22, 66); R_("S_B_BTN", 22, 90, 0, 20); R_("S_B_ART", 230, 44, 64, 64)
for k in range(4): R_(f"S_CAT_{k}", 8 + 77 * k, 122, 74, 56)
L["S_CAT_ICON_DY"] = 4; L["S_CAT_LABEL_DY"] = 38
T_("S_POP", 12, 184); T_("S_ALL_R", 296, 184); P_("S_ALL_ARROW", 299, 191)
for k in range(3): R_(f"S_CARD_{k}", 8 + 104 * k, 204, 98, 108)
L["S_CARD_ICON_DY"] = 8; L["S_CARD_NAME_DY"] = 46; L["S_CARD_PRICE_DY"] = 68
R_("S_CART", 322, 36, 150, 276); T_("S_CART_T", 358, 46); L["S_CART_Y0"] = 76; L["S_CART_STEP"] = 40; L["S_CART_ROWS"] = 4
L["S_CART_NAME_MAX"] = 86
T_("S_TOTAL_T", 334, 244); T_("S_TOTAL_R", 460, 264); R_("S_CHECKOUT", 334, 286, 126, 20)
# ---- settings
R_("G_SIDE", 8, 36, 140, 276)
for k in range(4): R_(f"G_NAV_{k}", 14, 46 + 26 * k, 128, 22); T_(f"G_NAV_T_{k}", 42, 50 + 26 * k)
T_("G_ABOUT_1", 20, 262); T_("G_ABOUT_2", 20, 282)
R_("G_MAIN", 156, 36, 316, 276); T_("G_HEAD", 170, 44)
for k in range(6): R_(f"G_WALL_{k}", 170 + 100 * (k % 3), 80 + 92 * (k // 3), 92, 56)
T_("G_BUBBLES_T", 170, 278); R_("G_BUBBLES_SW", 422, 277, 36, 18)
L["G_ROW_Y0"] = 80; L["G_ROW_STEP"] = 36; L["G_ROW_X"] = 166; L["G_ROW_W"] = 296

# ===================================================================== strings (checked against their boxes)
S("os.retrotech.name", "Lagoon OS", "Lagoon OS", 200)
S("os.retrotech.version", "версия 1.0", "version 1.0", 116)
S("os.retrotech.day", "День %s", "Day %s", 120)                         # %s = up to 5 digits, see Java fit
for k, ru, en in (("clear", "Ясно", "Clear"), ("night", "Ночь", "Night"), ("rain", "Дождь", "Rain"), ("snow", "Снег", "Snow"), ("thunder", "Гроза", "Storm")):
    S(f"os.retrotech.weather.{k}", ru, en, 64)
for k, ru, en in (("hot", "Жарко", "Hot"), ("warm", "Тепло", "Warm"), ("cool", "Свежо", "Cool"), ("cold", "Холод", "Cold")):
    S(f"os.retrotech.temp.{k}", ru, en, 64)
S("os.retrotech.app.music", "Музыка", "Music", 96)
for k, (ru, en) in enumerate((("Главная", "Home"), ("Альбомы", "Albums"), ("Исполнители", "Artists"), ("Папка", "Folder"))):
    S(f"os.retrotech.music.nav{k}", ru, en, 134)
S("os.retrotech.music.playlists", "Плейлисты", "Playlists", 124)
S("os.retrotech.music.all", "Все треки", "All tracks", 182, bold=True)
S("os.retrotech.music.playlist", "Плейлист", "Playlist", 182)
S("os.retrotech.music.album", "Альбом", "Album", 182)
S("os.retrotech.music.artist", "Исполнитель", "Artist", 182)
S("os.retrotech.music.albums", "Альбомы", "Albums", 180, bold=True)
S("os.retrotech.music.artists", "Исполнители", "Artists", 180, bold=True)
S("os.retrotech.music.tracks", "%s тр.", "%s tr.", 182)
S("os.retrotech.music.albumsn", "%s альб.", "%s alb.", 120)
S("os.retrotech.music.unknown", "Неизвестен", "Unknown", 182)
S("os.retrotech.music.singles", "Синглы", "Singles", 84)
S("os.retrotech.music.nothing", "Тишина", "Silence", 108)
S("os.retrotech.music.empty", "Положи .ogg в папку", "Put .ogg files into", 264)
S("os.retrotech.music.empty2", "lagoon/music", "lagoon/music", 264)
S("os.retrotech.shop.food", "Доставка еды", "Food delivery", 200)
S("os.retrotech.shop.tools", "Инструменты", "Tools", 200)
S("os.retrotech.shop.order", "Заказать", "Order", 140)
S("os.retrotech.shop.popular", "Популярное", "Popular", 200)
S("os.retrotech.shop.all", "Все", "All", 60)
S("os.retrotech.shop.cart", "Корзина", "Cart", 102)
S("os.retrotech.shop.total", "Итого:", "Total:", 126)
S("os.retrotech.shop.checkout", "Оформить", "Checkout", 118)
S("os.retrotech.shop.empty", "Пусто", "Empty", 126)
S("os.retrotech.shop.ok", "Готово!", "Done!", 118)
S("os.retrotech.shop.poor", "Не хватает", "Not enough", 118)
S("os.retrotech.shop.food.b1", "Скидка 20%", "20% off", 200)
S("os.retrotech.shop.food.b2", "на все торты", "all cakes", 200)
S("os.retrotech.shop.tools.b1", "Новинка!", "New!", 200)
S("os.retrotech.shop.tools.b2", "Незеритовый меч", "Netherite sword", 200)
for k, ru, en in (("lunch", "Обед", "Lunch"), ("meat", "Мясо", "Meat"), ("fish", "Рыба", "Fish"), ("cakes", "Торты", "Cakes"),
                  ("pickaxes", "Кирки", "Picks"), ("swords", "Мечи", "Swords"), ("axes", "Топоры", "Axes"), ("bows", "Луки", "Bows")):
    S(f"os.retrotech.cat.{k}", ru, en, 74)
ITEMS = [("bread", "Хлеб", "Bread"), ("cookie", "Печенье", "Cookie"), ("melon_slice", "Арбуз", "Melon"),
         ("cooked_beef", "Стейк", "Steak"), ("cooked_porkchop", "Свинина", "Pork"), ("cooked_chicken", "Курица", "Chicken"),
         ("cooked_salmon", "Лосось", "Salmon"), ("cooked_cod", "Треска", "Cod"), ("rabbit_stew", "Рагу", "Stew"), ("dried_kelp", "Нори", "Kelp"),
         ("cake", "Торт", "Cake"), ("pumpkin_pie", "Пирог", "Pie"),
         ("stone_pickaxe", "Кирка", "Pickaxe"), ("iron_pickaxe", "Кирка", "Pickaxe"), ("diamond_pickaxe", "Кирка", "Pickaxe"),
         ("stone_sword", "Меч", "Sword"), ("iron_sword", "Меч", "Sword"), ("diamond_sword", "Меч", "Sword"),
         ("stone_axe", "Топор", "Axe"), ("iron_axe", "Топор", "Axe"), ("diamond_axe", "Топор", "Axe"),
         ("bow", "Лук", "Bow"), ("crossbow", "Арбалет", "X-bow"), ("arrow", "Стрелы", "Arrows"), ("netherite_sword", "Меч", "Sword")]
for item, ru, en in ITEMS:
    S(f"os.retrotech.item.{item}", ru, en, 86)          # the narrowest place a name appears: cart rows (86px)
S("os.retrotech.settings", "Настройки", "Settings", 200)
for k, (ru, en) in enumerate((("Обои", "Wallpaper"), ("Экран", "Display"), ("Звук", "Sound"), ("Система", "System"))):
    S(f"os.retrotech.set.nav{k}", ru, en, 98)
    S(f"os.retrotech.set.head{k}", ru, en, 286, bold=True)
for k, (ru, en) in WALL_NAMES.items(): S(f"os.retrotech.wall.{k}", ru, en, 92)
S("os.retrotech.set.bubbles", "Пузырьки на обоях", "Wallpaper bubbles", 240)
# label room depends on the control on the right of the row: switch 220px, slider 160px, value 200px
L["G_LABEL_MAX_SWITCH"] = 220; L["G_LABEL_MAX_SLIDER"] = 160; L["G_LABEL_MAX_VALUE"] = 200
for k, ru, en, room in (("crt", "Эффект ЭЛТ", "CRT effect", 220), ("brightness", "Яркость", "Brightness", 160), ("volume", "Громкость", "Volume", 160),
                        ("clicks", "Звук клавиш", "Key clicks", 220), ("camera", "Анимация камеры", "Camera animation", 220), ("clock", "Часы", "Clock", 200),
                        ("power", "Выключить", "Shut down", 200)):
    S(f"os.retrotech.set.{k}", ru, en, room)
S("os.retrotech.set.h24", "24 ч", "24 h", 60); S("os.retrotech.set.h12", "12 ч", "12 h", 60)

# ===================================================================== atlas (dynamic sprites)
ATLAS_W = ATLAS_H = 256
SPR = []     # (name, w, h, border, draw_fn(c, x, y))
def spr(name, w, h, border=0):
    def deco(fn): SPR.append((name, w, h, border, fn)); return fn
    return deco
@spr("pill_hl", 22, 22, 10)
def _(c, x, y): rr(c, x + 0.5, y + 0.5, 21, 21, 10.5); c.set_source_rgba(1, 1, 1, 0.38); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(1.2); c.stroke()
@spr("row", 20, 20, 8)
def _(c, x, y): rr(c, x + 0.7, y + 0.7, 18.6, 18.6, 8); c.set_source_rgba(1, 1, 1, 0.16); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.7); c.set_line_width(1.4); c.stroke()
@spr("row_hl", 20, 20, 8)
def _(c, x, y): rr(c, x + 0.7, y + 0.7, 18.6, 18.6, 8); c.set_source_rgba(1, 1, 1, 0.38); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(1.4); c.stroke()
@spr("frame", 20, 20, 8)
def _(c, x, y): rr(c, x + 1, y + 1, 18, 18, 7); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(2); c.stroke()
@spr("frame_sel", 20, 20, 8)
def _(c, x, y): rr(c, x + 1.5, y + 1.5, 17, 17, 7); c.set_source_rgba(1, 1, 1, 1); c.set_line_width(3); c.stroke()
@spr("btn_primary", 24, 20, 10)
def _(c, x, y):
    rr(c, x + 0.75, y + 0.75, 22.5, 18.5, 9.25); g = cairo.LinearGradient(0, y, 0, y + 20); g.add_color_stop_rgb(0, 0.55, 0.85, 1); g.add_color_stop_rgb(1, 0.1, 0.48, 0.95)
    c.set_source(g); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(1.5); c.stroke()
    c.save(); rr(c, x, y, 24, 20, 10); c.clip(); c.rectangle(x, y, 24, 9); c.set_source_rgba(1, 1, 1, 0.25); c.fill(); c.restore()
@spr("qty", 24, 18, 9)
def _(c, x, y): rr(c, x + 0.6, y + 0.6, 22.8, 16.8, 8.4); c.set_source_rgba(1, 1, 1, 0.3); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.9); c.set_line_width(1.2); c.stroke()
@spr("track", 12, 6, 3)
def _(c, x, y): rr(c, x + 0.5, y + 0.5, 11, 5, 2.5); c.set_source_rgba(1, 1, 1, 0.45); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.9); c.set_line_width(1); c.stroke()
@spr("fill", 12, 6, 3)
def _(c, x, y):
    rr(c, x, y, 12, 6, 3); g = cairo.LinearGradient(0, y, 0, y + 6); g.add_color_stop_rgb(0, 0.65, 1, 0.45); g.add_color_stop_rgb(1, 0.2, 0.7, 0.15); c.set_source(g); c.fill()
@spr("knob", 16, 16)
def _(c, x, y): orb(c, x + 8, y + 8, 7, *WHITE)
@spr("switch_on", 36, 18)
def _(c, x, y):
    rr(c, x + 0.7, y + 0.7, 34.6, 16.6, 8.3); g = cairo.LinearGradient(0, y, 0, y + 18); g.add_color_stop_rgb(0, 0.65, 1, 0.45); g.add_color_stop_rgb(1, 0.2, 0.7, 0.15)
    c.set_source(g); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(1.4); c.stroke(); orb(c, x + 27, y + 9, 7, *WHITE)
@spr("switch_off", 36, 18)
def _(c, x, y):
    rr(c, x + 0.7, y + 0.7, 34.6, 16.6, 8.3); c.set_source_rgba(1, 1, 1, 0.3); c.fill_preserve(); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(1.4); c.stroke(); orb(c, x + 9, y + 9, 7, *WHITE)
@spr("play_big", 40, 40)
def _(c, x, y): green_orb(c, x + 20, y + 20, 17); g_play(c, x + 22, y + 20, 20, (0.05, 0.1, 0.05))
@spr("pause_big", 40, 40)
def _(c, x, y): green_orb(c, x + 20, y + 20, 17); g_pause(c, x + 20, y + 20, 18, (0.05, 0.1, 0.05))
@spr("play_white", 36, 36)
def _(c, x, y): orb(c, x + 18, y + 18, 17, *WHITE); g_play(c, x + 20, y + 18, 18, (0.1, 0.2, 0.35))
@spr("pause_white", 36, 36)
def _(c, x, y): orb(c, x + 18, y + 18, 17, *WHITE); g_pause(c, x + 18, y + 18, 18, (0.1, 0.2, 0.35))
@spr("mini_play", 22, 22)
def _(c, x, y): orb(c, x + 11, y + 11, 10, *BLUE); g_play(c, x + 12, y + 11, 12)
@spr("mini_pause", 22, 22)
def _(c, x, y): orb(c, x + 11, y + 11, 10, *BLUE); g_pause(c, x + 11, y + 11, 11)
@spr("orb_note", 16, 16)
def _(c, x, y): green_orb(c, x + 8, y + 8, 6.5); g_note(c, x + 8, y + 8, 10)
@spr("check_orb", 18, 18)
def _(c, x, y): green_orb(c, x + 9, y + 9, 7.5); g_check(c, x + 9, y + 9)
@spr("plus_orb", 20, 20)
def _(c, x, y): orb(c, x + 10, y + 10, 9, *BLUE); g_plus(c, x + 10, y + 10, 4)
for nm, fn in (("ring_shuffle", lambda c, x, y: g_shuffle(c, x + 13, y + 13, 6)), ("ring_repeat", lambda c, x, y: g_repeat(c, x + 13, y + 13, 6)),
               ("ring_folder", lambda c, x, y: g_folder(c, x + 13, y + 13))):
    spr(nm, 26, 26)(lambda c, x, y, fn=fn: (ring(c, x + 13, y + 13, 12), fn(c, x, y)))
@spr("ring_on", 26, 26)        # active toggle highlight drawn behind a ring icon
def _(c, x, y): c.arc(x + 13, y + 13, 12, 0, 2 * math.pi); c.set_source_rgba(0.5, 1, 0.4, 0.45); c.fill()
@spr("i_speaker", 16, 16)
def _(c, x, y): g_speaker(c, x + 8, y + 8)
@spr("i_signal", 16, 16)
def _(c, x, y): g_signal(c, x + 8, y + 8)
@spr("i_eq", 16, 16)
def _(c, x, y): g_eq(c, x + 8, y + 8)
@spr("i_person", 16, 16)
def _(c, x, y): g_person(c, x + 8, y + 8)
@spr("i_x", 10, 10)
def _(c, x, y): g_x(c, x + 5, y + 5, 3)
@spr("i_minus", 10, 10)
def _(c, x, y): g_minus(c, x + 5, y + 5, 3)
@spr("i_plus", 10, 10)
def _(c, x, y): g_plus(c, x + 5, y + 5, 3, 1.8)
@spr("i_prev", 16, 16)
def _(c, x, y): g_skip(c, x + 8, y + 8, 12, -1)
@spr("i_next", 16, 16)
def _(c, x, y): g_skip(c, x + 8, y + 8, 12, 1)
@spr("i_chevron", 8, 12)
def _(c, x, y): g_chevron(c, x + 2, y + 1)
@spr("i_dots", 18, 6)
def _(c, x, y): g_dots(c, x + 9, y + 3)
for nm, dr in (("wx_clear", lambda c, x, y: sun(c, x + 20, y + 16, 9)),
               ("wx_night", lambda c, x, y: (moon(c, x + 20, y + 16, 10), [c.arc(x + 34 + i * 2, y + 6 + i * 9, 1.2, 0, 2 * math.pi) or c.set_source_rgb(1, 1, 0.9) or c.fill() for i in range(2)])),
               ("wx_rain", lambda c, x, y: (cloud(c, x + 22, y + 13, 24, True), [(c.move_to(x + 12 + k * 7, y + 24), c.line_to(x + 9 + k * 7, y + 32), white(c, 2)) for k in range(4)])),
               ("wx_snow", lambda c, x, y: (cloud(c, x + 22, y + 13, 24), [(c.arc(x + 12 + k * 7, y + 28 + (k % 2) * 3, 1.6, 0, 2 * math.pi), c.set_source_rgb(1, 1, 1), c.fill()) for k in range(4)])),
               ("wx_thunder", lambda c, x, y: (cloud(c, x + 22, y + 12, 24, True), c.move_to(x + 22, y + 20), c.line_to(x + 17, y + 28), c.line_to(x + 22, y + 28), c.line_to(x + 18, y + 35), c.set_source_rgb(1, 0.85, 0.2), c.set_line_width(2.4), c.stroke()))):
    spr(nm, 44, 36)(dr)
@spr("bubble", 24, 24)
def _(c, x, y): bubble(c, x + 12, y + 12, 11)
@spr("hover", 20, 20, 8)
def _(c, x, y): rr(c, x, y, 20, 20, 8); c.set_source_rgba(1, 1, 1, 0.22); c.fill()
APP_COLORS = [((1, 0.82, 0.45), (0.95, 0.5, 0.1)), ((0.55, 0.92, 0.85), (0.1, 0.6, 0.6)), ((0.85, 0.7, 1), (0.55, 0.3, 0.9)), ((0.85, 0.88, 0.95), (0.45, 0.52, 0.66))]
for k, nm in enumerate(("app_food", "app_tools", "app_music", "app_settings")):
    def _d(c, x, y, k=k):
        tile(c, x + 1, y + 1, 18, *APP_COLORS[k]); cx, cy = x + 10, y + 10
        (g_burger, g_wrench, g_note, g_gear)[k](c, cx, cy, 18)
    spr(nm, 20, 20)(_d)
@spr("cover_default", 64, 64)
def _(c, x, y):
    rr(c, x, y, 64, 64, 8); g = cairo.LinearGradient(x, y, x + 64, y + 64); g.add_color_stop_rgb(0, 0.6, 0.8, 1); g.add_color_stop_rgb(1, 0.35, 0.47, 0.92); c.set_source(g); c.fill()
    g_note(c, x + 32, y + 32, 56)

def pack_atlas():
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, ATLAS_W, ATLAS_H); c = cairo.Context(s)
    pos, sky = {}, [0] * ATLAS_W
    for (name, w, h, border, fn) in sorted(SPR, key=lambda t: (-t[2], -t[1], t[0])):
        best = None
        for x in range(0, ATLAS_W - w - 1):
            y = max(sky[x:x + w + 2])
            if y + h + 2 <= ATLAS_H and (best is None or (y, x) < best): best = (y, x)
        assert best, f"atlas full at {name}"
        y, x = best
        for i in range(x, x + w + 2): sky[i] = y + h + 2       # 2px gutter against bleeding
        c.save(); c.rectangle(x, y, w, h); c.clip(); fn(c, x, y); c.restore()
        pos[name] = (x, y, w, h, border)
    to_image(s).save(f"{TEX}/atlas.png")
    return pos

# ===================================================================== overlays (static glass + static icons per app)
def ov_desktop(idle=False):
    s, c = surface()
    x, y, w, h = L["D_STATUS"]; glass(c, x, y, w, h, 11, 1.1)
    px_, py_, _, _ = L["D_POWER"]; orb(c, px_ + 8, py_ + 8, 6, *BLUE)
    x, y, w, h = L["D_DOCK"]; glass(c, x, y, w, h, 14)
    apps = [("food", (1, 0.82, 0.45), (0.95, 0.5, 0.1)), ("tools", (0.55, 0.92, 0.85), (0.1, 0.6, 0.6)),
            ("music", (0.85, 0.7, 1), (0.55, 0.3, 0.9)), ("settings", (0.85, 0.88, 0.95), (0.45, 0.52, 0.66))]
    for k, (kind, c1, c2) in enumerate(apps):
        tx, ty, ts, _ = L[f"D_APP_{k}"]; tile(c, tx, ty, ts, c1, c2)
        cx, cy = tx + ts / 2, ty + ts / 2
        {"food": lambda: g_burger(c, cx, cy, ts), "tools": lambda: g_wrench(c, cx, cy, ts), "music": lambda: g_note(c, cx, cy, ts),
         "settings": lambda: g_gear(c, cx, cy, ts)}[kind]()
    if not idle:
        for k in ("D_W_MUSIC", "D_W_CLOCK", "D_W_WEATHER"): x, y, w, h = L[k]; glass(c, x, y, w, h, 12)
        x, y, w, h = L["D_MW_PROG"]; rr(c, x, y, w, h, 2); c.set_source_rgba(1, 1, 1, 0.4); c.fill()
        x, y, w, h = L["D_MW_PREV"]; g_skip(c, x + 8, y + 8, 12, -1)
        x, y, w, h = L["D_MW_NEXT"]; g_skip(c, x + 8, y + 8, 12, 1)
    return to_image(s)
def ov_music():
    s, c = surface()
    x, y, w, h = L["M_SIDE"]; glass(c, x, y, w, h, 14)
    green_orb(c, x + 18, y + 18, 11); g_note(c, x + 18, y + 18, 16)
    for k, ic in enumerate((g_house, g_disc, g_person, g_folder)):
        nx, ny, nw, nh = L[f"M_NAV_{k}"]; ic(c, x + 17, ny + 11 + (1 if k == 0 else 0))
    dy = L["M_NAV_3"][1] + 22 + 4 + 4
    divider(c, x + 10, x + w - 10, dy)
    g_plus(c, *L["M_PL_PLUS"], 4)
    cx, cy = L["M_CLOSE"]; ring(c, cx, cy, 8); g_x(c, cx, cy, 3.5, 2)
    x, y, w, h = L["M_MAIN"]; glass(c, x, y, w, h, 16)
    x, y, w, h = L["M_PLAYER"]; glass(c, x, y, w, h, 16)
    g_skip(c, *L["M_P_PREV"], 14, -1); g_skip(c, *L["M_P_NEXT"], 14, 1)
    return to_image(s)
def ov_title(c):
    x, y, w, h = L["A_TITLE"]; glass(c, x, y, w, h, 12)
    for nm, g in (("A_MIN", lambda cx, cy: g_minus(c, cx, cy + 1, 4, 2)), ("A_CLOSE", lambda cx, cy: g_x(c, cx, cy, 3.5, 2))):
        cx, cy = L[nm]; ring(c, cx, cy, 8); g(cx, cy)
def ov_shop():
    s, c = surface(); ov_title(c)
    x, y, w, h = L["S_BANNER"]; glass(c, x, y, w, h, 14, 1.2)
    for (sx, sy, r) in ((x + 228, y + 14, 3), (x + 292, y + 22, 2), (x + 220, y + 58, 2)): c.arc(sx, sy, r, 0, 2 * math.pi); c.set_source_rgba(1, 1, 1, 0.9); c.fill()
    for k in range(4): x, y, w, h = L[f"S_CAT_{k}"]; glass(c, x, y, w, h, 12, 1.1)
    g_arrow(c, *L["S_ALL_ARROW"])
    for k in range(3):
        x, y, w, h = L[f"S_CARD_{k}"]; glass(c, x, y, w, h, 12, 1.1)
        orb(c, x + w - 18, y + h - 18, 9, *BLUE); g_plus(c, x + w - 18, y + h - 18, 4)
    x, y, w, h = L["S_CART"]; glass(c, x, y, w, h, 14)
    g_cart(c, x + 12, y + 8); divider(c, x + 10, x + w - 10, y + 32); divider(c, x + 10, x + w - 10, L["S_TOTAL_T"][1] - 6)
    return to_image(s)
def ov_settings():
    s, c = surface(); ov_title(c)
    x, y, w, h = L["G_SIDE"]; glass(c, x, y, w, h, 14)
    for k, ic in enumerate((g_image, g_monitor, lambda c_, cx, cy: g_speaker(c_, cx + 1, cy), lambda c_, cx, cy: g_gear(c_, cx, cy, 20))):
        nx, ny, nw, nh = L[f"G_NAV_{k}"]; ic(c, x + 18, ny + 11)
    divider(c, x + 10, x + w - 10, L["G_ABOUT_1"][1] - 8)
    x, y, w, h = L["G_MAIN"]; glass(c, x, y, w, h, 16)
    return to_image(s)

# ===================================================================== write everything
for name, fn in WALLS: fn().save(f"{TEX}/wall_{name}.png", optimize=False)
ov_desktop().save(f"{TEX}/ov_desktop.png"); ov_desktop(idle=True).save(f"{TEX}/ov_idle.png")
ov_music().save(f"{TEX}/ov_music.png"); ov_shop().save(f"{TEX}/ov_shop.png"); ov_settings().save(f"{TEX}/ov_settings.png")
ATL = pack_atlas()

# CRT: тонкие строки развёртки + лёгкая виньетка (один слой, рисуется поверх всего)
def ov_scan():
    s, c = surface()
    for y in range(0, H, 4): c.rectangle(0, y + 2, W, 1); c.set_source_rgba(0, 0.05, 0.1, 0.10); c.fill()
    g = cairo.RadialGradient(W / 2, H / 2, H * 0.45, W / 2, H / 2, W * 0.62)
    g.add_color_stop_rgba(0, 0, 0, 0, 0); g.add_color_stop_rgba(1, 0, 0.03, 0.08, 0.30)
    c.rectangle(0, 0, W, H); c.set_source(g); c.fill()
    return to_image(s)
ov_scan().save(f"{TEX}/ov_scan.png")
# монитор в мире: обои + стеклянный рабочий стол одним слоем, половинное разрешение
idle = Image.open(f"{TEX}/ov_idle.png")
for name, _ in WALLS:
    im = Image.open(f"{TEX}/wall_{name}.png").convert("RGBA"); im.alpha_composite(idle)
    im.convert("RGB").resize((W // 2, H // 2), Image.LANCZOS).save(f"{TEX}/idle_{name}.png")
os.remove(f"{TEX}/ov_idle.png")

def jname(k): return k
with open(f"{JAVA}/OsLayout.java", "w") as f:
    f.write("// GENERATED by tools/gen_ui.py — do not edit by hand. Canvas pixels (480x320, 1 OS unit = 2 px).\n")
    f.write("package com.retrotech.client.os.gen;\n\npublic final class OsLayout {\n    private OsLayout() {}\n")
    f.write("    public static final int W = 480, H = 320;\n")
    for k, v in L.items():
        if isinstance(v, tuple) and len(v) == 4: f.write(f"    public static final int[] {jname(k)} = {{{v[0]}, {v[1]}, {v[2]}, {v[3]}}};\n")
        elif isinstance(v, tuple): f.write(f"    public static final int[] {jname(k)} = {{{v[0]}, {v[1]}}};\n")
        else: f.write(f"    public static final int {jname(k)} = {v};\n")
    f.write("    public static final String[] WALLPAPERS = {" + ", ".join(f'"{n}"' for n, _ in WALLS) + "};\n}\n")
with open(f"{JAVA}/OsAtlas.java", "w") as f:
    f.write("// GENERATED by tools/gen_ui.py — do not edit by hand.\npackage com.retrotech.client.os.gen;\n\n")
    f.write("import com.retrotech.client.os.Sprite;\n\npublic final class OsAtlas {\n    private OsAtlas() {}\n")
    f.write(f"    public static final int SIZE = {ATLAS_W};\n")
    for name, (x, y, w, h, b) in sorted(ATL.items()):
        f.write(f"    public static final Sprite {name.upper()} = new Sprite({x}, {y}, {w}, {h}, {b});\n")
    f.write("}\n")

for lang, idx in (("ru_ru", 0), ("en_us", 1)):
    p = f"{ASSETS}/lang/{lang}.json"
    d = json.load(open(p))
    d = {k: v for k, v in d.items() if not k.startswith("os.retrotech.")}
    for k, v in STRINGS.items(): d[k] = v[idx]
    json.dump(d, open(p, "w"), indent=2, ensure_ascii=False)

print(f"wallpapers {len(WALLS)}, sprites {len(ATL)}, layout entries {len(L)}, strings {len(STRINGS)} (all fit in ru & en)")
