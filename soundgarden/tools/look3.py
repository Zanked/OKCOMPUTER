import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from orch_models import *
from PIL import Image
OUT = "/home/claude/preview/"
def shot(f, *k, size=(420, 420), eye=(14, 6, 34), look=(0, 2, 0), fov=34, at=128, ground=None, **kw):
    a = Atlas(at); m = f(a, *k, **kw); print(f.__name__, k, m.count(), "граней; дыры:", m.check() or "нет"); return render([m], size, eye, look, fov, ground=ground)
if __name__ == "__main__":
    r1 = [shot(fiddle, "honey", "walnut", look=(0, 6, 0), eye=(14, 10, 40)), shot(fiddle, "cherry", "rosewood", 2.0, 8.0, False, look=(0, 2, 0), eye=(20, 6, 48)), shot(bow, look=(0, 9, 0), eye=(20, 12, 34)), shot(flute, look=(0, -8, 0), eye=(14, -4, 34)), shot(reed, "oboe", look=(0, -9, 0), eye=(14, -4, 34)), shot(reed, "clarinet", look=(0, -10, 0), eye=(14, -4, 34))]
    r2 = [shot(bassoon, look=(0, -5, 0), eye=(16, 4, 44)), shot(sax, look=(0, -8, -4), eye=(28, 2, -30)), shot(trumpet, look=(0, 0, 8), eye=(28, 12, 24)), shot(horn, look=(2, -4, 5), eye=(-16, 2, 32)), shot(tuba, look=(0, -5, 4), eye=(14, 6, -36)), shot(rose, look=(0, 2, 0), eye=(8, 10, 18))]
    def trb(a):
        m = trombone(a, "body"); p = trombone(a, "slide")
        for n, fs in p.parts:
            m.solid(n)
            for q, uv in fs: m.quad(q, uv)
        return m
    r3 = [shot(trb, look=(0, 0, 6), eye=(34, 14, 24)), shot(baton, look=(0, 5, 0), eye=(8, 8, 20)), shot(mallet, look=(0, 5, 0), eye=(8, 8, 20)), shot(podium, True, look=(0, 9, 0), eye=(14, 24, 32), ground=2), shot(timpani, look=(0, 6, 0), eye=(14, 34, 40), ground=2), shot(percussion, look=(0, 9, 0), eye=(14, 28, 44), ground=2)]
    r4 = [shot(grand, size=(840, 620), look=(0, 9, 0), eye=(30, 34, 50), at=256, ground=2), shot(upright, size=(840, 620), look=(0, 10, 2), eye=(24, 26, 50), at=256, ground=2), shot(harp, size=(840, 620), look=(0, 13, 0), eye=(44, 24, 28), ground=2)]
    Image.fromarray(np.vstack([np.hstack(r1), np.hstack(r2), np.hstack(r3)])).save(OUT + "orch1.png")
    Image.fromarray(np.hstack(r4)).save(OUT + "orch2.png")
