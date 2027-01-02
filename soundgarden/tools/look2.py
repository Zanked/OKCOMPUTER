import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from stage_models import *
from PIL import Image
OUT = "/home/claude/preview/"
def shot(f, *k, size=(560, 460), eye=(18, 24, 34), look=(0, 5, 0), fov=34, at=128, ground=2, **kw):
    a = Atlas(at); m = f(a, *k, **kw); print(f.__name__, k, m.count(), "граней; дыры:", m.check() or "нет"); return render([m], size, eye, look, fov, ground=ground)
r1 = [shot(synth, "cherry", size=(840, 460), eye=(10, 34, 42), look=(0, 10, 0)), shot(synth, "mint", size=(840, 460), eye=(-16, 24, -42), look=(0, 9, 0))]
r2 = [shot(pedal, k, True, size=(560, 380), eye=(9, 16, 18), look=(0, 1, 0), fov=36) for k in ("echo", "wah", "octave")]
def spot(a, on):
    m = spot_base(a)
    for p, t in ((spot_yoke(a), None), (spot_head(a), 1), (spot_lens(a, on), 1)):
        with m.at(0, 8 if t else 0, 0, rx=-20 if t else 0):
            for n, fs in p.parts:
                m.solid(n)
                for pts, uv in fs: m.quad(pts, uv)
    return m
r3 = [shot(spot, True, size=(420, 460), eye=(16, 14, 30)), shot(fogger, size=(420, 460), eye=(18, 18, 28), look=(0, 3, 0)), shot(sparker, size=(420, 460), eye=(14, 18, 22), look=(0, 3, 0)), shot(truss, size=(420, 460), eye=(26, 22, 34), look=(0, 8, 0))]
r4 = [shot(studio, size=(1000, 460), eye=(6, 24, 20), look=(0, 2, 0)), shot(phone, size=(680, 460), eye=(3, 4, 8), look=(0, 1.3, 0), ground=None)]
Image.fromarray(np.vstack([np.hstack(r) for r in (r1, r2, r3, r4)])).save(OUT + "stage.png")
