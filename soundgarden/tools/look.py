import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from models import *
from PIL import Image
what = sys.argv[1:] or ["guitars", "kit", "amp"]
def info(n, m): print(n, m.count(), "граней; дыры:", m.check() or "нет")
OUT = "/home/claude/preview/"
if "guitars" in what:
    ims = []
    for f, c in ((comet, "cherry"), (comet, "mint"), (comet, "honey"), (arrow, "graphite"), (arrow, "sakura"), (whale, "sky"), (whale, "walnut")):
        a = Atlas(128); m = f(a, c); info(f.__name__ + " " + c, m)
        ims.append(render([m], (300, 760), (17, 14, 62), (0, 12.5, 0), 44))
    Image.fromarray(np.hstack(ims)).save(OUT + "guitars.png")
    a = Atlas(128); m = comet(a, "cherry"); Image.fromarray(render([m], (900, 700), (12, -4, 24), (0, 0, 0), 44)).save(OUT + "guitar_close.png")
if "kit" in what:
    a = Atlas(512); m = kit_base(a, "cherry"); info("kit", m); ms = [m]; b = Atlas(128)
    for w, (x, y, z), rx, rz in (("hat", KIT["hat"], 0, 0), ("crash", (-7.0, 23.0, -10.8), 14, 8), ("ride", (8.8, 20.6, -10.2), 14, -10), ("beater", (0, 4.75, -4.4), -8, 0)):
        p = kit_part(b, w); info(w, p)
        q = Mesh(b); q.parts = p.parts
        mm = Mesh(b)
        with mm.at(x, y + .35, z, rx=rx, rz=rz):
            for n, fs in p.parts:
                mm.solid(n)
                for pts, uv in fs: mm.quad(pts, uv)
        ms.append(mm)
    Image.fromarray(render(ms, (1100, 760), (22, 26, -46), (0, 9, -3), 38, ground=3)).save(OUT + "kit_front.png")
    Image.fromarray(render(ms, (1100, 760), (-20, 34, 34), (0, 9, -4), 42, ground=3)).save(OUT + "kit_back.png")
if "amp" in what:
    ms = []
    for i, (c, on) in enumerate((("cream", True), ("graphite", False))):
        a = Atlas(128); m = amp(a, c, on); info("amp " + c, m)
        ms.append(render([m], (640, 560), (20, 22, 38), (0, 7, 0), 32, ground=2))
    a = Atlas(128); r = rack(a); info("rack", r); ms.append(render([r], (440, 560), (20, 20, 38), (0, 7, 0), 32, ground=2))
    a = Atlas(64); r = sticks(a); info("sticks", r); ms.append(render([r], (300, 560), (6, 6, 38), (0, 0, 0), 26))
    Image.fromarray(np.hstack(ms)).save(OUT + "amp.png")

if "mic" in what:
    a = Atlas(64); m = microphone(a); info("mic", m)
    Image.fromarray(render([m], (420, 620), (9, 9, 13), (0, 4.7, 0), 40)).save(OUT + "mic.png")
