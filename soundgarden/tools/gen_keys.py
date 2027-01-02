#!/usr/bin/env python3
"""Клавиши, крики зала и машины сцены.

  SOUNDGARDEN_KEYS/SalamanderGrandPiano — рояль: github.com/sfzinstruments/SalamanderGrandPiano (Alexander Holm, CC BY 3.0)
  SOUNDGARDEN_KEYS/jlearman.jRhodes3c   — электропиано Rhodes: github.com/sfzinstruments/jlearman.jRhodes3c (Jeff Learman, CC BY 4.0)
  Орган и синтезатор считаются здесь же: оба и в жизни складывают звук из простых волн.
"""
import glob, os, re, sys
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sound as g

SRC = os.environ.get("SOUNDGARDEN_KEYS", "/home/claude/snd3")
SR = g.SR
LOW, HIGH, LOOP = 36, 84, 3.0
HZ = lambda m: 440 * 2 ** ((m - 69) / 12)


def piano():
    names = {0: "C", 3: "D#", 6: "F#", 9: "A"}
    for m in range(LOW, HIGH + 1, 3):
        x = g.cut(g.load(f"{SRC}/SalamanderGrandPiano/Samples/{names[m % 12]}{m // 12 - 1}v10.flac"), .001, .02)
        x = g.eq(g.hp(x, 45), (250, .8, -3), (2600, .7, 3), (6000, .7, 2))        # в рок-группе роялю нужны молоточки, а не гул
        x = g.squeeze(x / np.abs(x).max(), .22, 30)
        g.write(f"keys/piano/{m}", g.level(g.fade(g.room(x[:SR * 5], .10), 3.6, 1.6), .15, 500), 32000)


def rhodes():
    fs = {}
    for f in glob.glob(SRC + "/jlearman.jRhodes3c/jRhodes3c-looped-flac-sfz/*-mono.flac"):
        q = re.search(r"As_(\d+)__[A-G]\d_(\d)", f)
        fs.setdefault(int(q[1]), {})[int(q[2])] = f
    for m in range(LOW, HIGH + 1, 4):
        n = min(fs, key=lambda k: abs(k - m))
        lay = fs[n][min(k for k in fs[n] if k >= 2)]
        x = g.shift(g.cut(g.load(lay), .001, .02), 2 ** ((m - n) / 12))
        k = np.arange(len(x)) / SR
        x = g.clip(x / np.abs(x).max(), 1.35, .08) * (1 + .13 * np.sin(2 * np.pi * 5.1 * k))    # чуть хруста и тремоло
        x = g.eq(g.hp(x, 50), (400, .8, -2), (2200, .8, 2))
        g.write(f"keys/rhodes/{m}", g.level(g.fade(g.room(x[:SR * 5], .08), 3.4, 1.5), .17, 500), 32000)


def loop_hz(f):
    """Частота, у которой в круге целое число волн: стык не слышен."""
    return max(1, round(f * LOOP)) / LOOP


def circle(path, x, rms):
    """Записать круг: пересчитать частоту так, чтобы конец по-прежнему переходил в начало, и начать с нуля вверх."""
    n = len(x)
    y = g.resample_poly(np.tile(x, 3), 320, 441)[n * 320 // 441: 2 * (n * 320 // 441)]
    k = np.argmax((y[:-1] <= 0) & (y[1:] > 0))
    y = np.roll(y, -int(k) - 1)
    g.write(path, y / np.sqrt((y ** 2).mean()) * rms, 32000, 5, 32000)


def organ():
    n = np.arange(int(LOOP * SR))
    t = n / SR
    bars = ((.5, .8), (1.5, .55), (1, 1), (2, .5), (3, .32), (4, .22), (6, .10), (8, .12))
    spin = 2 * np.pi * loop_hz(6.3) * t
    for m in range(LOW, HIGH + 1, 3):
        x = np.zeros(len(t))
        for k, a in bars:
            f = HZ(m) * k
            while f > 6500:
                f /= 2
            dev = .0016 * f / (2 * np.pi * loop_hz(6.3)) * 2 * np.pi                            # рупор кружится: тон чуть плывёт
            x += a * np.sin(2 * np.pi * loop_hz(f) * t + dev * (np.sin(spin + k) - np.sin(k)))
        x = x / np.abs(x).max()
        x = np.tanh(x * 1.9 + .12) - np.tanh(.12)
        x *= 1 + .16 * np.sin(spin + .7)
        y = np.fft.rfft(x)                                                                       # фильтр по кругу, чтобы не сломать стык
        f = np.fft.rfftfreq(len(x), 1 / SR)
        y *= 1 / (1 + (f / 4200) ** 4) * (f > 45)
        x = np.fft.irfft(y, len(x))
        circle(f"keys/organ/{m}", x, .115)


def synth():
    t = np.arange(int(LOOP * SR)) / SR
    r = np.random.default_rng(8)
    for m in range(LOW, HIGH + 1, 3):
        Y = np.zeros(len(t) // 2 + 1, complex)
        base = HZ(m)
        for d, a in ((0, 1), (-.09, .7), (.10, .7), (-.19, .45), (.21, .45), (-12, .5)):
            f = round(base * 2 ** (d / 12) * LOOP)
            for k in range(1, int(9000 * LOOP / f) + 1):
                hz = f * k / LOOP
                Y[f * k] += a / k / (1 + (hz / (900 + base * 2.4)) ** 2) * np.exp(1j * (r.uniform(0, .5) - np.pi / 2)) * (1 + .8 * np.exp(-((hz - 1500) / 700) ** 2))
        x = np.fft.irfft(Y, len(t))
        x = np.tanh(x / np.abs(x).max() * 1.4)
        circle(f"keys/synth/{m}", x, .11)


def crowd():
    """Зал: «Эй! Эй!» хором с хлопками и рёв. Голоса живые (272 Merry Orks, CC0), каждый сдвинут по-своему."""
    P = os.environ.get("SOUNDGARDEN_VOX", "/home/claude/vox") + "/orks/samples/"
    V = [g.cut(g.load(f), .003, .03) for p in ("misc/hey_rr*", "misc/ey_rr*", "misc/oi_rr*") for f in sorted(glob.glob(P + p))]
    L = [g.cut(g.load(f), .003, .03) for p in ("dipthongs/ow_*", "dipthongs/o_*", "vowels/a_from_car*", "misc/argh*") for f in sorted(glob.glob(P + p))]
    clap = [g.cut(g.load(f)) for f in sorted(glob.glob(g.C + "/**/*clap*.wav", recursive=True) + glob.glob(g.C + "/**/*clap*.flac", recursive=True))][:12]
    for take in (1, 2):
        r = np.random.default_rng(take)
        who = [(V[r.integers(len(V))], r.uniform(-7, 2), r.uniform(.3, 1), r.uniform(0, .05)) for _ in range(11)]
        out = np.zeros(int(4.4 * SR))
        for b in range(8):                                                                       # восемь долей, темп 120
            for v, s, a, d in who:
                if b % 2 == 0 and r.random() < .9:
                    x = g.shift(v, 2 ** ((s + r.normal(0, .5)) / 12))[:int(.42 * SR)]
                    x = x / np.abs(x).max() * np.minimum(1, (len(x) - np.arange(len(x))) / 2500) * a
                    at = int((b * .5 + d + r.uniform(0, .03)) * SR)
                    out[at:at + len(x)] += x[:len(out) - at]
            for _ in range(7):
                x = clap[r.integers(len(clap))]
                x = x / np.abs(x).max() * r.uniform(.2, .6)
                at = int((b * .5 + r.uniform(0, .05)) * SR)
                out[at:at + len(x)] += x[:len(out) - at]
        out = g.room(g.lp(g.hp(out, 160), 6500), .5)[:int(4.4 * SR)]
        g.write(f"crowd/encore{take}", g.level(g.fade(out, 4.4, .5), .16, 3000), 32000)
        out = np.zeros(int(3.2 * SR))
        for _ in range(26):
            x = g.shift(L[r.integers(len(L))], 2 ** (r.uniform(-9, 1) / 12))[:int(r.uniform(.7, 1.6) * SR)]
            e = np.minimum(1, np.arange(len(x)) / 3000) * np.minimum(1, (len(x) - np.arange(len(x))) / 12000)
            at = int(abs(r.normal(0, .5)) * SR)
            x = (x / np.abs(x).max() * e * r.uniform(.2, .7))[:max(0, len(out) - at)]
            out[at:at + len(x)] += x
        out = g.room(g.lp(g.hp(out, 180), 5500), .6)[:int(3.2 * SR)]
        g.write(f"crowd/cheer{take}", g.level(g.fade(out, 3.2, 1.2), .15, 1500), 32000)


def machines():
    r = np.random.default_rng(4)
    t = np.arange(int(1.6 * SR)) / SR
    x = g.hp(g.lp(r.standard_normal(len(t)), 5200), 700) * np.minimum(1, t / .06) * np.exp(-t * 1.6)
    g.write("stage/fog", g.level(g.fade(x, 1.6, .7), .06, 800), 32000)
    t = np.arange(int(1.9 * SR)) / SR
    x = g.hp(r.standard_normal(len(t)), 2500) * .25 * np.minimum(1, t / .03) * np.exp(-t * .9)
    for _ in range(170):                                                                         # треск
        at = int(r.uniform(0, 1.6) * SR)
        n = int(r.uniform(.002, .010) * SR)
        x[at:at + n] += r.standard_normal(n) * np.exp(-np.arange(n) / (n / 4)) * r.uniform(.3, 1.3)
    g.write("stage/sparks", g.level(g.fade(g.hp(x, 1200), 1.9, .6), .07, 800), 32000)
    t = np.arange(int(.9 * SR)) / SR                                                             # хлопок пушки и шелест бумажек
    x = np.sin(2 * np.pi * (70 * t + 90 * (1 - np.exp(-t * 30)) / 30)) * np.exp(-t * 22) * 1.2 + g.lp(r.standard_normal(len(t)), 3800) * np.exp(-t * 38)
    x += g.hp(r.standard_normal(len(t)), 3500) * .10 * np.minimum(1, t / .05) * np.exp(-t * 5)
    g.write("stage/pop", g.level(g.fade(x, .9, .4), .16, 60), 32000)
    t = np.arange(int(1.1 * SR)) / SR                                                            # столб огня
    x = g.hp(g.lp(r.standard_normal(len(t)), 900), 60) * np.minimum(1, t / .035) * np.exp(-t * 4.2) * (1 + .35 * np.sin(2 * np.pi * 17 * t + 3 * np.sin(t * 40)))
    g.write("stage/blaze", g.level(g.fade(x, 1.1, .4), .14, 300), 32000)


if __name__ == "__main__":
    for f in (piano, rhodes, organ, synth, crowd, machines):
        if len(sys.argv) < 2 or f.__name__ in sys.argv[1:]:
            f()
    g.index()
