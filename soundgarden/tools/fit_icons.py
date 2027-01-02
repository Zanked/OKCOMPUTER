"""Вписывает все предметы в ячейку инвентаря: считает, куда попадёт каждая вершина, и подправляет масштаб и сдвиг окна."""
import glob, json, math, os
import numpy as np

HOME = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src")
ROOTS = [HOME + "/main/resources/assets/soundgarden/", HOME + "/orchestra/resources/assets/soundgarden/"]
EDGE, FULL = 0.5, 15.0                                         # поле до края ячейки и самый большой размер, пиксели


def find(path):
    return next((r + path for r in ROOTS if os.path.exists(r + path)), None)


def verts(obj):
    return np.array([[float(v) for v in l.split()[1:4]] for l in open(find(obj)) if l.startswith("v ")])


def turn(r):
    a, b, c = (math.radians(v) for v in r)
    X = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
    Y = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
    Z = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
    return X @ Y @ Z


def box(v, g):
    s = np.array(g.get("scale", [1, 1, 1]), float)
    p = ((v - .5) * s) @ turn(g.get("rotation", [0, 0, 0])).T * 16 + np.array(g.get("translation", [0, 0, 0]), float)
    return p[:, :2].min(0), p[:, :2].max(0)


def fit(write=True):
    rows = []
    for r in ROOTS:
        for f in sorted(glob.glob(r + "models/item/*.json") + glob.glob(r + "models/block/*.json")):
            m = json.load(open(f))
            g = m.get("display", {}).get("gui")
            if not g or "model" not in m:
                continue
            v = verts(m["model"].replace("soundgarden:", ""))
            lo, hi = box(v, g)
            big = max(hi - lo)
            out = max(-8 + EDGE - lo.min(), hi.max() - 8 + EDGE)
            if out <= 0.01:
                continue
            k = min(1, FULL / big)
            g["scale"] = [round(q * k, 4) for q in g["scale"]]
            lo, hi = box(v, g)
            g["translation"] = [round(t - c, 3) for t, c in zip(g.get("translation", [0, 0, 0])[:2], (lo + hi) / 2)] + list(g.get("translation", [0, 0, 0]))[2:]
            rows.append((os.path.basename(f)[:-5], round(float(out - EDGE), 2), round(k, 2)))
            if write:
                json.dump(m, open(f, "w"), indent=1, ensure_ascii=False)
    return rows


if __name__ == "__main__":
    for n, o, k in fit():
        print("%-26s %s" % (n, "вылезал на %.1f пикс., масштаб x%.2f" % (o, k) if o > 0 else "стоял впритык"))
