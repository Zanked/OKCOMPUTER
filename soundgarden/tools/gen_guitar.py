#!/usr/bin/env python3
"""Гитары «Группы»: живые струны (Karoryfer, CC0) -> слепок лампового усилителя -> снятая микрофоном колонка -> .ogg

  SOUNDGARDEN_SRC — записи струн (см. gen_sound.py)
  SOUNDGARDEN_NAM — слепки усилителей: github.com/pelennor2170/NAM_models (GPL-3.0; в мод идёт только готовый звук)
  SOUNDGARDEN_IR  — колонки: Jesterdyne, freesound.org/people/jesterdyne/packs/6385 (CC BY 4.0)
  takes.txt  — ноты соло: java -cp <классы мода> tools/Dump.java > takes.txt

  gen_guitar.py takes.txt [звук ...]
"""
import json, os, sys, zlib
import numpy as np
from concurrent.futures import ProcessPoolExecutor
from scipy.signal import butter, fftconvolve, resample_poly, sosfilt

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sound as g

FS = 48000
NAM = os.environ.get("SOUNDGARDEN_NAM", "/home/claude/ext/nam")
IR = os.environ.get("SOUNDGARDEN_IR", "/home/claude/ext/rustortion/impulse_responses/Jesterdyne")
CABS = {"jensen": "Jensen/sm57-center.wav", "engl": "Engl/sm57-center-01.wav", "engl2": "Engl/e606-center-02.wav", "celestion": "Hughes & Kettner/sm57-center.wav", "air": "Hughes & Kettner/c414-center.wav"}

# звук: усилитель и колонки для ритма, для соло; full — полные аккорды; eq — полосы (частота, добротность, дБ); room, echo — воздух и эхо соло
RIGS = {
    "clean": dict(rhythm=("Tim R Fender TwinVerb Norm Bright", {"jensen": .8, "air": .5}, .55), full=True, eq=[(300, .7, 5), (900, .7, 2), (4600, .6, -9)], room=.14, echo=.12, squash=.12),
    "blues": dict(rhythm=("Sascha S DirtyShirleyMini_crunch_G6", {"jensen": .8, "celestion": .4}, .45), full=True, eq=[(330, .7, 4), (850, .7, 2.5), (4600, .6, -8)], room=.10, echo=.10, squash=.15),
    "alt": dict(rhythm=("Mikhail K SovtekMIG50 + DOD FX56B", {"engl2": .7, "jensen": .5}, .40), full=False, eq=[(170, .8, 4), (420, .8, 5), (3600, .7, -3)], low=170, room=.10, echo=.16, squash=.15),
    "hard": dict(rhythm=("Tim R JCM2000 L2 G6", {"jensen": .8, "engl": .4}, .45), lead=("Tim R JCM2000 L2 G8 805'd", {"jensen": .8, "engl": .35}, .42), full=False, eq=[(210, .8, -4), (1700, .8, 3)], room=.07, echo=.18, squash=.2),
    "punk": dict(rhythm=("Tim R 5152 Crunch No Boost", {"celestion": .7, "jensen": .5}, .50), full=False, eq=[(350, .7, 5), (1100, .7, 2), (4700, .6, -7)], room=.05, echo=.06, squash=.2),
    "post": dict(rhythm=("Phillipe P JVM-OD1-GR-NoDrive-ESR0,015", {"engl": .7, "air": .5}, .50), full=True, eq=[(330, .7, 7), (850, .8, 4), (4400, .5, -10)], room=.15, echo=.20, squash=.15),
    "metal": dict(rhythm=("Helga B 5150 BlockLetter - Boosted", {"engl": .7, "jensen": .5}, .45), lead=("Tim R JCM2000 L2 G8 805'd", {"jensen": .8, "engl": .35}, .42), full=False, eq=[(110, .9, 2), (420, .8, -3), (2800, .9, 1.5)], room=.04, echo=.20, squash=.2),
}


def band(x, f, kind, n=2): return sosfilt(butter(n, f, kind, fs=FS, output="sos"), x)
def rms(x): return np.sqrt((x ** 2).mean() + 1e-15)


def eq(x, bands):
    was, g.SR = g.SR, FS
    try:
        return g.eq(x, *bands)
    finally:
        g.SR = was


def env(x, ms):
    was, g.SR = g.SR, FS
    try:
        return g.env(x, ms)
    finally:
        g.SR = was


# ---------------------------------------------------------------- усилитель и колонка
NETS = {}


def nam(name, x):
    """Нейронный слепок настоящего усилителя (Neural Amp Modeler, WaveNet)."""
    if name not in NETS:
        NETS[name] = json.load(open(f"{NAM}/{name}.nam"))
    d, p = NETS[name], 0
    w = np.array(d["weights"], np.float32)

    def take(*s):
        nonlocal p
        n = int(np.prod(s))
        p += n
        return w[p - n:p].reshape(s)

    x = np.pad(x.astype(np.float32), (8192, 0))
    cond, h, head = x[None], x[None], None
    for l in d["config"]["layers"]:
        c, k, o, gate = l["channels"], l["kernel_size"], l["head_size"], l["gated"]
        n = c * 2 if gate else c
        h = take(c, l["input_size"]) @ h
        acc = np.zeros((c, h.shape[1]), np.float32) if head is None else head
        for dil in l["dilations"]:
            conv, bias, mix, one, ob = take(n, c, k), take(n), take(n, 1), take(c, c), take(c)
            z = mix @ cond + bias[:, None]
            for i in range(k):
                s = (k - 1 - i) * dil
                z += conv[:, :, i] @ (np.pad(h, ((0, 0), (s, 0)))[:, :h.shape[1]] if s else h)
            z = np.tanh(z[:c]) / (1 + np.exp(-z[c:])) if gate else np.tanh(z)
            acc = acc + z
            h = h + one @ z + ob[:, None]
        head = take(o, c) @ acc
        if l["head_bias"]:
            head = head + take(o)[:, None]
    scale = take(1)[0]
    assert p == len(w)
    return (head[0] * scale).astype(np.float64)[8192:]


IRS = {}


def cab(x, mix):
    out = 0
    for n, v in mix.items():
        if n not in IRS:
            y = g.load(f"{IR}/{CABS[n]}", FS)
            y = y[max(0, int(np.argmax(np.abs(y) > .05 * np.abs(y).max())) - 4):][:int(.12 * FS)].copy()
            y[-1500:] *= np.linspace(1, 0, min(1500, len(y)))
            IRS[n] = y / np.sqrt((y ** 2).sum())
        out = out + v * fftconvolve(x, IRS[n])[:len(x)]
    return out


ROOM = None


def room(x, wet):
    global ROOM
    if ROOM is None:
        r = np.random.default_rng(5).standard_normal(int(.7 * FS)) * np.exp(-np.arange(int(.7 * FS)) / (.10 * FS))
        r[:int(.011 * FS)] = 0
        r = band(band(r, 260, "high"), 4300, "low")
        ROOM = r / np.sqrt((r ** 2).sum())
    return x + wet * fftconvolve(x, ROOM)[:len(x)]


def amp(rig, x, lead=False, air=True):
    r = RIGS[rig]
    name, cabs, gain = r.get("lead", r["rhythm"]) if lead else r["rhythm"]
    y = cab(nam(name, x * gain), cabs)
    y = band(y - y.mean(), r.get("low", 95) if lead else 78, "high")
    y = band(eq(y, r["eq"] if not (lead and "lead" in r) else []), 9000, "low")
    return room(y, r["room"]) if air else y


def weigh(x):
    """Громкость, как её слышит ухо (K-взвешивание, на глаз)."""
    return band(x, 90, "high", 1) + .6 * band(x, 1500, "high", 1)


def level(x, want=.17, ms=350, top=.93):
    n = min(len(x), int(ms / 1000 * FS))
    x = x * want / rms(weigh(x[:n]))
    m = np.abs(x).max()
    return x if m < top else np.tanh(x / m * 1.25) / np.tanh(1.25) * top


def fade(x, sec, tail):
    n = int(sec * FS)
    x = np.pad(x, (0, max(0, n - len(x))))[:n].copy()
    t = int(min(tail, sec * .8) * FS)
    x[-t:] *= np.cos(np.linspace(0, np.pi / 2, t)) ** 1.5
    return x


def write(path, x, sr=24000, q=3):
    was, g.SR = g.SR, FS
    try:
        g.write(path, x, sr, q)
    finally:
        g.SR = was


# ---------------------------------------------------------------- струна
DI = {}


def string(m, kind="ord", rr=1):
    k = (m, kind, rr)
    if k not in DI:
        x = resample_poly(g.string(m, kind, rr), 160, 147)
        DI[k] = x / np.abs(x[:FS // 3]).max()
    return DI[k]


def sustain(x, k, top=14):
    e = env(x, 18) + 1e-3
    return x * np.minimum((e.max() / e) ** k, top)


def warp(x, semi, start=0):
    """Одна запись струны, а высоту ведёт кривая: подтяжка, вибрато, слайд, рычаг."""
    p = np.minimum(start + np.concatenate([[0], np.cumsum(2 ** (semi[:-1] / 12))]), len(x) - 2)
    i = p.astype(int)
    return x[i] + (x[i + 1] - x[i]) * (p - i)


def palm(m, rr=1):
    """Струна под ребром ладони."""
    x = string(m, "stac")[:int(.26 * FS)]
    if rr == 2:
        x = warp(x, np.full(len(x) - 200, -.04), 40)
    t = np.arange(len(x)) / FS
    x = band(x, 1500 if rr == 1 else 1350, "low") * np.exp(-t / .075) + .13 * x * np.exp(-t / .010)
    return x / np.abs(x).max()


def strum(notes, step, sec, rr, up=False, get=None):
    out = np.zeros(int(sec * FS) + FS)
    for i, m in enumerate(reversed(notes) if up else notes):
        x, at = (get or string)(m, *(() if get else ("ord", rr if m <= 84 else 1))), int(i * step * FS)
        x = x[:len(out) - at]
        out[at:at + len(x)] += x * (.9 if up else 1) * (1 - .05 * i)
    return out / 1.9


def pinch(m, sec):
    """Визжащий флажолет: основной тон почти убран, верхние обертоны заводятся и дрожат."""
    f0, x = 440 * 2 ** ((m - 69) / 12), string(m)[:int((sec + .3) * FS)]
    y = .2 * band(x, f0 * 2.5, "high", 4)
    for h, v in ((4, .5), (5, 1.0), (6, .45)):
        y = y + 5 * v * band(x, [f0 * h * .96, f0 * h * 1.04], "band")
    y = sustain(y / np.abs(y).max(), .5)
    n = np.arange(int(sec * FS)) / FS
    y = warp(y / np.abs(y).max(), .20 * np.clip(n / .5, 0, 1) * np.sin(2 * np.pi * 6 * n))
    return y / np.abs(y).max()


# ---------------------------------------------------------------- набор записей одного звука
def one(rig):
    r, d = RIGS[rig], f"guitar/{rig}/"
    dry, loud = rig == "clean", .20 if rig == "clean" else .22
    for m in range(40, 89, 2):
        sec = 3.2 if dry else 2.4
        write(d + f"n{m}", level(fade(amp(rig, sustain(string(m), r["squash"])[:int(4 * FS)], True), sec, .8), loud), 32000 if dry else 24000)
    for m in range(40, 89, 4):
        x = sustain(string(m), r["squash"] + .1)[int(.028 * FS):][:int(2.4 * FS)].copy()      # палец упал на лад: удара медиатора нет
        x[:int(.004 * FS)] *= np.linspace(0, 1, int(.004 * FS))
        write(d + f"h{m}", level(fade(amp(rig, x / np.abs(x).max() * .85, True), 1.7, .5), loud * .95))
        if not dry:
            loop(rig, d, m, loud)
    for m in range(40, 77, 4):
        write(d + f"m{m}", level(fade(amp(rig, palm(m), True), .32, .18), loud * .9, 90))
    chords(rig)
    if rig not in ("clean", "blues"):
        for m in range(40, 69, 4):
            write(d + f"q{m}", level(fade(amp(rig, pinch(m, 1.9), True), 1.8, .7), loud * .95))
    return rig


def chords(rig):
    """Аккорды: звенят почти пять секунд, чтобы между ударами не было обрыва."""
    r, d = RIGS[rig], f"guitar/{rig}/"
    dry, loud = rig == "clean", .20 if rig == "clean" else .22
    for c in range(40, 52, 2):
        for q in ("maj", "min") if r["full"] else ("pow",):
            v = g.voicing(c, q)
            for t in (1, 2):
                write(d + f"d{c}_{q}{t}", level(fade(amp(rig, strum(v, .010 if t == 1 else .012, 5, t)), 4.8, 2.4), loud * 1.05), 32000 if dry else 24000)
            write(d + f"u{c}_{q}", level(fade(amp(rig, strum(v[-4:], .008, 3.8, 2, True)), 3.6, 1.8), loud * .9))
        for t in (1, 2):
            write(d + f"c{c}_{t}", level(fade(amp(rig, strum(g.voicing(c, "pow"), .003, .4, 1, get=lambda m, t=t: palm(m, t))), .34, .2), loud, 90))
    return rig


def loop(rig, d, m, loud):
    """Нота, которая тянется сама: кусок устоявшегося звука, склеенный в кольцо точно по периоду."""
    y = amp(rig, sustain(string(m), .8, 60)[:int(2.6 * FS)], True, False)
    a, n, per = int(.5 * FS), int(1.25 * FS), FS / (440 * 2 ** ((m - 69) / 12))
    e = env(y, 60)
    y = y / (e + .05 * e.max())
    best = max((np.corrcoef(y[a:a + 3300], y[a + q:a + q + 3300])[0, 1], q) for q in (int(round(k * per)) for k in range(int((n - 1000) / per), int((n + 1000) / per))))
    q, f = best[1], int(.09 * FS)
    seg = y[a:a + q + f].copy()
    w = np.linspace(0, 1, f)
    seg[:f] = seg[:f] * np.sqrt(w) + seg[q:q + f] * np.sqrt(1 - w)
    seg = seg[:q]
    z = int(np.argmax((seg[:-1] <= 0) & (seg[1:] > 0) & (np.arange(q - 1) > 200)))
    write(d + f"s{m}", level(np.roll(seg, -z - 1), loud * .82))


# ---------------------------------------------------------------- цельные соло
def smooth(t, a, b):
    u = np.clip((t - a) / max(b - a, 1e-4), 0, 1)
    return u * u * (3 - 2 * u)


def express(notes, rig, rng):
    """Там, где в нотах не сказано, как играть, решить за гитариста: где связно, где подтянуть, где дать вибрато."""
    out, prev, run = [], None, 0
    for i, (ms, ln, m, how) in enumerate(notes):
        alone = sum(1 for n in notes if n[0] == ms) == 1
        if how == "-" or how == "o":
            how = ""
            if ln < 170 and prev and prev[1] < 170 and ms - prev[0] < 200 and 0 < abs(m - prev[2]) <= 5 and run % 4:
                how = "l"
            elif ln > 330:
                how = "v"
                if rig != "clean" and alone and ln > 430 and m >= 62 and rng.random() < .38:
                    how += "b"
                elif alone and prev and m - prev[2] >= 5 and rng.random() < .5:
                    how += "s"
            run = run + 1 if ln < 170 else 0
        prev = (ms, ln, m)
        out.append((ms, ln, m, how))
    return out


def solo(job):
    name, ln, rig, beat, notes = job
    rng = np.random.default_rng(zlib.crc32(name.encode()))
    notes = express(notes, rig, rng)
    out = np.zeros(int((ln / 1000 + 1.0) * FS))
    starts = sorted({n[0] for n in notes})
    after = {a: b for a, b in zip(starts, starts[1:])}
    for j, (ms, dur, m, how) in enumerate(notes):
        soft = "l" in how or "t" in how
        a = max(0, int((ms / 1000 + (0 if soft or ms <= 12 else rng.normal(0, .003))) * FS))
        sec = min(dur, after.get(ms, 1e9) - ms) / 1000
        if "m" in how:
            y = palm(m)[:int(.2 * FS)] * .9
            out[a:a + len(y)] += y[:len(out) - a]
            continue
        n = int((sec + .012) * FS)
        t = np.arange(n) / FS
        c = np.zeros(n)
        if "b" in how:
            c += -2 * (1 - smooth(t, .02, min(.20, sec * .45) + .02))
        if "s" in how:
            c += (-5 if m < 74 else -9) * (1 - smooth(t, 0, min(.13, sec * .3)))
        if "d" in how:
            c += -15 * smooth(t, sec * .55, sec)
        if "v" in how or "d" in how:
            on = smooth(t, .20, .85) * (1 - smooth(t, sec * .5, sec * .6) if "d" in how else 1)
            c += on * (.36 if m > 80 else .28) * np.sin(np.cumsum(2 * np.pi * (5.5 + .5 * on) / FS))
        if "q" in how:
            y = pinch(m, min(2.2, sec + .012))
            y = np.pad(y, (0, max(0, n - len(y))))[:n]
        else:
            x = string(m, "ord", 1 if j % 2 or m > 84 else 2)
            y = sustain(warp(x, c, int((.018 if "t" in how else .030) * FS) if soft else 0), .55 if sec > .38 else .3)
            y = y / np.abs(y[:FS // 4]).max() * (.82 if soft else 1)
        i, o = int((.004 if soft else .0008) * FS), min(int(.010 * FS), n // 3)
        y[:i] *= np.linspace(0, 1, i)
        y[-o:] *= np.linspace(1, 0, o)
        out[a:a + n] += y[:len(out) - a]
    r = RIGS[rig]
    y = amp(rig, out / max(1, np.abs(out).max() / 1.15), True)
    quiet = env(out, 8)
    y = y * band(np.clip(np.maximum(quiet, np.concatenate([np.zeros(2400), quiet[:-2400]])) / .01, 0, 1), 25, "low", 1)       # в паузах усилитель не шипит
    e, d = np.zeros(len(y)), int(beat * .75 / 1000 * FS)
    w = band(band(y, 300, "high"), 3400, "low")
    for i in range(1, 4):
        if d * i < len(y):
            e[d * i:] += w[:len(y) - d * i] * r["echo"] * .4 ** (i - 1)
    y = y + e
    k = weigh(y)[:len(y) // 2400 * 2400].reshape(-1, 2400)
    p = np.sort(np.sqrt((k ** 2).mean(1)))[::-1]
    y = y * (.24 if rig == "clean" else .26) / np.sqrt((p[:max(4, len(p) * 2 // 5)] ** 2).mean())
    m = np.abs(y).max()
    y = y if m < .93 else np.tanh(y / m * 1.3) / np.tanh(1.3) * .93
    write(f"solo/{name}", fade(y, ln / 1000 + .9, .5), 32000, 3)
    return name


def main():
    jobs = []
    for l in open(sys.argv[1]):
        w = l.split()
        if w and w[0] == "TAKE":
            jobs.append((w[1], int(w[2]), w[3], float(w[4]), []))
        elif w and w[0] == "N":
            jobs[-1][4].append((int(w[1]), int(w[2]), int(w[3]), w[4]))
    only = sys.argv[2:]
    with ProcessPoolExecutor(2) as pool:
        for f in [pool.submit(chords if "chords" in only else one, r) for r in RIGS if not only or r in only or "chords" in only] + [pool.submit(solo, j) for j in jobs if not only or "solo" in only or j[0] in only]:
            print(f.result(), end=" ", flush=True)
    print()
    g.index()


if __name__ == "__main__":
    main()
