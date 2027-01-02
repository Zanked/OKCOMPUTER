#!/usr/bin/env python3
"""Голоса оркестра и оперы: живые записи -> короткие .ogg.

  SOUNDGARDEN_VSCO/VSCO-2-CE — струнные, духовые, арфа, ударные: github.com/sgossner/VSCO-2-CE (Versilian Studios, CC0)
  SOUNDGARDEN_KEYS/VCSL — саксофон (Versilian Studios, CC0), SOUNDGARDEN_KEYS/upright-piano-KW — пианино: github.com/freepats/upright-piano-KW (CC0)
  SOUNDGARDEN_VSCO/vocalset-vowel-voicebanks — певцы VocalSet (Wilkins, Seetharaman, Wahl, Pardo, 2018), CC BY 4.0
Оперный голос: спетую гласную раскладываем вокодером WORLD и ставим на нужную ноту с вибрато — тембр и дыхание остаются человеческими."""
import glob, os, re, sys
from concurrent.futures import ThreadPoolExecutor
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sound as g

V = os.environ.get("SOUNDGARDEN_VSCO", "/home/claude/snd4") + "/"
K = os.environ.get("SOUNDGARDEN_KEYS", "/home/claude/snd3") + "/"
S = V + "VSCO-2-CE/"
SR = g.SR
HZ = lambda m: 440 * 2 ** ((m - 69) / 12)
NAME = {"C": 0, "C#": 1, "Db": 1, "D": 2, "D#": 3, "Eb": 3, "E": 4, "F": 5, "F#": 6, "G": 7, "G#": 8, "A": 9, "A#": 10, "Bb": 10, "B": 11}


def f0(x, pc):
    """Настоящая нота записи: класс берём из имени файла, октаву и центы — из звука (октавы в именах у всех свои)."""
    a = int(min(len(x) * .25, .35 * SR))
    w = x[a:a + 32768]
    n = 1 << 18
    s = np.abs(np.fft.rfft(w * np.hanning(len(w)), n))
    at = lambda f: s[int(f * n / SR)] if f < SR / 2.2 else 0
    best, out = -1, None
    for m in range(24 + pc, 110, 12):
        for c in range(-60, 61, 4):
            f = HZ(m + c / 100)
            odd = sum(np.log1p(at(f * h)) / h ** .5 for h in (1, 2, 3, 4, 5, 6))
            half = sum(np.log1p(at(f * (h + .5))) / (h + .5) ** .5 for h in range(0, 5))
            q = odd - half * .9
            if q > best:
                best, out = q, m + c / 100
    return out


def bank(files):
    """{нота: запись}. Октава в именах у каждого инструмента сдвинута по-своему: сдвиг узнаём голосованием всех записей."""
    out, raw = {}, []
    for f in files:
        q = re.search(r"_([A-G][#b]?)(-?\d)(?:_|\.|-)", os.path.basename(f))
        if not q: continue
        x = g.cut(g.load(f), .003, .03)
        if len(x) < 2000: continue
        raw.append((NAME[q[1]] + 12 * int(q[2]), f0(x, NAME[q[1]]), x, f))
    up = [round((m - n) / 12) for n, m, _, _ in raw]
    k = max(set(up), key=up.count)
    for n, m, x, f in raw:
        out.setdefault(n + 12 * k, (n + 12 * k + ((m - n + 6) % 12 - 6), x, f))
    return out


def notes(name, files, lo, hi, step, sec, rms, kind="s", tail=.5, wet=.16, eq=(), rate=32000, q=2, far=9):
    b = bank(files)
    have = sorted(b)
    assert have, name
    def one(m):
        n = min(have, key=lambda k: abs(k - m) + (k > m) * .3)
        real, x, f = b[n]
        x = g.shift(x[:int((sec + 1.5) * SR * 2)], 2 ** ((m - real) / 12))
        x = g.hp(x, max(30, HZ(m) * .55))
        if kind == "s" and name != "harp":                                  # медленный вдох срезан: нота звучит, когда её сыграли
            a = np.convolve(np.abs(x[:SR]), np.ones(300) / 300, "same")
            i = max(0, int(np.argmax(a > .30 * a.max())) - int(.022 * SR))
            x = x[i:].copy()
            k = int(.018 * SR)
            x[:k] *= np.linspace(0, 1, k) ** 1.5
        if eq: x = g.eq(x, *eq)
        x = g.fade(g.room(np.pad(x[:int(sec * SR * 1.05)], (0, 2000)), wet), min(sec, len(x) / SR + .2), min(tail, sec * .45))
        g.write(f"orch/{name}/{kind}{m}", g.level(x, rms, 700 if kind == "s" else 180), rate, q)
        return m - n
    with ThreadPoolExecutor(4) as p:
        d = list(p.map(one, range(lo, hi + 1, step)))
    print("%-10s %s записей %2d (%d..%d), сдвиг до %d" % (name, kind, len(have), have[0], have[-1], max(map(abs, d))))


def layer(pat, *good):
    """Файлы по маске; из слоёв силы — первый из good."""
    fs = sorted(glob.glob(S + pat))
    out = {}
    for f in fs:
        n = re.search(r"_([A-G][#b]?-?\d)(?:_|\.|-)", os.path.basename(f))
        r = [i for i, k in enumerate(good) if k in os.path.basename(f)]
        if n and (r or not good) and (n[1] not in out or (r or [0])[0] < out[n[1]][0]):
            out[n[1]] = ((r or [0])[0], f)
    return [f for _, f in out.values()]


def strings():
    vib = layer("Strings/Solo Violin/Arco Vib/*.wav", "_f.")
    notes("violin", vib, 55, 103, 4, 4.4, .13, tail=.35, wet=.24, eq=((3200, .8, -3), (260, .8, 1.5)))
    notes("violin", layer("Strings/Solo Violin/spic/*.wav", "v2_rr1") , 55, 103, 6, .75, .17, "t", wet=.22)
    notes("violin", layer("Strings/Violin Section/Pizz/*.wav", "v2_rr1"), 55, 97, 6, 1.0, .17, "p", wet=.2)
    notes("cello", layer("Strings/Cello Section/susvib/*.wav", "v3_1", "v1_1"), 36, 76, 4, 4.4, .14, wet=.18)
    notes("cello", layer("Strings/Cello Section/spic/*.wav", "v2_RR1"), 36, 72, 6, .8, .18, "t", wet=.2)
    notes("cello", layer("Strings/Cello Section/pizzT/*.wav", "v2_RR1"), 36, 72, 6, 1.2, .19, "p", wet=.18)
    notes("contrabass", layer("Strings/Solo Contrabass/SusVib/*.wav", "v3_rr1"), 28, 56, 4, 4.4, .17, wet=.16, eq=((120, .8, 2), (900, .8, 2)), rate=24000)
    notes("contrabass", layer("Strings/Solo Contrabass/Spic/*.wav", "v3_rr1", "v1_rr1", "v2_rr1"), 28, 52, 6, .9, .2, "t", eq=((900, .8, 2),), rate=24000)
    notes("contrabass", layer("Strings/Solo Contrabass/Pizz/*.wav", "v1_rr1"), 28, 52, 6, 1.5, .22, "p", eq=((120, .8, 2), (800, .8, 2)), rate=24000)
    notes("harp", layer("Strings/Harp/*.wav"), 28, 100, 6, 3.4, .15, tail=1.8, wet=.2)


def winds():
    w = "Woodwinds/"
    notes("flute", layer(w + "Flute/expvib/*.wav") or layer(w + "Flute/*expvib*.wav"), 60, 98, 4, 4.0, .12, wet=.22)
    notes("flute", layer(w + "Flute/stac/*.wav", "v3_rr1", "v2_rr1", "v1_rr1"), 60, 96, 6, .6, .14, "t", wet=.22)
    notes("oboe", layer(w + "Oboe/Vib/*.wav", "v3"), 58, 90, 4, 4.0, .12, wet=.22, eq=((1200, .9, -2),))
    notes("oboe", layer(w + "Oboe/Stacc/*.wav", "v3_rr1"), 58, 90, 6, .6, .14, "t", wet=.22)
    notes("clarinet", layer(w + "Clarinet/susLong/*.wav", "v3", "v2"), 50, 90, 4, 4.0, .12, wet=.22)
    notes("clarinet", layer(w + "Clarinet/stac/*.wav", "v3_rr1"), 50, 90, 6, .6, .14, "t", wet=.22)
    notes("bassoon", (layer(w + "Bassoon/vib/*.wav", "v2_1", "v1_1") + [f for f in layer(w + "Bassoon/sus/*.wav", "v2", "v1") if re.search("_(A#0|C1|E1|D1|F1)_", f)]), 34, 72, 4, 4.0, .14, wet=.2)
    notes("bassoon", layer(w + "Bassoon/stac/*.wav", "v2_rr1"), 34, 70, 6, .6, .16, "t", wet=.2)
    sax = sorted(glob.glob(K + "VCSL/Aerophones/Reed Aerophones/Tenor Saxophone/Vibrato/*.wav"))
    notes("sax", sax, 44, 80, 4, 4.0, .13, wet=.2)
    st = [f for f in sorted(glob.glob(K + "VCSL/Aerophones/Reed Aerophones/Tenor Saxophone/Staccato/*.wav")) if "rr1" in f.lower()] or sorted(glob.glob(K + "VCSL/Aerophones/Reed Aerophones/Tenor Saxophone/Staccato/*.wav"))
    notes("sax", st, 44, 80, 6, .6, .15, "t", wet=.2)


def brass():
    b = "Brass/"
    notes("trumpet", layer(b + "Trumpet/susvib/*.wav", "v2_rr1"), 53, 86, 4, 4.0, .13, wet=.24)
    notes("trumpet", layer(b + "Trumpet/stac/*.wav", "v3_rr1", "v2_rr1"), 53, 86, 6, .7, .16, "t", wet=.24)
    notes("horn", layer(b + "F Horn/sus/*.wav", "v3_1", "v2_1", "v1_1"), 40, 77, 4, 4.0, .14, wet=.28)
    notes("horn", layer(b + "F Horn/stac/*.wav", "v3_rr1", "v2_rr1", "v1_rr1"), 40, 77, 6, .7, .16, "t", wet=.28)
    notes("trombone", layer(b + "Tenor Trombone/sus/*.wav", "v3_1", "v2_1"), 36, 72, 4, 4.0, .14, wet=.24)
    notes("trombone", layer(b + "Tenor Trombone/stac/*.wav", "v3_rr1", "v4_rr1"), 36, 72, 6, .7, .17, "t", wet=.24)
    notes("tuba", layer(b + "Tuba/sus/*.wav", "v3_rr1", "v1_rr1"), 28, 60, 4, 4.0, .17, wet=.2, rate=24000)
    notes("tuba", layer(b + "Tuba/stac/*.wav", "v2_rr1", "v1_rr1", "v3_rr1"), 28, 58, 6, .8, .2, "t", wet=.2, rate=24000)


def percussion():
    """Литавры по нотам и отдельные удары: бочка, малый, тарелки, подвесная, треугольник, бубен, гонг."""
    drums = {}
    for i, note in enumerate((41.5, 46.8, 49.5, 52.4, 54.6), 1):     # основной тон каждого котла
        drums[note] = g.cut(g.load(S + f"Percussion/Timpani/Timpani{i}_Hit_v3_rr1_Sum.wav"), .002, .03)
    for m in range(40, 56, 3):
        n = min(drums, key=lambda k: abs(k - m))
        g.write(f"orch/timpani/s{m}", g.level(g.fade(g.room(g.shift(drums[n], 2 ** ((m - n) / 12))[:SR * 3], .2), 2.4, 1.4), .2, 400), 32000, 2)
    P, Q = S + "Percussion/", S + "VSCO 1 Percussion/"
    for name, f, sec, rms in (("bd1", P + "BDrumNewhit_v6_rr1_Sum.wav", 1.8, .24), ("bd2", P + "BDrumNewhit_v5_rr1_Sum.wav", 1.8, .22), ("sn1", P + "Snare2-HitSN_v7_rr1_Sum.wav", .7, .2), ("sn2", P + "Snare2-HitSN_v5_rr2_Sum.wav", .7, .18),
                              ("cym1", P + "cymbal-crash1_ff_rr1.wav", 3.6, .2), ("cym2", P + "cymbal-crash1_mf_rr2.wav", 3.0, .18), ("sus1", P + "susCymb1-hit_f_rr1.wav", 2.6, .16), ("sus2", P + "susCymb1-hit_mp_rr1.wav", 2.4, .15),
                              ("tri1", P + "Triangle6-Hit_v2_rr1_Sum.wav", 1.6, .11), ("tri2", P + "Triangle6-Hit_v1_rr1_Sum.wav", 1.6, .10), ("tam1", P + "Tamb1-Hit_v2_rr1_Sum.wav", .7, .15), ("tam2", P + "Tamb1-Hit_v1_rr2_Sum.wav", .7, .14), ("gong1", P + "gongHit_f.wav", 4.2, .2)):
        x = g.cut(g.load(f), .002, .05)
        g.write("orch/perc/" + name, g.level(g.fade(g.room(g.hp(x, 35)[:int(SR * sec * 1.1)], .18), sec, sec * .55), rms, 250), 32000, 2)


def upright():
    fs = sorted(glob.glob(K + "upright-piano-KW/samples/*.flac"))
    fs = [f for f in fs if re.search(r"vH", f)] or fs
    b = {}
    for f in fs:
        q = re.match(r"([A-G]#?)(\d)", os.path.basename(f))
        b[NAME[q[1]] + 12 * int(q[2]) + 12] = f
    for m in range(36, 85, 4):
        n = min(b, key=lambda k: abs(k - m))
        x = g.shift(g.cut(g.load(b[n]), .001, .02), 2 ** ((m - n) / 12))
        x = g.squeeze(g.hp(x, 45) / np.abs(x).max(), .2, 30)
        g.write(f"keys/upright/{m}", g.level(g.fade(g.room(x[:SR * 4], .12), 3.0, 1.4), .15, 500), 32000, 2)
    print("upright", len(b))


# ---------------------------------------------------------------- опера
def opera():
    import pyworld as pw
    src = V + "vocalset-vowel-voicebanks/source/vocalset/"
    r = np.random.default_rng(2)
    def learn(who, v):
        """На каждой гласной певец держит три ноты: до, до октавой выше и фа. Вернуть ровную середину каждой."""
        x = g.load(src + f"{who}_long_straight_{v}.wav").astype(np.float64)
        f, t = pw.dio(x, SR, f0_floor=90, f0_ceil=1100)
        f = pw.stonemask(x, f, t, SR)
        m = np.where(f > 0, 69 + 12 * np.log2(np.maximum(f, 1) / 440), 0)
        out, i = [], 0
        while i < len(m):
            j = i
            while m[i] and j < len(m) and m[j] and abs(m[j] - np.median(m[max(i, j - 40):j + 1])) < .8: j += 1
            if j - i > 260:
                y = x[int(t[i + 30] * SR):int(t[j - 20] * SR)].copy()
                y *= .2 / np.sqrt((y ** 2).mean())
                q, tt = pw.harvest(y, SR, f0_floor=90, f0_ceil=1100)
                out.append((float(np.median(m[i:j])), pw.cheaptrick(y, q, tt, SR), pw.d4c(y, q, tt, SR)))
            i = max(j, i + 1)
        return out
    def sing(sp, ap, src_note, m, sec, male):
        n = int(sec / .005) + 1
        w = len(sp) - 24
        idx = 12 + (w - 1 - np.abs(np.arange(n) % (2 * w - 2) - (w - 1)))                           # туда и обратно по спетой ноте: без стыков
        S_, A_ = sp[idx].copy(), ap[idx].copy()
        d = m - src_note
        warp = 2 ** (np.clip(d, -12, 20) / 12 * (.22 if d > 0 else .12))                            # выше нота — чуть короче рот: форманты едут следом
        bins = np.arange(S_.shape[1]) / warp
        i0 = np.minimum(bins.astype(int), S_.shape[1] - 2)
        fr = bins - i0
        L = np.log(S_ + 1e-16)
        S_ = np.exp(L[:, i0] * (1 - fr) + L[:, i0 + 1] * fr)
        hz = np.arange(S_.shape[1]) * SR / 2 / (S_.shape[1] - 1)
        ring = 2850 if male else 3250                                                               # певческая форманта: ею голос слышно поверх оркестра
        S_ *= 10 ** ((6.5 if male else 3.5) * np.exp(-((hz - ring) / 620) ** 2) / 10)
        S_ *= 10 ** (-np.clip((hz - 6500) / 2500, 0, 3) * .8)
        t = np.arange(n) * .005
        deep = np.clip((t - .18) / .45, 0, 1) * (.48 if male else .55)
        rate = 5.3 if male else 5.7
        ph = 2 * np.pi * np.cumsum(rate * (1 + .05 * np.sin(2 * np.pi * .7 * t + m))) * .005
        drift = np.convolve(r.standard_normal(n + 60), np.hanning(60) / 30, "same")[:n] * .035
        scoop = -.55 * np.exp(-t / .055)
        f = HZ(m + deep * np.sin(ph) + drift + scoop)
        y = pw.synthesize(f.copy(order="C"), np.ascontiguousarray(S_), np.ascontiguousarray(np.clip(A_ * .9, 0, 1)), SR)
        e = np.interp(np.arange(len(y)) / SR, [0, .03, .16, .5, sec], [0, .35, .86, 1, .92]) * (1 + .07 * np.interp(np.arange(len(y)) / SR, t, deep * np.sin(ph + .6)))
        return y * e
    for sex, who, lo, hi in (("f", "f3", 57, 90), ("m", "m7", 43, 73)):
        for v in "aeo":
            a = learn(who, v) or learn("m3", v)
            for m in range(lo, hi, 4):
                note, sp, ap = min(a, key=lambda q: abs(q[0] - m) + (q[0] > m) * 2)
                y = sing(sp, ap, note, m, 3.6, sex == "m")
                y = g.room(np.pad(g.hp(y, 90), (0, 3000)), .30)
                g.write(f"orch/opera/{sex}{v}{m}", g.level(g.fade(y, 3.6, .5), .15, 900), 32000, 3)
    print("опера готова")


if __name__ == "__main__":
    for f in (strings, winds, brass, percussion, upright, opera):
        if len(sys.argv) < 2 or f.__name__ in sys.argv[1:]:
            f()
    g.index()
