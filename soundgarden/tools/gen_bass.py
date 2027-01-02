#!/usr/bin/env python3
"""Бас-гитара: шесть характеров из живых записей. Перегруженный бас делает gen_sound.py.

Записи (папка — в SOUNDGARDEN_BASS): sfzinstruments/karoryfer.growlybass, karoryfer.pastabass, karoryfer.swagbass — CC0;
слэп и безладовый бас — банк FluidR3 GM, Frank Wen, CC BY 3.0 (github.com/gleitz/midi-js-soundfonts);
глухие ноты — sfzinstruments/karoryfer.black-and-blue-basses, CC0.
"""
import glob, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
import gen_sound as g
from gen_sound import SR, load, cut, fade, shift, eq, hp, lp, clip, squeeze, level, room

S = os.environ.get("SOUNDGARDEN_BASS", "/home/claude/snd5")
GM = S + "/gm/FluidR3_GM/"


def pitch(x):
    """Высота в полутонах: автокорреляция устойчивой части струны, с поправкой до сотых."""
    s = lp(hp(x[int(.12 * SR):int(.52 * SR)], 25), 900)
    n = len(s)
    f = np.fft.rfft(s * np.hanning(n), 4 * n)
    r = np.fft.irfft(np.abs(f) ** 2)[:SR // 24]
    w = np.fft.irfft(np.abs(np.fft.rfft(np.hanning(n), 4 * n)) ** 2)[:len(r)]
    r = r / (w + 1e-9 * w[0])
    r /= max(1e-12, r[0])
    lo = SR // 520
    top = r[lo:].max()
    i = next((k for k in range(lo, len(r) - 1) if r[k] > .88 * top and r[k] >= r[k - 1] and r[k] >= r[k + 1]), 0)
    if not i:
        return 0
    a, b, c = r[i - 1:i + 2]
    return 69 + 12 * np.log2(SR / (i + .5 * (a - c) / (a - 2 * b + c)) / 440)


def bank(pattern, lo=24, hi=72):
    """Нота -> запись, по тому, что в ней на самом деле звучит."""
    out = {}
    for f in sorted(glob.glob(S + "/" + pattern)):
        x = cut(load(f))
        if len(x) < SR * .55:
            continue
        m = pitch(x)
        if lo <= m <= hi:
            out.setdefault(round(m), (x / np.abs(x).max(), m))
    return out


def clear(b):
    """Без записей, где под нотой гудит ещё одна, октавой ниже."""
    out = {}
    for k, (x, m) in b.items():
        s = np.abs(np.fft.rfft(x[4000:36768] * np.hanning(32768)))
        at = lambda f: s[max(0, int(f * 32768 / SR) - 3):int(f * 32768 / SR) + 4].max()
        f0 = 440 * 2 ** ((m - 69) / 12)
        if at(f0 / 2) < .09 * s.max() and at(f0 / 1.5) < .14 * s.max() and at(f0 * 1.5) < .12 * s.max():
            out[k] = x, m
    return out


def note(b, m):
    k = min(b, key=lambda q: abs(q - m) + (.3 if q > m else 0))
    x, real = b[k]
    return shift(x, 2 ** ((m - real) / 12)), m - k


def chorus(x, depth=.0011, rate=.7, wet=.45):
    i = np.arange(len(x))
    d = (.012 + depth * np.sin(2 * np.pi * rate * i / SR)) * SR
    p = np.maximum(0, i - d)
    a = p.astype(int)
    y = x[a] + (x[np.minimum(a + 1, len(x) - 1)] - x[a]) * (p - a)
    return x + wet * y


def phaser(x, rate=.55, wet=.8):
    """Четыре всепропускающих звена плывут вверх и вниз: звук будто вращается."""
    y, f0 = x.copy(), 0
    out = np.zeros_like(x)
    z = np.zeros((6, 2))
    for s in range(0, len(x), 64):
        f = 260 * 2 ** (1.7 * (1 + np.sin(2 * np.pi * rate * s / SR + .6)))
        c = (np.tan(np.pi * f / SR) - 1) / (np.tan(np.pi * f / SR) + 1)
        b = x[s:s + 64]
        for k in range(6):
            b, zi = g.lfilter([c, 1], [1, c], b, zi=[z[k, 0]])
            z[k, 0] = zi[0]
        out[s:s + 64] = b
    return x + wet * out


def mouth(x, lo=240, hi=1500, q=3.2):
    """Фильтр, который открывается на каждой ноте и медленно закрывается: бас будто говорит."""
    y, low, band = np.zeros_like(x), 0.0, 0.0
    t = np.arange(len(x)) / SR
    o = np.minimum(1, t / .05) * (.18 + .82 * np.exp(-np.maximum(0, t - .05) / .34)) + .10 * np.sin(2 * np.pi * 1.1 * t) * np.minimum(1, t)
    F = 2 * np.sin(np.pi * lo * (hi / lo) ** np.clip(o, 0, 1) / SR)
    for i in range(len(x)):
        low += F[i] * band
        band += F[i] * (x[i] - low - band / q)
        y[i] = band + .55 * low
    return y


RATE = 32000


def soft(x):
    """Срезать только щелчок атаки: тело ноты остаётся почти нетронутым."""
    return clip(x / np.abs(x).max(), 3, 0)


def save(voice, kind, m, x, rms, sec, tail, ms=350):
    g.write(f"bass/{voice}/{kind}{m}", level(fade(x, sec, tail), rms, ms), RATE, 3)


def main():
    growl, motown, picked, palm = bank("growlybass/sustain/*_ff_rr1.wav"), bank("swagbass/notes/*_f_rr1.wav"), bank("pastabass/samples/spaghetti/*_vl3_rr1.wav"), bank("pastabass/samples/tagliatelle/*_vl3_rr1.wav")
    thumb, pop, fretless = bank("gm/FluidR3_GM/slap_bass_1-mp3/*[1-4].mp3"), bank("gm/FluidR3_GM/slap_bass_2-mp3/*[1-4].mp3"), bank("gm/FluidR3_GM/fretless_bass-mp3/*[1-4].mp3")
    thumb = clear(thumb)
    for n, b in dict(growl=growl, motown=motown, picked=picked, palm=palm, thumb=thumb, pop=pop, fretless=fretless).items():
        print(n, len(b), min(b), max(b), "строй", round(max(abs(m - k) for k, (x, m) in b.items()), 2))
    cook = {
        "finger": (growl, lambda x: lp(eq(hp(clip(squeeze(x, .36), 1.35, .06), 34), (80, .9, 3), (260, .9, -2.5), (780, .9, 3.5), (2200, 1, 2)), 5200), .24, 2.6),
        "slap": (thumb, lambda x: eq(hp(clip(squeeze(x, .18, 12), 1.25, .03), 36), (72, .9, 4), (420, .8, -5), (2400, .7, 9), (5200, .7, 8)), .23, 2.4),
        "motown": (motown, lambda x: lp(eq(hp(clip(squeeze(x, .5), 2.6, .1), 32), (95, .8, 3), (380, .9, 1), (1100, .8, 9), (2400, .8, 8)), 4600, 2), .25, 2.2),
        "pick": (picked, lambda x: lp(eq(hp(clip(squeeze(x, .28), 1.8, .08), 38), (90, .9, 2.5), (330, .9, -3), (1600, .9, 4.5), (3200, 1, 3)), 6200), .23, 2.6),
        "fretless": (fretless, lambda x: lp(chorus(eq(hp(squeeze(x, .32), 32), (100, .9, 2), (620, 1.1, 5), (1100, 1.1, 5), (2400, .9, 5))), 5200), .24, 3.0),
        "space": (fretless, lambda x: soft(squeeze(room(squeeze(phaser(mouth(clip(eq(squeeze(x, .35), (1400, .6, 8)), 3.6, .12), 260, 2300) + .35 * lp(x, 180)), .55, 90), .12), .3, 40)), .24, 3.0)}
    for v, (b, run, rms, sec) in cook.items():
        for m in range(28, 65, 3):
            x, off = note(b, m)
            y = run(x)
            if v == "slap":                                            # щелчок большого пальца острый: прижать, иначе сама нота тихая
                y = clip(y / np.abs(y).max(), 2.6)
            save(v, "n", m, y, rms, sec, 1.0 if v in ("fretless", "space") else .8)
    for m in range(40, 68, 3):                                     # «поп»: струну поддели, и она щёлкнула о лады
        x, off = note(pop, m)
        y = eq(hp(clip(squeeze(x, .15, 10), 1.5, .05), 70), (140, .9, 2), (500, .8, -4), (3000, .8, 6), (6000, .8, 5))
        save("slap", "p", m, y, .23, 1.5, .7, 200)
    ghost = {}
    for f in sorted(glob.glob(g.B + "/ghost/*_f_rr1.wav")):
        x = cut(load(f))
        ghost[os.path.basename(f).split("_")[1]] = x / np.abs(x).max()
    names = {k: g.NAMES.index(k[:-1]) + 12 * int(k[-1]) for k in ghost}
    base = {m: ghost[k] for k, m in names.items()}
    print("глухие", sorted(base))
    for m in range(28, 61, 8):                                      # глухие ноты: почти один щелчок, на них держится грув
        k = min(base, key=lambda q: abs(q - m))
        x = shift(base[k], 2 ** ((m - k) / 12))
        n = int(.05 * SR)                                           # щелчок пальца о струну — от настоящей ноты, тело — от глухой
        tick = lambda b, f: hp(note(b, m + 12)[0][:n] * np.linspace(1, 0, n) ** 2, f)
        y = x.copy()
        y[:n] += .9 * tick(growl, 700)
        save("finger", "m", m, lp(eq(hp(y, 45), (900, .9, 3)), 5200), .17, .22, .12, 90)
        y = .7 * hp(x, 80)
        y[:n] += 1.5 * tick(pop, 600)
        save("slap", "m", m, eq(y, (2800, .8, 5), (5000, .8, 4)), .17, .18, .1, 80)
        save("motown", "m", m, lp(eq(hp(x, 40), (1300, .8, 8)), 3200), .17, .22, .12, 90)
        p, _ = note(palm, m)
        save("pick", "m", m, lp(eq(hp(clip(p, 1.8), 40), (1500, .9, 7), (3000, .8, 6)), 6000), .20, .26, .16, 110)
        q, _ = note(fretless, m)
        save("fretless", "m", m, lp(eq(hp(q, 36), (1100, .8, 7)), 4000), .19, .26, .18, 110)
        q, _ = note(fretless, m)
        save("space", "m", m, mouth(clip(q, 3, .1), 300, 2400), .19, .3, .2, 110)


if __name__ == "__main__":
    main()
    g.index()
