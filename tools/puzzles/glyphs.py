"""Цифры, значки и мелкие рисунки «Сапёра» и «Судоку»."""
import math
from PIL import Image
from px import *

def split(block, w):
    """Блок из нескольких картинок, стоящих в ряд через пустой столбец."""
    rows = block.strip("\n").split("\n"); n = (max(map(len, rows)) + 1) // (w + 1)
    return ["\n".join(r.ljust((w + 1) * n)[k * (w + 1):k * (w + 1) + w] for r in rows) for k in range(n)]

SMALL = split("""
.XXX. .XX.. XXXX. XXXX. XX.XX XXXXX .XXX. XXXXX .XXX. .XXX.
XX.XX XXX.. ...XX ...XX XX.XX XX... XX... ...XX XX.XX XX.XX
XX.XX .XX.. ...XX ...XX XX.XX XXXX. XXXX. ...XX XX.XX XX.XX
XX.XX .XX.. .XXX. .XXX. XXXXX ...XX XX.XX ..XX. .XXX. .XXXX
XX.XX .XX.. XX... ...XX ...XX ...XX XX.XX ..XX. XX.XX ...XX
XX.XX .XX.. XX... ...XX ...XX ...XX XX.XX .XX.. XX.XX ...XX
.XXX. XXXX. XXXXX XXXX. ...XX XXXX. .XXX. .XX.. .XXX. .XXX.
""", 5)
MID = split("""
.XXXXX. ..XX... .XXXXX. XXXXXX. ....XXX XXXXXXX .XXXXX. XXXXXXX .XXXXX. .XXXXX.
XXXXXXX .XXX... XXXXXXX XXXXXXX ...XXXX XXXXXXX XXXXXXX XXXXXXX XXXXXXX XXXXXXX
XX...XX XXXX... XX...XX .....XX ..XX.XX XX..... XX..... .....XX XX...XX XX...XX
XX...XX ..XX... .....XX ..XXXX. .XX..XX XXXXXX. XXXXXX. ....XX. .XXXXX. XX...XX
XX...XX ..XX... ...XXX. ..XXXXX XX...XX XXXXXXX XXXXXXX ....XX. .XXXXX. XXXXXXX
XX...XX ..XX... .XXX... .....XX XXXXXXX .....XX XX...XX ...XX.. XX...XX .XXXXXX
XX...XX ..XX... XXX.... XX...XX XXXXXXX XX...XX XX...XX ...XX.. XX...XX .....XX
XXXXXXX XXXXXX. XXXXXXX XXXXXXX .....XX XXXXXXX XXXXXXX ..XX... XXXXXXX XXXXXXX
.XXXXX. XXXXXX. XXXXXXX .XXXXX. .....XX .XXXXX. .XXXXX. ..XX... .XXXXX. .XXXXX.
""", 7)
BIG = split("""
..XXXX.. ...XX... ..XXXX.. .XXXXX.. .....XX. XXXXXXXX ...XXXX. XXXXXXXX ..XXXX.. ..XXXX..
.XXXXXX. ..XXX... .XXXXXX. XXXXXXX. ....XXX. XXXXXXXX ..XXXXX. XXXXXXXX .XXXXXX. .XXXXXX.
XXX..XXX .XXXX... XXX..XXX XX...XXX ...XXXX. XX...... .XXX.... ......XX XXX..XXX XXX..XXX
XX....XX XX.XX... XX....XX ......XX ..XXXXX. XX...... XXX..... .....XXX XX....XX XX....XX
XX....XX ...XX... ......XX .....XXX .XXX.XX. XXXXXX.. XX.XXX.. .....XX. XXX..XXX XX....XX
XX....XX ...XX... .....XXX ..XXXXX. XXX..XX. XXXXXXX. XXXXXXX. ....XXX. .XXXXXX. XXX..XXX
XX....XX ...XX... ...XXXX. ..XXXXX. XX...XX. .....XXX XXX..XXX ....XX.. .XXXXXX. .XXXXXXX
XX....XX ...XX... ..XXX... .....XXX XXXXXXXX ......XX XX....XX ...XXX.. XXX..XXX ..XXX.XX
XX....XX ...XX... .XXX.... ......XX XXXXXXXX ......XX XX....XX ...XX... XX....XX .....XXX
XXX..XXX ...XX... XXX..... XX...XXX .....XX. XX...XXX XXX..XXX ..XXX... XXX..XXX ....XXX.
.XXXXXX. .XXXXXX. XXXXXXXX XXXXXXX. .....XX. XXXXXXX. .XXXXXX. ..XX.... .XXXXXX. .XXXXX..
..XXXX.. .XXXXXX. XXXXXXXX .XXXXX.. .....XX. .XXXXX.. ..XXXX.. ..XX.... ..XXXX.. .XXXX...
""", 8)
TINY = split("""
XXX .X. XXX XXX X.X XXX XXX XXX XXX XXX
X.X XX. ..X ..X X.X X.. X.. ..X X.X X.X
X.X .X. XXX XXX XXX XXX XXX ..X XXX XXX
X.X .X. X.. ..X ..X ..X X.X .X. X.X ..X
XXX XXX XXX XXX ..X XXX XXX .X. XXX XXX
""", 3)

def lcd():
    """Семисегментные цифры 7x11 (10-я — «тлеющая» восьмёрка-подложка, 11-я — минус, 12-я — двоеточие 3 px)."""
    seg = {0: "abcdef", 1: "bc", 2: "abged", 3: "abgcd", 4: "fgbc", 5: "afgcd", 6: "afgedc", 7: "abc", 8: "abcdefg", 9: "abcdfg", 10: "abcdefg", 11: "g"}
    box = {"a": (1, 0, 5, 1), "d": (1, 10, 5, 1), "g": (1, 5, 5, 1), "f": (0, 1, 1, 4), "b": (6, 1, 1, 4), "e": (0, 6, 1, 4), "c": (6, 6, 1, 4)}
    fat = {"a": (2, 1, 3, 1), "d": (2, 9, 3, 1), "f": (1, 2, 1, 2), "b": (5, 2, 1, 2), "e": (1, 7, 1, 2), "c": (5, 7, 1, 2)}
    out = []
    for k in range(12):
        im = new(7, 11); p = im.load()
        for s in seg[k]:
            for b in (box, fat):
                if s in b:
                    x, y, w, h = b[s]
                    for yy in range(y, y + h):
                        for xx in range(x, x + w): p[xx, yy] = (255, 255, 255, 255)
        out.append(im)
    colon = new(2, 11); p = colon.load()
    for y in (3, 4, 7, 8):
        for x in (0, 1): p[x, y] = (255, 255, 255, 255)
    return out + [colon]

# ---------------------------------------------------------------- котобомбы
BPAL = {"D": hx("1D1433"), "B": hx("43356F"), "H": hx("7C6BB8"), "h": hx("5A4A8C"), "W": hx("FFFFFF"), "K": hx("1D1433"), "P": hx("FF8FB1"),
        "F": hx("C9B79A"), "Y": hx("FFD84D"), "O": hx("FF8A3C")}
BOMB = {
10: """
.D..FY..D.
DPD.F..DPD
DBBDDDDBBD
DBHBBBBBBD
DBWKBBWKBD
DBWKBBWKBD
DPBBPPBBPD
DBBBBBBBBD
.DBBBBBBD.
..DDDDDD..""",
12: """
.DD...FY.DD.
DBPD..F.DPBD
DBBBDDDDBBBD
DBHHBBBBBBBD
DBHBBBBBBBBD
DBBWWBBWWBBD
DBBWKBBWKBBD
DBBWKBBWKBBD
DPPBBPPBBPPD
DBBBBBBBBBBD
.DBBBBBBBBD.
..DDDDDDDD..""",
16: """
..D......FY..D..
.DPD....F...DPD.
.DPPD...F..DPPD.
.DBBBDDDDDDBBBD.
DBBHHHBBBBBBBBBD
DBHHBBBBBBBBBBBD
DBHBBBBBBBBBBBBD
DBBBWWWBBWWWBBBD
DBBBWKKBBWKKBBBD
DBBBWKKBBWKKBBBD
DBPPBBBPPBBBPPBD
DBBBBBKBBKBBBBBD
DBBBBBBKKBBBBBBD
.DBBBBBBBBBBBBD.
..DDhhhhhhhhDD..
....DDDDDDDD...."""}
def bomb(s, mood="up"):
    rows = BOMB[s].strip("\n").split("\n")
    if mood == "sleep":                                           # спит: глазки — чёрточки, фитиль погас
        rows = [r.replace("Y", ".").replace("O", ".") for r in rows]
        eye = [y for y, r in enumerate(rows) if "W" in r]
        last = eye[-1]
        for y in eye: rows[y] = rows[y].replace("W", "B").replace("K", "B")
        src = BOMB[s].strip("\n").split("\n")[last]
        rows[last] = "".join("K" if c in "WK" else c for c in src) if s > 10 else rows[last][:2] + "KK" + rows[last][4:6] + "KK" + rows[last][8:]
    im = art("\n".join(rows), BPAL)
    if mood == "soot":
        p = im.load()
        for y in range(im.height):
            for x in range(im.width):
                if p[x, y][3]: p[x, y] = mix(p[x, y], (30, 24, 36), 0.55)
    return im

FPAL = {"P": hx("5B4636"), "p": hx("8A6B50"), "R": hx("F0425A"), "r": hx("C92B49"), "L": hx("FF7B88"), "W": hx("FFFFFF"), "D": hx("3A2B2A", 150)}
FLAG = {
10: """
.PLLL....
.PRRRRR..
.PRRRRRRR
.PRRRRR..
.Prrr....
.P.......
.P.......
.Pp......
PPpp.....""",
12: """
.PLLLL.....
.PRRRRRR...
.PRRRRRRRR.
.PRRRRRRRRR
.PRRRRRRRR.
.PrrrRRR...
.Prrr......
.P.........
.P.........
.Pp........
PPppp......""",
16: """
..PLLLLL.......
..PRRRRRRRR....
..PRWRRWRRRRR..
..PRWRWRRWRRRR.
..PRRRRRRWRRRRR
..PRRWWWRRRRRR.
..PRRWWWWRRRR..
..PrrRWWRRRR...
..Prrrrrr......
..P............
..P............
..Pp...........
..Pp...........
.PPppp.........
PPPPppp........"""}

def burst(r, k):
    """Вспышка: рваная звезда радиуса r, кадр k (0 — белая и плотная, 2 — рассыпается)."""
    n = r * 2 + 1; im = new(n, n); p = im.load(); cols = [hx("FFFFFF"), hx("FFE45C"), hx("FF9A2E"), hx("F04A3A")]
    for y in range(n):
        for x in range(n):
            dx, dy = x - r, y - r; d = math.hypot(dx, dy) / r; a = math.atan2(dy, dx)
            edge = 0.72 + 0.28 * abs(math.cos(a * 4 + k * 0.5)) ** 0.6 * (1 if (math.sin(a * 3 + k) > -0.6) else 0.75)
            if d > edge: continue
            t = d / edge
            if k == 2 and (t < 0.45 or dith(x, y) < 0.35): continue
            q = 0 if t < 0.35 - 0.1 * k else 1 if t < 0.6 - 0.1 * k else 2 if t < 0.85 else 3
            p[x, y] = cols[min(3, q + (1 if k == 2 else 0))]
    return im

# ---------------------------------------------------------------- картинки вместо цифр
ICONS = {
1: ("""
..............
......OO......
....OOOOOO..o.
...OLLOOOOo.oo
..OLKOOOOOOooo
..OOOOOOOOOooo
..OOOOOOOOOooo
...OOOOOOoo.oo
....oOOOoo..o.
......oo......""", {"O": "FF9A3D", "o": "E0742A", "L": "FFC98A", "K": "3A2018"}),
2: ("""
....PP..PP....
....PP..PP....
.PP.PP..PP.PP.
.PP........PP.
.PP..PPPP..PP.
....PPPPPP....
...PPPPPPPP...
...PPPPPPPP...
...PPpPPpPP...
....pp..pp....""", {"P": "FF7FA8", "p": "E35B8A"}),
3: ("""
....BBBBBB....
...BLBBBBbB...
..BLBLBBbBBB..
..BBLBLbBBBb..
..BBBLBBBBbB..
..BBbBLBBbBb..
..BbBBBLbBBb..
...BBBbBLBb...
....BbBBbb..b.
......bbbbbb..""", {"B": "4AA3FF", "b": "2F78D8", "L": "A8D6FF"}),
4: ("""
.....WWWW.....
....WwwwwW....
....CCCCCC....
...WWWWWWWC...
...WWWWWWWC...
...WBBWBBWC...
...WBBBBBWC...
...WWBBBWWC...
...WWWWWWWC...
...CCCCCCCC...""", {"W": "FFFFFF", "w": "C8E2F2", "C": "9CC4DE", "B": "5BB6E8"}),
5: ("""
..GG......GG..
.GPPG....GPPG.
.GPPGGGGGGPPG.
..GGGGGGGGGG..
...GKGGGGKG...
...GGGGGGGG...
...gGGPPGGg...
....gGGGGg....
......gg...g..
.......gggg...""", {"G": "A3A8B8", "g": "7D8296", "P": "FFB3C6", "K": "2A2838"}),
6: ("""
......YY......
.....YYYY.....
....YLYYYy....
...YLYYYYYy...
...YLYYYYYy...
...YYYYYYYy...
..YYYYYYYYyy..
.yyyyyyyyyyyy.
......OO......
......OO......""", {"Y": "FFD23F", "y": "E0A21E", "L": "FFF0A8", "O": "B5701A"}),
7: ("""
..RRR....RRR..
.RLRRR..RRRRR.
.LLRRRRRRRRRR.
.LRRRRRRRRRRr.
.RRRRRRRRRRrr.
..RRRRRRRRrr..
...RRRRRRrr...
....RRRRrr....
.....RRrr.....
......rr......""", {"R": "F0425A", "r": "C22845", "L": "FFA0AC"}),
8: ("""
.........GG...
....GGGGGGGg..
...GLLGGGGgg..
..GLGGGGggGg..
..GGGGggGGGg..
..GGggGGGGgg..
..GgGGGGGGg...
..gGGGGGgg....
.gg.gggg......
.g............""", {"G": "5CCB6B", "g": "37994C", "L": "B4F0B0"}),
9: ("""
.....VVVV.....
...VVVLL......
..VVVL........
..VVV......v..
.VVVV.........
.VVVV.....V...
..VVVV........
..VVVVVv..VV..
...vVVVVVVV...
.....vvvv.....""", {"V": "9B6BF2", "v": "7446C9", "L": "D3BBFF"}),
}
MINI = {1: (["..X.X", ".XXXX", "XXXXX", ".XXXX", "..X.X"], "F08020"), 2: (["X.X.X", ".....", ".XXX.", "XXXXX", ".X.X."], "F0608E"),
        3: ([".XXX.", "XX.XX", "X.X.X", "XX.XX", ".XXX."], "2F86E8"), 4: ([".XXX.", "XXXXX", "X...X", "XXXXX", "XXXXX"], "58AEDC"),
        5: (["XX.XX", "XXXXX", "X.X.X", "XXXXX", ".XXX."], "868CA2"), 6: (["..X..", ".XXX.", ".XXX.", "XXXXX", "..X.."], "E0A21E"),
        7: ([".X.X.", "XXXXX", "XXXXX", ".XXX.", "..X.."], "E03550"), 8: (["..XXX", ".XXXX", "XXXX.", "XXX..", "X...."], "3FA856"),
        9: ([".XXX.", "XX...", "XX...", "XX..X", ".XXX."], "8656E0")}

def small_icon(k):
    """Картинка 10x10 для клетки телефона: та же фигура, что в пометках, но крупнее и с тенью."""
    rows, col = MINI[k]; c = hx(col); im = new(10, 10); p = im.load()
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch == "X":
                for a in range(2):
                    for b in range(2): p[x * 2 + a, y * 2 + b] = light(c, 0.3) if a == 0 and b == 0 and (y == 0 or rows[y - 1][x] != "X") else c
    return im

# ---------------------------------------------------------------- белые значки (красятся при рисовании)
G = {}
G["back"] = ["...XX", "..XX.", ".XX..", "XX...", ".XX..", "..XX.", "...XX"]
G["play"] = ["XX.....", "XXXX...", "XXXXXX.", "XXXXXXX", "XXXXXX.", "XXXX...", "XX....."]
G["pause"] = ["XX.XX"] * 7
G["undo"] = ["...X.....", "..XX.....", ".XXXXXX..", "XXXXXXXX.", ".XXXXXXX.", "..XX..XXX", "...X...XX", ".......XX", "..XXXXXX.", "..XXXXX.."]
G["pencil"] = [".......XX.", "......XXXX", ".....X.XXX", "....XXX.X.", "...XXXXX..", "..XXXXX...", ".XXXXX....", "X.XXX.....", "XX.X......", "XXX......."]
G["eraser"] = ["......XX...", ".....XXXX..", "....XXXXXX.", "...X.XXXXXX", "..XXX.XXXX.", ".XXXXX.XX..", "XXXXXXX....", ".XXXXX.....", "..XXX......", "XXXXXXXXXXX"]
G["bulb"] = ["..XXXXX..", ".XX...XX.", "XX..X..XX", "XX.X...XX", "XX.....XX", ".XX...XX.", "..XXXXX..", "..XXXXX..", ".........", "..XXXXX..", "...XXX..."]
G["clock"] = ["..XXXXX..", ".XX.X.XX.", "XX..X..XX", "X...X...X", "XXX.XX.XX", "X.....X.X", "XX.....XX", ".XX...XX.", "..XXXXX.."]
G["cup"] = [".XXXXXXX.", "XXXXXXXXX", "X.XXXXX.X", "X.XXXXX.X", ".XXXXXXX.", "...XXX...", "....X....", "...XXX...", "..XXXXX.."]
G["check"] = [".......XX", "......XXX", ".....XXX.", "XX..XXX..", "XXXXXX...", ".XXXX....", "..XX....."]
G["cross"] = ["XX...XX", "XXX.XXX", ".XXXXX.", "..XXX..", ".XXXXX.", "XXX.XXX", "XX...XX"]
G["day"] = [".X.....X.", "XXXXXXXXX", "XXXXXXXXX", "X.......X", "X.XX.XX.X", "X.XX.XX.X", "X.......X", "X.XX....X", "XXXXXXXXX"]
G["flame"] = ["...X....", "...XX...", "..XXX.X.", ".XXXXXX.", "XXXXXXXX", "XXX.XXXX", "XX..XXXX", "XX...XXX", ".XX..XX."]
G["shovel"] = [".......XX.", "......XXXX", ".....XX.XX", "....XX.XX.", ".X.XX.....", "XXXX......", "XXXXX.....", "XXXXXX....", "XXXXX.....", ".XXX......"]
G["flag"] = ["XXXX....", "XXXXXXX.", "XXXXXXXX", "XXXXXXX.", "XXXX....", "XX......", "XX......", "XX......", "XXXX...."]
G["speaker"] = ["...X...X.", "..XX.X..X", "XXXX..X.X", "XXXX..X.X", "XXXX..X.X", "..XX.X..X", "...X...X."]
G["mute"] = ["...X.....", "..XX.X.X.", "XXXX..X..", "XXXX.X.X.", "XXXX.....", "..XX.....", "...X....."]
G["cat"] = ["X.......X", "XX.....XX", "XXXXXXXXX", "XXXXXXXXX", "XX.XXX.XX", "XX.XXX.XX", "XXXXXXXXX", "XXXX.XXXX", ".XXXXXXX."]
G["fair"] = ["....X....", "XXXXXXXXX", ".X..X..X.", ".X..X..X.", "XXX.X.XXX", "XXX.X.XXX", "....X....", "...XXX...", ".XXXXXXX."]
G["paws"] = [".XX.XX.", ".XX.XX.", "X.....X", "XXXXXXX", ".XXXXX.", ".XX.XX."]
G["again"] = ["..XXXX.X.", ".XXXXXXX.", "XX...XXX.", "XX..XXXX.", "XX.......", "XX.....XX", "XX.....XX", ".XXXXXXX.", "..XXXXX.."]
G["spark"] = ["...X...", "...X...", "..XXX..", "XXXXXXX", "..XXX..", "...X...", "...X..."]
G["star"] = ["....X....", "...XXX...", "...XXX...", "XXXXXXXXX", ".XXXXXXX.", "..XXXXX..", "..XXXXX..", ".XXX.XXX.", ".X.....X."]
G["zed"] = ["XXXX", "..X.", ".X..", "XXXX"]
G["heart"] = [".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."]
G["petal"] = [".XX.", "XXXX", "XXX.", ".X.."]
G["ring"] = [".XXX.", "X...X", "X...X", "X...X", ".XXX."]
G["cloud"] = ["........XXXXX.............", ".....XXXXXXXXXX...........", "....XXXXXXXXXXXX..XXXX....", "..XXXXXXXXXXXXXXXXXXXXXX..", ".XXXXXXXXXXXXXXXXXXXXXXXX.", "XXXXXXXXXXXXXXXXXXXXXXXXXX", "XXXXXXXXXXXXXXXXXXXXXXXXXX", ".XXXXXXXXXXXXXXXXXXXXXXXX."]

def all_glyphs():
    out = {}
    for name, set_ in (("s", SMALL), ("m", MID), ("l", BIG), ("t", TINY)):
        for k, r in enumerate(set_): out[f"n{name}{k}"] = white(r)
    for k, im in enumerate(lcd()): out[f"lcd{k:02d}"] = im
    for s in BOMB:
        for m in ("up", "sleep", "soot"): out[f"bomb{s}_{m}"] = bomb(s, m)
        out[f"flag{s}"] = art(FLAG[s], FPAL)
        for k in range(3): out[f"burst{s}_{k}"] = burst(s // 2 + 3, k)
    for k, (rows, pal) in ICONS.items():
        out[f"icon{k}"] = outline(art(rows, {a: hx(c) for a, c in pal.items()}), hx("2A1B3D", 70))
        out[f"mini{k}"] = art("\n".join(MINI[k][0]), {"X": hx(MINI[k][1])})
        out[f"tile{k}"] = small_icon(k)
    for k, r in G.items(): out["g_" + k] = white("\n".join(r))
    out["px"] = new(3, 3, (255, 255, 255, 255))
    return out

if __name__ == "__main__":
    import sys
    s = all_glyphs(); sheet, pos, used = pack(s, 320); bg = new(320, used + 2, hx("8FA3B8")); bg.alpha_composite(sheet.crop((0, 0, 320, used + 2)))
    bg.resize((1280, (used + 2) * 4), 0).save(sys.argv[1]); print(len(s), used)
