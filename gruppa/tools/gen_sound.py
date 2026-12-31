#!/usr/bin/env python3
"""Звуки «Группы»: живые записи (CC0 и CC-BY 4.0) -> примочка -> усилитель -> колонка -> короткие .ogg и sounds.json.

Записи берутся из открытых библиотек (папка с ними — первый аргумент):
  sfzinstruments/karoryfer.black-and-green-guitars, karoryfer.black-and-blue-basses, karoryfer.big-rusty-drums, body_percussion;
  sfzinstruments/DrumGizmo.MuldjordKit — CC-BY 4.0, Lars Muldjord
Готовые .ogg уже лежат в моде, запускать заново нужно, только если хочется другой звук.
"""
import json, os, re, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from scipy.signal import butter, sosfilt, lfilter, resample_poly

SRC = sys.argv[1] if len(sys.argv) > 1 else "/home/claude/snd"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/gruppa")
SR = 44100
G = SRC + "/karoryfer.black-and-green-guitars/Samples/black"
B = SRC + "/karoryfer.black-and-blue-basses/Samples/darkblack"
C = SRC + "/body_percussion/Samples/body"
NAMES = ["c", "db", "d", "eb", "e", "f", "gb", "g", "ab", "a", "bb", "b"]


def name(midi):
    return "%s%d" % (NAMES[midi % 12], midi // 12)


import functools


@functools.lru_cache(maxsize=4000)
def load(f, sr=SR):
    r = subprocess.run(["ffmpeg", "-v", "error", "-i", f, "-ac", "1", "-ar", str(sr), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(r, np.float32).astype(np.float64)


def cut(x, pre=0.002, level=0.04):
    """Срезать тишину перед ударом: иначе игра отвечала бы с задержкой."""
    i = int(np.argmax(np.abs(x) > level * np.abs(x).max())) - int(pre * SR)
    x = x[max(0, i):].copy()
    n = int(0.001 * SR)
    x[:n] *= np.linspace(0, 1, n)
    return x


def fade(x, sec, tail=0.35):
    n = int(sec * SR)
    x = np.pad(x, (0, max(0, n - len(x))))[:n].copy()
    t = int(min(tail, sec * 0.8) * SR)
    x[-t:] *= np.cos(np.linspace(0, np.pi / 2, t)) ** 1.5
    return x


def shift(x, k):
    """Сдвиг высоты: k > 1 выше."""
    if abs(k - 1) < 1e-5:
        return x
    i = np.arange(0, len(x) - 1, k)
    a = i.astype(int)
    return x[a] + (x[a + 1] - x[a]) * (i - a)


def peak(f, q, db):
    a, w = 10 ** (db / 40), 2 * np.pi * f / SR
    al, c = np.sin(w) / (2 * q), np.cos(w)
    b = np.array([1 + al * a, -2 * c, 1 - al * a])
    d = np.array([1 + al / a, -2 * c, 1 - al / a])
    return b / d[0], d / d[0]


def eq(x, *bands):
    for f, q, db in bands:
        b, a = peak(f, q, db)
        x = lfilter(b, a, x)
    return x


def hp(x, f, n=2):
    return sosfilt(butter(n, f, "high", fs=SR, output="sos"), x)


def lp(x, f, n=2):
    return sosfilt(butter(n, f, "low", fs=SR, output="sos"), x)


def clip(x, gain, bias=0.0):
    """Ламповый перегруз с передискретизацией, чтобы не было цифрового песка."""
    y = resample_poly(x, 4, 1) * gain
    y = np.tanh(y + bias) - np.tanh(bias)
    return resample_poly(y, 1, 4)[:len(x)]


def env(x, ms):
    k = np.exp(-1 / (ms / 1000 * SR))
    return lfilter([1 - k], [1, -k], np.abs(x))


def squeeze(x, amount, ms=25):
    e = env(x, ms) + 1e-4
    return x * (e / e.max()) ** (-amount)


ROOM = None


def room(x, wet, sec=0.5):
    """Чуть-чуть воздуха: короткий хвост комнаты."""
    global ROOM
    if ROOM is None:
        r = np.random.default_rng(5)
        n = int(0.8 * SR)
        ROOM = lp(hp(r.standard_normal(n), 250), 4200) * np.exp(-np.arange(n) / (0.11 * SR))
        ROOM[:int(0.012 * SR)] = 0
        ROOM /= np.sqrt((ROOM ** 2).sum())
    n = len(x) + len(ROOM)
    y = np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(ROOM, n), n)[:len(x)]
    return x + wet * y


def cabinet(x, top):
    x = hp(x, 78, 2)
    x = eq(x, (115, 1.0, 3.0), (420, 0.9, -3.0), (1500, 0.8, 1.5), (2700, 1.1, 5.0))
    return lp(x, top, 4)


def amp(x, tone):
    """x — «прямой» звук с датчика, уже выровненный по громкости (пик около 1)."""
    if tone == 0:
        y = clip(squeeze(x, 0.18), 0.9, 0.08)
        y = room(cabinet(eq(y, (220, 0.8, -1.5), (4200, 0.9, 3)), 6800), 0.16)
    elif tone == 1:
        y = clip(eq(hp(x, 95), (850, 0.7, 3.5)), 7.0, 0.18)
        y = clip(y, 1.3)
        y = room(cabinet(y, 5400), 0.10)
    else:
        y = clip(eq(hp(x, 130), (900, 0.6, 5)), 22.0, 0.12)
        y = clip(lp(hp(y, 70), 7500), 2.2, 0.05)
        y = room(cabinet(eq(y, (500, 0.8, -2.5)), 4900), 0.08)
    return y


def level(x, rms, ms=350, top=0.93):
    n = int(ms / 1000 * SR)
    x = x * rms / (np.sqrt((x[:n] ** 2).mean()) + 1e-9)
    m = np.abs(x).max()
    return x if m < top else np.tanh(x / m * 1.2) / np.tanh(1.2) * top


def write(path, x, sr=SR, q=3):
    f = os.path.join(OUT, "sounds", path + ".ogg")
    os.makedirs(os.path.dirname(f), exist_ok=True)
    x = np.clip(x, -1, 1).astype(np.float32)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-ar", str(sr), "-map_metadata", "-1",
                    "-c:a", "libvorbis", "-q:a", str(q), f], input=x.tobytes(), check=True)
    made.append(path)


made = []

# ---------------------------------------------------------------- строй: каждую запись подгоняем до цента
def detune(x, midi):
    s = x[6000:6000 + 16384]
    s = np.pad(s, (0, 16384 - len(s))) * np.hanning(16384)
    n = 1 << 17
    sp, best = np.abs(np.fft.rfft(s, n)), (-1, 0)
    for c in np.linspace(-0.45, 0.45, 181):
        f = 440 * 2 ** ((midi + c - 69) / 12)
        v = sum(np.log1p(sp[int(round(f * h * n / SR))]) for h in range(1, 7) if f * h < 9000)
        if v > best[0]:
            best = (v, c)
    return best[1]


CACHE = {}


def string(midi, kind="ord", rr=1):
    k = (midi, kind, rr)
    if k not in CACHE:
        m = min(midi, 84)
        f = f"{G}/ord/twang_{name(m)}_f_rr{rr}.wav" if kind == "ord" else f"{G}/stac/staccato_{name(m)}_rr1.wav"
        x = cut(load(f))
        c = detune(x, m) if kind == "ord" else 0
        x = shift(x, 2 ** ((midi - m - c) / 12))
        CACHE[k] = x / np.abs(x[:SR // 2]).max()
    return CACHE[k]


def strum(notes, step, kind, sec, up=False):
    order = list(reversed(notes)) if up else notes
    out = np.zeros(int(sec * SR) + SR)
    for i, m in enumerate(order):
        x, at = string(m, kind, 2 if up and kind == "ord" and m <= 84 else 1), int(i * step * SR)
        x = x[:len(out) - at]
        out[at:at + len(x)] += x * (0.9 if up else 1.0) * (1 - 0.05 * i)
    return out / 2.2


TONES = ["clean", "crunch", "lead"]
RMS = [0.15, 0.17, 0.17]


def voicing(root, q):
    """Аппликатура, как на настоящем грифе: от шестой струны или от пятой."""
    t = 4 if q == "maj" else 3
    if q == "pow":
        return [root, root + 7, root + 12]
    if root < 45:
        return [root, root + 7, root + 12, root + 12 + t, root + 19, root + 24]
    return [root, root + 7, root + 12, root + 12 + t, root + 19]


def guitar():
    for t, tone in enumerate(TONES):
        sr = 32000 if t == 0 else 24000
        for m in range(40, 87, 2):
            sec = 3.2 if m < 70 else 2.6
            write(f"guitar/{tone}/n{m}", level(fade(amp(string(m), t), sec, 0.9), RMS[t]), sr)
        for m in range(40, 77, 4):
            write(f"guitar/{tone}/m{m}", level(fade(amp(string(m, "stac"), t), 0.32, 0.2), RMS[t] * 0.9, 90), sr)
        for r in range(40, 52, 2):
            for q in (("pow",) if t == 2 else ("maj", "min")):
                v = voicing(r, q)
                write(f"guitar/{tone}/d{r}_{q}", level(fade(amp(strum(v, 0.011, "ord", 3.4), t), 3.4, 1.1), RMS[t] * 1.1), sr)
                write(f"guitar/{tone}/u{r}_{q}", level(fade(amp(strum(v[-4:], 0.008, "ord", 2.4, True), t), 2.4, 0.9), RMS[t] * 0.9), sr)
            write(f"guitar/{tone}/c{r}_pow", level(fade(amp(strum(voicing(r, "pow"), 0.004, "stac", 0.4), t), 0.34, 0.2), RMS[t] * 1.05, 90), sr)


def bass():
    for t, tone in enumerate(("clean", "drive")):
        def run(x):
            x = squeeze(x, 0.2)
            if t:
                x = 0.55 * lp(x, 260) * 1.6 + 0.5 * clip(eq(hp(x, 180), (900, 0.7, 4)), 9, 0.15)
            else:
                x = clip(x, 1.1, 0.05)
            return lp(eq(hp(x, 32), (85, 0.9, 3), (330, 0.9, -3.5), (1500, 0.9, 3)), 4300, 3)
        for m in range(28, 63, 2):
            x = cut(load(f"{B}/reg/darkblack_{name(m)}_f_rr1.wav"))
            x = shift(x, 2 ** (-detune(x, m) / 12))
            write(f"bass/{tone}/n{m}", level(fade(run(x / np.abs(x).max()), 2.8, 0.9), 0.25), 24000)
        for m in range(28, 62, 4):
            x = cut(load(f"{B}/stac/darkblack_{name(m)}_stac_rr1.wav"))
            write(f"bass/{tone}/m{m}", level(fade(run(x / np.abs(x).max()), 0.3, 0.15), 0.23, 120), 24000)


def punch(x, drive=1.6):
    x = x / np.abs(x).max()
    return clip(x, drive)


def done(x, sec, top, tail=0.3):
    x = fade(x, sec, tail)
    return x / np.abs(x).max() * top


MK = SRC + "/DrumGizmo.MuldjordKit/DrumGizmo/MuldjordKit/Samples"
RK = SRC + "/karoryfer.big-rusty-drums/Samples"


def gather(files, **w):
    """Свести микрофоны одного удара: files — {микрофон: файл}, w — громкость каждого; время общее, фаза не едет."""
    out = np.zeros(6 * SR)
    for mic, k in w.items():
        x = load(files[mic])[:len(out)]
        out[:len(x)] += x * k
    return out


def takes(main):
    """Все удары, от тихого к сильному, по главному микрофону."""
    p = {f: np.abs(load(f)[:SR]).max() for f in main}
    return sorted(main, key=p.get)


def pick(lst, lo, hi, n):
    """n разных ударов из части списка, без самых крайних."""
    a, b = int(len(lst) * lo), max(int(len(lst) * hi), int(len(lst) * lo) + 1)
    return [lst[min(len(lst) - 1, a + int((i + .5) * (b - a) / n))] for i in range(n)]


def tail(x, sec, tau):
    n = np.arange(len(x)) / SR
    return x * np.where(n < sec, 1, np.exp(-(n - sec) / tau))


def gated(x, wet, sec=0.16):
    """Комната, которая резко обрывается: малый звучит больше, но не мажет."""
    y = room(x, 1.0) - x
    y = y * np.exp(-np.maximum(0, np.arange(len(y)) / SR - sec) * 28)
    return x + wet * y / (np.abs(y).max() + 1e-9) * np.abs(x).max()


def metal():
    import glob
    def files(d, mics):
        out = {}
        for f in glob.glob(f"{MK}/{d}/*.flac"):
            n, _, mic = os.path.basename(f)[:-5].split("-", 2)
            out.setdefault(int(n), {})[mic] = f
        return [v for v in out.values() if all(m in v for m in mics)]

    def layers(d, main, lo_hi, n, mics):
        fs = files(d, mics)
        order = takes([f[main] for f in fs])
        by = {f[main]: f for f in fs}
        return [[by[q] for q in pick(order, lo, hi, n)] for lo, hi in lo_hi]

    for name_, d, mic, amb in (("kick", "KdrumR", "KdrumR", "AmbR"), ("kick2", "KdrumL", "KdrumL", "AmbL")):
        oh = "OHR" if d == "KdrumR" else "OHL"
        for l, group in enumerate(layers(d, mic, ((.15, .45), (.6, .97)), 4, (mic, "Trigger", oh, amb))):
            for i, f in enumerate(group):
                k = cut(gather(f, **{mic: 1.0, "Trigger": .45, oh: .22, amb: .30}), 0.001, 0.06)
                k = k / np.abs(k).max()
                n = np.arange(len(k)) / SR
                sub = np.sin(2 * np.pi * (54 * n + 4.2 * (1 - np.exp(-n * 34)))) * np.exp(-n * 13)
                k = tail(eq(hp(k, 32), (60, 1.0, 5), (330, .8, -9), (2600, 1.0, 3), (5200, .8, 9 if l else 5)), .09, .07) + .55 * sub
                write(f"drums/metal/{name_}{l + 1}_{i + 1}", done(punch(k, 2.0), .38, .95, .15))
    sm = ("Snare_top", "Snare_bottom", "OHL", "OHR", "AmbL")
    for l, group in enumerate(layers("Snare", "Snare_top", ((.03, .2), (.4, .62), (.78, .99)), 4, sm)):
        for i, f in enumerate(group):
            x = cut(gather(f, Snare_top=1.0, Snare_bottom=-.45, OHL=.45, OHR=.45, AmbL=.8), .001, .06)
            x = eq(hp(x, 90), (195, 1.0, 5), (480, .9, -5), (1100, 1.0, 2), (5200, .7, 6))
            x = gated(punch(x, 2.4 if l == 2 else 1.7), .30 if l else .12)
            write(f"drums/metal/snare{l + 1}_{i + 1}", done(tail(x, .16, .11), .6, .88))
    for out, d in (("tom1", "Tom1"), ("tom2", "Tom2"), ("tom4", "Tom3"), ("tom3", "Tom4")):
        for l, group in enumerate(layers(d, d, ((.2, .5), (.65, .99)), 2, (d, "OHL", "OHR", "AmbL"))):
            for i, f in enumerate(group):
                x = cut(gather(f, **{d: 1.0, "OHL": .3, "OHR": .3, "AmbL": .5}), .001, .06)
                x = gated(punch(eq(hp(x, 50), (95 if out in ("tom3", "tom4") else 130, 1.0, 5), (420, .8, -8), (3800, .8, 7)), 1.9), .18, .24)
                write(f"drums/metal/{out}{l + 1}_{i + 1}", done(tail(x, .3, .22), 1.1, .9, .5))
    for out, d, sec, top, sp in (("crash", "CrashL", 3.0, .60, 1), ("crash2", "CrashR", 3.0, .60, 1.06), ("china", "China", 2.2, .60, 1), ("splash", "CrashR", .95, .5, 1.55)):
        for i, f in enumerate(layers(d, "OHL", ((.6, .99),), 2, ("OHL", "OHR", "AmbL"))[0]):
            x = shift(cut(gather(f, OHL=1.0, OHR=1.0, AmbL=.35), .001, .05), sp)
            x = eq(hp(x, 260 if sp < 1.5 else 500), (3500, .8, 2), (9000, .8, 3))
            write(f"drums/metal/{out}1_{i + 1}", done(np.tanh(x / np.abs(x).max() * 1.7), sec, top, sec * .6))
    for l, group in enumerate(layers("HihatClosed", "Hihat", ((.2, .5), (.65, .98)), 4, ("Hihat", "OHL"))):
        for i, f in enumerate(group):
            write(f"drums/metal/hat{l + 1}_{i + 1}", done(eq(hp(cut(gather(f, Hihat=.8, OHL=.6), .001, .05), 420), (8000, .8, 3)), .2, .46, .12))
    for i, f in enumerate(layers("HihatOpen", "Hihat", ((.65, .98),), 2, ("Hihat", "OHL"))[0]):
        x = hp(cut(gather(f, Hihat=.8, OHL=.6), .001, .05), 380)
        write(f"drums/metal/open1_{i + 1}", done(x, 1.3, .5, .8))
        write(f"drums/metal/half1_{i + 1}", done(tail(np.tanh(x / np.abs(x).max() * 1.5), .12, .16), .6, .5, .3))
    for i, f in enumerate(layers("HihatClosed", "Hihat", ((.0, .15),), 2, ("Hihat", "OHL"))[0]):
        write(f"drums/metal/pedal1_{i + 1}", done(lp(hp(cut(gather(f, Hihat=.9, OHL=.3), .001, .05), 300), 7000), .16, .34, .1))
    for out, d, lv in (("ride", "RideR", ((.2, .5), (.65, .98))), ("bell", "RideRBell", ((.5, .98),))):
        for l, group in enumerate(layers(d, "RideR", lv, 2, ("RideR", "OHR"))):
            for i, f in enumerate(group):
                write(f"drums/metal/{out}{l + 1}_{i + 1}", done(eq(hp(cut(gather(f, RideR=.7, OHR=.8), .001, .05), 320), (5000, .8, 3)), 1.7, .44, 1.1))


def raw():
    def files(d, mics):
        names = sorted(set.intersection(*(set(os.listdir(f"{RK}/{d}/{m}")) for m in mics)))
        return [{m: f"{RK}/{d}/{m}/{n}" for m in mics} for n in names]

    def layers(d, lo_hi, n, mics):
        fs = files(d, mics)
        by = {f[mics[0]]: f for f in fs}
        order = takes(list(by))
        return [[by[q] for q in pick(order, lo, hi, n)] for lo, hi in lo_hi]

    grit = lambda x, g: lp(clip(x / np.abs(x).max(), g, .1), 11000)
    for name_, a, sp in (("kick", 0, 1.0), ("kick2", 1, 1.03)):
        for l, group in enumerate(layers("kick_24/kick", ((.25, .5), (.65, .99)), 8, ("kick", "oh", "sn"))):
            for i, f in enumerate(group[a::2]):
                k = shift(cut(gather(f, kick=1.0, oh=.8, sn=.35), .001, .06), sp)
                k = tail(eq(hp(k, 34), (68, 1.0, 5), (260, .8, -5), (3000, .9, 5)), .12, .09)
                write(f"drums/raw/{name_}{l + 1}_{i + 1}", done(grit(k, 2.2), .42, .93, .18))
    for l, (d, r) in enumerate((("center", (.05, .25)), ("center", (.5, .75)), ("rimshot", (.55, .99)))):
        for i, f in enumerate(layers("snare_14/" + d, (r,), 4, ("top", "btm", "oh"))[0]):
            x = cut(gather(f, top=1.0, btm=.5, oh=1.1), .001, .06)
            x = eq(hp(x, 110), (230, 1.0, 4), (600, .9, -3), (2200, .9, 3), (6000, .8, 3))
            write(f"drums/raw/snare{l + 1}_{i + 1}", done(tail(room(grit(x, 2.8 if l == 2 else 2.0), .22 if l else .1), .2, .13), .55, .86))
    for out, d in (("tom1", "tom_14"), ("tom2", "tom_15"), ("tom4", "tom_18"), ("tom3", "tom_22")):
        for l, group in enumerate(layers(d + "/center", ((.2, .5), (.65, .99)), 2, ("cl", "oh", "sn"))):
            for i, f in enumerate(group):
                x = cut(gather(f, cl=1.0, oh=.7, sn=.2), .001, .06)
                write(f"drums/raw/{out}{l + 1}_{i + 1}", done(tail(room(grit(eq(hp(x, 45), (110, 1.0, 3), (400, .8, -5), (3000, .8, 4)), 2.0), .12), .35, .25), 1.1, .88, .5))
    for out, d, sec, top, sp in (("crash", "crash_17/cr", 2.8, .6, 1), ("crash2", "crash_sizzle_17/cr", 3.0, .6, 1), ("china", "china_18/cn", 2.2, .6, 1), ("splash", "stack_3_layer/ed", .7, .55, 1.1)):
        for i, f in enumerate(layers(d, ((.6, .99),), 2, ("oh", "cl"))[0]):
            x = hp(shift(cut(gather(f, oh=1.0, cl=.5), .001, .05), sp), 240)
            write(f"drums/raw/{out}1_{i + 1}", done(np.tanh(x / np.abs(x).max() * 2.0), sec, top, sec * .6))
    for l, group in enumerate(layers("hihat_14/cl", ((.2, .5), (.6, .98)), 4, ("cl", "oh"))):
        for i, f in enumerate(group):
            write(f"drums/raw/hat{l + 1}_{i + 1}", done(hp(cut(gather(f, cl=.8, oh=.7), .001, .05), 350), .24, .46, .14))
    for out, d, sec, top in (("open", "open", 1.3, .52), ("half", "ho", .8, .52), ("pedal", "chik", .2, .36)):
        for i, f in enumerate(layers("hihat_14/" + d, ((.6, .98),), 2, ("cl", "oh"))[0]):
            write(f"drums/raw/{out}1_{i + 1}", done(hp(cut(gather(f, cl=.8, oh=.7), .001, .05), 330), sec, top, sec * .6))
    for out, d, lv in (("ride", "rd", ((.2, .5), (.65, .98))), ("bell", "bl", ((.5, .98),))):
        for l, group in enumerate(layers("ride_22/" + d, lv, 2, ("cl", "oh"))):
            for i, f in enumerate(group):
                write(f"drums/raw/{out}{l + 1}_{i + 1}", done(hp(cut(gather(f, cl=.7, oh=.8), .001, .05), 300), 1.7, .44, 1.1))
    x = cut(gather(layers("snare_14/sidestick", ((.6, .98),), 1, ("top", "btm", "oh"))[0][0], top=1.0, oh=.6), .001, .06)
    for kit in ("raw", "metal"):
        write(f"drums/{kit}/stick1_1", done(hp(x, 200), .22, .7, .12))


def drums():
    metal()
    raw()


def endless():
    """Нота, которая тянется сама: кусок устоявшегося звука, склеенный в кольцо точно по периоду."""
    for t, tone in ((1, "crunch"), (2, "lead")):
        for m in range(40, 85, 4):
            y = amp(string(m), t)
            a, n = int(.45 * SR), int(1.25 * SR)
            e = env(y, 60)
            y = y / (e + .05 * e.max())                          # ровная громкость, как при заводке
            per = SR / (440 * 2 ** ((m - 69) / 12))
            best = None
            for k in range(int((n - 900) / per), int((n + 900) / per)):
                q = int(round(k * per))
                c = np.corrcoef(y[a:a + 3000], y[a + q:a + q + 3000])[0, 1]
                if best is None or c > best[0]:
                    best = (c, q)
            q, f = best[1], int(.09 * SR)
            seg = y[a:a + q + f].copy()
            w = np.linspace(0, 1, f)
            seg[:f] = seg[:f] * np.sqrt(w) + seg[q:q + f] * np.sqrt(1 - w)
            seg = seg[:q]
            z = int(np.argmax((seg[:-1] <= 0) & (seg[1:] > 0) & (np.arange(q - 1) > 200)))
            write(f"guitar/{tone}/s{m}", level(np.roll(seg, -z - 1), RMS[t] * .82), 24000)


def squeal():
    """Визжащий флажолет: основной тон почти убран, верхние обертоны заводятся и дрожат."""
    for m in range(40, 69, 4):
        x = string(m)[:int(2.4 * SR)]
        f0 = 440 * 2 ** ((m - 69) / 12)
        n = np.arange(len(x)) / SR
        y = .25 * hp(x, f0 * 2.5, 4)
        for h, g in ((4, .5), (5, 1.0), (6, .45), (8, .3)):
            y = y + .5 * g * sosfilt(butter(2, [f0 * h * .96, f0 * h * 1.04], "band", fs=SR, output="sos"), x) * 6
        y = y / np.abs(y).max()
        y = amp(squeeze(y, .5) / np.abs(squeeze(y, .5)).max(), 2)
        vib = 1 + .011 * np.clip(n / .5, 0, 1) * np.sin(2 * np.pi * 6.2 * n)
        p = np.clip(np.cumsum(vib), 0, len(y) - 2)
        i = p.astype(int)
        y = y[i] + (y[i + 1] - y[i]) * (p - i)
        write(f"guitar/lead/q{m}", level(fade(y, 2.2, .9), RMS[2] * .95), 24000)


def crowd():
    r = np.random.default_rng(12)
    import glob
    cl = [cut(load(f)) for f in sorted(glob.glob(C + "/*handclap*")) + sorted(glob.glob(C + "/*fingerclap*"))]
    cl = [c / np.abs(c).max() for c in cl]
    for i in range(3):
        write(f"crowd/clap{i + 1}", done(room(hp(cl[3 + i * 2], 300), 0.25), 0.3, 0.55, 0.15))
    for v in range(2):                                      # аплодисменты: четыре десятка людей, каждый в своём темпе
        n = int(5.0 * SR)
        y = np.zeros(n + SR)
        for _ in range(42):
            t, step = r.uniform(0, 0.5), r.uniform(0.17, 0.30)
            tone, vol, stop = r.uniform(0.85, 1.2), r.uniform(0.25, 1.0), r.uniform(2.8, 4.7)
            while t < stop:
                c = shift(cl[r.integers(len(cl))], tone * r.uniform(0.97, 1.03))[:SR // 3]
                a = int(t * SR)
                y[a:a + len(c)] += c * vol * r.uniform(0.7, 1.0) * min(1, (stop - t) * 1.5)
                t += step * r.uniform(0.9, 1.1)
        y = room(lp(hp(y[:n], 350), 8500), 0.5)
        write(f"crowd/applause{v + 1}", done(np.tanh(y / np.abs(y).max() * 2.2), 5.0, 0.6, 1.2), 32000)


def small():
    n = np.arange(int(0.09 * SR)) / SR
    r = np.random.default_rng(3)
    k = hp(r.standard_normal(len(n)), 900) * np.exp(-n * 900) * 0.5 + np.sin(2 * np.pi * 1900 * n) * np.exp(-n * 220) * 0.5
    k[int(0.028 * SR):] += (np.sin(2 * np.pi * 1300 * n) * np.exp(-n * 260))[:len(n) - int(0.028 * SR)] * 0.5
    write("amp/knob", done(k, 0.09, 0.5, 0.03))
    n = np.arange(int(0.55 * SR)) / SR                      # воткнули провод
    p = np.sin(2 * np.pi * 70 * n) * np.exp(-n * 45) + 0.35 * np.sign(np.sin(2 * np.pi * 50 * n)) * np.exp(-n * 9) * (n > 0.03)
    write("amp/plug", done(lp(p + 0.2 * r.standard_normal(len(n)) * np.exp(-n * 60), 2500), 0.55, 0.45, 0.3))


for part in (guitar, endless, squeal, bass, drums, crowd, small):
    part()

ev = {}
for p in sorted(made):
    group = p.split("/")[0]
    m = re.fullmatch(r"(crowd)/([a-z]+)(\d)", p)
    key = p.replace("/", ".") if not m else f"{m[1]}.{m[2]}"
    far = {"guitar": 48, "bass": 48, "drums": 48, "crowd": 24, "amp": 12}[group]
    e = ev.setdefault(key, {"sounds": [], "subtitle": f"subtitles.gruppa.{group}"})
    e["sounds"].append({"name": "gruppa:" + p, "attenuation_distance": far})
json.dump(ev, open(OUT + "/sounds.json", "w"), indent=1)
size = sum(os.path.getsize(f"{OUT}/sounds/{p}.ogg") for p in made)
print(len(made), "файлов,", size // 1024, "КБ,", len(ev), "событий")
