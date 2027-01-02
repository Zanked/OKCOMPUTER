#!/usr/bin/env python3
"""Голос вокалиста «Группы»: живые люди, а не синтез речи.

  SOUNDGARDEN_VOX/hv   — спетые ноты: github.com/vocobox/human-voice-dataset (MIT, (c) 2014 vocobox)
  SOUNDGARDEN_VOX/orks — рык и крики: github.com/sfzinstruments/karoryfer.272-merry-orks (CC0, Karoryfer Lecolds)

Каждая нота — три-четыре дубля разных попыток одного певца, подтянутых в строй: так пишут припевы на студии.
"""
import glob, os, re, sys
import numpy as np, pyworld
from scipy.signal import resample_poly

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sound as g

SRC = os.environ.get("SOUNDGARDEN_VOX", "/home/claude/vox")
SR, FR = g.SR, 5.0
rng = np.random.default_rng(11)
VO = SRC + "/hv/data/voices/martin"


def take(f):
    x = g.load(f).astype(np.float64)
    x = x[max(0, np.argmax(np.abs(x) > .05 * np.abs(x).max()) - 200):]
    f0, t = pyworld.harvest(x, SR, f0_floor=60, f0_ceil=600, frame_period=FR)
    f0 = pyworld.stonemask(x, f0, t, SR)
    sp, ap = pyworld.cheaptrick(x, f0, t, SR), pyworld.d4c(x, f0, t, SR)
    v = np.nonzero(f0 > 0)[0]
    a, b = v[0], v[-1] + 1
    e = sp[a:b].sum(1)
    on = np.nonzero(e > e.max() * .02)[0]
    a, b = a + on[0], a + on[-1] + 1
    f0 = f0[a:b].copy()
    bad = f0 <= 0
    f0[bad] = np.interp(np.nonzero(bad)[0], np.nonzero(~bad)[0], f0[~bad])
    m = 69 + 12 * np.log2(f0 / 440)
    return dict(m=m, mid=float(np.median(m)), sp=sp[a:b], ap=ap[a:b])


def tone(ts):
    """Средняя окраска гласной, лог-спектр."""
    r = np.mean([np.log(t["sp"][len(t["sp"]) // 4:-len(t["sp"]) // 4] + 1e-16).mean(0) for t in ts], 0)
    k = np.ones(25) / 25
    return np.convolve(np.pad(r, 12, "edge"), k, "valid")


NOTES = [take(f) for f in sorted(glob.glob(VO + "/notes/exports/mono/*.wav")) if not re.search("bend|ko|instable", f)]
NOTES = [t for t in NOTES if len(t["m"]) > 90 and np.std(t["m"][20:-20]) < .5]
VOW = {v: tone([take(f) for f in sorted(glob.glob(f"{VO}/voyels/exports/mono/_-{v}-c3*.wav"))]) for v in ("a", "o", "ou")}


def sing(t, midi, sec, vowel, r):
    """Один дубль: попытка t, спетая на ноту midi."""
    n, L = int(sec * 1000 / FR), len(t["m"])
    a, z = int(L * .22), int(L * .72)
    k = np.arange(n, dtype=float)
    ix = np.where(k < a, k, a + (z - a) * (.5 - .5 * np.cos((k - a) / (z - a) * .55)))     # после атаки медленно ходим по середине ноты туда и обратно
    i0 = np.clip(ix.astype(int), 0, L - 1)
    live = np.clip(t["m"] - np.median(t["m"][a:z]), -.35, .35)[i0]                     # живая неровность голоса
    s = k * FR / 1000
    m = midi + live * .5 - 1.6 * np.exp(-s / .045) + r.normal(0, .05)
    m += .26 * np.clip((s - .45) / .5, 0, 1) * np.sin(2 * np.pi * (5.2 + r.normal(0, .15)) * s + r.uniform(0, 6))
    sp = np.log(t["sp"][i0] + 1e-16)
    lift = np.clip((midi - t["mid"]) / 12, -.3, 1)
    fr = np.arange(sp.shape[1]) * SR / 2 / (sp.shape[1] - 1)
    to = VOW["o"] - VOW["a"] if vowel == "o" else 0
    w = np.exp(-s / .05)[:, None] if vowel == "o" else 0                                # «уоу»: начинается с «у»
    sp = sp + to + (w * (VOW["ou"] - VOW["o"]) if vowel == "o" else 0) + lift * 1.7 * np.clip((fr - 700) / 2200, 0, 1) * np.clip((9000 - fr) / 3000, 0, 1)
    up = 1 + .05 * lift
    j = np.clip(np.arange(sp.shape[1]) / up, 0, sp.shape[1] - 1).astype(int)
    y = pyworld.synthesize(440 * 2 ** ((m - 69) / 12), np.exp(sp[:, j]).copy(order="C"), t["ap"][i0].copy(order="C"), SR, FR)
    return y / np.sqrt((y[SR // 5:SR] ** 2).mean() + 1e-12)


def note(midi, vowel, sec=2.5):
    r = np.random.default_rng(midi * 7 + (vowel == "a"))
    c = sorted(NOTES, key=lambda t: abs(t["mid"] - min(midi, 57)) + r.random() * 1.2)[:4]
    out = np.zeros(int(sec * SR) + SR // 4)
    for i, t in enumerate(c):
        y = sing(t, midi + [0, .07, -.08, .02][i], sec, vowel, r) * [1, .6, .6, .42][i]
        if i:
            y = g.hp(g.lp(y, 7000), 180)
        at = int([0, .013, .021, .031][i] * SR)
        out[at:at + len(y)] += y[:len(out) - at]
    out = g.eq(g.hp(out, 95), (240, .9, -2), (1200, .8, 2.5), (3000, .8, 5))
    out = g.squeeze(out / np.abs(out).max(), .35, 20)
    out = g.clip(out / np.abs(out).max(), 1.9, .06)
    out = g.room(out[:int(sec * SR)], .22)
    at = np.minimum(1, np.arange(len(out)) / (.018 * SR))
    return g.level(g.fade(out * at, sec, .5), .245, 1200)


def shouts():
    P = SRC + "/orks/samples/"
    def get(f): return g.cut(g.load(P + f), .003, .03)
    for name, fs, sec in (("hey", ["misc/hey_rr%d", "misc/ey_rr%d", "misc/oi_rr%d"], .8), ("go", ["misc/go_rr%d", "misc/oh_rr%d", "misc/argh_rr%d"], .8),
                          ("scream", ["dipthongs/ow_from_cow_rr1", "dipthongs/o_from_go_rr1", "vowels/a_from_car_rr1"], 1.7)):
        for i in range(3):
            fmt = [f % (i + 1) if "%" in f else fs[(i + j) % 3] for j, f in enumerate(fs)]
            out = np.zeros(int(sec * SR) + SR // 4)
            for j, f in enumerate([fmt[0], fmt[0], fmt[1] if name != "scream" else fmt[0]] if name != "go" else [fmt[0], fmt[0], fmt[0]]):
                f = glob.glob(P + f + ".*")[0][len(P):]
                x = g.shift(get(f), 2 ** ([0, -3.5, -5.5][j] / 12))                      # одна глотка — хорошо, три — банда
                x = x / np.abs(x).max() * [1, .6, .5][j]
                at = int([0, .012, .02][j] * SR)
                n = min(len(x), len(out) - at)
                out[at:at + n] += x[:n]
            out = g.clip(out / np.abs(out).max(), 2.2, .05)
            out = g.room(g.eq(g.hp(out, 130), (1500, .8, 3), (3200, .8, 3)), .25)
            g.write(f"voice/{name}{i + 1}", g.level(g.fade(out, sec, .3), .25, 400), 32000)


if __name__ == "__main__":
    for v, n in (("o", "oh"), ("a", "ah")):
        for m in range(48, 70, 2):
            g.write(f"voice/{n}{m}", note(m, v), 32000)
    shouts()
    g.index()
