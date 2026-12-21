"""Пиксельные эмодзи ParanoidOS: каждый рисуется дважды, без сглаживания —
  16x16  textures/gui/os/emoji.png  (панель выбора, реакции, крупные сообщения)
   9x9   textures/font/emoji.png    (внутри текста, шрифт retrotech:emoji)
и список кодов в EmojiList.java. Порядок — это номера реакций в сохранённых мирах: новые добавлять ТОЛЬКО в конец.

usage: python3 tools/gen_emoji.py <project-root>
"""
import json, os, sys
from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
ASSETS = f"{ROOT}/src/main/resources/assets/retrotech"
COLS = 16
PAL = {k: tuple(int(v[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for k, v in {
    "k": "4A2608", "K": "1C1C22", "W": "FFFFFF", "w": "D5DCE8", "R": "F0304A", "r": "B81634", "p": "FF8FA8", "P": "FF5FA2",
    "Y": "FFD83A", "y": "F2A51E", "O": "FF8A1F", "o": "D9600E", "G": "5CC83C", "g": "2F8F2C", "B": "3FA2FF", "b": "1F62D6",
    "C": "8CF0F0", "c": "2FBDC4", "V": "A45CF0", "v": "6A2FC0", "N": "9A5A2C", "n": "5F3416", "S": "A9AEBC", "s": "6B7080",
    "T": "FFE9A8", "H": "FFD04A", "h": "D98E1C", "M": "7A1420", "L": "BFE6FF", "D": "50505E"}.items()}


def new(n): return Image.new("RGBA", (n, n), (0, 0, 0, 0))
def put(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height: im.putpixel((x, y), PAL[c] if isinstance(c, str) else c)
def art(im, rows, x0=0, y0=0):
    if isinstance(rows, str): rows = rows.strip("\n").split("\n")
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch != ".": put(im, x0 + x, y0 + y, ch)
    return im
def mix(a, b, t): return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)

def ball(n, top=(255, 230, 92), bot=(255, 178, 38), rim=(222, 132, 18)):
    """Круглая голова: переход сверху вниз ступенями, тёмный край снизу, блик сверху."""
    im = new(n); r = n / 2
    ins = lambda x, y: (x + .5 - r) ** 2 + (y + .5 - r) ** 2 <= (r - .02) ** 2 + (.3 if n == 16 else .1)
    for y in range(n):
        for x in range(n):
            if not ins(x, y): continue
            c = mix(top, bot, round(y / (n - 1) * 4) / 4)
            edge = not all(ins(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if edge: c = mix(c, rim, .75 if y > n * .45 else .4)
            im.putpixel((x, y), c)
    return im

# ---------------------------------------------------------------- глаза и рты: 16 px и 9 px
E16 = {
    "dot": ["..kk....kk..", "..kk....kk..", "..kk....kk.."],
    "happy": ["............", "..kk....kk..", ".k..k..k..k."],
    "shut": ["............", ".k..k..k..k.", "..kk....kk.."],
    "line": ["............", ".kkkk..kkkk.", "............"],
    "wink": ["..kk........", "..kk...kkkk.", "..kk........"],
    "heart": ["RR.RR..RR.RR", "RRRRR..RRRRR", ".RRR....RRR.", "..R......R.."],
    "star": ["..O......O..", "OOOOO..OOOOO", ".OOO....OOO.", ".O.O....O.O."],
    "wide": [".WWW....WWW.", ".WkW....WkW.", ".WWW....WWW."],
    "up": [".WkW....WkW.", ".WWW....WWW.", ".WWW....WWW."],
    "side": ["...kk....kk.", "...kk....kk.", "............"],
    "squint": [".k........k.", "..kk....kk..", ".k........k."],
    "x": [".k.k....k.k.", "..k......k..", ".k.k....k.k."],
    "crazy": [".WWWW.......", ".WkkW...WWW.", ".WkkW...WkW.", ".WWWW...WWW."],
    "puppy": [".kkkk..kkkk.", ".kWkk..kWkk.", ".kkkk..kkkk.", ".kkkW..kkkW."],
    "angry": [".kk......kk.", "..kkk..kkk..", "..kk....kk.."],
    "sad": ["..k......k..", ".kk......kk.", "..kk....kk.."],
    "brow": [".kkk........", "........kkk.", "..kk....kk..", "..kk....kk.."],
}
M16 = {
    "smile": ["k......k", ".k....k.", "..kkkk.."],
    "open": ["kkkkkkkk", "kWWWWWWk", "kMMMMMMk", ".kMRRMk.", "..kkkk.."],
    "teeth": ["kkkkkkkk", "kWWkWWWk", "kWWkWWWk", ".kkkkkk."],
    "flat": ["", ".kkkkkk."],
    "frown": ["..kkkk..", ".k....k.", "k......k"],
    "o": ["..kkkk..", "..kMMk..", "..kMMk..", "..kkkk.."],
    "oo": ["...kk...", "...kk..."],
    "wave": ["", ".kk..kk.", "k..kk..k"],
    "smirk": [".......k", "......k.", ".kkkkk.."],
    "kiss": ["...kk...", ".....k..", "...kk...", ".....k..", "...kk..."],
    "tongue": ["kkkkkkkk", ".kMMMMk.", "..kRRk..", "...RR..."],
    "yum": ["k......k", ".kkkkRR.", ".....RR."],
    "wail": ["..kkkk..", ".kMMMMk.", ".kMMMMk.", ".kMRRMk.", "..kkkk.."],
    "none": [],
}
E9 = {
    "dot": [".k...k.", ".k...k."], "happy": [".k...k.", "k.k.k.k"], "shut": ["", "kk...kk"], "line": ["", "kk...kk"],
    "wink": [".k.....", ".k..kk."], "heart": ["RR...RR", "RR...RR"], "star": ["OO...OO", "OO...OO"], "wide": ["WW...WW", "Wk...kW"],
    "up": ["Wk...Wk", "WW...WW"], "side": ["..k...k", "..k...k"], "squint": ["k.....k", ".k...k."], "x": ["k.k.k.k", ".k...k."],
    "crazy": ["WWW....", "WkW..Wk"], "puppy": ["kW...kW", "kk...kk"], "angry": ["k.....k", ".k...k."], "sad": [".k...k.", "k.....k"],
    "brow": ["kk.....", ".k...kk"],
}
M9 = {
    "smile": ["k...k", ".kkk."], "open": ["WWWWW", ".MRM."], "teeth": ["kWkWk", "kWkWk"], "flat": ["", ".kkk."], "frown": [".kkk.", "k...k"],
    "o": ["..k..", "..k.."], "oo": ["", "..k.."], "wave": [".k.k.", "k.k.k"], "smirk": ["....k", ".kkk."], "kiss": ["..kk.", "..RR."],
    "tongue": ["kkkkk", "..RR."], "yum": ["k...k", ".kkRR"], "wail": [".kkk.", ".MMM."], "none": [],
}

def face(eyes, mouth, ex16=None, ex9=None, ball_c=None, dx=0):
    def f(n):
        im = ball(n, *(ball_c or ()))
        if n == 16:
            art(im, E16[eyes], 2, 4); art(im, M16[mouth], 4 + dx, 9)
            for (x, y, rows) in ex16 or []: art(im, rows, x, y)
        else:
            art(im, E9[eyes], 1, 2); art(im, M9[mouth], 2, 5)
            for (x, y, rows) in ex9 or []: art(im, rows, x, y)
        return im
    return f

RED_C = ((255, 120, 84), (228, 44, 48), (160, 20, 34))
GRN_C = ((176, 222, 92), (104, 176, 54), (58, 118, 36))
ICE_C = ((160, 226, 255), (74, 156, 246), (32, 92, 190))
VIO_C = ((190, 130, 255), (126, 62, 214), (78, 30, 150))
BLUSH16 = [(1, 8, ["pp"]), (13, 8, ["pp"])]
BLUSH9 = [(0, 4, ["p"]), (8, 4, ["p"])]

def heart(a, b, hi="W"):
    big = ["..aaaa....aaaa..", ".aaaaaa..aaaaaa.", "aaWWaaaaaaaaaaab", "aaWaaaaaaaaaaaab", "aaaaaaaaaaaaaaab", "aaaaaaaaaaaaaaab",
           "aaaaaaaaaaaaaabb", ".aaaaaaaaaaaabb.", "..aaaaaaaaaabb..", "...aaaaaaaabb...", "....aaaaaabb....", ".....aaaabb.....", "......aabb......", ".......bb......."]
    small = [".aa...aa.", "aWaa.aaab", "aaaaaaaab", "aaaaaaaab", ".aaaaaab.", "..aaaab..", "...aab...", "....b...."]
    def f(n):
        rows = [r.replace("W", hi).replace("a", a).replace("b", b) for r in (big if n == 16 else small)]
        return art(new(n), rows, 0, 1 if n == 16 else 0)
    return f

def pic(big, small):
    return lambda n: art(new(n), big if n == 16 else small)

THUMB16 = """
.......hh.......
......hHHh......
......hHHh......
......hHHh......
.....hHHHh......
.....hHHHhhhhh..
....hHHHHHHHHHh.
hhhhHHHHHHHHHHh.
hHhHHHHHHHHhhh..
hHhHHHHHHHHHHHh.
hHhHHHHHHHHhhh..
hHhHHHHHHHHHHh..
hHhHHHHHHHHhh...
hHhHHHHHHHHHh...
hhhhHHHHHHHh....
....hhhhhhh....."""
THUMB9 = """
....hh...
...hHh...
...hHh...
hhhHHhhh.
hHhHHHHHh
hHhHHHHh.
hHhHHHHHh
hHhHHHHh.
hhhhhhh.."""
def flip(f): return lambda n: f(n).transpose(Image.FLIP_TOP_BOTTOM)

POOP16 = """
.......n........
......nNn.......
.....nNNNn......
.....nNNNNn.....
...nnNNNNNNn....
..nNNNNNNNNNn...
..nNNNNNNNNNn...
..nNWWWNNWWWn...
.nnNWKWNNWKWnn..
nNNNWWWNNWWWNNn.
nNNNNNNNNNNNNNn.
nnNNWWWWWWWWNnn.
nNNNNWWWWWWNNNNn
nNNNNNWWWWNNNNNn
nNNNNNNNNNNNNNNn
.nnnnnnnnnnnnnn."""
SKULL16 = """
....ssssssss....
..ssWWWWWWWWss..
.sWWWWWWWWWWWws.
sWWWWWWWWWWWWWws
sWWWWWWWWWWWWWws
sWWDDDWWWWDDDWws
sWDDDDDWWDDDDDws
sWDDDDDWWDDDDDws
sWWDDDWWWWDDDWws
.sWWWWWDDWWWWws.
.sWWWWWDDWWWWws.
..ssWWWWWWWWss..
...sWsWWsWWs....
...sWsWWsWWs....
...sWsWWsWWs....
....ssssssss...."""
GHOST16 = """
.....ssssss.....
...ssWWWWWWss...
..sWWWWWWWWWWs..
..sWKKWWWWKKWs..
.sWWKKWWWWKKWWs.
.sWWKKWWWWKKWWs.
.sWWWWWKKWWWWWs.
ssWWWWKRRKWWWWss
sWWWWWKRRKWWWWWs
.ssWWWWRRWWWWss.
..sWWWWWWWWWWs..
..sWWWWWWWWWWs..
..sWWWWWWWWWWs..
..sWWWWWWWWWWs..
..sWWsWWWWsWWs..
...ss.ssss.ss..."""
ALIEN16 = """
.....ssssss.....
...ssSSSSSSss...
..sSSSSSSSSSSs..
.sSSSSSSSSSSSSs.
.sSSSSSSSSSSSSs.
sSKKKSSSSSSKKKSs
sSKWKKSSSSKKWKSs
sSKKKKKSSKKKKKSs
.sSKKKKSSKKKKSs.
.sSSKKKSSKKKSSs.
..sSSSSSSSSSSs..
..sSSSSSSSSSSs..
...sSSKKKKSSs...
....sSSSSSSs....
.....sSSSSs.....
......ssss......"""
ROBOT16 = """
.......RR.......
.......ss.......
..ssssssssssss..
.sSSSSSSSSSSSSs.
.sSWWWSSSSWWWSs.
.sSWCWSSSSWCWSs.
RsSWWWSSSSWWWSsR
RsSSSSSSSSSSSSsR
RsSSSSSssSSSSSsR
.sSSSSSSSSSSSSs.
.sSsssssssssSSs.
.sSsWsWsWsWssSs.
.sSsssssssssSSs.
.sSSSSSSSSSSSSs.
..ssssssssssss..
................"""
CREEP16 = """
gGGGGGGGGGGGGGGg
GGGgGGGGGGgGGGGG
GGGGGGGGGGGGGgGG
GGKKKKGGGGKKKKGG
GgKKKKGGGGKKKKGG
GGKKKKGGGGKKKKgG
GGKKKKGGGGKKKKGG
GGGGGGKKKKGGGGGG
GGgGGGKKKKGGGgGG
GGGGKKKKKKKKGGGG
GGGGKKKKKKKKGGGG
GgGGKKKKKKKKGGgG
GGGGKKKKKKKKGGGG
GGGGKKGGGGKKGGGG
GGgGKKGGGGKKGgGG
gGGGGGGGGGGGGGGg"""
CREEP9 = """
gGGGGGGGg
GKKGGGKKG
GKKGGGKKG
GGGKKKGGG
GGKKKKKGG
GGKKKKKGG
GGKGGGKGG
gGGGGGGGg"""
FIRE16 = """
........O.......
.......OO.......
......OOO..O....
.....OOOOO.OO...
....OOOOOO.OO...
..O.OOOOOOOOOO..
..OOOOOOOOOOOO..
.OOOOOYOOOOOOOO.
.OOOOYYYOOYOOOO.
.OOOOYYYYYYOOOO.
.OOOYYYYYYYYOOO.
.oOOYYTTTYYYOOo.
.oOOYTTTTTYYOOo.
..oOYTTTTTYYOo..
...oOYTTTYYOo...
....ooooooooo..."""
FIRE9 = """
....O....
...OO....
..OOO.O..
.OOOOOO..
.OOYOOOO.
OOYYYYOO.
OOYTTYOO.
.OYTTYO..
..oooo..."""
GEM16 = """
................
...cccccccccc...
..cCWCCCCCCCCc..
.cCWCCcCCcCCCCc.
cCCCCcCCCCcCCCCc
cccccccccccccccc
.cCCCcCCCCcCCCc.
.cCCCcCCCCcCCCc.
..cCCCcCCcCCCc..
...cCCcCCcCCc...
....cCcCCcCc....
.....cCccCc.....
......cCCc......
.......cc.......
................"""
GEM9 = """
.ccccccc.
cCWCCCCCc
ccccccccc
cCCcCcCCc
.cCcCcCc.
..cCCCc..
...cCc...
....c...."""
CAT16 = """
.OO..........OO.
.OpO........OpO.
.OppOOOOOOOOppO.
.OOOOoOOOOoOOOO.
OOOOOoOOOOoOOOOO
OOOOOOOOOOOOOOOO
OOOKKOOOOOOKKOOO
OOOKWOOOOOOKWOOO
OOOKKOOOOOOKKOOO
ooOOOOOppOOOOOoo
OOOOOOWppWOOOOOO
ooOOOWWKKWWOOOoo
.OOOOWKWWKWOOOO.
.oOOOOWWWWOOOOo.
..ooOOOOOOOOoo..
....oooooooo...."""
CAT9 = """
OO.....OO
OpOOOOOpO
OOOOOOOOO
OKOOOOOKO
OKOOOOOKO
oOOWpWOOo
OOWKWKWOO
.oOWWWOo.
..ooooo.."""
DOG16 = """
................
...hhhhhhhhhh...
.nnhHHHHHHHHhnn.
nNnHHHHHHHHHHnNn
nNnHHHHHHHHHHnNn
nNnHKKHHHHKKHnNn
nNnHKWHHHHKWHnNn
nNnHKKHHHHKKHnNn
nNnHHHWWWWHHHnNn
.nnHHWWKKWWHHnn.
...HWWWKKWWWH...
...HWWKWWKWWH...
...hHWWRRWWHh...
....hHHRRHHh....
.....hhRRhh.....
................"""
DOG9 = """
..hhhhh..
nnHHHHHnn
nNHHHHHNn
nNKHHHKNn
nNKHWHKNn
nHWWKWWHn
.HWKRKWH.
..hHRHh..
...hhh..."""
PIG16 = """
.PP..........PP.
.PPPppppppppPPP.
.PPppppppppppPP.
..pppppppppppp..
.pppppppppppppp.
.ppKKppppppKKpp.
.ppKWppppppKWpp.
.ppKKppppppKKpp.
pppppPPPPPPppppp
ppppPPPPPPPPpppp
ppppPrPPPPrPpppp
.pppPrPPPPrPppp.
.pppPPPPPPPPppp.
..pppPPPPPPppp..
...pppppppppp...
.....pppppp....."""
FROG16 = """
..gggg....gggg..
.gWWWWg..gWWWWg.
.gWKKWgggGWKKWg.
.gWKKWGGGGWKKWg.
.gGWWGGGGGGWWGg.
gGGGGGGGGGGGGGGg
gGGGGGgGGgGGGGGg
gGGGGGGGGGGGGGGg
gGpGGGGGGGGGGpGg
gGKGGGGGGGGGGKGg
gGGKKGGGGGGKKGGg
.gGGGKKKKKKGGGg.
.gGGGGGGGGGGGGg.
..ggGGGGGGGGgg..
....gggggggg....
................"""
WAVE16 = """
.B....hh.hh.....
B....hHhhHHh....
B..hhhHHhHHhhh..
..hHHhHHhHHhHHh.
..hHHhHHhHHhHHh.
...hHHHHHHHhHHh.
hh.hHHHHHHHHHHh.
hHhhHHHHHHHHHHh.
hHHHHHHHHHHHHHh.
.hHHHHHHHHHHHHh.
..hHHHHHHHHHHHhB
...hHHHHHHHHHh.B
....hHHHHHHHHh.B
.....hHHHHHHh.B.
......hhhhhh....
................"""
WAVE9 = """
B..h.h...
B.hHhHhh.
..hHHHHHh
h.hHHHHHh
HhHHHHHHh
hHHHHHHHh
.hHHHHHhB
..hHHHh.B
...hhh.B."""
OK16 = """
.........hh.....
....hh..hHHh.hh.
...hHHh.hHHhhHHh
...hHHh.hHHhhHHh
....hHHhhHHhhHHh
..hhhhHHhHHhHHh.
.hHHHHhHHHHHHHh.
hHHhhHHhHHHHHHh.
hHh..hHhHHHHHHh.
hHh..hHHHHHHHHh.
hHHhhHHHHHHHHh..
.hHHHHHHHHHHHh..
..hhhHHHHHHHh...
....hHHHHHHHh...
.....hHHHHHh....
......hhhhh....."""
OK9 = """
....hh.h.
.hh.hHhHh
...hhHhHh
.hhhHHHHh
hH.hHHHHh
hh..hHHHh
hHhhHHHh.
.hHHHHHh.
..hhhhh.."""
PEACE16 = """
..hh......hh....
.hHHh....hHHh...
.hHHh....hHHh...
.hHHh...hHHh....
..hHHh..hHHh....
..hHHh.hHHh.....
...hHHhhHHh.....
...hHHhHHhhhh...
...hHHHHhHHhHHh.
.hhHHHHHhHHhHHh.
hHHhhHHHHhhHhhh.
hHHHHhhHHHHHHHh.
.hHHHHHHHHHHHh..
..hHHHHHHHHHHh..
...hHHHHHHHHh...
....hhhhhhhh...."""
PEACE9 = """
hh...hh..
hHh.hHh..
.hHhHh...
.hHHHhh..
hhHHHhHh.
hHhHHHHh.
hHHHHHHh.
.hHHHHh..
..hhhh..."""
CLAP16 = """
..B...B....B....
...B..B...B.....
.......hh.......
....hhhHHhh.....
...hHHhHHhHHh...
...hHHhHHhHHhh..
.hhhHHhHHhHHhHh.
hHHhHHHHhHHHhHh.
hHHhHHHHHHHHhHh.
.hHHHHHHHHHHHHh.
.hHHHHHHHHHHHHh.
..hHHHHHHHHHHHh.
...hHHHHHHHHHh..
....hHHHHHHHh...
.....hhhhhhh....
................"""
PRAY16 = """
.......hh.......
......hHHh......
..Y..hHhHHh..Y..
...Y.hHhHHh.Y...
.....hHhHHh.....
.YY..hHhHHh..YY.
.....hHhHHh.....
....hHHhHHHh....
....hHHhHHHh....
...hHHHhHHHHh...
...hHHHhHHHHh...
..hHHHHhHHHHHh..
.BbHHHHhHHHHbB..
BBBbHHhhHHHbBBB.
BBBBbh..hhbBBBB.
.BBB.......BBB.."""
MUSCLE16 = """
................
...hhhh.........
..hHHHHhh.......
..hHHHHHHh......
..hHhhHHHh......
...hhhHHh.......
....hHHh........
....hHHh..hhhh..
...hHHHhhhHHHHh.
...hHHHHHHHHHHHh
..hHHHHHHHhHHHHh
..hHHHHHHHHhHHHh
..hHHHHHHHHHHHHh
...hHHHHHHHHHHh.
....hhhhhhhhhh..
................"""
EYES16 = """
................
................
..ssss....ssss..
.sWWWWs..sWWWWs.
sWWWWWWssWWWWWWs
sWWWWWWssWWWWWWs
sKKKWWWssKKKWWWs
sKKKKWWssKKKKWWs
sKWKKWWssKWKKWWs
sKKKKWWssKKKKWWs
sKKKWWWssKKKWWWs
sWWWWWWssWWWWWWs
.sWWWWs..sWWWWs.
..ssss....ssss..
................"""
EYES9 = """

.ss...ss.
sWWs.sWWs
sWWs.sWWs
sKWs.sKWs
sKWs.sKWs
sWWs.sWWs
.ss...ss."""
BROKEN16 = """

..RRRR....RRRR..
.RRRRRR..RRRRRR.
RRWWRRR.RRRRRRRr
RRWRRRRR.RRRRRRr
RRRRRRR.RRRRRRRr
RRRRRR.RRRRRRRRr
RRRRRRR.RRRRRRrr
.RRRRRRR.RRRRrr.
..RRRRR.RRRRrr..
...RRR.RRRRrr...
....RRR.RRrr....
.....RR.Rrr.....
......R.rr......
........r......."""
BROKEN9 = """
.RR...RR.
RWRR.RRRr
RRR.RRRRr
RRRR.RRRr
.RR.RRRr.
..RR.Rr..
...R.r...
....r...."""
HUNDRED16 = """
................
..........RRR...
..R...RRRRR..RR.
.RR..RR.RR...RR.
RRR.RR..RR...RR.
.RR.RR..RR...RR.
.RR.RR..RR..RR..
.RR.RR.RRRRRR...
.RR..RRR..RR....
.RR.............
......RRRRRRRR..
.RRRRRRRR.......
......RRRRRRRR..
..RRRRRRR.......
................"""
HUNDRED9 = """
R.RR..RR.
RR..RR..R
RR..RR..R
RR..RR..R
R.RR..RR.
.........
RRRRRRRR.
.RRRRRR.."""
STAR16 = """
.......yy.......
.......YY.......
......yYYy......
......YTYY......
.....yYTYYy.....
yyyyyYYTYYYyyyyy
.yYYYTTTYYYYYYy.
..yYYYYYYYYYYy..
...yYYYYYYYYy...
....YYYYYYYY....
...yYYYYYYYYy...
...YYYYYYYYYY...
..yYYYYyyYYYYy..
..YYYyy..yyYYY..
.yyy........yyy.
................"""
STAR9 = """
....y....
...yYy...
...YTY...
yyyYTYyyy
.yYYYYYy.
..YYYYY..
.yYYYYYy.
.YYy.yYY.
yy.....yy"""
SPARK16 = """
...........Y....
..........YYY...
...........Y....
.....Y..........
.....Y..........
....yYy.........
....YTY.........
..yYTTTYy.......
YYYTTTTTYYY.....
..yYTTTYy.......
....YTY.....Y...
....yYy.....Y...
.....Y....YYTYY.
.....Y......Y...
............Y...
................"""
SPARK9 = """
.......Y.
...Y..YYY
...Y...Y.
..YTY....
YYTTTYY..
..YTY.Y..
...Y.YTY.
...Y..Y.."""
PARTY16 = """
...R......B..Y..
.G....VV......R.
.....V....R.B...
..Y..V.......G..
........B.......
.R..yy......YY..
....yYyG...Y....
...yYYYy..Y...P.
...yOYYYy.......
..yYYOYYYy..R...
..yYYYOYYYy.....
.yOYYYYOYYy.G...
.yYOYYYYyy......
yYYYOYyy......B.
yYYyyy..........
yyy............."""
GIFT16 = """
...PPP....PPP...
..PP.PP..PP.PP..
..PP..PPPP..PP..
...PPPPPPPPPP...
bBBBBBBPPBBBBBBb
bBBBBBBPPBBBBBBb
bbbbbbbPPbbbbbbb
.bBBBBBPPBBBBBb.
.bBBBBBPPBBBBBb.
.bBBBBBPPBBBBBb.
.bBBBBBPPBBBBBb.
.bBBBBBPPBBBBBb.
.bBBBBBPPBBBBBb.
.bBBBBBPPBBBBBb.
.bbbbbbbbbbbbbb.
................"""
CAKE16 = """
....O...O...O...
....Y...Y...Y...
....B...P...G...
....B...P...G...
..WWWWWWWWWWWW..
.WWWWWWWWWWWWWW.
.WRWWRWWRWWRWWW.
.WWWWWWWWWWWWWw.
.pWWppWWpppWWpp.
.pppppppppppppp.
.NNNNNNNNNNNNNN.
.WWWWWWWWWWWWWw.
.pppppppppppppp.
.NNNNNNNNNNNNNn.
sSSSSSSSSSSSSSSs
.ssssssssssssss."""
PIZZA16 = """
...ooNNNNNNoo...
.oNNNNNNNNNNNNo.
oNNNYYYYYYYYNNNo
.oNYYRRYYYYYYNo.
.oYYRRRRYYRRYYo.
..YYRRRRYRRRRY..
..oYYRRYYRRRRo..
...YYYYYYYRRY...
...oYYGYYYYYo...
....YYYYRRYY....
....oYYRRRRo....
.....YYRRRY.....
.....oYYRYo.....
......YYYY......
......oYYo......
.......oo......."""
APPLE16 = """
.........n......
........n.gGG...
.......n.gGGg...
..RRRR.nRRRR....
.RRRRRRnRRRRRR..
RRWWRRRRRRRRRRr.
RRWRRRRRRRRRRRr.
RWRRRRRRRRRRRRr.
RRRRRRRRRRRRRRr.
RRRRRRRRRRRRRRr.
RRRRRRRRRRRRRrr.
.RRRRRRRRRRRRr..
.RRRRRRRRRRRrr..
..RRRRRRRRRrr...
...rrrr.rrrr....
................"""
COFFEE16 = """
....w...w.......
.....w...w......
....w...w.......
................
.sssssssssss....
.sWNNNNNNNWssss.
.sWNNNNNNNWs..s.
.sWWWWWWWWWs..s.
.sWWWWWWWWws..s.
.sWWWWWWWWws.ss.
.sWWWWWWWWwsss..
.sWWWWWWWWws....
..sWWWWWWws.....
...ssssssss.....
sSSSSSSSSSSSs...
.sssssssssss...."""
GAME16 = """
................
................
...ssss..ssss...
..sSSSSssSSSSs..
.sSSSSSSSSSSSSs.
.sSSKSSSSSSRSSs.
sSSSKSSSSSSSSSSs
sSKKKKKSSSBSSYSs
sSSSKSSSSSSSSSSs
sSSSKSSsSsSGSSSs
sSSSSSSSSSSSSSSs
sSSSSssssssSSSSs
sSSSs......sSSSs
sSSs........sSSs
.ss..........ss.
................"""
GAME9 = """

.sss.sss.
sSSSsSSSs
sSKSSSRSs
sKKKSBSYs
sSKSSSGSs
sSSsssSSs
sSs...sSs
.s.....s."""
BALL16 = """
.....KKKKKK.....
...KKWWWWWWKK...
..KWWWWWWWWWWK..
.KKKWWWWWWWWKKK.
.KKKWWWKKWWWKKK.
KKKWWWKKKKWWWKKK
KWWWWKKKKKKWWWWK
KWWWWKKKKKKWWWWK
KWWWWWKKKKWWWWWK
KWWWWWWWWWWWWWWK
KWWWWWWWWWWWWWWK
.KWWKKWWWWKKWWK.
.KWKKKKWWKKKKWK.
..KKKKWWWWKKKK..
...KKWWWWWWKK...
.....KKKKKK....."""
HOUSE16 = """
.......RR..ss...
......RRRR.ss...
.....RRRRRRss...
....RRRRRRRRs...
...RRRRRRRRRR...
..RRRRRRRRRRRR..
.RRRRRRRRRRRRRR.
RrTTTTTTTTTTTTrR
..TTTTTTTTTTTT..
..TBBBTTTNNNTT..
..TBWBTTTNNNTT..
..TBBBTTTNNYTT..
..TTTTTTTNNNTT..
..hhhhhhhNNNhh..
GGGGGGGGGGGGGGGG
................"""
SUN16 = """
.......OO.......
.......OO.......
..OO........OO..
..OO.yyyyyy.OO..
....yYYYYYYy....
...yYTTYYYYYy...
...yYTYYYYYYy...
OO.yYYYYYYYYy.OO
OO.yYYYYYYYYy.OO
...yYYYYYYYYy...
...yYYYYYYYYy...
....yYYYYYYy....
..OO.yyyyyy.OO..
..OO........OO..
.......OO.......
.......OO......."""
SUN9 = """
....O....
.O.....O.
...yyy...
..yTYYy..
O.yYYYy.O
..yYYYy..
...yyy...
.O.....O.
....O...."""
MOON16 = """
......yyyy......
....yyYYyy......
...yYYYy........
..yYYYy.........
..yYYy..........
.yYYYy.......Y..
.yYYYy......YYY.
.yYYYy.......Y..
.yYYYYy.........
.yYYYYy.........
..yYYYYy......y.
..yYYYYYyy..yyy.
...yYYYYYYyyYy..
....yYYYYYYYy...
.....yyyyyyy....
................"""
RAIN16 = """
................
................
.....RRRRRR.....
...RRRRRRRRRR...
..RRROOOOOORRR..
.RRROOOOOOOORRR.
.RROOYYYYYYOORR.
RROOYYYYYYYYOORR
RROYYYGGGGYYYORR
RROYYGGGGGGYYORR
ROOYGGBBBBGGYOOR
ROYYGBBBBBBGYYOR
WWWWGBB..BBGWWWW
WWWWWB....BWWWWW
wWWWw......wWWWw
................"""
BOLT16 = """
.......yyyyyy...
......yYYYYy....
.....yYYYYy.....
.....yYYYy......
....yYYYy.......
....yYYYy.......
...yYYYYyyyy....
...yYYYYYYYy....
...yyyyYYYy.....
......yYYy......
.....yYYy.......
.....yYy........
....yYy.........
....yy..........
....y...........
................"""
BOLT9 = """
....yyyy.
...yYYy..
..yYYy...
..yYYyyy.
.yYYYYy..
.yyyYy...
...yYy...
..yy.....
..y......"""
PICK16 = """
......cccccc....
....ccCCCCCCc...
.....ccccccNCc..
..........NnCCc.
.........NnNcCc.
........NnN.cCCc
.......NnN...cCc
......NnN....cCc
.....NnN.....cCc
....NnN......cCc
...NnN........c.
..NnN...........
.NnN............
NnN.............
nN..............
................"""
PICK9 = """
...cccc..
....cCCc.
.....nCCc
....nNcCc
...nN..Cc
..nN...cc
.nN....c.
nN.......
N........"""
SWORD16 = """
.............ccc
............cCCc
...........cCCcc
..........cCCcc.
.........cCCcc..
........cCCcc...
.......cCCcc....
.cc...cCCcc.....
.cCc.cCCcc......
..cCcCCcc.......
..ccCccc........
...ccCc.........
..nNccCc........
.nNn..ccc.......
cNn.............
cc.............."""
SWORD9 = """
.......cc
......cCc
.....cCc.
....cCc..
c..cCc...
cccCc....
.ccc.....
.Nccc....
cN......."""
EXCL16 = """
......RRRR......
.....RRRRRr.....
.....RWRRRr.....
.....RWRRRr.....
.....RWRRRr.....
.....RRRRRr.....
......RRRr......
......RRRr......
......RRRr......
.......Rr.......
................
......RRRr......
.....RWRRRr.....
.....RRRRRr.....
......rrrr......
................"""
EXCL9 = """
..RRR....
..RRR....
..RRR....
..RRR....
...R.....
.........
..RRR....
..RRR...."""
QUES16 = """
....RRRRRRR.....
...RRRRRRRRR....
..RRRRrrRRRRr...
..RRRr..rRRRr...
..rrr...RRRRr...
.......RRRRr....
......RRRRr.....
.....RRRRr......
.....RRRr.......
.....rrr........
................
.....RRRr.......
.....RRRRr......
.....RRRr.......
.....rrr........
................"""
QUES9 = """
.RRRRR...
RR...RR..
.....RR..
...RRR...
...RR....
.........
...RR....
...RR...."""
CHECK16 = """
.gggggggggggggg.
gGGGGGGGGGGGGGGg
gGGGGGGGGGGGGGGg
gGGGGGGGGGGGWWGg
gGGGGGGGGGGWWWGg
gGGGGGGGGGWWWGGg
gGGGGGGGGGWWGGGg
gGWWGGGGGWWWGGGg
gGWWWGGGWWWGGGGg
gGGWWWGGWWGGGGGg
gGGGWWWWWWGGGGGg
gGGGGWWWWGGGGGGg
gGGGGGWWGGGGGGGg
gGGGGGGGGGGGGGGg
gGGGGGGGGGGGGGGg
.gggggggggggggg."""
CHECK9 = """
gGGGGGGGg
GGGGGGGWG
GGGGGGWWG
GWGGGWWGG
GWWGWWGGG
GGWWWGGGG
GGGWGGGGG
gGGGGGGGg"""
CROSS16 = """
................
.RRR........RRR.
.RRRR......RRRR.
.RRRRR....RRRRR.
..RRRRR..RRRRR..
...RRRRRRRRRR...
....RRRRRRRR....
.....RRRRRR.....
.....RRRRRR.....
....RRRRRRRR....
...RRRRRRRRRR...
..RRRRR..RRRRR..
.rRRRR....RRRRr.
.rRRR......RRRr.
.rrr........rrr.
................"""
CROSS9 = """
RR....RR.
RRR..RRR.
.RRRRRR..
..RRRR...
..RRRR...
.RRRRRR..
RRR..RRR.
rr....rr."""
PEAR16 = """
.........n......
........nn.GG...
.......nn.GGg...
......yyyy......
.....yYYYYy.....
.....YTYYYy.....
.....YTYYYy.....
....yYYYYYYy....
...yYYYYYYYYy...
..yYTYYYYYYYYy..
..yYTYYYYYYYYy..
..yYYYYYYYYYYy..
..yYYYYYYYYYYy..
...yYYYYYYYYy...
....yyYYYYyy....
......yyyy......"""

PARTY9 = """
..R..B..Y
.....V...
..yy..V..
..yYy...R
.yYOYy...
.yOYYOy.B
yYYOYy...
yYyy...G.
yy......."""

def shrink(rows):
    """Для предметов без своей мелкой версии: 16 → 9 по самому частому цвету клетки (без полутонов)."""
    big = art(new(16), rows); out = new(9)
    for y in range(9):
        for x in range(9):
            cnt = {}
            x0, x1, y0, y1 = x * 16 / 9, (x + 1) * 16 / 9, y * 16 / 9, (y + 1) * 16 / 9
            for yy in range(int(y0), min(16, int(y1 - 1e-6) + 1)):
                for xx in range(int(x0), min(16, int(x1 - 1e-6) + 1)):
                    a = (min(x1, xx + 1) - max(x0, xx)) * (min(y1, yy + 1) - max(y0, yy))
                    c = big.getpixel((xx, yy)); cnt[c] = cnt.get(c, 0) + a
            solid = {c: a for c, a in cnt.items() if c[3]}
            if sum(solid.values()) >= sum(cnt.values()) * .5: out.putpixel((x, y), max(solid, key=solid.get))
    return out
def auto(rows): return lambda n: art(new(16), rows) if n == 16 else shrink(rows)

def over(base, ex16, ex9):
    def f(n):
        im = base(n)
        for (x, y, rows) in (ex16 if n == 16 else ex9): art(im, rows, x, y)
        return im
    return f

TEAR16 = [(3, 8, [".B", "BB", "BB", "BB"])]
FACES, HANDS, HEARTS, NATURE, THINGS = range(5)
# (код, имя, категория, рисунок). Первые шесть — старые реакции, их номера уже лежат в мирах.
LIST = [
    ("2764", "heart", HEARTS, heart("R", "r")),
    ("1F44D", "thumbs_up", HANDS, pic(THUMB16, THUMB9)),
    ("1F602", "joy", FACES, face("happy", "open", [(0, 7, [".B", "BB", "BB"]), (14, 7, ["B.", "BB", "BB"])], [(0, 4, ["B", "B"]), (8, 4, ["B", "B"])])),
    ("1F525", "fire", THINGS, pic(FIRE16, FIRE9)),
    ("1F48E", "gem", THINGS, pic(GEM16, GEM9)),
    ("E000", "creeper", NATURE, pic(CREEP16, CREEP9)),
    ("1F600", "grinning", FACES, face("dot", "open")),
    ("1F604", "smile", FACES, face("happy", "open")),
    ("1F601", "grin", FACES, face("happy", "teeth")),
    ("1F605", "sweat_smile", FACES, face("happy", "open", [(12, 1, [".B", "BB", "BB"])], [(7, 0, [".B", "BB"])])),
    ("1F923", "rofl", FACES, lambda n: face("squint", "open", [(0, 7, [".B", "BB", "BB"]), (14, 7, ["B.", "BB", "BB"])], [(0, 4, ["B", "B"]), (8, 4, ["B", "B"])])(n)),
    ("1F642", "slight_smile", FACES, face("dot", "smile")),
    ("1F609", "wink", FACES, face("wink", "smile")),
    ("1F60A", "blush", FACES, face("happy", "smile", BLUSH16, BLUSH9)),
    ("1F60D", "heart_eyes", FACES, face("heart", "open")),
    ("1F970", "in_love", FACES, face("happy", "smile", BLUSH16 + [(0, 0, ["R.R", "RRR", ".R."]), (13, 1, ["R.R", "RRR", ".R."]), (12, 12, ["R.R", "RRR", ".R."])],
                                 [(0, 0, ["RR", "R."]), (7, 0, ["RR", ".R"]), (7, 7, [".R", "RR"])])),
    ("1F618", "kiss", FACES, face("wink", "kiss", [(10, 10, ["R.R", "RRR", ".R."])], [])),
    ("1F929", "star_struck", FACES, face("star", "open")),
    ("1F60B", "yum", FACES, face("happy", "yum")),
    ("1F61C", "tongue_wink", FACES, face("wink", "tongue")),
    ("1F92A", "zany", FACES, face("crazy", "tongue")),
    ("1F60E", "cool", FACES, face("line", "smile", [(1, 4, ["KKKKKKKKKKKKKK", ".KKWKKKKKWKKK.", ".KKKKK..KKKKK.", "..KKK....KKK.."])], [(0, 2, ["KKKKKKKKK", ".KWK.KWK."])])),
    ("1F913", "nerd", FACES, face("dot", "smile", [(2, 3, [".KKKK..KKKK.", "K....KK....K", "K....KK....K", "K....KK....K", ".KKKK..KKKK."]), (4, 5, ["kk....kk", "kk....kk"]), (7, 11, ["WW"])],
                              [(0, 2, ["KKKK.KKKK", "KWkKKKkWK", "KKKK.KKKK"])])),
    ("1F973", "party_face", FACES, face("happy", "smile", [(5, 0, ["...V..", "..VVV.", ".VYVYV"]), (1, 1, ["B"]), (13, 2, ["R"]), (14, 5, ["G"]), (9, 11, ["OYOYOY"])], [(3, 0, [".V.", "VYV"]), (0, 1, ["B"]), (8, 1, ["R"]), (6, 6, ["OYO"])])),
    ("1F914", "thinking", FACES, face("brow", "flat", [(2, 11, ["hhhhhh.", "hHHHHHh", "hHHHhh.", ".hhhh.."])], [(0, 6, ["hhhh", "HHHh", "hhh."])])),
    ("1F928", "eyebrow", FACES, face("brow", "flat")),
    ("1F610", "neutral", FACES, face("dot", "flat")),
    ("1F611", "expressionless", FACES, face("line", "flat")),
    ("1F636", "no_mouth", FACES, face("dot", "none")),
    ("1F644", "eye_roll", FACES, face("up", "flat")),
    ("1F60F", "smirk", FACES, face("side", "smirk")),
    ("1F62C", "grimace", FACES, face("dot", "teeth")),
    ("1F60C", "relieved", FACES, face("shut", "smile")),
    ("1F634", "sleeping", FACES, face("shut", "o", [(10, 0, ["bbbb", "..b.", ".b..", "bbbb"]), (14, 5, ["bb"])], [(5, 0, ["bbb", ".b.", "bbb"])])),
    ("1F62E", "wow", FACES, face("dot", "o")),
    ("1F632", "astonished", FACES, face("wide", "wail")),
    ("1F631", "scream", FACES, face("wide", "wail", [(0, 8, ["hh", "hH", "hH", "hH", ".h"]), (14, 8, ["hh", "Hh", "Hh", "Hh", "h."])], [(0, 5, ["h", "h", "h"]), (8, 5, ["h", "h", "h"])], ((150, 200, 255), (255, 196, 60), (200, 120, 30)))),
    ("1F633", "flushed", FACES, face("wide", "oo", [(1, 8, ["ppp"]), (12, 8, ["ppp"])], BLUSH9)),
    ("1F97A", "pleading", FACES, face("puppy", "frown", BLUSH16, [])),
    ("1F622", "cry", FACES, face("sad", "frown", TEAR16, [(1, 5, ["B", "B"])])),
    ("1F62D", "sob", FACES, face("shut", "wail", [(3, 7, ["BB", "BB", "BB", "BB", "BB", "BB", ".B"]), (11, 7, ["BB", "BB", "BB", "BB", "BB", "BB", "B."])], [(1, 4, ["B", "B", "B"]), (7, 4, ["B", "B", "B"])])),
    ("1F614", "pensive", FACES, face("shut", "flat")),
    ("1F61E", "sad", FACES, face("sad", "frown")),
    ("1F624", "huff", FACES, face("angry", "frown", [(0, 11, ["wWW", "WWW", ".Ww"]), (13, 11, ["WWw", "WWW", "wW."])], [(0, 7, ["WW"]), (7, 7, ["WW"])])),
    ("1F621", "rage", FACES, face("angry", "frown", None, None, RED_C)),
    ("1F92C", "swear", FACES, face("angry", "none", [(3, 9, ["KKKKKKKKKK", "KWKRKYKWKK", "KKWKRKYKWK", "KKKKKKKKKK"])], [(1, 5, ["KKKKKKK", "KWKYKWK"])], RED_C)),
    ("1F92F", "mind_blown", FACES, face("wide", "o", [(2, 0, ["..OYYYYYYO..", ".OYRYOOYRYO.", "OYYROOOORYYO", "..OYROORYO.."])], [(1, 0, ["OYYOYYO", ".YRORY."])])),
    ("1F976", "cold", FACES, face("dot", "teeth", [(2, 13, ["L.L..L..L..L", "L....L..L..."])], [], ICE_C)),
    ("1F975", "hot", FACES, face("shut", "tongue", [(1, 2, ["B", "B"]), (13, 2, ["B", "B"])], [(7, 1, ["B"])], RED_C)),
    ("1F922", "sick", FACES, face("sad", "wave", None, None, GRN_C)),
    ("1F92E", "vomit", FACES, face("squint", "none", [(5, 9, ["kkkkkk", "GGGGGG", "GGgGGG", "GGGGgG", "GgGGGG", "GGGGGG", ".GGGG."])], [(3, 5, ["kkk", "GGG", "GgG", "GGG"])])),
    ("1F637", "mask", FACES, face("dot", "none", [(0, 8, ["w..........w....", ".wLLLLLLLLLLLLw.", "..LwwwwwwwwwwL..", "..LLLLLLLLLLLL..", "...LwwwwwwwwL...", "....LLLLLLLL...."])], [(1, 5, ["LLLLLLL", "LwwwwwL", ".LLLLL."])])),
    ("1F607", "angel", FACES, face("happy", "smile", [(3, 0, [".CCCCCCCC.", "CWWWWWWWWC", ".CCCCCCCC."])], [(1, 0, ["CWWWWWC"])])),
    ("1F608", "devil", FACES, face("angry", "smile", [(0, 0, ["v..........v....", "vv", "vV"]), (14, 0, [".v", "vv", "Vv"]), (11, 0, ["."])], [(0, 0, ["v", "V"]), (8, 0, ["v", "V"])], VIO_C)),
    ("1F921", "clown", FACES, face("dot", "smile", [(0, 3, [".R", "RR", "RR", "RR"]), (14, 3, ["R.", "RR", "RR", "RR"]), (7, 7, ["RR", "RR"]), (3, 10, ["RR......RR", ".RRRRRRRR.", "..RRRRRR.."])],
                              [(0, 2, ["R", "R"]), (8, 2, ["R", "R"]), (4, 4, ["R"]), (2, 6, ["RRRRR"])], ((255, 255, 255), (222, 226, 238), (150, 156, 176)))),
    ("1F920", "cowboy", FACES, face("dot", "open", [(0, 0, ["....NNNN.NNN....", "...NNNNNNNNNN...", "...nnnnnnnnnn...", "NNNNNNNNNNNNNNNN"])], [(0, 0, ["..NNNNN..", "NNNNNNNNN"])])),
    ("1F480", "skull", FACES, auto(SKULL16)),
    ("1F47B", "ghost", FACES, auto(GHOST16)),
    ("1F47D", "alien", FACES, auto(ALIEN16)),
    ("1F916", "robot", FACES, auto(ROBOT16)),
    ("1F4A9", "poop", FACES, auto(POOP16)),
    ("1F44E", "thumbs_down", HANDS, flip(pic(THUMB16, THUMB9))),
    ("1F44B", "wave", HANDS, pic(WAVE16, WAVE9)),
    ("1F44C", "ok_hand", HANDS, pic(OK16, OK9)),
    ("270C", "peace", HANDS, pic(PEACE16, PEACE9)),
    ("1F44F", "clap", HANDS, auto(CLAP16)),
    ("1F64F", "pray", HANDS, auto(PRAY16)),
    ("1F4AA", "muscle", HANDS, auto(MUSCLE16)),
    ("1F440", "eyes", HANDS, pic(EYES16, EYES9)),
    ("1F9E1", "orange_heart", HEARTS, heart("O", "o")),
    ("1F49B", "yellow_heart", HEARTS, heart("Y", "y")),
    ("1F49A", "green_heart", HEARTS, heart("G", "g")),
    ("1F499", "blue_heart", HEARTS, heart("B", "b")),
    ("1F49C", "purple_heart", HEARTS, heart("V", "v")),
    ("1F5A4", "black_heart", HEARTS, heart("D", "K", "s")),
    ("1F90D", "white_heart", HEARTS, heart("W", "S")),
    ("1F494", "broken_heart", HEARTS, pic(BROKEN16, BROKEN9)),
    ("1F4AF", "hundred", HEARTS, pic(HUNDRED16, HUNDRED9)),
    ("2757", "exclamation", HEARTS, pic(EXCL16, EXCL9)),
    ("2753", "question", HEARTS, pic(QUES16, QUES9)),
    ("2705", "check", HEARTS, pic(CHECK16, CHECK9)),
    ("274C", "cross", HEARTS, pic(CROSS16, CROSS9)),
    ("1F431", "cat", NATURE, pic(CAT16, CAT9)),
    ("1F436", "dog", NATURE, pic(DOG16, DOG9)),
    ("1F437", "pig", NATURE, auto(PIG16)),
    ("1F438", "frog", NATURE, auto(FROG16)),
    ("2600", "sun", NATURE, pic(SUN16, SUN9)),
    ("1F319", "moon", NATURE, auto(MOON16)),
    ("1F308", "rainbow", NATURE, auto(RAIN16)),
    ("26A1", "bolt", NATURE, pic(BOLT16, BOLT9)),
    ("2B50", "star", NATURE, pic(STAR16, STAR9)),
    ("2728", "sparkles", NATURE, pic(SPARK16, SPARK9)),
    ("1F389", "party", THINGS, pic(PARTY16, PARTY9)),
    ("1F381", "gift", THINGS, auto(GIFT16)),
    ("1F382", "cake", THINGS, auto(CAKE16)),
    ("1F355", "pizza", THINGS, auto(PIZZA16)),
    ("1F34E", "apple", THINGS, auto(APPLE16)),
    ("1F350", "pear", THINGS, auto(PEAR16)),
    ("2615", "coffee", THINGS, auto(COFFEE16)),
    ("1F3AE", "game", THINGS, pic(GAME16, GAME9)),
    ("26BD", "football", THINGS, auto(BALL16)),
    ("1F3E0", "house", THINGS, auto(HOUSE16)),
    ("26CF", "pickaxe", THINGS, pic(PICK16, PICK9)),
    ("1F5E1", "sword", THINGS, pic(SWORD16, SWORD9)),
]
assert len({e[0] for e in LIST}) == len(LIST)

def main():
    rows = -(-len(LIST) // COLS)
    big = Image.new("RGBA", (COLS * 16, rows * 16), (0, 0, 0, 0)); small = Image.new("RGBA", (COLS * 9, rows * 9), (0, 0, 0, 0))
    for i, (code, name, cat, f) in enumerate(LIST):
        a, b = f(16), f(9)
        assert a.getbbox() and b.getbbox(), name
        big.paste(a, (i % COLS * 16, i // COLS * 16))
        bb = b.getbbox()                              # в тексте — вплотную к левому краю, по высоте по центру строки
        small.paste(b.crop(bb), (i % COLS * 9, i // COLS * 9 + (9 - (bb[3] - bb[1])) // 2))
    os.makedirs(f"{ASSETS}/textures/font", exist_ok=True); os.makedirs(f"{ASSETS}/font", exist_ok=True)
    big.save(f"{ASSETS}/textures/gui/os/emoji.png"); small.save(f"{ASSETS}/textures/font/emoji.png")
    chars = [[chr(int(e[0], 16)) for e in LIST[r * COLS:(r + 1) * COLS]] for r in range(rows)]
    chars = ["".join(r + ["\0"] * (COLS - len(r))) for r in chars]
    json.dump({"providers": [{"type": "bitmap", "file": "retrotech:font/emoji.png", "height": 9, "ascent": 8, "chars": chars}]},
              open(f"{ASSETS}/font/emoji.json", "w"), indent=2)
    d = f"{ROOT}/src/main/java/com/retrotech/chat"
    with open(f"{d}/EmojiList.java", "w", encoding="utf-8") as f:
        f.write("// GENERATED by tools/gen_emoji.py — do not edit by hand.\npackage com.retrotech.chat;\n\n")
        f.write("/** Эмодзи по порядку номеров (номер = реакция и клетка в emoji.png): код Unicode и раздел панели. */\nfinal class EmojiList {\n")
        f.write(f"    static final int COLS = {COLS}, ROWS = {rows};\n")
        for nm, k in (("CODES", 0), ("CATS", 2)):
            vals = [("0x" + e[0]) if k == 0 else str(e[2]) for e in LIST]
            f.write(f"    static final int[] {nm} = {{\n")
            for i in range(0, len(vals), 12): f.write("            " + ", ".join(vals[i:i + 12]) + ",\n")
            f.write("    };\n")
        f.write("\n    private EmojiList() {}\n}\n")
    print(len(LIST), "emoji")

if __name__ == "__main__": main()
