#!/usr/bin/env python3
"""Звуки «Группы»: живые записи (CC0) -> примочка -> усилитель -> колонка -> короткие .ogg и sounds.json.

Записи берутся из открытых библиотек с лицензией CC0 (папка с ними — первый аргумент):
  sfzinstruments/karoryfer.black-and-green-guitars, karoryfer.black-and-blue-basses, virtuosity_drums, body_percussion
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
D = SRC + "/virtuosity_drums/Samples"
C = SRC + "/body_percussion/Samples/body"
NAMES = ["c", "db", "d", "eb", "e", "f", "gb", "g", "ab", "a", "bb", "b"]


def name(midi):
    return "%s%d" % (NAMES[midi % 12], midi // 12)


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


def mix(kind, file, **w):
    """Свести микрофоны: ближний, общий, над тарелками."""
    out = None
    for mic, k in w.items():
        x = load(f"{D}/{mic}/{kind}/{mic}_{file}.flac")
        x = x / np.abs(x).max() * k
        out = x.copy() if out is None else out[:min(len(out), len(x))] + x[:min(len(out), len(x))]
    return cut(out, 0.001, 0.05)


def punch(x, drive=1.6):
    x = x / np.abs(x).max()
    return clip(x, drive)


def done(x, sec, top, tail=0.3):
    x = fade(x, sec, tail)
    return x / np.abs(x).max() * top


def drums():
    for i in (1, 2):
        k = mix("kick", f"kick_snoff_vl4_rr{i}", kickmic=1.0, mid=0.25)
        k = shift(k, 0.86)
        n = np.arange(len(k)) / SR
        k = k / np.abs(k).max()
        body = np.sin(2 * np.pi * (52 * n + 5.5 * (1 - np.exp(-n * 26)) / 1.0)) * np.exp(-n * 11)
        k = punch(eq(k * np.exp(-n * 6), (60, 1.0, 4), (300, 0.9, -7), (3200, 0.9, 7)) + 0.75 * body, 1.7)
        write(f"drums/kick{i}", done(k, 0.5, 0.95))
        s = mix("snare", f"snare_center_vl{29 + i - 1}", snaremic=1.0, oh=0.35, mid=0.3)
        s = room(punch(eq(s, (190, 1.0, 4), (500, 1.0, -3), (4500, 0.8, 4)), 2.0), 0.18)
        write(f"drums/snare{i}", done(s, 0.55, 0.85))
        h = mix("hh", f"hh_closed_vl{i + 2}_rr{i}", mid=0.6, oh=1.0)
        write(f"drums/hat{i}", done(hp(h, 350), 0.28, 0.5, 0.15))
        o = mix("hh", f"hh_open_vl3_rr{i}", mid=0.6, oh=1.0)
        write(f"drums/open{i}", done(hp(o, 300), 1.3, 0.52, 0.8))
        c = mix("crash", f"crash_crash_vl3_rr{i}", mid=0.6, oh=1.0)
        write(f"drums/crash{i}", done(hp(c, 220), 2.8, 0.62, 1.6))
    write("drums/ghost1", done(mix("snare", "snare_center_vl12", snaremic=1.0, oh=0.3), 0.3, 0.5))
    write("drums/pedal1", done(hp(mix("hh", "hh_pedal_vl3_rr1", mid=0.6, oh=1.0), 300), 0.25, 0.4, 0.15))
    write("drums/stick1", done(mix("snare", "snare_crossstick_vl9", snaremic=1.0, oh=0.4), 0.22, 0.7, 0.12))
    for n, kind, file, k in (("tom1", "htom", "htom_center_vl14", 1.0), ("tom2", "ltom", "ltom_center_vl14", 1.12), ("tom3", "ltom", "ltom_center_vl15", 0.84)):
        x = shift(mix(kind, file, mid=1.0, oh=0.4), k)
        write(f"drums/{n}1", done(room(punch(eq(x, (110, 0.9, 3), (400, 0.9, -4), (3500, 0.9, 4)), 1.7), 0.1), 0.9, 0.85, 0.5))
    write("drums/ride1", done(hp(mix("ride", "ride_ride_vl3_rr1", mid=0.6, oh=1.0), 300), 1.8, 0.45, 1.2))
    write("drums/bell1", done(hp(mix("ride", "ride_bell_vl3_rr1", mid=0.6, oh=1.0), 300), 1.5, 0.45, 1.0))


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


for part in (guitar, bass, drums, crowd, small):
    part()

ev = {}
for p in sorted(made):
    group = p.split("/")[0]
    m = re.fullmatch(r"(drums|crowd)/([a-z]+\d?)(\d)", p)
    key = p.replace("/", ".") if not m else f"{m[1]}.{m[2]}"
    far = {"guitar": 48, "bass": 48, "drums": 48, "crowd": 24, "amp": 12}[group]
    e = ev.setdefault(key, {"sounds": [], "subtitle": f"subtitles.gruppa.{group}"})
    e["sounds"].append({"name": "gruppa:" + p, "attenuation_distance": far})
json.dump(ev, open(OUT + "/sounds.json", "w"), indent=1)
size = sum(os.path.getsize(f"{OUT}/sounds/{p}.ogg") for p in made)
print(len(made), "файлов,", size // 1024, "КБ,", len(ev), "событий")
