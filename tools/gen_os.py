"""ParanoidOS asset generator: pixel art at 1:1 with the 480x320 OS canvas.

Every texture here is drawn pixel by pixel (no anti-aliasing): one texture pixel is one OS pixel on screen,
and the OS is shown with a whole number of physical pixels per OS pixel, so nothing is ever resampled.

Writes into <project-root>:
  textures/gui/os/atlas.png        glyphs (white masks, tinted in Java) and colour sprites, 256x256
  textures/gui/os/wall_*.png       6 wallpapers, 480x320
  textures/gui/os/banner_*.png     app banners
  textures/gui/os/scan.png         CRT scanlines + vignette
  textures/gui/os/idle_*.png       the in-world monitor: wallpaper + menu bar + dock, 480x320
  java .../client/os/gen/OsAtlas.java   sprite rectangles and wallpaper names
  lang ru_ru / en_us               OS strings, each checked against its box with Minecraft font advances

usage: python3 tools/gen_os.py <project-root>
"""
import json, math, os, random, sys
from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = f"{ROOT}/src/main/resources/assets/retrotech"
TEX = f"{ASSETS}/textures/gui/os"
JAVA = f"{ROOT}/src/main/java/com/retrotech/client/os/gen"
os.makedirs(TEX, exist_ok=True); os.makedirs(JAVA, exist_ok=True)
W, H = 480, 320


# ===================================================================== colour + pixel helpers
def hexc(s, a=255):
    s = s.lstrip("#"); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)
def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(len(a)))

BAYER4 = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
def dither_q(v, x, y, step):
    """Ordered dither of a float channel value to multiples of step (pixel-art banding without hard edges)."""
    t = (BAYER4[y & 3][x & 3] + 0.5) / 16.0
    q = math.floor(v / step + t) * step
    return max(0, min(255, int(q)))

def circle_profile(d):
    """Pixel circle of diameter d: how many pixels to cut from each row of the top half (same formula as OsDraw.java)."""
    r = d / 2; out = []
    for i in range((d + 1) // 2):
        dy = i + 0.5 - r; s = r * r - dy * dy
        out.append(int(r) if s < 0 else max(0, math.ceil(r - math.sqrt(s) - 0.5)))
    return out

CORNER = {0: [], 1: [1], 2: [2, 1], 3: [3, 1, 1], 4: [4, 2, 1, 1], 5: [5, 3, 2, 1, 1]}   # mirrors OsDraw.CORNER

def rrect_mask(w, h, r):
    prof = CORNER[r] if r in CORNER else circle_profile(2 * r)
    m = [[True] * w for _ in range(h)]
    for i, cut in enumerate(prof):
        for x in range(cut):
            for (yy, xx) in ((i, x), (i, w - 1 - x), (h - 1 - i, x), (h - 1 - i, w - 1 - x)):
                if 0 <= yy < h and 0 <= xx < w: m[yy][xx] = False
    return m

def disc_mask(d):
    prof = circle_profile(d)
    m = [[True] * d for _ in range(d)]
    for i, cut in enumerate(prof):
        for x in range(cut):
            for (yy, xx) in ((i, x), (i, d - 1 - x), (d - 1 - i, x), (d - 1 - i, d - 1 - x)): m[yy][xx] = False
    return m

def art(rows, pal):
    """Char-map pixel art -> RGBA image. '.' and ' ' are transparent."""
    h, w = len(rows), max(len(r) for r in rows)
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); px = im.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch not in ". ": px[x, y] = pal[ch]
    return im

def mask(rows):
    return art(rows, {"X": (255, 255, 255, 255)})


# ===================================================================== glyphs: white masks, tinted at draw time
G = {}
def glyph(name, s): G[name] = [r for r in s.strip("\n").split("\n")]

glyph("logo", """
.....XX..
....XX...
....X....
...XXX...
..XXXXX..
..XXXXX..
.XXXXXXX.
XXXXXXXXX
XXXXXXXXX
.XXXXXXX.
..XXXXX..""")
glyph("home", """
....X....
...XXX...
..XXXXX..
.XXXXXXX.
XXXXXXXXX
.XXXXXXX.
.XXX.XXX.
.XXX.XXX.""")
glyph("grid", """
XXX.XXX
XXX.XXX
XXX.XXX
.......
XXX.XXX
XXX.XXX
XXX.XXX""")
glyph("cart", """
XX.......
.X.......
.XXXXXXXX
.XXXXXXXX
..XXXXXX.
..XXXXX..
..X......
...XXXXX.
...X...X.""")
glyph("heart_o", """
.XX...XX.
X..X.X..X
X...X...X
X.......X
.X.....X.
..X...X..
...X.X...
....X....""")
glyph("wand", """
......X.X
.......X.
......X.X
.....X...
....X....
...X.....
..X......
.X.......
X........""")
glyph("heart", """
.XX...XX.
XXXX.XXXX
XXXXXXXXX
XXXXXXXXX
.XXXXXXX.
..XXXXX..
...XXX...
....X....""")
glyph("star", """
...X...
...X...
XXXXXXX
.XXXXX.
..XXX..
.XX.XX.
.X...X.""")
glyph("star_big", """
......X......
......X......
.....XXX.....
.....XXX.....
XXXXXXXXXXXXX
.XXXXXXXXXXX.
..XXXXXXXXX..
...XXXXXXX...
...XXXXXXX...
..XXXXXXXXX..
..XXXX.XXXX..
.XXX.....XXX.
.X.........X.""")
glyph("play", """
X......
XXX....
XXXXX..
XXXXXXX
XXXXX..
XXX....
X......""")
glyph("pause", """
XX..XX
XX..XX
XX..XX
XX..XX
XX..XX
XX..XX
XX..XX""")
glyph("next", """
X...X....
XX..XX...
XXX.XXX..
XXXXXXXX.
XXX.XXX..
XX..XX...
X...X....""")
G["prev"] = [r[::-1] for r in G["next"]]
glyph("boom", """
.XXXXX.
XXX.XXX
XXXXXXX
XX...XX
X..X..X
X.XXX.X
X..X..X
XX...XX
.XXXXX.""")
glyph("play_s", """
X...
XX..
XXX.
XX..
X...""")
glyph("shuffle", """
.......X.
XX...XXXX
..X.X..X.
...X.....
..X.X..X.
XX...XXXX
.......X.""")
glyph("repeat", """
......X..
.XXXXXXX.
X.....X.X
X.......X
X.X.....X
.XXXXXXX.
..X......""")
glyph("speaker", """
...X.....
..XX...X.
XXXX.X..X
XXXX..X.X
XXXX.X..X
..XX...X.
...X.....""")
glyph("speaker_1", """
...X.....
..XX.....
XXXX.X...
XXXX..X..
XXXX.X...
..XX.....
...X.....""")
glyph("speaker_x", """
...X.....
..XX.....
XXXX.X.X.
XXXX..X..
XXXX.X.X.
..XX.....
...X.....""")
glyph("pip", """
XXXXXXXXX
X.......X
X.......X
X...XXXXX
X...XXXXX
X...XXXXX
XXXXXXXXX""")
glyph("radio", """
..XXXXX..
.X.....X.
X..XXX..X
X.X...X.X
X..XXX..X
.X.....X.
..XXXXX..""")
glyph("speaker_s", """
...X.
..XX.
XXXX.
XXXX.
XXXX.
..XX.
...X.""")
glyph("cc", """
.XXXXXXX.
XXX.....X
XXX.....X
.XXXXXXX.
.........
.XXXXXXX.
X.....XXX
X.....XXX
.XXXXXXX.""")
glyph("note", """
..XXXXXX
..XXXXXX
..X....X
..X....X
..X....X
XXX..XXX
XXX.XXXX
XX...XX.""")
glyph("disc", """
..XXXXX..
.XX...XX.
XX.....XX
X...X...X
X..XXX..X
X...X...X
XX.....XX
.XX...XX.
..XXXXX..""")
glyph("person", """
..XXX..
.XXXXX.
.XXXXX.
..XXX..
.......
.XXXXX.
XXXXXXX
XXXXXXX""")
glyph("list", """
X.XXXXXX
........
X.XXXXXX
........
X.XXXXXX
........
X.XXXXXX""")
glyph("folder", """
XXX......
XXXXXXXXX
X........
XXXXXXXXX
XXXXXXXXX
XXXXXXXXX
XXXXXXXXX""")
glyph("plus", """
...X...
...X...
...X...
XXXXXXX
...X...
...X...
...X...""")
glyph("minus", """
XXXXXXX""")
glyph("x", """
X.....X
.X...X.
..X.X..
...X...
..X.X..
.X...X.
X.....X""")
glyph("check", """
......X
.....XX
X...XX.
XX.XX..
.XXX...
..X....""")
glyph("chev_r", """
X...
XX..
.XX.
..XX
.XX.
XX..
X...""")
G["chev_l"] = [r[::-1] for r in G["chev_r"]]
glyph("chev_r_s", """
X..
.X.
..X
.X.
X..""")
glyph("chev_d", """
X.....X
XX...XX
.XX.XX.
..XXX..
...X...""")
glyph("clock", """
..XXX..
.X...X.
X..X..X
X..XX.X
X.....X
.X...X.
..XXX..""")
glyph("history", """
.XXXX...
X....X..
...X..X.
X..XX.X.
X.....X.
.X...X..
..XXX...""")
glyph("tv", """
.X...X...
..X.X....
XXXXXXXXX
X.......X
X..X....X
X..XX...X
X..X....X
X.......X
XXXXXXXXX""")
glyph("thumb", """
...XX...
...XX...
..XX....
XX.XXXXX
XX.XXXXX
XX.XXXXX
XX.XXXX.
XX.XXX..""")
glyph("expand", """
XXX...XXX
X.......X
X.......X
.........
.........
X.......X
X.......X
XXX...XXX""")
glyph("shrink", """
..X...X..
..X...X..
XXX...XXX
.........
.........
XXX...XXX
..X...X..
..X...X..""")
glyph("trash", """
..XXX..
XXXXXXX
.X...X.
.X.X.X.
.X.X.X.
.X.X.X.
.XXXXX.""")
G["chev_u"] = G["chev_d"][::-1]
glyph("comment", """
XXXXXXXX.
X......X.
X.XXXX.X.
X......X.
X.XXX..X.
XXXXXXXX.
.XX......
.X.......""")
glyph("shorts", """
...XXX.
..XXXX.
.XX..X.
XX.X.XX
XX.XX.X
.X..XX.
.XXXX..
.XXX...""")
glyph("lines", """
XXXXXXX
.......
XXXXX..
.......
XXXXXXX
.......
XXXX...""")
glyph("image", """
XXXXXXXXX
X.......X
X.XX....X
X.XX..X.X
X....XXXX
X.X.XXXXX
XXXXXXXXX""")
glyph("monitor", """
XXXXXXXXX
X.......X
X.......X
X.......X
XXXXXXXXX
...XXX...
..XXXXX..""")
glyph("gear", """
....X....
.X.XXX.X.
..XXXXX..
.XXX.XXX.
XXX...XXX
.XXX.XXX.
..XXXXX..
.X.XXX.X.
....X....""")
glyph("sun", """
....X....
.X.....X.
...XXX...
..XXXXX..
X.XXXXX.X
..XXXXX..
...XXX...
.X.....X.
....X....""")
glyph("sun_s", """
X..X..X
.......
..XXX..
X.XXX.X
..XXX..
.......
X..X..X""")
glyph("moon", """
..XXX..
.XXX...
XXX....
XXX....
XXX....
.XXX..X
..XXXX.""")
glyph("power", """
....X....
.X..X..X.
X...X...X
X...X...X
X.......X
X.......X
.X.....X.
..XXXXX..""")
glyph("appearance", """
..XXXXX..
.X..XXXX.
X...XXXXX
X...XXXXX
X...XXXXX
X...XXXXX
X...XXXXX
.X..XXXX.
..XXXXX..""")
glyph("info", """
..XXX..
.XX.XX.
XXXXXXX
XXX.XXX
XXX.XXX
.XX.XX.
..XXX..""")
glyph("search", """
.XXX....
X...X...
X...X...
X...X...
.XXX....
....X...
.....X..
......X.""")
glyph("bag", """
..XXX..
.X...X.
XXXXXXX
XXXXXXX
XXXXXXX
XXXXXXX
XXXXXXX""")
glyph("wallet", """
.XXXXXXX.
XXXXXXXXX
XXXXXX..X
XXXXXX..X
XXXXXXXXX
XXXXXXXXX""")
glyph("tl_x", "X.X\n.X.\nX.X")
glyph("tl_min", "...\nXXX\n...")
glyph("tl_plus", ".X.\nXXX\n.X.")
glyph("dot", "XX\nXX")
# circle masks: traffic lights, switch knobs, slider knobs, artist photos (ring of the background colour)
for d in (5, 7, 8, 9, 12, 16):
    G[f"disc{d}"] = ["".join("X" if v else "." for v in row) for row in disc_mask(d)]
def corner_cut(d):
    """Inverse of a disc: paints the corners outside a circle of diameter d (used to round photos)."""
    m = disc_mask(d); return ["".join("." if v else "X" for v in row) for row in m]
for d in (64,):
    G[f"round{d}"] = corner_cut(d)
# rounded-corner cut for covers: radius 3, painted in the background colour over each corner of a square image
G["corner_tl"] = ["XXX", "X..", "X.."]
G["corner_tr"] = [r[::-1] for r in G["corner_tl"]]
G["corner_bl"] = G["corner_tl"][::-1]
G["corner_br"] = G["corner_tr"][::-1]


# ===================================================================== colour sprites
C = {}   # name -> Image

def gradient_shape(w, h, m, top, bottom, step=12, hl=True):
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); px = im.load()
    for y in range(h):
        t = y / max(1, h - 1)
        col = mix(top, bottom, t)
        for x in range(w):
            if not m[y][x]: continue
            px[x, y] = (dither_q(col[0], x, y, step), dither_q(col[1], x, y, step), dither_q(col[2], x, y, step), 255)
    if hl:   # one-pixel light rim on top, darker rim at the bottom: reads as a soft bevel at 1x
        for x in range(w):
            for y in range(h):
                if m[y][x]:
                    px[x, y] = mix(px[x, y], (255, 255, 255, 255), 0.35); break
            for y in range(h - 1, -1, -1):
                if m[y][x]:
                    px[x, y] = mix(px[x, y], (0, 0, 0, 255), 0.18); break
    return im

def paste(dst, src, x, y): dst.alpha_composite(src, (x, y))

def app_icon(top, bottom, motif, mx=None, my=None):
    im = gradient_shape(24, 24, rrect_mask(24, 24, 5), hexc(top), hexc(bottom))
    if motif is not None:
        mx = (24 - motif.width) // 2 if mx is None else mx
        my = (24 - motif.height) // 2 if my is None else my
        # soft drop shadow under the motif, one pixel down
        sh = Image.new("RGBA", motif.size, (0, 0, 0, 0)); sp = sh.load(); mp = motif.load()
        for y in range(motif.height):
            for x in range(motif.width):
                if mp[x, y][3]: sp[x, y] = (0, 0, 0, 60)
        paste(im, sh, mx, my + 1); paste(im, motif, mx, my)
    return im

BURGER = art("""
....bbbbbb....
..bbbsbbbbbb..
.bbbbbbbsbbbb.
bsbbbbbbbbbbsb
bbbbbbbbbbbbbb
gggggggggggggg
.gyyyyyyyyyyg.
pppppppppppppp
PPPPPPPPPPPPPP
rrrrrrrrrrrrrr
BBBBBBBBBBBBBB
.BBBBBBBBBBBB.""".strip("\n").split("\n"),
    {"b": hexc("F6B85E"), "s": hexc("FFF4D6"), "g": hexc("67CF5C"), "y": hexc("FFD63A"), "p": hexc("8A4A2F"),
     "P": hexc("6B3522"), "r": hexc("F0533F"), "B": hexc("E49A46")})
def pick_motif():
    """Pickaxe: handle from bottom-left to top-right, head arc centred on the handle base."""
    im = Image.new("RGBA", (14, 14), (0, 0, 0, 0)); px = im.load()
    cx, cy = 2.0, 12.0
    for y in range(14):
        for x in range(14):
            dx, dy = x + 0.5 - cx, cy - (y + 0.5); r = math.hypot(dx, dy); a = math.degrees(math.atan2(dy, dx))
            if 8.6 <= r <= 11.0 and 4 <= a <= 86:
                px[x, y] = hexc("EFFFFF") if r > 9.9 else hexc("74DDE9")
    for k in range(9):
        x, y = 1 + k, 12 - k
        for (xx, yy, col) in ((x, y, "C98A4E"), (x + 1, y, "8C5528")):
            if xx < 14 and px[xx, yy][3] == 0: px[xx, yy] = hexc(col)
    return im
PICK = pick_motif()
NOTE_W = art("""
.....wwwwwww
...wwwwwwwww
...wwwww...w
...w.......w
...w.......w
...w.......w
...w.......w
.www.....www
wwww....wwww
wwww....wwww
.ww......ww.""".strip("\n").split("\n"), {"w": (255, 255, 255, 255)})
def gear_motif(n=14):
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0)); px = im.load(); c = n / 2
    for y in range(n):
        for x in range(n):
            dx, dy = x + 0.5 - c, y + 0.5 - c; r = math.hypot(dx, dy); a = math.degrees(math.atan2(dy, dx)) % 45
            tooth = min(a, 45 - a) < 11
            if r <= 2.3: continue
            if r <= 5.0 or (tooth and r <= 6.9):
                px[x, y] = hexc("FFFFFF") if dx + dy < -1 else hexc("E3E6EA") if dx + dy < 3 else hexc("C4C9D0")
    return im
GEAR = gear_motif()

C["app_food"] = app_icon("FF8A5C", "EF3E5C", BURGER)
C["app_tools"] = app_icon("37C9B8", "11807E", PICK)
C["app_music"] = app_icon("C17BFF", "6A35F0", NOTE_W)
C["app_settings"] = app_icon("A9AEB6", "5D636D", GEAR)

def folder_icon():
    im = Image.new("RGBA", (24, 24), (0, 0, 0, 0))
    back = gradient_shape(22, 15, rrect_mask(22, 15, 2), hexc("4AA3F0"), hexc("2F83D8"), hl=False)
    tab = gradient_shape(9, 4, rrect_mask(9, 4, 1), hexc("4AA3F0"), hexc("3D96E8"), hl=False)
    front = gradient_shape(22, 13, rrect_mask(22, 13, 2), hexc("8FD0FF"), hexc("55AFF6"))
    paste(im, tab, 1, 4); paste(im, back, 1, 6); paste(im, front, 1, 9)
    note = mask(G["note"]).copy(); n = note.load()
    for y in range(note.height):
        for x in range(note.width):
            if n[x, y][3]: n[x, y] = (40, 120, 205, 255)
    paste(im, note, 8, 12)
    return im
C["app_folder"] = folder_icon()


# ---- ParanoidOS dock icons, 28x28: superellipse tile, top-lit gradient, same-hue rim, white symbol with soft shadow
def squircle(n=28, power=5.0):
    r = n / 2; m = [[False] * n for _ in range(n)]
    for y in range(n):
        for x in range(n):
            dx, dy = abs(x + 0.5 - r) / r, abs(y + 0.5 - r) / r
            m[y][x] = dx ** power + dy ** power <= 1.0
    return m
SQ = squircle()
def tile28(top, bottom, step=1):
    im = gradient_shape(28, 28, SQ, hexc(top), hexc(bottom), step=step, hl=False); px = im.load()
    for x in range(28):
        ys = [y for y in range(28) if SQ[y][x]]
        if not ys: continue
        px[x, ys[0]] = mix(px[x, ys[0]], (255, 255, 255, 255), 0.28)
        px[x, ys[-1]] = mix(px[x, ys[-1]], (0, 0, 0, 255), 0.10)
    for y in range(28):
        xs = [x for x in range(28) if SQ[y][x]]
        if not xs: continue
        for x in (xs[0], xs[-1]): px[x, y] = mix(px[x, y], (0, 0, 0, 255), 0.04)
    return im
def symbol(im, motif, x, y, shadow=70):
    sh = Image.new("RGBA", motif.size, (0, 0, 0, 0)); sp = sh.load(); mp = motif.load()
    for j in range(motif.height):
        for i in range(motif.width):
            if mp[i, j][3]: sp[i, j] = (0, 0, 0, shadow)
    im.alpha_composite(sh, (x, y + 1)); im.alpha_composite(motif, (x, y))
WH = {"W": (255, 255, 255, 255), "w": (232, 230, 240, 255), "g": (205, 202, 216, 255)}
CLOCHE = art("""
........WW........
.......WWWW.......
........WW........
.....WWWWWWWW.....
...WWWWWWWWWWwW...
..WWWWWWWWWWWwwW..
.WWgWWWWWWWWWWwwW.
.WgWWWWWWWWWWWwwW.
WWWWWWWWWWWWWWWwwW
WWWWWWWWWWWWWWwwwW
..................
WWWWWWWWWWWWWWWWWW
.wwwwwwwwwwwwwwww.""".strip("\n").split("\n"), WH)
NOTE2 = art("""
.......WWWWWWWW
....WWWWWWWWWWW
....WWWWWWWwwWW
....WWWW....wWW
....WW.......WW
....WW.......WW
....WW.......WW
....WW.......WW
....WW.......WW
.WWWWW....WWWWW
WWWWWW...WWWWWW
WWWWWw...WWWWWw
.WWWw.....WWWw.""".strip("\n").split("\n"), WH)
def pick28():
    im = Image.new("RGBA", (18, 18), (0, 0, 0, 0)); px = im.load(); cx, cy = 2.5, 15.5
    for y in range(18):
        for x in range(18):
            dx, dy = x + 0.5 - cx, cy - (y + 0.5); r = math.hypot(dx, dy); a = math.degrees(math.atan2(dy, dx))
            if 11.2 <= r <= 14.2 and 3 <= a <= 87: px[x, y] = WH["W"] if r > 12.6 else WH["w"]
    for k in range(12):
        x, y = 1 + k, 16 - k
        for (xx, yy, c) in ((x, y, "W"), (x + 1, y, "W"), (x + 1, y + 1, "g")):
            if xx < 18 and px[xx, yy][3] == 0: px[xx, yy] = WH[c]
    return im
def gear28():
    n = 20; im = Image.new("RGBA", (n, n), (0, 0, 0, 0)); px = im.load(); c = n / 2
    for y in range(n):
        for x in range(n):
            dx, dy = x + 0.5 - c, y + 0.5 - c; r = math.hypot(dx, dy); a = math.degrees(math.atan2(dy, dx)) % 30
            tooth = min(a, 30 - a) < 7.5
            if r <= 3.2: continue
            if r <= 7.4 or (tooth and r <= 9.8):
                base = (86, 92, 104) if r > 4.4 else (66, 70, 80)
                k = 0.35 if dx + dy < -2 else 0.0 if dx + dy < 4 else -0.25
                col = mix(base + (255,), (255, 255, 255, 255), k) if k > 0 else mix(base + (255,), (0, 0, 0, 255), -k)
                px[x, y] = col
    return im
def icon28(top, bottom, motif):
    im = tile28(top, bottom); symbol(im, motif, (28 - motif.width) // 2, (28 - motif.height) // 2); return im
C["app_food"] = icon28("FF9A4A", "EE3A5E", CLOCHE)
C["app_tools"] = icon28("3CC8D8", "1F6FD0", pick28())
C["app_music"] = icon28("B67CFF", "F0509A", NOTE2)
st = tile28("F2F3F6", "B8BCC6"); symbol(st, gear28(), 4, 4, 50); C["app_settings"] = st
TUBE = art("""
...W.....W...
....W...W....
.....W.W.....
WWWWWWWWWWWWW
WwwwwwwwwwwwW
Www..r.....wW
Www..rr....wW
Www..rrr...wW
Www..rr....wW
Www..r.....wW
WwwwwwwwwwwwW
WWWWWWWWWWWWW
.gg.......gg.""".strip("\n").split("\n"), {"W": (255, 255, 255, 255), "w": (255, 236, 236, 255), "g": (255, 205, 205, 255), "r": (230, 42, 52, 255)})
C["app_tube"] = icon28("FF5A4E", "D4162C", TUBE)

# ---- «Чирик» (мессенджер): значок, глифы, реакции, стикеры
BIRD = art("""
.....WWWW.......
...WWWWWWWW.....
..WWWWWWkWWW....
..WWWWWWWWWWoo..
.WWWWWWWWWWWooo.
.WWwwwwWWWWW....
WWWwwwwwWWWWW...
WWWWwwwwWWWWW...
.WWWWWWWWWWWW...
..WWWWWWWWWW....
....WWWWWWW.....
.....o...o......
....oo..oo......""".strip("\n").split("\n"), {"W": (255, 255, 255, 255), "w": (206, 226, 245, 255), "k": (24, 30, 44, 255), "o": (255, 170, 40, 255)})
C["app_chat"] = icon28("5CC8FF", "1F7BE0", BIRD)

# ---- Заметки, Калькулятор, Календарь, Магазин
NOTEPAD = art("""
.YYYYYYYYYYYY.
YYYYYYYYYYYYYY
YyyyyyyyyyyyyY
WWWWWWWWWWWWWW
WWWWWWWWWWWWWW
WWggggggggggWW
WWWWWWWWWWWWWW
WWggggggggWWWW
WWWWWWWWWWWWWW
WWggggggggggWW
WWWWWWWWWWWWWW
WWggggggWWWWWW
WWWWWWWWWWWWWW
.WWWWWWWWWWWW.""".strip("\n").split("\n"), {"Y": (255, 204, 40, 255), "y": (230, 170, 20, 255), "W": (255, 255, 255, 255), "g": (196, 196, 204, 255)})
C["app_notes"] = icon28("FFF4C8", "E8D9A0", NOTEPAD)
CALCI = art("""
.ddddddddddddd.
ddWWWWWWWWWWWdd
ddWWWWWWWWWWWdd
ddddddddddddddd
dgg.gg.gg.oo.dd
dgg.gg.gg.oo.dd
ddddddddddddddd
dgg.gg.gg.oo.dd
dgg.gg.gg.oo.dd
ddddddddddddddd
dgg.gg.gg.oo.dd
dgg.gg.gg.oo.dd
ddddddddddddddd
.ddddddddddddd.""".strip("\n").split("\n"), {"d": (40, 40, 46, 255), ".": (40, 40, 46, 255), "W": (230, 236, 230, 255), "g": (120, 120, 130, 255), "o": (255, 149, 0, 255)})
C["app_calc"] = icon28("5A5A64", "2A2A30", CALCI)
def calendar_icon():
    """Отрывной календарь: красная шапка (без колец-«ушек»), крупное «17» чистым пикселем, под листом — стопка страниц."""
    im = tile28("FFFFFF", "ECECF1")
    px = im.load()
    R1, R2 = hexc("FF5E57"), hexc("E2332C")
    for y in range(0, 9):                       # красная шапка (в форме плитки)
        for x in range(28):
            if px[x, y][3]: px[x, y] = mix(R1, R2, y / 8)
    for x in range(28):                         # блик и тень на краю шапки
        if px[x, 9][3]: px[x, 9] = (205, 40, 36, 255)
    ONE = ["..XX..", ".XXX..", "XXXX..", "..XX..", "..XX..", "..XX..", "..XX..", "..XX..", "..XX..", "XXXXXX", "XXXXXX"]
    SEVEN = ["XXXXXX", "XXXXXX", "....XX", "...XX.", "...XX.", "..XX..", "..XX..", "..XX..", ".XX...", ".XX...", ".XX..."]
    ink = (32, 32, 40, 255)
    for ox, rows in ((7, ONE), (15, SEVEN)):
        for yy, row in enumerate(rows):
            for xx, c in enumerate(row):
                if c == "X": px[ox + xx, 12 + yy] = ink
    for x in range(4, 24):                      # стопка листов внизу
        if px[x, 24][3]: px[x, 24] = (214, 214, 222, 255)
        if px[x, 26][3] and 5 <= x <= 22: px[x, 26] = (200, 200, 210, 255)
    return im
C["app_calendar"] = calendar_icon()
def launchpad_icon():
    im = tile28("9A9AA6", "5C5C68")
    px = im.load()
    cols = [(255, 95, 87), (255, 189, 46), (40, 200, 64), (10, 132, 255), (175, 82, 222), (255, 45, 85), (100, 210, 255), (255, 149, 0), (52, 199, 89)]
    for k, c in enumerate(cols):
        gx, gy = 5 + (k % 3) * 6, 5 + (k // 3) * 6
        for yy in range(5):
            for xx in range(5):
                if (xx in (0, 4)) and (yy in (0, 4)): continue
                cc = c if yy > 0 else tuple(min(255, v + 40) for v in c[:3]) + (255,)
                px[gx + xx, gy + yy] = cc if len(cc) == 4 else cc + (255,)
    return im
C["app_launchpad"] = launchpad_icon()
# PearStore: белая сумка с вырезанной грушей (вырез — цвета плитки)
BAG_ROWS = """
.....WWWWWWW.....
....WW.....WW....
....W.......W....
..WWWWWWWWWWWWW..
..WgggggggggggW..
..WWWWWWWSGWWWW..
..WWWWWWWSGGWWW..
..WWWWWWbbbWWWW..
..WWWWWbbbbbWWW..
..WWWWbbbbbbbWW..
..WWWWbbbbbbbWW..
..WWWWbbbbbbbWW..
..WWWWWbbbbbWWW..
..WWWWWWbbbWWWW..
..WWWWWWWWWWWWW..""".strip("\n").split("\n")
SPROUT = art(BAG_ROWS, {"W": (255, 255, 255, 255), "g": (214, 228, 248, 255), "b": (38, 116, 226, 255), "S": (120, 76, 36, 255), "G": (110, 214, 90, 255)})
SPROUT_GLASS = art(BAG_ROWS, {"W": (255, 255, 255, 255), "g": (255, 255, 255, 150), "b": (0, 0, 0, 0), "S": (0, 0, 0, 0), "G": (0, 0, 0, 0)})
C["app_store"] = icon28("4FB3FF", "1E5BD8", SPROUT)

# ---- Погода, Почта, Банк
WXI = art("""
...Y..........
.Y.YYY........
..YYYYY.......
YYYYYYY.......
..YYYWWWW.....
.YYYWWWWWW....
...WWWWWWWWWW.
..WWWWWWWWWWWW
.WWWWWWWWWWWWW
.WWWWWWWWWWWWw
..wwwwwwwwwww.""".strip("\n").split("\n"), {"Y": (255, 214, 64, 255), "W": (255, 255, 255, 255), "w": (214, 230, 248, 255)})
C["app_weather"] = icon28("4FB0FF", "1F62D6", WXI)
MAILI = art("""
WWWWWWWWWWWWWWWW
WbWWWWWWWWWWWWbW
WWbbWWWWWWWWbbWW
WWWWbbWWWWbbWWWW
WWWWWWbbbbWWWWWW
WWWWWWWWWWWWWWWW
WWWWWWWWWWWWWWWW
WWWWWWWWWWWWWWWW
WWWWWWWWWWWWWWWW
wwwwwwwwwwwwwwww""".strip("\n").split("\n"), {"W": (255, 255, 255, 255), "w": (214, 228, 246, 255), "b": (120, 170, 235, 255)})
C["app_mail"] = icon28("5AB4FF", "1F6AE0", MAILI)
BANKI = art("""
.WWWWWWWWWWWWWWW.
WWWWWWWWWWWWWWWWW
WWWWWWWWWWWWWWWWW
kkkkkkkkkkkkkkkkk
WWWWWWWWWWWWWWWWW
WWyyyWWWWWWWWgGWW
WWyYyWWWWWWWgGGgW
WWyyyWWWWWWWWgGWW
WWWWWWWWWWWWWWWWW
.wwwwwwwwwwwwwww.""".strip("\n").split("\n"), {"W": (255, 255, 255, 255), "w": (210, 236, 222, 255), "k": (30, 70, 52, 255),
    "y": (255, 204, 64, 255), "Y": (230, 160, 30, 255), "g": (60, 210, 120, 255), "G": (20, 150, 80, 255)})
C["app_bank"] = icon28("34D17E", "0E8A52", BANKI)
# ---- телефон: трубка (иконка приложения «Телефон» и глиф)
PHONEI = art("""
.WWW..........
WWWWW.........
WWWWW.........
WWWW..........
.WWW..........
.WWWW.........
..WWWW........
...WWWW...WW..
....WWWWWWWWW.
.....WWWWWWWWW
.......WWWWWWW
.........WWWW.""".strip("\n").split("\n"), {"W": (255, 255, 255, 255)})
C["app_phone"] = icon28("6EF08A", "1FB84F", PHONEI)
# ---- телефон: «Сообщения» — белое облачко с хвостиком, как в iOS
BUBBLEI = art("""
....WWWWWWWW....
..WWWWWWWWWWWW..
.WWWWWWWWWWWWWW.
WWWWWWWWWWWWWWWW
WWWWWWWWWWWWWWWW
WWWWWWWWWWWWWWWW
WWWWWWWWWWWWWWWW
.WWWWWWWWWWWWWW.
..WWWWWWWWWWWW..
.WWWWWWWWWWW....
WWWW............""".strip("\n").split("\n"), {"W": (255, 255, 255, 255)})
C["app_msgs"] = icon28("7CF28C", "22C04A", BUBBLEI)
# ---- телефон: игра «Рыжик» — мордочка из текстуры кота (лицевая сторона головы u 6..26, v 7..25) и ушки
def cat_icon():
    im = tile28("FFE1B0", "FFB36B")
    face = Image.open(f"{ASSETS}/textures/phone/cat/normal.png").convert("RGBA").crop((6, 7, 26, 25))
    ear = (236, 140, 62, 255); inner = (255, 182, 193, 255)
    px = im.load()
    for k, x0 in enumerate((5, 17)):
        for j in range(5):
            for i in range(6 - j):
                xx = x0 + (i + j // 2 if k == 0 else i + (j + 1) // 2)
                px[xx, 4 + (4 - j)] = ear
        px[x0 + 2, 7] = inner; px[x0 + 3, 7] = inner
    sh = Image.new("RGBA", (20, 18), (0, 0, 0, 60))
    im.alpha_composite(sh, (4, 9)); im.alpha_composite(face, (4, 8))
    return im
C["app_cat"] = cat_icon()
# ---- телефон: игры «Блоки», «Пташка», «Змейка»
def blocks_icon():
    im = tile28("D9C4FF", "A98BF0"); px = im.load()
    cells = [(8, 7, "8FD8F0"), (14, 7, "8FD8F0"), (8, 13, "FFE08A"), (14, 13, "FF9FB4"), (20, 13, "FF9FB4"), (8, 19, "9BE3B0"), (14, 19, "FFE08A"), (20, 19, "FFE08A")]
    for x, y, col in cells:
        c = hexc(col)
        for j in range(5):
            for i in range(5):
                px[x + i, y + j] = c
        for i in range(5): px[x + i, y] = mix(c, (255, 255, 255, 255), 0.5)
        for j in range(5): px[x + 4, y + j] = mix(c, (90, 78, 112, 255), 0.25)
    return im
C["app_blocks"] = blocks_icon()
CHICK = art("""
...YYYYY....
..YYYYYWW...
.YYYYYWKW...
WWWYYYYWWOO.
WWWWYYPYOOOO
.WWYYYYYOO..
..YYYYYYY...
...YYYYY....""".strip("\n").split("\n"), {"Y": (255, 224, 122, 255), "W": (255, 251, 240, 255), "K": (90, 78, 112, 255),
                                         "O": (255, 160, 90, 255), "P": (255, 179, 193, 255)})
def bird_icon():
    im = tile28("BDE8FF", "7FCBEB"); px = im.load()
    for x in range(28):
        for y in range(21, 27):
            if SQ[y][x]: px[x, y] = (168, 224, 184, 255) if y < 23 else (243, 217, 177, 255)
    for y in range(3, 9):
        for x in range(19, 25): px[x, y] = (168, 230, 196, 255)
    big = CHICK.resize((CHICK.width * 1, CHICK.height * 1))
    im.alpha_composite(big, (7, 10))
    return im
C["app_bird"] = bird_icon()
def snake_icon():
    im = tile28("CFF2E0", "8FD8B2"); px = im.load()
    path = [(6, 18), (7, 18), (8, 18), (9, 18), (10, 18), (10, 17), (10, 16), (10, 15), (10, 14), (11, 14), (12, 14), (13, 14), (14, 14), (15, 14), (16, 14), (16, 13), (16, 12), (16, 11), (16, 10), (17, 10), (18, 10), (19, 10)]
    for k, (x, y) in enumerate(path):
        c = mix((184, 235, 207, 255), (108, 196, 151, 255), k / len(path))
        for j in range(3):
            for i in range(3): px[x - 1 + i, y - 1 + j] = c
    hx, hy = 20, 10
    for j in range(5):
        for i in range(5): px[hx - 1 + i, hy - 2 + j] = (108, 196, 151, 255)
    px[hx + 1, hy - 1] = (255, 255, 255, 255); px[hx + 2, hy - 1] = (62, 53, 80, 255)
    for (x, y) in [(20, 19), (21, 19), (19, 20), (20, 20), (21, 20), (22, 20), (20, 21), (21, 21)]: px[x, y] = (255, 143, 163, 255)
    px[20, 18] = (127, 211, 166, 255); px[21, 18] = (127, 211, 166, 255)
    return im
C["app_snake"] = snake_icon()
PETALS = [(255, 149, 0), (255, 204, 0), (52, 199, 89), (48, 176, 199), (0, 122, 255), (88, 86, 214), (175, 82, 222), (255, 59, 48)]
def flower(n=20):
    """Цветок «Фото»: восемь полупрозрачных лепестков по кругу."""
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0)); px = im.load(); c = n / 2
    for k, col in enumerate(PETALS):
        a = math.radians(k * 45 - 90); ca, sa = math.cos(a), math.sin(a)
        for y in range(n):
            for x in range(n):
                dx, dy = x + 0.5 - c, y + 0.5 - c
                u = dx * ca + dy * sa - 4.6; v = -dx * sa + dy * ca
                if (u / 4.6) ** 2 + (v / 2.5) ** 2 <= 1:
                    old = px[x, y]
                    new = col + (255,)
                    px[x, y] = new if old[3] == 0 else tuple(round(old[i] * 0.45 + new[i] * 0.55) for i in range(3)) + (255,)
    return im
FLOWER = flower()
def photos_icon():
    im = tile28("FFFFFF", "E9E9EF"); im.alpha_composite(FLOWER, (4, 4)); return im
C["app_photos"] = photos_icon()
def paint_art(mono=False):
    """Иконка рисовалки: кисть с каплей краски и радужный мазок под ней (28x28, чистым пикселем)."""
    im = Image.new("RGBA", (28, 28), (0, 0, 0, 0)); px = im.load()
    def put(x, y, c):
        if 0 <= x < 28 and 0 <= y < 28: px[x, y] = c
    def thick(x0, y0, x1, y1, t, c):
        n = max(abs(x1 - x0), abs(y1 - y0))
        for i in range(n + 1):
            x = round(x0 + (x1 - x0) * i / max(1, n)); y = round(y0 + (y1 - y0) * i / max(1, n))
            for dx in range(t):
                for dy in range(t): put(x + dx, y + dy, c)
    W = (255, 255, 255, 255)
    bands = ["FF4D6D", "FFB020", "3DDC84", "3AA0FF"]
    for xx in range(4, 24):                                  # радужный мазок
        t = (xx - 4) / 19
        cy = 22.5 - 4.2 * math.sin(math.pi * t * 0.92)
        for bi, col in enumerate(bands):
            y0 = round(cy + (bi - 2) * 1.7)
            for dy in range(2): put(xx, y0 + dy, W if mono else hexc(col))
    for yy in range(18, 27):                                 # скруглённые концы мазка
        pass
    thick(21, 2, 13, 10, 4, W)                               # ручка
    if not mono:
        thick(24, 5, 16, 13, 1, (205, 210, 232, 255)); thick(21, 2, 14, 9, 1, (255, 255, 255, 255))   # тень и блик на ручке
        thick(13, 10, 11, 12, 4, (176, 184, 204, 255))       # обойма
        thick(12, 12, 10, 14, 4, (200, 206, 224, 255))
    else:
        thick(13, 11, 10, 14, 3, W)
    for (bx, by) in ((8, 14), (9, 14), (10, 14), (8, 15), (9, 15), (10, 15), (11, 15), (7, 16), (8, 16), (9, 16), (10, 16), (8, 17), (9, 17), (8, 18)):   # щетина с краской
        put(bx, by, W if mono else hexc("FF4D6D"))
    if not mono:
        put(8, 15, (255, 190, 200, 255)); put(9, 14, (255, 150, 170, 255))
    return im
def paint_icon():
    im = tile28("9C8CFF", "4B3FE0"); px = im.load()
    art = paint_art()
    # мягкая тень под рисунком
    sh = Image.new("RGBA", (28, 28), (0, 0, 0, 0)); sp = sh.load(); ap = art.load()
    for y in range(28):
        for x in range(28):
            if ap[x, y][3] and 0 <= x + 1 < 28 and 0 <= y + 1 < 28: sp[x + 1, y + 1] = (30, 20, 120, 110)
    im.alpha_composite(sh); im.alpha_composite(art)
    return im
PAINTART = paint_art(True)
C["app_paint"] = paint_icon()
# «Сапёр» и «Судоку»: котобомба с флажком и доска с цифрами (рисунки — tools/puzzles)
sys.path.insert(0, HERE + "/puzzles")
import glyphs as pz
def mines_icon():
    im = tile28("A6E36C", "4FA83A"); px = im.load()
    for y in range(28):                                      # клетки поля
        for x in range(28):
            if SQ[y][x] and (x // 7 + y // 7) % 2: px[x, y] = mix(px[x, y], (255, 255, 255, 255), 0.13)
    b = pz.bomb(16); sh = Image.new("RGBA", b.size, (0, 0, 0, 0)); sp = sh.load(); bp = b.load()
    for y in range(16):
        for x in range(16):
            if bp[x, y][3]: sp[x, y] = (20, 60, 10, 90)
    im.alpha_composite(sh, (5, 9)); im.alpha_composite(b, (4, 8)); im.alpha_composite(pz.art(pz.FLAG[10], pz.FPAL), (17, 4))
    return im
C["app_mines"] = mines_icon()
def sudoku_grid(mono=False):
    """Доска 3x3 клеток 18x18 с парой цифр."""
    im = Image.new("RGBA", (18, 18), (0, 0, 0, 0)); px = im.load()
    show = {(0, 0): 5, (2, 0): 3, (1, 1): 9, (0, 2): 2, (2, 2): 7}; col = {(1, 1): "FF9FC0", (2, 0): "FFE08A", (0, 2): "BFE6FF"}
    for j in range(3):
        for i in range(3):
            for y in range(5):
                for x in range(5): px[i * 6 + x, j * 6 + y] = (255, 255, 255, 255) if mono or (i, j) not in col else hexc(col[i, j])
            if (i, j) in show:
                for y, r in enumerate(pz.TINY[show[i, j]].split("\n")):
                    for x, ch in enumerate(r):
                        if ch == "X": px[i * 6 + 1 + x, j * 6 + y] = (0, 0, 0, 0) if mono else hexc("5C3148")
    return im
def sudoku_icon():
    im = tile28("FFA9C6", "D94F82"); sh = Image.new("RGBA", (18, 18), (0, 0, 0, 0)); sp = sh.load(); m = sudoku_grid(); mp = m.load()
    for y in range(18):
        for x in range(18):
            if mp[x, y][3]: sp[x, y] = (110, 20, 60, 80)
    im.alpha_composite(sh, (5, 6)); im.alpha_composite(m, (5, 5)); return im
C["app_sudoku"] = sudoku_icon()
# Почти все значки — из tools/icons.py: один стиль, простой символ с одной мягкой тенью (рисунки выше остались символами интерфейса)
import icons as app_icons
ICONS = {n: v for n, v in app_icons.icons().items() if n != "pad"}
for n, (a, b, m) in ICONS.items():
    C["app_" + n] = app_icons.tile(a, b, m)
def relief(m):
    """Стеклянный вид: белый рельеф рисунка — светлое плотнее, тёмное прозрачнее."""
    p = m.load(); L = {(x, y): .3 * p[x, y][0] + .59 * p[x, y][1] + .11 * p[x, y][2] for y in range(28) for x in range(28) if p[x, y][3]}
    lo, hi = min(L.values()), max(L.values()); out = Image.new("RGBA", (28, 28), (0, 0, 0, 0))
    for q, v in L.items(): out.putpixel(q, (255, 255, 255, int(115 + 140 * (v - lo) / max(1, hi - lo))))
    return out
GAMEPAD = art("""
..XXXXXXXXXX..
.XXXXXXXXXXXX.
XXX.XXXXXX.XXX
XX...XXXX.X.XX
XXX.XXXXXX.XXX
XXXXXXXXXXXXXX
.XXX......XXX.""".strip("\n").split("\n"), {"X": (255, 255, 255, 255)})
CATI = art("""
.W.........W..
.WW.......WW..
.WWW.....WWW..
.WWWWWWWWWWW..
WWWWWWWWWWWWW.
WWW..WWW..WWW.
WWW..WWW..WWW.
WWWWWWWWWWWWW.
WWWWW...WWWWW.
.WWWWWWWWWWW..
..WWWWWWWWW...""".strip("\n").split("\n"), {"W": (255, 255, 255, 255)})
glyph("logo_s", """
....XX.
...XX..
...X...
..XXX..
..XXX..
.XXXXX.
XXXXXXX
XXXXXXX
.XXXXX.""")
glyph("mic", """
..XXX..
.XXXXX.
.XXXXX.
.XXXXX.
.XXXXX.
X.XXX.X
X.....X
.XXXXX.
...X...
.XXXXX.""")
glyph("phone", """
XX.......
XXX......
XXX......
.XX......
.XXX.....
..XXX..XX
...XXXXXX
....XXXXX
......XX.""")
glyph("wifi", """
..XXXXXXX..
XX.......XX
...XXXXX...
..X.....X..
....XXX....
.....X.....""")
glyph("wifi2", """
...........
...........
...XXXXX...
..X.....X..
....XXX....
.....X.....""")
glyph("wifi1", """
...........
...........
...........
...........
....XXX....
.....X.....""")
glyph("wind", """
.....XX
XXXXX..
.......
XXXXXXX
.......
XXXX...
....XX.""")
glyph("drop", """
..X..
..X..
.XXX.
XXXXX
XXXXX
XXXXX
.XXX.""")
glyph("card", """
XXXXXXXXX
XXXXXXXXX
.........
XXXXXXXXX
XX...XXXX
XXXXXXXXX""")
glyph("inbox", """
XXXXXXX
X.....X
X.....X
XXX.XXX
X.XXX.X
XXXXXXX""")
glyph("reply", """
..X....
.XX....
XXXXXX.
.XX...X
..X...X
......X""")
glyph("reply_all", """
..X.X....
.XX.XX...
XXXXXXXX.
.XX.XX..X
..X.X...X
........X""")
glyph("forward", """
....X..
....XX.
.XXXXXX
X...XX.
X...X..
X......""")
glyph("clip", """
.XXX.
X...X
X.X.X
X.X.X
X.X.X
X...X
.XXX.""")
glyph("envelope", """
XXXXXXXXX
XX.....XX
X.X...X.X
X..XXX..X
X.......X
XXXXXXXXX""")
glyph("bank", """
....X....
..XXXXX..
XXXXXXXXX
.X.X.X.X.
.X.X.X.X.
.X.X.X.X.
XXXXXXXXX""")
glyph("in", """
...X...
...X...
.X.X.X.
..XXX..
...X...
X.....X
XXXXXXX""")
glyph("out", """
...X...
..XXX..
.X.X.X.
...X...
...X...
X.....X
XXXXXXX""")
glyph("swap", """
....X..
XXXXXX.
....X..
..X....
.XXXXXX
..X....""")
glyph("piggy", """
...XXXX..
XXXXXXXXX
.XXXXXX.X
.XXXXXXXX
..XXXXXX.
..X...X..""")
glyph("percent", """
XX...X
XX..X.
...X..
..X...
.X..XX
X...XX""")

# ---- Liquid Glass: белые маски символов приложений (рисуются поверх стеклянной плитки и тонируются)
def white_mask(motif, cut=0.22):
    out = Image.new("RGBA", motif.size, (0, 0, 0, 0)); op = out.load(); mp = motif.load()
    for y in range(motif.height):
        for x in range(motif.width):
            r, g, b, a = mp[x, y]
            if not a: continue
            lum = (0.3 * r + 0.59 * g + 0.11 * b) / 255
            if lum < cut: continue
            op[x, y] = (255, 255, 255, int(a * min(1.0, 0.35 + 0.75 * lum)))
    return out
def shape_mask(icon, dark=True):
    """Символ на светлой/серой плитке: всё яркое-цветное или тёмное — в белую маску 28x28."""
    out = Image.new("RGBA", (28, 28), (0, 0, 0, 0)); op = out.load(); ip = icon.load()
    for y in range(28):
        for x in range(28):
            r, g, b, a = ip[x, y]
            if a < 200 or not SQ[y][x]: continue
            mx_, mn = max(r, g, b), min(r, g, b)
            sat = (mx_ - mn) / max(1, mx_); lum = (0.3 * r + 0.59 * g + 0.11 * b) / 255
            if sat > 0.3 or (dark and lum < 0.45): op[x, y] = (255, 255, 255, 255 if lum < 0.45 else 235)
    return out
def framed(mask):
    """Маску символа — в центр поля 28x28 (как на цветной иконке)."""
    im = Image.new("RGBA", (28, 28), (0, 0, 0, 0)); im.alpha_composite(mask, ((28 - mask.width) // 2, (28 - mask.height) // 2)); return im
C["glass_food"] = framed(white_mask(CLOCHE))
C["glass_tools"] = framed(white_mask(pick28()))
C["glass_music"] = framed(white_mask(NOTE2))
C["glass_tube"] = framed(white_mask(TUBE))
C["glass_chat"] = framed(white_mask(BIRD))
def notes_mask():
    m = white_mask(NOTEPAD); p = m.load(); src = NOTEPAD.load()
    for y in range(m.height):
        for x in range(m.width):
            r, g, b, a = src[x, y]
            if a and abs(r - g) < 12 and r < 215: p[x, y] = (255, 255, 255, 70)   # серые строчки — «прорези»
    return m
C["glass_notes"] = framed(notes_mask())
C["glass_calc"] = framed(white_mask(CALCI, 0.3))
C["glass_store"] = framed(white_mask(SPROUT_GLASS))
C["glass_phone"] = framed(white_mask(PHONEI))
C["glass_msgs"] = framed(white_mask(BUBBLEI))
C["glass_cat"] = framed(white_mask(CATI))
C["glass_blocks"] = framed(white_mask(GAMEPAD))
C["glass_bird"] = framed(white_mask(CHICK))
C["glass_snake"] = framed(white_mask(GAMEPAD))
C["glass_photos"] = framed(white_mask(FLOWER, 0.1))
C["glass_paint"] = framed(white_mask(PAINTART, 0.05))
C["glass_mines"] = framed(white_mask(pz.bomb(16), 0.1))
C["glass_sudoku"] = framed(sudoku_grid(True))
C["glass_settings"] = framed(white_mask(gear28(), 0.15))
C["glass_weather"] = framed(white_mask(WXI))
C["glass_mail"] = framed(white_mask(MAILI))
C["glass_bank"] = framed(white_mask(BANKI))
for n in ICONS: C["glass_" + n] = relief(ICONS[n][2])
# «Магазин игр» и диски аддона: рисунки общие, поэтому и стеклянные символы лежат здесь
C["glass_pad"] = relief(app_icons.icons()["pad"][2])
for n, (a, b, m) in enumerate(app_icons.discs()): C[f"glass_disc_{n}"] = relief(m)
def glass_tile():
    """Стеклянная плитка той же формы, что цветные значки: сама форма и блики по краю (сверху ярче, снизу тусклее)."""
    base = Image.new("RGBA", (28, 28), (0, 0, 0, 0)); rim = base.copy(); b, r = base.load(), rim.load()
    on = lambda x, y: 0 <= x < 28 and 0 <= y < 28 and SQ[y][x]
    for y in range(28):
        for x in range(28):
            if not SQ[y][x]: continue
            b[x, y] = (255, 255, 255, 255)
            a = 20 if y < 14 else 0
            if not on(x, y - 1): a = 178
            elif not on(x - 1, y) and y < 14: a = 104
            elif not (on(x - 1, y) and on(x + 1, y) and on(x, y + 1)): a = 66
            if a: r[x, y] = (255, 255, 255, a)
    return base, rim
C["glass_tile"], C["glass_rim"] = glass_tile()
C["glass_calendar"] = shape_mask(C["app_calendar"])
C["glass_launchpad"] = shape_mask(C["app_launchpad"], False)
def glass_trash(full):
    """Корзина для стекла: белый контур ведра с мягкой заливкой (тонируется как остальные символы)."""
    im = Image.new("RGBA", (28, 28), (0, 0, 0, 0)); px = im.load()
    cx, top, bot, rt, rb, ry = 14.0, 9.5, 22.5, 7.5, 5.5, 2.2
    def half(Y): return rt + (rb - rt) * (Y - top) / (bot - top)
    def body(x, y):
        X, Y = x + .5, y + .5
        return top <= Y <= bot and abs(X - cx) <= half(Y)
    def ell(x, y, r, k):
        X, Y = x + .5, y + .5
        return ((X - cx) / r) ** 2 + ((Y - top) / k) ** 2 <= 1
    for y in range(28):
        for x in range(28):
            if body(x, y): px[x, y] = (255, 255, 255, 120)
            if ell(x, y, rt, ry): px[x, y] = (255, 255, 255, 70)
    for y in range(28):
        for x in range(28):
            edge_body = body(x, y) and (not body(x - 1, y) or not body(x + 1, y) or not body(x, y + 1))
            rim = ell(x, y, rt, ry) and not ell(x, y, rt - 1.1, ry - 0.9)
            if edge_body or rim: px[x, y] = (255, 255, 255, 255)
    if full:
        for (bx, by, r) in ((10.5, 7.2, 2.6), (14.5, 6.0, 2.9), (18.0, 7.4, 2.4)):
            for y in range(28):
                for x in range(28):
                    d = ((x + .5 - bx) ** 2 + ((y + .5 - by) * 1.2) ** 2) ** .5
                    if d <= r and y + .5 < top + .5: px[x, y] = (255, 255, 255, 255 if d > r - 1 else 170)
    return im
C["glass_trash"] = glass_trash(False)
C["glass_trash_full"] = glass_trash(True)
glyph("cbox", """
XXXXXXX
X.....X
X.....X
X.....X
X.....X
X.....X
XXXXXXX""")
glyph("cboxon", """
XXXXXXX
X.....X
X....XX
XX..X.X
X.XX..X
X..X..X
XXXXXXX""")
glyph("case", """
..XXXXX..
..X...X..
XXXXXXXXX
XXXXXXXXX
XXXX.XXXX
XXXXXXXXX
XXXXXXXXX""")
glyph("pad", """
.XXXXXXXXX.
XX.XXXXX.XX
X...XXX.X.X
XX.XXXXX.XX
XXXXXXXXXXX
XXX.....XXX
.X.......X.""")
glyph("wrench", """
.....XX
....X.X
...XXX.
..XXX..
.XXX...
XXX....
XX.....""")
glyph("down", """
...X...
...X...
...X...
XX.X.XX
.XXXXX.
..XXX..
X..X..X
XXXXXXX""")
glyph("bell", """
...X...
..XXX..
.XXXXX.
.XXXXX.
.XXXXX.
XXXXXXX
...X...""")
glyph("lock", """
..XXX..
.X...X.
.X...X.
XXXXXXX
XXX.XXX
XXX.XXX
XXXXXXX""")
glyph("bell_off", """
X..X....
.X.XX...
.XXXXX..
.XX.XXX.
.XXX.XX.
XXXXX.X.
...X...X""")
glyph("bksp", """
...XXXXXX
..XX.....X
.XX.X.X..X
XX...X...X
.XX.X.X..X
..XX.....X
...XXXXXX.""")
glyph("sidebar", """
XXXXXXXXX
X..X....X
X..X....X
X..X....X
X..X....X
XXXXXXXXX""")
glyph("star_s", """
..X..
.XXX.
XXXXX
.XXX.
.X.X.""")
glyph("pin", """
.XXXXX.
XXXXXXX
XX...XX
XX...XX
XXXXXXX
.XXXXX.
..XXX..
...X...""")
glyph("smile", """
.XXXXX.
X.....X
X.X.X.X
X.....X
X.X.X.X
X..X..X
.XXXXX.""")
glyph("fire", """
...X...
..XX...
..XXX.X
.XXXXXX
XXX.XXX
XX...XX
XX...XX
.XXXXX.""")
glyph("gem", """
.XXXXX.
XX.X.XX
XXXXXXX
.XXXXX.
..XXX..
...X...""")
glyph("creeper", """
XXXXXXX
X..X..X
X..X..X
XXX.XXX
XX...XX
XX.X.XX
XXXXXXX""")
glyph("lol", """
.XXXXX.
XXXXXXX
X.XXX.X
XXXXXXX
X.....X
XX...XX
.XXXXX.""")
glyph("checks", """
.......X..X
......X..X.
X....X..X..
.X..X..X...
..XX..X....
...X.......""")
glyph("send", """
...X...
..XXX..
.XXXXX.
XX.X.XX
...X...
...X...
...X...""")
glyph("bus", """
.XXXXXXX.
X.......X
X.......X
XXXXXXXXX
XXXXXXXXX
X.XXXXX.X
XXXXXXXXX
.XX...XX.""")
glyph("farm", """
.XX...XX.
XXXX.XXXX
XXXXXXXXX
.XXXXXXX.
...XXX...
....X....
....X....
.XXXXXXX.""")
glyph("mine", """
..XXXXX..
.X....XX.
......XXX
.....XX.X
....XX..X
...XX...X
..XX.....
.XX......
XX.......""")
glyph("people", """
...XX..........
..XXXX...XX....
..XXXX..XXXX...
...XX...XXXX...
.XXXXXX..XX....
XXXXXXXXXXXXX..
XXXXXXXXXXXXXX.""")
glyph("globe", """
..XXXXX..
.X..X..X.
X..X.X..X
XXXXXXXXX
X..X.X..X
X..X.X..X
XXXXXXXXX
.X..X..X.
..XXXXX..""")
glyph("pen", """
.....XX
....XXX
...XXX.
..XXX..
.XXX...
XXX....
XX.....""")
glyph("door", """
XXXXX...
X...X...
X...X.X.
X..XXXXX
X...X.X.
X...X...
XXXXX...""")
glyph("navi", """
...X...
..XXX..
.XXXXX.
XXXXXXX
...X...
...X...""")

def sticker(draw):
    im = Image.new("RGBA", (24, 24), (0, 0, 0, 0)); px = im.load()
    def put(x, y, c):
        if 0 <= x < 24 and 0 <= y < 24: px[x, y] = c
    def ell(cx, cy, rx, ry, c):
        for y in range(24):
            for x in range(24):
                if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1: put(x, y, c)
    def box(x0, y0, w, h, c):
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w): put(x, y, c)
    draw(put, ell, box)
    # белая обводка, как у наклейки
    out = Image.new("RGBA", (24, 24), (0, 0, 0, 0)); op = out.load()
    for y in range(24):
        for x in range(24):
            if px[x, y][3]: continue
            if any(0 <= x + dx < 24 and 0 <= y + dy < 24 and px[x + dx, y + dy][3] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                op[x, y] = (255, 255, 255, 255)
    out.alpha_composite(im)
    return out
GRY, GRY2, PNK, BLK, WHT = (168, 168, 180, 255), (138, 138, 152, 255), (242, 150, 176, 255), (28, 28, 34, 255), (255, 255, 255, 255)
def cat_face(put, ell, box, eyes="open"):
    for x0 in (4, 15):                                   # уши
        for k in range(5):
            box(x0 + (k if x0 == 4 else 0), 4 + k, 5 - k, 1, GRY2)
    ell(12, 13, 9, 7.5, GRY)
    if eyes == "open":
        box(7, 11, 2, 3, BLK); box(15, 11, 2, 3, BLK); put(7, 11, WHT); put(15, 11, WHT)
    else:
        box(6, 12, 3, 1, BLK); box(15, 12, 3, 1, BLK)
    box(11, 14, 2, 1, PNK); put(10, 15, BLK); put(13, 15, BLK); box(11, 16, 2, 1, BLK)
    put(5, 15, PNK); put(6, 15, PNK); put(17, 15, PNK); put(18, 15, PNK)
def s_wave(put, ell, box):
    cat_face(put, ell, box)
    ell(20.5, 7, 2.6, 3.2, GRY); box(19, 4, 1, 2, GRY2); box(21, 4, 1, 2, GRY2)
def s_love(put, ell, box):
    cat_face(put, ell, box, "shut")
    R = (232, 50, 72, 255)
    for (hx, hy) in ((17, 2), (4, 1)):
        box(hx, hy, 2, 1, R); box(hx + 3, hy, 2, 1, R); box(hx - 1, hy + 1, 7, 2, R); box(hx, hy + 3, 5, 1, R); box(hx + 1, hy + 4, 3, 1, R); put(hx + 2, hy + 5, R)
def s_creeper(put, ell, box):
    G1, G2, G3 = (93, 187, 63, 255), (71, 154, 47, 255), (126, 211, 94, 255)
    box(3, 3, 18, 18, G1)
    for (x, y) in ((5, 5), (12, 4), (17, 8), (6, 17), (16, 18), (9, 12)): box(x, y, 2, 2, G2)
    for (x, y) in ((4, 9), (14, 15), (18, 4)): box(x, y, 2, 1, G3)
    box(6, 8, 4, 4, BLK); box(14, 8, 4, 4, BLK); box(10, 12, 4, 3, BLK); box(8, 14, 8, 4, BLK); box(8, 18, 2, 1, BLK); box(14, 18, 2, 1, BLK)
def s_diamond(put, ell, box):
    C1, C2, C3 = (143, 245, 240, 255), (74, 224, 217, 255), (43, 184, 178, 255)
    for k, (w, c) in enumerate(((8, C1), (12, C1), (16, C2), (16, C2), (14, C2), (12, C3), (10, C3), (8, C3), (6, C3), (4, C3), (2, C3))):
        box(12 - w // 2, 6 + k, w, 1, c)
    box(9, 7, 2, 2, WHT); put(8, 9, WHT)
    Y = (255, 226, 90, 255)
    for (x, y) in ((3, 4), (20, 6), (19, 18)): put(x, y, Y); put(x - 1, y, Y); put(x + 1, y, Y); put(x, y - 1, Y); put(x, y + 1, Y)
def s_gg(put, ell, box):
    P1 = (124, 77, 255, 255)
    ell(12, 12, 11, 9.5, P1)
    for x0 in (4, 13):                                   # «G»
        box(x0 + 1, 7, 5, 2, WHT); box(x0, 8, 2, 8, WHT); box(x0 + 1, 15, 5, 2, WHT); box(x0 + 5, 11, 2, 5, WHT); box(x0 + 3, 11, 3, 2, WHT)
def s_cake(put, ell, box):
    CR, BR, RD = (250, 244, 236, 255), (168, 92, 50, 255), (226, 40, 60, 255)
    box(3, 11, 18, 9, BR); box(3, 9, 18, 4, CR); box(4, 8, 16, 1, CR)
    for x in (5, 9, 13, 17): box(x, 13, 2, 2 if x % 2 else 3, CR)
    for (x, y) in ((6, 9), (11, 8), (16, 10), (8, 11), (14, 11)): put(x, y, RD)
    box(11, 3, 2, 5, (120, 170, 255, 255)); box(11, 1, 2, 2, (255, 190, 40, 255)); put(11, 0, (255, 236, 140, 255))
def s_pear(put, ell, box):
    Y1, Y2 = (255, 210, 60, 255), (235, 170, 30, 255)
    ell(12, 15, 7.5, 6.5, Y1); ell(12, 9, 4.5, 5, Y1); ell(14, 17, 4, 3.5, Y2)
    box(12, 2, 1, 3, (110, 70, 30, 255)); box(13, 2, 4, 2, (90, 180, 70, 255)); put(9, 10, WHT); put(9, 11, WHT)
def s_sleep(put, ell, box):
    cat_face(put, ell, box, "shut")
    B = (90, 120, 230, 255)
    box(16, 1, 5, 1, B); put(19, 2, B); put(18, 3, B); put(17, 4, B); box(16, 5, 5, 1, B)
    box(20, 7, 3, 1, B); put(21, 8, B); box(20, 9, 3, 1, B)
for i, f in enumerate((s_wave, s_love, s_creeper, s_diamond, s_gg, s_cake, s_pear, s_sleep)):
    C[f"sticker{i}"] = sticker(f)
def folder28():
    im = Image.new("RGBA", (28, 28), (0, 0, 0, 0))
    tab = gradient_shape(11, 5, rrect_mask(11, 5, 1), hexc("4AA6F2"), hexc("3D98EA"), hl=False, step=1)
    back = gradient_shape(26, 18, rrect_mask(26, 18, 2), hexc("48A2F0"), hexc("2E82D8"), hl=False, step=1)
    front = gradient_shape(26, 15, rrect_mask(26, 15, 2), hexc("94D3FF"), hexc("58B2F7"), step=1)
    paste(im, tab, 1, 4); paste(im, back, 1, 7); paste(im, front, 1, 11)
    note = mask(G["note"]).copy(); n = note.load()
    for y in range(note.height):
        for x in range(note.width):
            if n[x, y][3]: n[x, y] = (40, 120, 205, 255)
    paste(im, note, 10, 15)
    return im
C["app_folder"] = folder28()

# ---- корзина в доке, как в macOS: матовое полупрозрачное ведро без крышки; в полной — горка мятых газет и фото
def trash28(full):
    im = Image.new("RGBA", (28, 28), (0, 0, 0, 0)); px = im.load()
    cx, top, bot = 14.0, 8.5, 26.0          # центр, кромка (центр эллипса), дно
    rt, rb, ry = 10.5, 7.5, 3.0             # полуширина сверху / снизу, полувысота эллипса кромки
    def half(Y):
        return rt + (rb - rt) * (Y - top) / (bot - top)
    def body(x, y):
        X, Y = x + 0.5, y + 0.5
        if Y < top or Y > bot: return False
        hw = half(Y)
        if abs(X - cx) > hw: return False
        r = 2.5                              # скруглённое дно
        if Y > bot - r:
            dx = abs(X - cx) - (hw - r)
            if dx > 0 and dx * dx + (Y - (bot - r)) ** 2 > r * r: return False
        return True
    def ell(x, y, r, k):
        X, Y = x + 0.5, y + 0.5
        return ((X - cx) / r) ** 2 + ((Y - top) / k) ** 2 <= 1
    def put(x, y, c):
        if 0 <= x < 28 and 0 <= y < 28: px[x, y] = c
    # 1. отверстие: тёмная внутренность за кромкой
    for y in range(28):
        for x in range(28):
            if ell(x, y, rt - 0.6, ry - 0.6):
                put(x, y, (128, 136, 152, 215) if y + 0.5 < top + 0.5 else (150, 158, 172, 210))
    # 2. задняя кромка
    for y in range(28):
        for x in range(28):
            if ell(x, y, rt, ry) and not ell(x, y, rt - 1.2, ry - 1.0) and y + 0.5 <= top:
                put(x, y, (238, 241, 246, 250))
    # 3. мятая бумага горкой над кромкой
    if full:
        NEWS, INK, WH, SH, SH2 = hexc("ECEBE6"), hexc("7A7E8A"), hexc("FFFFFF"), hexc("C9CED8"), hexc("9EA5B3")
        BLUE, ORG, GRN, PNK = hexc("3E8EEA"), hexc("F0963A"), hexc("57B65E"), hexc("E8608A")
        blobs = [  # x, y, радиус, вид
            (7.6, 7.4, 3.3, "news"), (20.4, 7.2, 3.3, "photo"), (11.4, 5.2, 3.6, "white"),
            (16.6, 4.8, 3.4, "news2"), (14.0, 7.6, 3.2, "photo2"), (9.2, 8.6, 2.6, "white")]
        for (bx, by, r, kind) in blobs:
            for y in range(28):
                for x in range(28):
                    X, Y = x + 0.5, y + 0.5
                    d = ((X - bx) ** 2 + ((Y - by) * 1.2) ** 2) ** 0.5
                    if d > r or Y > top + 1.2: continue
                    if d > r - 0.9: c = SH2 if Y > by else SH                   # мятая кромка
                    elif kind.startswith("news"): c = INK if (y % 2 == (0 if kind == "news" else 1) and (x * 3 + y) % 7 > 1) else NEWS
                    elif kind == "photo": c = BLUE if Y < by - 0.4 else ORG if X < bx + 0.5 else GRN
                    elif kind == "photo2": c = PNK if X < bx - 0.5 else ORG if Y < by else BLUE
                    else: c = WH if (x * 2 + y * 3) % 9 else SH
                    put(x, y, c)
    # 4. тело: матовое, полупрозрачное, с объёмом цилиндра
    for y in range(28):
        for x in range(28):
            if not body(x, y) or ell(x, y, rt - 0.6, ry - 0.6) and y + 0.5 < top + ry - 0.6: 
                if not body(x, y): continue
                if ell(x, y, rt - 0.6, ry - 0.6): continue
            hw = half(y + 0.5)
            t = ((x + 0.5) - (cx - hw)) / (2 * hw)
            if t < 0.09: c = (255, 255, 255, 240)
            elif t < 0.20: c = (250, 251, 253, 228)
            elif t < 0.58: c = (238, 241, 246, 212)
            elif t < 0.80: c = (224, 228, 236, 218)
            elif t < 0.92: c = (208, 213, 223, 228)
            else: c = (190, 196, 208, 238)
            put(x, y, c)
    # 5. передняя кромка: яркая белая дуга
    for y in range(28):
        for x in range(28):
            if ell(x, y, rt, ry) and not ell(x, y, rt - 1.2, ry - 1.0) and y + 0.5 > top:
                put(x, y, (255, 255, 255, 255))
    # 6. лёгкий контур по бокам и дну, чтобы ведро читалось на светлых обоях
    for y in range(int(top), 28):
        for x in range(28):
            if body(x, y) and (not body(x - 1, y) or not body(x + 1, y) or not body(x, y + 1)):
                if y + 0.5 > top + ry * 0.6: put(x, y, (118, 126, 142, 170))
    for x in range(9, 19):                                      # тень
        if px[x, 27][3] == 0: put(x, 27, (0, 0, 0, 40))
    return im
C["app_trash"] = trash28(False)
C["app_trash_full"] = trash28(True)

# ---- ParanoidOS brand: the pear, colour, 22x28 (стебель, лист, грушевидное тело с бликом)
def pear_logo():
    W_, H_ = 22, 28; im = Image.new("RGBA", (W_, H_), (0, 0, 0, 0)); px = im.load()
    cx = 11.0
    y1, r1, y2, r2 = 11.5, 4.6, 19.5, 8.3          # верхняя «шейка» и нижняя часть
    def radius(y):
        if y <= y1: return math.sqrt(max(0.0, r1 * r1 - (y - y1) ** 2))
        if y >= y2: return math.sqrt(max(0.0, r2 * r2 - (y - y2) ** 2))
        t = (y - y1) / (y2 - y1); t = t * t * (3 - 2 * t)
        return r1 + (r2 - r1) * t
    inside = lambda x, y: abs(x - cx) <= radius(y)
    ink = hexc("1F3A14")
    hi, mid, lo = hexc("D7F05A"), hexc("8CCB2E"), hexc("3F8A22")
    for y in range(H_):
        for x in range(W_):
            X, Y = x + 0.5, y + 0.5
            if not inside(X, Y): continue
            edge = any(not inside(X + ox, Y + oy) for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if edge: px[x, y] = ink; continue
            # свет сверху слева: чем дальше от него, тем темнее
            d = math.hypot(X - (cx - 4), Y - 13) / 13
            c = mix(hi, mid, min(1, d * 1.3)) if d < 0.75 else mix(mid, lo, min(1, (d - 0.75) * 2.2))
            px[x, y] = c
    for (x, y) in ((7, 15), (7, 16), (8, 14), (6, 17)): px[x, y] = (250, 255, 210, 255)     # блик
    for (x, y) in ((11, 3), (11, 4), (11, 5), (10, 6), (10, 7)): px[x, y] = hexc("5A3A1E")  # стебель
    leaf = [(12, 3), (13, 3), (14, 3), (12, 4), (13, 4), (14, 4), (15, 4), (16, 3), (15, 3), (13, 2), (14, 2), (15, 2)]
    for (x, y) in leaf: px[x, y] = hexc("4DB33A")
    for (x, y) in ((13, 2), (16, 3), (15, 2)): px[x, y] = hexc("2E7D28")
    px[14, 3] = hexc("8EE06A")
    return im
C["brand"] = pear_logo()

# ---- pixel cursors: black body, white outline added automatically
def cursor(rows):
    body = [[ch == "B" for ch in r] for r in rows]
    h, w = len(body) + 2, max(len(r) for r in rows) + 2
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); px = im.load()
    for y in range(h):
        for x in range(w):
            b = 0 <= y - 1 < len(body) and 0 <= x - 1 < len(body[y - 1]) and body[y - 1][x - 1]
            if b: px[x, y] = (18, 18, 22, 255); continue
            for oy in (-1, 0, 1):
                for ox in (-1, 0, 1):
                    yy, xx = y - 1 + oy, x - 1 + ox
                    if 0 <= yy < len(body) and 0 <= xx < len(body[yy]) and body[yy][xx]: px[x, y] = (255, 255, 255, 255)
    return im
C["cur_arrow"] = cursor("""
B.........
BB........
BBB.......
BBBB......
BBBBB.....
BBBBBB....
BBBBBBB...
BBBBBBBB..
BBBBBBBBB.
BBBBBB....
BB.BBB....
B...BBB...
....BBB...
.....BB...""".strip("\n").split("\n"))
H_ARROW = """
..B.......B..
.BB.......BB.
BBBBBBBBBBBBB
.BB.......BB.
..B.......B..""".strip("\n").split("\n")
C["cur_h"] = cursor(H_ARROW)
C["cur_v"] = cursor(["".join(r[i] for r in H_ARROW) for i in range(len(H_ARROW[0]))])
D_ARROW = """
BBBB.....
BB.......
B.B......
B..B.....
....B....
.....B..B
......B.B
.......BB
.....BBBB""".strip("\n").split("\n")
C["cur_d1"] = cursor(D_ARROW)
C["cur_d2"] = cursor([r[::-1] for r in D_ARROW])

# currencies, 9x9
INGOT = """
.........
.........
..aaaaa..
.abbbbca.
abbbbbcca
acccccdda
.aaaaaaa.
.........
........."""
C["cur_iron"] = art(INGOT.strip("\n").split("\n"), {"a": hexc("6E6E72"), "b": hexc("F2F2F2"), "c": hexc("C9C9CD"), "d": hexc("9D9DA2")})
C["cur_gold"] = art(INGOT.strip("\n").split("\n"), {"a": hexc("A8701A"), "b": hexc("FFF59A"), "c": hexc("FCCB3A"), "d": hexc("E09A1E")})
C["cur_emerald"] = art("""
....a....
...aba...
..abbca..
.abbbcca.
.abbccda.
.abbccda.
..abcda..
...ada...
....a....""".strip("\n").split("\n"), {"a": hexc("0B6E3A"), "b": hexc("7CF2A4"), "c": hexc("22C268"), "d": hexc("12974E")})
C["cur_diamond"] = art("""
.........
.aaaaaaa.
abbcbccda
abbbccdda
.abbccda.
..abcda..
...ada...
....a....
.........""".strip("\n").split("\n"), {"a": hexc("1C7F8C"), "b": hexc("D6FFFB"), "c": hexc("66E6E0"), "d": hexc("2DB5B9")})

# weather, 16x16
def wx_sun():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); px = im.load()
    for (x, y) in ((7, 0), (8, 0), (7, 15), (8, 15), (0, 7), (0, 8), (15, 7), (15, 8), (2, 2), (13, 2), (2, 13), (13, 13), (3, 3), (12, 3), (3, 12), (12, 12)):
        px[x, y] = hexc("FFC83D")
    d = disc_mask(10)
    for y in range(10):
        for x in range(10):
            if d[y][x]: px[3 + x, 3 + y] = hexc("FFE47A") if (x + y) < 7 else hexc("FFC83D")
    return im
def wx_moon():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); px = im.load()
    a, b = disc_mask(12), disc_mask(10)
    for y in range(12):
        for x in range(12):
            if a[y][x]:
                bx, by = x - 4, y + 1
                if 0 <= bx < 10 and 0 <= by < 10 and b[by][bx]: continue
                px[1 + x, 2 + y] = hexc("FFF0B3")
    for (x, y) in ((12, 2), (14, 6), (11, 9)): px[x, y] = hexc("FFFFFF")
    return im
def cloud(px, ox, oy, light, dark):
    for (cx, cy, d) in ((3, 4, 6), (6, 1, 8), (9, 3, 6)):
        m = disc_mask(d)
        for y in range(d):
            for x in range(d):
                if m[y][x]: px[ox + cx - 3 + x, oy + cy + y] = light
    for x in range(1, 14): px[ox + x, oy + 9] = dark; px[ox + x, oy + 8] = light
def wx_cloud(kind):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); px = im.load()
    light, dark = (hexc("FFFFFF"), hexc("D5DEE8")) if kind == "snow" else (hexc("E9EEF4"), hexc("B9C3CF"))
    cloud(px, 1, 1, light, dark)
    if kind == "rain":
        for (x, y) in ((4, 12), (3, 14), (8, 12), (7, 14), (12, 12), (11, 14)): px[x, y] = hexc("5BB8FF")
    if kind == "snow":
        for (x, y) in ((4, 13), (8, 14), (12, 13)):
            for (dx, dy) in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)): px[x + dx, y + dy] = hexc("FFFFFF")
    if kind == "thunder":
        for (x, y) in ((8, 10), (7, 11), (6, 12), (7, 12), (8, 12), (7, 13), (6, 14)): px[x, y] = hexc("FFD43B")
    return im
C["wx_clear"], C["wx_night"] = wx_sun(), wx_moon()
for k in ("rain", "snow", "thunder"): C[f"wx_{k}"] = wx_cloud(k)

# default album cover, 48x48
def cover_default():
    im = Image.new("RGBA", (48, 48)); px = im.load()
    a, b = hexc("FF8FB1"), hexc("7B5CFA")
    for y in range(48):
        for x in range(48):
            col = mix(a, b, (x + y) / 94)
            px[x, y] = (dither_q(col[0], x, y, 10), dither_q(col[1], x, y, 10), dither_q(col[2], x, y, 10), 255)
    note = NOTE_W.resize((24, 22), Image.NEAREST)
    paste(im, note, 12, 13)
    return im
C["cover_default"] = cover_default()

# ---- delivery: courier cat (side view on a scooter, 2 frames), avatar faces, houses, stars
CAT_FURS = {"ginger": ("F2A860", "DE8046", "FFF0DE", "36302F"), "grey": ("B0B4C0", "8A8E9E", "F4F4F8", "36343F"),
            "cream": ("F6E4C8", "E6C6A0", "FFFCF4", "463634"), "tuxedo": ("4C4C5A", "3C3C48", "FAFAFC", "B2D66E")}
RIDER_A = """
..........F...F.......
..........FCCCCcc.....
.........FFFFFFF......
.........SFFFFEF.gss..
.........FFFFFFLP.s...
..........FFFFLL..s...
......BBBFFFFFF.FFs...
......BBBFFFFFLF..s...
......WWWFFFFFL....s..
......BBBFFFFFL....s..
.......BBFFFFFF....s..
....FFF...F..F......s.
.....F....L..L......s.
....DDDDDDDDDDDDDDDDD.
...kkk.cccccccccc.kkk.
..kkhkk..........kkhkk
..kkkkk..........kkkkk
...kkk............kkk."""
RIDER_B = RIDER_A.replace("""....FFF...F..F......s.
.....F....L..L......s.""", """....FFF..FF..F......s.
.....F..LF...L......s.""").replace("""..kkhkk..........kkhkk""", """..kkkhk..........kkkhk""")
FACE = """
.FF........FF...
.FPF......FPF...
.FPPF....FPPF...
.FFFFFFFFFFFF...
FFFSFFSSFFSFFF..
FFFFFFFFFFFFFF..
FFEEFFFFFFEEFF..
FFEWFFFFFFEWFF..
FFEEFFLLLLEEFF..
FBBFFLLPPLLFBBF.
FFFFFLLLLLLFFFF.
.FFFFFLLLLFFFF..
..FFFFFFFFFFF...
....FFFFFFF.....""".replace("\n.", "\n.")
HOUSE = """
.......RR.......
......RRRR......
.....RRRRRR.....
....RRRRRRRR....
...RRRRRRRRRR...
..RRRRRRRRRRRR..
....WWWWWWWW....
....WGGWWddW....
....WGGWWddW....
....WWWWWddW....
....WWWWWddW...."""
SHOPICON = """
..AAAAAAAAAAAA..
.AWAWAWAWAWAWAW.
.AWAWAWAWAWAWAW.
..WWWWWWWWWWWW..
..WGGGWWWWddWW..
..WGGGWWWWddWW..
..WWWWWWWWddWW..
..WWWWWWWWddWW.."""
def courier_pal(fur, shop):
    f, st, li, eye = CAT_FURS[fur]
    return {"F": hexc(f), "S": hexc(st), "L": hexc(li), "E": hexc(eye), "W": hexc("FFFFFF"), "P": hexc("F69EAA"),
            "C": hexc(shop), "c": tuple(int(v * 0.82) for v in hexc(shop)[:3]) + (255,), "B": hexc(shop),
            "g": hexc("40404A"), "s": hexc("C8CCD6"), "D": hexc(shop), "k": hexc("3A3A44"), "h": hexc("DCDEE6")}
for fur in CAT_FURS:
    pal = courier_pal(fur, "F05C68")
    C[f"cat_ride_{fur}_0"] = art(RIDER_A.strip("\n").split("\n"), pal)
    C[f"cat_ride_{fur}_1"] = art(RIDER_B.strip("\n").split("\n"), pal)
    pal2 = dict(pal); pal2["B"] = hexc("FFB0BC") if fur != "tuxedo" else hexc("FF9CAE")
    C[f"cat_face_{fur}"] = art([r.ljust(16, ".") for r in FACE.strip("\n").split("\n")], pal2)
C["house"] = art(HOUSE.strip("\n").split("\n"), {"R": hexc("F07A5C"), "W": hexc("FFF6EA"), "G": hexc("8FD3FF"), "d": hexc("B9875A")})
C["taxi_car"] = Image.open(f"{HERE}/taxi_car.png").convert("RGBA")
C["taxi_side"] = art("""
..........LLLLL...........
.....YYYYYYYYYYYYYYY......
....YwwwwYwwwwwYwwwwY.....
....YwwwwYwwwwwYwwwwwY....
...YYYYYYYYYYYYYYYYYYYYYY.
..YYYYYYYYYYYYYYYYYYYYYYYY
..dfdfdfdfdfdfdfdfdfdfYYYW
..fdfdfdfdfdfdfdfdfdfdYYYW
..OOkkkkOOOOOOOOOkkkkOOOOO
..OkkkkkkOOOOOOOkkkkkkOOO.
...kkSSkk.......kkSSkk....
....kkkk.........kkkk.....""".strip("\n").split("\n"), {"L": hexc("FFF6D6"), "Y": hexc("FFD24A"), "O": hexc("EBAA2A"), "w": hexc("BFE0F6"), "d": hexc("3A3642"), "f": hexc("FFFAEC"), "k": hexc("2C2A34"), "S": hexc("D4D8E2"), "W": hexc("FFFFFF")})
C["shop_icon"] = art(SHOPICON.strip("\n").split("\n"), {"A": hexc("F0475E"), "W": hexc("FFF6EA"), "G": hexc("8FD3FF"), "d": hexc("B9875A")})
glyph("star_o", """
...X...
..X.X..
XXX.XXX
X.....X
.X...X.
.X.X.X.
XX...XX""")
glyph("box", """
.XXXXXXX.
XXXX.XXXX
XXXX.XXXX
X.......X
XXXXXXXXX
XXXXXXXXX
XXXXXXXXX
XXXXXXXXX""")
glyph("scooter", """
........X
........X
.......X.
.......X.
......X..
XXXXXXXX.
.XX...XX.""")

# soft pattern tile used on product cards (white dots on transparent, tinted/alpha'd in Java)
C["pattern"] = art("""
X.......
........
........
........
....X...
........
........
........""".strip("\n").split("\n"), {"X": (255, 255, 255, 255)})


# ===================================================================== atlas packing
ATLAS_SIZE = 512
def pack(sprites, size=ATLAS_SIZE):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0)); pos = {}; sky = [0] * size
    for name, spr in sorted(sprites.items(), key=lambda t: (-t[1].height, -t[1].width, t[0])):
        w, h = spr.size; best = None
        for x in range(0, size - w - 1):
            y = max(sky[x:x + w + 1])
            if y + h + 1 <= size and (best is None or (y, x) < best): best = (y, x)
        assert best, f"atlas full at {name}"
        y, x = best
        for i in range(x, x + w + 1): sky[i] = y + h + 1
        im.alpha_composite(spr, (x, y)); pos[name] = (x, y, w, h)
    return im, pos

SPRITES = {f"g_{k}": mask(v) for k, v in G.items()}
SPRITES.update(C)
atlas, POS = pack(SPRITES)
atlas.save(f"{TEX}/atlas.png")


# ===================================================================== wallpapers: layered waves, quantised + dithered
def render_waves(spec, seed=1, stars=0, tilt=0.0):
    """spec: sky (top, bottom) + list of layers (base_y, [(amp, period, phase)], top_col, bottom_col, rim_col)."""
    sky_top, sky_bot, layers = spec
    R = random.Random(seed)
    buf = [[None] * W for _ in range(H)]
    for y in range(H):
        col = mix(sky_top, sky_bot, y / (H - 1))
        for x in range(W): buf[y][x] = col
    for _ in range(stars):
        x, y = R.randrange(W), R.randrange(int(H * 0.55))
        buf[y][x] = mix(buf[y][x], (255, 255, 240), 0.6 + R.random() * 0.4)
    for (base, waves, c_top, c_bot, rim) in layers:
        tops = []
        for x in range(W):
            t = base + tilt * (x - W / 2) + sum(a * math.sin(2 * math.pi * x / p + ph) for (a, p, ph) in waves)
            tops.append(t)
        for x in range(W):
            top = tops[x]; it = int(math.floor(top))
            for y in range(max(0, it), H):
                k = (y - top) / max(1.0, H - top)
                col = mix(c_top, c_bot, min(1.0, k * 1.6))
                if y - top < 7:   # light catching the crest
                    col = mix(col, rim, (1 - (y - top) / 7) * 0.55)
                buf[y][x] = col
            # soft shadow the layer casts on what is behind it, just above the crest
            for d in range(1, 5):
                y = it - d
                if 0 <= y < H: buf[y][x] = mix(buf[y][x], (0, 0, 0), 0.05 * (5 - d) / 4)
    im = Image.new("RGB", (W, H)); px = im.load()
    for y in range(H):
        for x in range(W):
            c = buf[y][x]; px[x, y] = (dither_q(c[0], x, y, 6), dither_q(c[1], x, y, 6), dither_q(c[2], x, y, 6))
    return im

P = math.pi
WALLS = [
    ("sky", ((120, 186, 255), (214, 236, 255), [
        (150, [(26, 520, 0.4), (8, 170, 1.2)], (162, 210, 255), (96, 160, 245), (240, 248, 255)),
        (200, [(22, 460, 2.2), (7, 130, 0.3)], (120, 180, 250), (60, 120, 230), (225, 240, 255)),
        (250, [(18, 400, 4.0), (6, 110, 2.0)], (80, 140, 236), (40, 92, 210), (200, 228, 255))]), 3, 0),
    ("ocean", ((20, 66, 150), (70, 150, 230), [
        (120, [(30, 600, 1.0), (10, 190, 0.0)], (40, 120, 220), (16, 60, 160), (140, 210, 255)),
        (180, [(26, 500, 3.0), (8, 150, 1.5)], (28, 96, 200), (10, 44, 130), (110, 190, 255)),
        (240, [(20, 420, 5.0), (7, 120, 0.7)], (18, 70, 170), (8, 30, 100), (90, 170, 250))]), 5, 0),
    ("meadow", ((150, 214, 255), (226, 246, 236), [
        (160, [(24, 560, 0.2), (8, 180, 2.0)], (150, 220, 140), (90, 180, 110), (230, 255, 220)),
        (210, [(20, 480, 2.6), (7, 140, 0.4)], (90, 190, 120), (40, 140, 96), (200, 250, 200)),
        (260, [(16, 400, 4.4), (6, 120, 1.0)], (50, 150, 110), (20, 100, 80), (170, 235, 190))]), 2, 0),
    ("sunset", ((255, 150, 120), (255, 214, 150), [
        (110, [(34, 620, 0.6), (10, 210, 1.4)], (255, 120, 120), (240, 60, 110), (255, 220, 200)),
        (170, [(30, 520, 2.8), (9, 160, 0.2)], (246, 70, 120), (190, 40, 140), (255, 190, 200)),
        (230, [(24, 440, 4.8), (8, 130, 1.8)], (170, 50, 160), (100, 30, 140), (240, 150, 220)),
        (285, [(14, 380, 1.1), (5, 110, 3.0)], (90, 40, 150), (50, 20, 110), (200, 140, 240))]), 7, 0),
    ("night", ((10, 12, 40), (52, 40, 110), [
        (190, [(26, 560, 1.4), (8, 170, 0.6)], (70, 56, 150), (36, 28, 100), (150, 130, 240)),
        (240, [(20, 470, 3.6), (7, 140, 2.2)], (44, 36, 120), (20, 16, 70), (120, 100, 220)),
        (285, [(14, 400, 0.8), (5, 120, 1.1)], (28, 22, 84), (12, 10, 46), (100, 80, 200))]), 11, 160),
    ("lagoon", ((90, 220, 236), (200, 246, 244), [
        (150, [(24, 520, 2.0), (8, 170, 0.8)], (60, 200, 210), (20, 150, 180), (220, 255, 250)),
        (205, [(20, 460, 4.2), (7, 140, 2.6)], (30, 170, 190), (10, 120, 160), (200, 250, 250)),
        (262, [(14, 420, 1.6), (6, 120, 0.2)], (250, 226, 170), (226, 190, 130), (255, 248, 220))]), 13, 0),
]
WALL_NAMES = {"sky": ("Утро", "Morning"), "ocean": ("Океан", "Ocean"), "meadow": ("Холмы", "Hills"),
              "sunset": ("Закат", "Sunset"), "night": ("Ночь", "Night"), "lagoon": ("Лагуна", "ParanoidOS")}
WALL_IMG = {}
TILT = {"sky": 0.08, "ocean": -0.12, "meadow": 0.07, "sunset": -0.2, "night": 0.1, "lagoon": -0.06}
for name, spec, seed, stars in WALLS:
    WALL_IMG[name] = render_waves(spec, seed, stars, TILT[name])
    WALL_IMG[name].save(f"{TEX}/wall_{name}.png")
# обои «жидкое стекло» (tools/glass_walls.py)
sys.path.insert(0, HERE)
import glass_walls
for (gname, gru, gen, ga, gb, gglow, grib) in glass_walls.GLASS_WALLS:
    WALL_IMG["g_" + gname] = glass_walls.render(ga, gb, gglow, grib)
    WALL_IMG["g_" + gname].save(f"{TEX}/wall_g_{gname}.png")
    WALL_NAMES["g_" + gname] = (gru, gen)


for name, im in WALL_IMG.items():
    im.resize((72, 48), Image.LANCZOS).save(f"{TEX}/thumb_{name}.png")
# чёрная рамка вокруг экрана монитора (как у ноутбука): 9x6 блочных пикселей стекла -> 270x180, рамка 9/6 px
def bezel():
    # 100 px текстуры на пиксель блока: стекло 9x6 -> 900x600, рамка 9 px по бокам и 6 px сверху/снизу (тонкая)
    BW, BH, SX, SY = 900, 600, 9, 6
    im = Image.new("RGBA", (BW, BH), (12, 12, 14, 255)); px = im.load()
    for y in range(BH):
        g = 12 + int(5 * (1 - y / BH))
        for x in range(BW):
            px[x, y] = (g, g, g + 2, 255)
    for x in range(BW):
        px[x, 0] = (44, 44, 48, 255); px[x, BH - 1] = (6, 6, 7, 255)
    for y in range(BH):
        px[0, y] = (34, 34, 38, 255); px[BW - 1, y] = (26, 26, 30, 255)
    # камера: крошечная точка в верхней кромке
    cx, cy = BW // 2, SY // 2
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            if abs(dx) + abs(dy) < 2: px[cx + dx, cy + dy] = (32, 34, 42, 255)
    px[cx, cy] = (46, 70, 120, 255)
    return im
bezel().save(f"{TEX}/bezel.png")

# размытые обои для «жидкого стекла»: стеклянные панели показывают сквозь себя размытый стол
from PIL import ImageFilter, ImageEnhance
for name, im in WALL_IMG.items():
    bl = im.convert("RGB").resize((240, 160), Image.LANCZOS).filter(ImageFilter.GaussianBlur(5)).resize((480, 320), Image.BICUBIC)
    bl = ImageEnhance.Color(bl).enhance(1.25)
    bl.save(f"{TEX}/blur_{name}.png")


# ===================================================================== banners
def banner(w, h, c0, c1, deco, seed=1):
    im = Image.new("RGBA", (w, h)); px = im.load(); R = random.Random(seed)
    buf = [[mix(c0, c1, (x / w) * 0.8 + (y / h) * 0.2) for x in range(w)] for y in range(h)]
    deco(buf, w, h, R)
    for y in range(h):
        for x in range(w):
            c = buf[y][x]; px[x, y] = (dither_q(c[0], x, y, 8), dither_q(c[1], x, y, 8), dither_q(c[2], x, y, 8), 255)
    return im      # углы скругляет Java (баннер обрезается под ширину окна)

def blob(buf, cx, cy, r, col, a):
    h, w = len(buf), len(buf[0])
    for y in range(max(0, int(cy - r)), min(h, int(cy + r) + 1)):
        for x in range(max(0, int(cx - r)), min(w, int(cx + r) + 1)):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if d <= r: buf[y][x] = mix(buf[y][x], col, a * (1 - (d / r) ** 3))

def deco_food(buf, w, h, R):
    blob(buf, w - 52, h / 2, 46, (255, 236, 200), 0.55)
    blob(buf, w - 52, h / 2, 30, (255, 250, 235), 0.45)
    for _ in range(26):
        x, y = R.randrange(w // 2, w), R.randrange(h)
        col = R.choice([(255, 255, 255), (255, 214, 90), (255, 160, 190)])
        for (dx, dy) in ((0, 0), (1, 0), (0, 1), (1, 1))[: R.choice((1, 4))]:
            if x + dx < w and y + dy < h: buf[y + dy][x + dx] = col
    for x in range(w):   # wavy lighter band along the bottom
        t = int(h - 9 + 3 * math.sin(x / 13))
        for y in range(t, h): buf[y][x] = mix(buf[y][x], (255, 255, 255), 0.14)

def deco_tools(buf, w, h, R):
    for _ in range(40):
        x, y = R.randrange(w), R.randrange(h // 2)
        buf[y][x] = mix(buf[y][x], (255, 255, 255), 0.7 if R.random() < 0.3 else 0.35)
    blob(buf, w - 50, h / 2 + 4, 40, (120, 255, 230), 0.35)
    for (base, amp, per, col) in ((h - 22, 12, 60, (20, 70, 90)), (h - 12, 8, 37, (12, 46, 66))):
        for x in range(w):
            t = int(base - amp * abs(((x / per) % 2) - 1) * 2 + amp)
            for y in range(max(0, t), h): buf[y][x] = col
    for (x, y) in ((w - 90, 14), (w - 24, 10), (w - 70, 40), (40, 8)):
        for (dx, dy) in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            if 0 <= x + dx < w and 0 <= y + dy < h: buf[y + dy][x + dx] = (255, 255, 255)

def deco_music(buf, w, h, R):
    for k, (amp, per, ph, a) in enumerate(((10, 160, 0.0, 0.18), (8, 120, 2.0, 0.14), (6, 90, 4.0, 0.12))):
        base = h * (0.45 + 0.16 * k)
        for x in range(w):
            t = base + amp * math.sin(2 * P * x / per + ph)
            for y in range(max(0, int(t)), h): buf[y][x] = mix(buf[y][x], (255, 255, 255), a)
    blob(buf, w * 0.82, h * 0.3, 40, (255, 210, 240), 0.35)

BANNERS = {"food": banner(420, 64, (255, 128, 92), (239, 62, 92), deco_food, 3),
           "tools": banner(420, 64, (22, 86, 118), (18, 128, 118), deco_tools, 5),
           "music": banner(420, 72, (150, 96, 255), (255, 110, 160), deco_music, 7)}
for k, im in BANNERS.items(): im.save(f"{TEX}/banner_{k}.png")


# ===================================================================== CRT scanlines + vignette
def scan():
    im = Image.new("RGBA", (W, H)); px = im.load()
    for y in range(H):
        for x in range(W):
            dx, dy = (x - W / 2) / (W / 2), (y - H / 2) / (H / 2)
            # мягкая виньетка только у самых углов, без дизеринга (в мире пиксель экрана крупный — узор лезет в глаза)
            v = max(0.0, (dx ** 4 + dy ** 4) - 0.6) * 0.18
            a = round(v * 255)
            if y % 3 == 2: a += 7
            px[x, y] = (6, 10, 18, min(255, a))
    return im
scan().save(f"{TEX}/scan.png")


# ===================================================================== the in-world monitor: wallpaper + menu bar + dock
DOCK_APPS = ["app_launchpad", "app_food", "app_tools", "app_music", "app_tube", "app_chat", "app_store", "app_settings"]
def idle(name):
    im = WALL_IMG[name].convert("RGBA")
    bar = Image.new("RGBA", (W, 12), (244, 244, 248, 204)); im.alpha_composite(bar, (0, 0))
    lg = mask(G["logo"]); lp = lg.load()   # ParanoidOS pear
    for y in range(lg.height):
        for x in range(lg.width):
            if lp[x, y][3]: lp[x, y] = (30, 30, 34, 255)
    im.alpha_composite(lg, (7, 1))
    N = len(DOCK_APPS); SLOT = 32; DH = 36; dw = 4 + N * SLOT + 9 + SLOT + 4; dx, dy = (W - dw) // 2, H - 4 - DH   # = Shell.DOCK_*
    m = rrect_mask(dw, DH, 5)
    dock = Image.new("RGBA", (dw, DH)); dp = dock.load()
    for y in range(DH):
        for x in range(dw):
            if m[y][x]: dp[x, y] = (255, 255, 255, 102)
    im.alpha_composite(dock, (dx, dy))
    for k, a in enumerate(DOCK_APPS):
        im.alpha_composite(C[a], (dx + 4 + k * SLOT + 2, dy + 4))
    for y in range(dy + 6, dy + DH - 6): im.putpixel((dx + 4 + N * SLOT + 4, y), (200, 200, 205, 255))
    im.alpha_composite(C["app_folder"], (dx + 4 + N * SLOT + 9 + 2, dy + 4))
    return im.convert("RGB")
for name in WALL_IMG: idle(name).save(f"{TEX}/idle_{name}.png")
for old in ("ov_desktop", "ov_music", "ov_shop", "ov_settings", "ov_scan"):
    p = f"{TEX}/{old}.png"
    if os.path.exists(p): os.remove(p)


# ===================================================================== strings (checked with Minecraft font advances, 1 font px = 1 OS px)
ADV = json.load(open(f"{HERE}/mc_font_widths.json"))["advance"]
def mc_width(s, bold=False): return sum(ADV.get(c, 8) + (1 if bold else 0) for c in s)
STRINGS = {}; TOO_WIDE = []
def S(key, ru, en, max_px, bold=False):
    for lang, s in (("ru", ru), ("en", en)):
        w = mc_width(s.replace("%s", "00"), bold)
        if w > max_px: TOO_WIDE.append(f"[{lang}] '{s}' is {w}px, box is {max_px}px ({key})")
    STRINGS[key] = (ru, en)

exec(open(f"{HERE}/os_strings.py", encoding="utf-8").read())
for k, (ru, en) in WALL_NAMES.items(): S(f"os.retrotech.wall.{k}", ru, en, 72)
assert not TOO_WIDE, "strings do not fit:\n  " + "\n  ".join(TOO_WIDE)

for lang, idx in (("ru_ru", 0), ("en_us", 1)):
    p = f"{ASSETS}/lang/{lang}.json"
    d = json.load(open(p, encoding="utf-8"))
    d = {k: v for k, v in d.items() if not k.startswith("os.retrotech.")}
    for k, v in STRINGS.items(): d[k] = v[idx]
    json.dump(d, open(p, "w", encoding="utf-8"), indent=2, ensure_ascii=False)


# ===================================================================== java
with open(f"{JAVA}/OsAtlas.java", "w") as f:
    f.write("// GENERATED by tools/gen_os.py — do not edit by hand.\npackage com.retrotech.client.os.gen;\n\n")
    f.write("import com.retrotech.client.os.Sprite;\n\n/** Sprites of atlas.png. G_* are white masks (tinted when drawn), the rest are colour pixel art. */\n")
    f.write("public final class OsAtlas {\n    private OsAtlas() {}\n")
    f.write(f"    public static final int SIZE = {ATLAS_SIZE};\n")
    for name, (x, y, w, h) in sorted(POS.items()):
        f.write(f"    public static final Sprite {name.upper()} = new Sprite({x}, {y}, {w}, {h});\n")
    f.write("    public static final String[] WALLPAPERS = {" + ", ".join(f'"{n}"' for n in WALL_IMG) + "};\n")
    f.write("    public static final int BANNER_W = 420;\n")
    f.write("}\n")

print(f"sprites {len(POS)}, wallpapers {len(WALLS)}, strings {len(STRINGS)} (all fit in ru & en)")
