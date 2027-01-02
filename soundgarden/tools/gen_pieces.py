#!/usr/bin/env python3
"""Ноты для пульта дирижёра: записи Mutopia Project (.ly -> lilypond -> .mid) раскладываются на оркестр мода.

  SOUNDGARDEN_MIDI — папка с .mid, собранными lilypond из github.com/MutopiaProject/MutopiaProject.
Почти всё там отдано в общественное достояние (CC0); Канон Пахельбеля набрал Michael Fischer v. Mollard, «Ночь на Лысой горе» — Robert Clausecker (обе CC BY 4.0).
Фортепианные переложения оркестрованы здесь же. Готовые .mid лежат в ресурсах мода."""
import os, sys
import mido

SRC = os.environ.get("SOUNDGARDEN_MIDI", "/home/claude/snd4/midi") + "/"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/orchestra/resources/soundgarden_pieces/")
VL, VA, VC, CB, PIZZ, HARP, TIMP, CHOIR, TRP, TRB, TUBA, HORN, OB, FAG, CL, FL, PIANO = 40, 41, 42, 43, 45, 46, 47, 52, 56, 57, 58, 60, 68, 70, 71, 73, 0
PERC = -1
BD, SN, CYM, TRI, TAM = 36, 38, 49, 81, 54


def load(name):
    """Дорожки файла: списки (начало, конец, нота, сила) в четвертях."""
    m = mido.MidiFile(SRC + name + "-1.mid")
    out = []
    for t in m.tracks:
        at, on, l = 0, {}, []
        for x in t:
            at += x.time
            if x.type == "note_on" and x.velocity:
                on.setdefault((x.channel, x.note), []).append((at, x.velocity))
            elif x.type in ("note_off", "note_on") and on.get((x.channel, x.note)):
                s, v = on[(x.channel, x.note)].pop(0)
                l.append((s / m.ticks_per_beat, at / m.ticks_per_beat, x.note, v))
        if l:
            out.append(sorted(l))
    return out


def cut(l, a, b=1e9, to=0):
    return [(s - a + to, min(e, b) - a + to, n, v) for s, e, n, v in l if a - 1e-3 <= s < b - 1e-3]


def up(l, k, lo=0, hi=127):
    r = []
    for s, e, n, v in l:
        n += k
        while n < lo: n += 12
        while n > hi: n -= 12
        r.append((s, e, n, v))
    return r


def loud(l, k):
    return [(s, e, n, max(1, min(127, int(v * k)))) for s, e, n, v in l]


def when(l, *spans):
    return [x for x in l if any(a <= x[0] < b for a, b in spans)]


def chords(l):
    g = {}
    for x in l:
        g.setdefault(round(x[0], 3), []).append(x)
    return [sorted(v, key=lambda x: x[2]) for _, v in sorted(g.items())]


def top(l):
    return [c[-1] for c in chords(l)]


def low(l):
    return [c[0] for c in chords(l)]


def voice(l, i):
    """i-я сверху нота каждого созвучия, если она есть."""
    return [c[-1 - i] for c in chords(l) if len(c) > i]


def legato(l, most=4.0):
    """Тянуть ноту до следующей, но не дольше most."""
    l = sorted(l)
    return [(s, max(e, min(l[i + 1][0] if i + 1 < len(l) else e, s + most)), n, v) for i, (s, e, n, v) in enumerate(l)]


def thin(l, step):
    """Не чаще одной ноты на step четвертей: медь не строчит шестнадцатыми."""
    r, last = [], -9
    for x in sorted(l):
        if x[0] - last >= step - 1e-3:
            r.append(x)
            last = x[0]
    return legato(r, step)


def drum(kind, pattern, a, b, bar, v=90):
    """Рисунок ударных: доли такта через запятую."""
    r, t = [], a
    while t < b - 1e-3:
        r += [(t + p, t + p + .25, kind, v) for p in pattern if t + p < b - 1e-3]
        t += bar
    return r


METER = dict(anitra=(3, 4), brindisi=(3, 8), elise=(3, 8), gymno=(3, 4), clair=(9, 8), blitz=(2, 4), turca=(2, 4), rag=(2, 4), napoli=(2, 4), fate=(2, 4))


def save(name, parts, tempo, end=None):
    """parts: (имя, программа, ноты); tempo: [(четверть, темп)]."""
    Q = 480
    m = mido.MidiFile(ticks_per_beat=Q)
    t = mido.MidiTrack()
    a, b = METER.get(name, (4, 4))
    t.append(mido.MetaMessage("time_signature", numerator=a, denominator=b, time=0))
    last = 0
    for q, bpm in tempo:
        t.append(mido.MetaMessage("set_tempo", tempo=int(mido.bpm2tempo(bpm)), time=int(round(q * Q)) - last))
        last = int(round(q * Q))
    m.tracks.append(t)
    ch, n = 0, 0
    for title, prog, l in parts:
        l = [x for x in l if end is None or x[0] < end - 1e-3]
        if not l:
            continue
        t = mido.MidiTrack()
        c = 9 if prog == PERC else ch
        if prog != PERC:
            ch = (ch + 1) % 15
            ch += ch == 9
        t.append(mido.Message("program_change", program=max(0, prog), channel=c, time=0))
        ev = []
        seen = {}
        for s, e, p, v in sorted(l):
            if end is not None: e = min(e, end)
            k = (round(s * Q), p)
            if k in seen: continue
            seen[k] = 1
            ev += [(int(round(s * Q)), 1, p, v), (max(int(round(s * Q)) + 20, int(round(e * Q)) - 6), 0, p, 0)]
        ev.sort()
        at = 0
        for s, on, p, v in ev:
            t.append(mido.Message("note_on" if on else "note_off", note=p, velocity=v if on else 0, channel=c, time=s - at))
            at = s
        n += len(l)
        m.tracks.append(t)
    os.makedirs(OUT, exist_ok=True)
    m.save(OUT + name + ".mid")
    print("%-10s %3d с, партий %2d, нот %5d, %3d КБ" % (name, m.length, len(m.tracks) - 1, n, os.path.getsize(OUT + name + ".mid") // 1024))


def slow(bpm, end, by=4, k=.62):
    """Замедление в самом конце."""
    return [(end - by, bpm), (end - by * .6, bpm * (1 + k) / 2), (end - by * .25, bpm * k)]


def norm(tracks, lo=52, hi=108):
    v = sorted(x[3] for t in tracks for x in t)
    a, b = v[len(v) // 20], v[-1 - len(v) // 20]
    return [[(s, e, n, int(max(30, min(120, lo + (q - a) / max(1, b - a) * (hi - lo)))) if b > a else 84) for s, e, n, q in t] for t in tracks]


# ---------------------------------------------------------------- произведения
def king():
    r, l = norm(load("king"))
    E = max(x[1] for x in r + l)
    a, b = E * .36, E * .64
    mel, sub, bas, mid = top(r), voice(r, 1), low(l), voice(l, 0)
    lowmel, himel = [x for x in mel if x[2] < 62], [x for x in mel if x[2] >= 62]
    full = (b, E + 1)
    save("king", [
        ("Фагот", FAG, loud(when(lowmel, (0, b)), 1)), ("Контрабасы", PIZZ, when(up(bas, 0, 28, 50), (0, b))), ("Виолончели", PIZZ, when(up(lowmel, 0, 36, 62), (0, a))),
        ("Скрипки пиццикато", PIZZ, when(himel, (0, a)) + loud(when(sub, (0, a)), .7)), ("Гобой", OB, when(himel, (a * .55, b))), ("Кларнет", CL, loud(when(sub + mid, (a, b)), .8)),
        ("Скрипки I", VL, when(up(mel, 12 * 0, 55), (a, E + 1))), ("Скрипки II", VL, loud(when(up(sub, 0, 55), (a, E + 1)), .85)), ("Виолончели и альты", VC, when(up(mid, 0, 40, 67), (a, E + 1))),
        ("Флейта", FL, when(up(himel, 12, 72, 96), full)), ("Валторна", HORN, loud(thin(when(up(sub, 0, 48, 72), full), .5), .8)), ("Труба", TRP, loud(thin(when(up(mel, 0, 57, 81), full), .5), .86)), ("Тромбон", TRB, loud(thin(when(up(mid, 0, 43, 64), full), .5), .85)),
        ("Туба", TUBA, loud(thin(when(up(bas, 0, 29, 48), full), 1), .9)), ("Контрабасы смычком", CB, when(up(bas, 0, 28, 48), full)),
        ("Литавры", TIMP, loud(thin(when(up(bas, 0, 41, 53), (E * .5, E + 1)), 1), .9)),
        ("Ударные", PERC, drum(BD, (1, 3), b, E * .8, 4, 84) + drum(BD, (1, 3), E * .8, E, 4, 100) + drum(CYM, (1, 3), E * .8, E - 4, 4, 96) + drum(TRI, (0, 1, 2, 3), a, b, 4, 60))],
        [(0, 116), (a * .5, 124), (a, 138), ((a + b) / 2, 150), (b, 164), (E * .76, 182), (E * .88, 200)])


def fate():
    t = norm(load("fate"))
    # экспозиция и сразу кода: от такта 1 до 124 и последние такты
    E = max(x[1] for p in t for x in p)
    names = [("Флейта", FL), ("Гобой", OB), ("Кларнет", CL), ("Фагот", FAG), ("Валторна", HORN), ("Труба", TRP), ("Литавры", TIMP), ("Скрипки I", VL), ("Скрипки II", VL), ("Альты", VA), ("Виолончели", VC), ("Контрабасы", CB)]
    bar = 2.0
    A, tail = 124 * bar, E - 30 * bar
    off = lambda l: cut(l, 0, A) + cut(l, tail, 1e9, A)
    save("fate", [(n, p, off(l) if p != CB else up(off(l), -12, 28, 50)) for (n, p), l in zip(names, t)], [(0, 168), (2 * bar, 92), (2.9 * bar, 200), (4.0 * bar, 92), (5 * bar, 204)])


def nacht():
    a, b, c, d = norm(load("nacht"))
    save("nacht", [("Скрипки I", VL, a), ("Скрипки II", VL, b), ("Альты", VA, c), ("Виолончели", VC, d), ("Контрабасы", CB, up(d, -12, 28, 50))], [(0, 138)] + slow(138, 55 * 4, 3, .75), 55 * 4)


def queen():
    t = norm(load("queen"))
    names = [("Флейта", FL), ("Гобой", OB), ("Фагот", FAG), ("Валторна", HORN), ("Труба", TRP), ("Литавры", TIMP), ("Скрипки I", VL), ("Скрипки II", VL), ("Альты", VA), ("Виолончели", VC), ("Контрабасы", CB), ("Царица ночи", CHOIR)]
    t[5] = up(t[5], -5, 41, 53)
    t[3] = up(t[3], -12)
    t[11] = loud(t[11], 1.25)
    save("queen", [(n, p, l) for (n, p), l in zip(names, t)], [(0, 148)])


def brindisi():
    u, l = norm(load("brindisi"))
    E = max(x[1] for x in u + l)
    mel, sub, third, bas, mid = top(u), voice(u, 1), voice(u, 2), low(l), voice(l, 0)
    # мелодию держит голос: мужской в первом куплете, женский во втором, вместе — в конце
    sing = legato([x for x in up(mel, 0, 60, 84) if x[1] - x[0] > .2], 1.2)
    a, b, c = E * .36, E * .68, E * .07
    save("brindisi", [
        ("Альфред", CHOIR, loud(when(up(sing, -12, 48, 70), (c, a), (b, E + 1)), 1.15)), ("Виолетта", CHOIR, loud(when(sing, (a, E + 1)), 1.15)),
        ("Скрипки I", VL, loud(when(mel, (0, c), (b, E + 1)), 1) + loud(when(up(sub, 0, 55), (c, b)), .6)), ("Скрипки II", VL, loud(up(voice(l, 0), 0, 55, 79), .6)), ("Альты", VA, loud(up(voice(l, 1), 0, 50, 72), .6)),
        ("Флейта", FL, loud(when(up(mel, 12, 72, 96), (0, c), (b, E + 1)), .8)), ("Кларнет", CL, loud(when(up(mel, 0, 55, 82), (a, b)), .55)), ("Валторна", HORN, loud(thin(up(mid, 0, 48, 67), 1.5), .6)),
        ("Виолончели", PIZZ, up(bas, 0, 36, 60)), ("Контрабасы", PIZZ, up(bas, -12, 28, 48)), ("Труба", TRP, loud(thin(when(up(mel, 0, 57, 79), (b, E + 1)), .5), .7)), ("Тромбон", TRB, loud(thin(when(up(mid, 0, 43, 62), (b, E + 1)), 1.5), .7)),
        ("Литавры", TIMP, loud(thin(when(up(bas, 0, 41, 53), (b, E + 1)), 1.5), .8)), ("Ударные", PERC, drum(TRI, (0,), a, b, 1.5, 60) + drum(CYM, (0,), E * .84, E - 1, 3, 80) + drum(BD, (0,), b, E - 1, 1.5, 76))],
        [(0, 104)] + slow(104, E, 3, .8))


def ave():
    m, r, l = norm(load("ave"))
    E = 32 * 4                                                       # вступление и две строфы
    E = min(E, max(x[1] for x in r))
    save("ave", [("Сопрано", CHOIR, loud(up(m, 0, 60, 84), 1.2)), ("Арфа", HARP, loud(r, .72)), ("Виолончели", VC, loud(legato(up(low(l), 0, 36, 62), 2), .7)), ("Контрабасы", CB, loud(legato(up(low(l), -12, 28, 48), 2), .6)),
        ("Скрипки I", VL, loud(thin(up(top(r), 0, 62, 84), 2), .42)), ("Скрипки II", VL, loud(thin(up(voice(r, 1) or r, 0, 55, 76), 2), .42)), ("Альты", VA, loud(thin(up(low(r), 0, 50, 70), 2), .42))], [(0, 58)] + slow(58, E, 4, .7), E)


def dies():
    t = norm(load("dies"), 64, 112)
    names = [("Кларнет", CL), ("Фагот", FAG), ("Труба", TRP), ("Литавры", TIMP), ("Скрипки I", VL), ("Скрипки II", VL), ("Альты", VA), ("Сопрано", CHOIR), ("Альт", CHOIR), ("Тенор", CHOIR), ("Бас", CHOIR), ("Виолончели", VC)]
    p = [(n, k, l) for (n, k), l in zip(names, t)]
    p[1] = ("Фагот", FAG, top(t[1]))
    p[11] = ("Виолончели", VC, low(t[11]))
    p.append(("Контрабасы", CB, up(low(t[11]), -12, 28, 48)))
    p.append(("Тромбон", TRB, loud(t[10], .8)))
    save("dies", p, [(0, 156)])


def napoli():
    f, tam, u, l = norm(load("napoli"))
    E = max(x[1] for x in f + u)
    save("napoli", [("Труба", TRP, f), ("Флейта", FL, loud(when(up(f, 12, 72, 94), (E * .5, E + 1)), .75)), ("Ударные", PERC, [(s, e, TAM, 70) for s, e, n, v in tam]),
        ("Скрипки I", VL, loud(up(top(u), 0, 55), .7)), ("Скрипки II", VL, loud(up(voice(u, 1), 0, 55), .65)), ("Альты", VA, loud(voice(u, 2), .65)), ("Виолончели", PIZZ, up(low(l), 0, 36, 60)), ("Контрабасы", PIZZ, up(low(l), -12, 28, 48)),
        ("Кларнет", CL, loud(thin(up(voice(u, 1), 0, 55, 79), 1), .5)), ("Фагот", FAG, loud(thin(up(low(l), 0, 41, 60), 1), .6))], [(0, 76), (E * .55, 84), (E * .72, 120)])


def anitra():
    t = norm(load("anitra"))
    E = max(x[1] for p in t for x in p)
    save("anitra", [("Скрипки I", VL, t[0]), ("Скрипки II", VL, loud(t[1], .9)), ("Альты пиццикато", PIZZ, t[2] + t[3]), ("Виолончели пиццикато", PIZZ, up(t[4] + t[5], 0, 36, 67)), ("Контрабасы", PIZZ, up(t[6], 0, 28, 50)), ("Треугольник", PERC, [(s, e, TRI, 76) for s, e, n, v in t[7]]),
        ("Флейта", FL, loud(when(up(top(t[0]), 0, 72, 96), (E * .55, E)), .5))], [(0, 156)] + slow(156, E, 3, .75))


def canon():
    a, b, c, d = norm(load("canon"))
    E = 33 * 4
    fin = [(E, E + 4, n, 80) for n in (38, 50)]
    save("canon", [("Скрипка I", VL, a), ("Скрипка II", VL, b), ("Скрипка III", VL, c), ("Виолончели", VC, d), ("Контрабасы", CB, loud(up(d, -12, 28, 50), .7)), ("Арфа", HARP, loud(up(d, 12, 50, 74), .8)), ("Флейта", FL, loud(when(legato(up(top(a), 0, 74, 96), 1), (E * .6, E)), .5))],
        [(0, 60)] + slow(60, E, 4, .65), E)


def bald():
    r, l = norm(load("bald"), 60, 114)
    E = 76 * 4.0
    r, l = cut(r, 0, E), cut(l, 0, E)
    mel, bas = top(r), low(l)
    save("bald", [("Скрипки I", VL, up(mel, 0, 55)), ("Скрипки II", VL, loud(up(voice(r, 1), 0, 55), .85)), ("Альты", VA, loud(up(voice(l, 0), 0, 48, 74), .8)), ("Виолончели", VC, up(bas, 0, 36, 62)), ("Контрабасы", CB, up(bas, -12, 28, 48)),
        ("Флейта", FL, loud(when(up(mel, 12, 72, 96), (E * .2, E)), .7)), ("Гобой", OB, loud(when(up(voice(r, 1), 0, 58, 86), (E * .1, E)), .6)), ("Кларнет", CL, loud(up(voice(r, 2), 0, 52, 84), .6)),
        ("Тромбон", TRB, thin(up(bas, 0, 40, 62), 1)), ("Туба", TUBA, thin(up(bas, -12, 29, 48), 1)), ("Фагот", FAG, loud(up(bas, 0, 36, 60), .8)), ("Труба", TRP, loud(thin(when(up(mel, 0, 57, 80), (E * .35, E)), 1), .7)), ("Валторна", HORN, loud(thin(up(voice(l, 0), 0, 48, 70), 1), .7)),
        ("Литавры", TIMP, loud(thin(up(bas, 0, 41, 53), 1), .9)), ("Ударные", PERC, drum(CYM, (0,), E * .25, E, 16, 100) + drum(BD, (0, 2), E * .35, E, 4, 84))], [(0, 190)] + slow(190, E, 8, .7), E)


def blitz():
    u, l = norm(load("blitz"))
    E = 88 * 2.0
    u, l = cut(u, 0, E), cut(l, 0, E)
    mel, bas = top(u), low(l)
    save("blitz", [("Скрипки I", VL, up(mel, 0, 55)), ("Скрипки II", VL, loud(up(voice(u, 1), 0, 55), .8)), ("Альты", VA, loud(up(voice(l, 0), 0, 50, 74), .75)), ("Виолончели", PIZZ, up(bas, 0, 36, 60)), ("Контрабасы", PIZZ, up(bas, -12, 28, 48)),
        ("Флейта", FL, loud(up(mel, 12, 74, 97), .8)), ("Кларнет", CL, loud(up(mel, 0, 55, 84), .6)), ("Труба", TRP, loud(thin(up(voice(u, 1), 0, 57, 79), .5), .7)), ("Валторна", HORN, loud(up(voice(l, 0), 0, 48, 70), .6)), ("Тромбон", TRB, loud(thin(up(voice(l, 1), 0, 43, 62), 1), .7)), ("Туба", TUBA, loud(up(bas, -12, 29, 48), .8)),
        ("Литавры", TIMP, loud(thin(when(up(bas, 0, 41, 53), (E * .5, E)), 1), .8)), ("Ударные", PERC, drum(BD, (0, 1), 0, E, 2, 82) + drum(SN, (.5, 1.5), 0, E, 2, 66) + drum(CYM, (0,), 15.5, E, 16, 104))], [(0, 148)], E)


def toccata():
    r, l, p = norm(load("toccata"), 66, 112)
    E = 30 * 4.0
    r, l, p = cut(r, 0, E), cut(l, 0, E), cut(p, 0, E)
    save("toccata", [("Скрипки I", VL, up(top(r), 0, 55)), ("Скрипки II", VL, loud(up(voice(r, 1) + top(l), 0, 55), .85)), ("Альты", VA, loud(up(voice(l, 0), 0, 48, 76), .8)), ("Виолончели", VC, up(low(l), 0, 36, 64)),
        ("Флейта", FL, loud(up(top(r), 12, 72, 96), .8)), ("Гобой", OB, loud(up(top(r), 0, 58, 86), .7)), ("Кларнет", CL, loud(up(voice(r, 1), 0, 52, 84), .7)), ("Фагот", FAG, loud(up(low(l), 0, 36, 64), .8)),
        ("Контрабасы", CB, legato(up(p or low(l), -12, 28, 48))), ("Туба", TUBA, legato(up(p, -12, 29, 48))), ("Тромбон", TRB, legato(up(p, 0, 40, 60))), ("Валторна", HORN, loud(thin(up(voice(r, 2), 0, 50, 74), 1), .8)), ("Литавры", TIMP, loud(thin(up(p, 0, 41, 53), 1), .9))], [(0, 58), (12, 74)] + slow(74, E, 6, .6), E)


def air():
    f, g = norm(load("air"))
    E = max(x[1] for x in f + g)
    save("air", [("Скрипки I", VL, legato(f)), ("Скрипки II", VL, loud(thin(up(voice(g, 0), 0, 55, 79), .5), .6)), ("Альты", VA, loud(thin(up(voice(g, 1) or g, 0, 50, 72), .5), .6)), ("Виолончели", VC, loud(up(low(g), -12, 38, 60), .75)), ("Контрабасы", PIZZ, loud(up(low(g), -24, 28, 48), .8)), ("Арфа", HARP, loud(g, .5))], [(0, 54)] + slow(54, E, 3, .7))


def piano(name, bpm, end=None, strings=.42, every=2.0, extra=(), ritard=4):
    """Фортепианная пьеса: рояль играет всё, струнные тихо держат гармонию."""
    r, l = norm(load(name), 50, 104)
    E = end or max(x[1] for x in r + l)
    r, l = cut(r, 0, E), cut(l, 0, E)
    save(name, [("Рояль", PIANO, r + l), ("Виолончели", VC, loud(thin(up(low(l), 0, 36, 60), every), strings)), ("Контрабасы", CB, loud(thin(up(low(l), -12, 28, 47), every), strings)),
        ("Скрипки II", VL, loud(thin(up(voice(l, 0), 12, 57, 76), every), strings * .8)), ("Альты", VA, loud(thin(up(voice(l, 1) or l, 0, 50, 70), every), strings * .8)), *[(n, p, f(r, l, E)) for n, p, f in extra]], [(0, bpm)] + slow(bpm, E, ritard, .7), E)


def turca():
    r, l = norm(load("turca"))
    E = max(x[1] for x in r + l)
    save("turca", [("Рояль", PIANO, r + l), ("Скрипки I", VL, loud(when(up(top(r), 0, 55), (E * .3, E + 1)), .7)), ("Флейта", FL, loud(when(up(top(r), 12, 74, 97), (E * .62, E + 1)), .6)), ("Виолончели", PIZZ, loud(up(low(l), 0, 36, 60), .7)), ("Контрабасы", PIZZ, loud(up(low(l), -12, 28, 48), .7)),
        ("Фагот", FAG, loud(thin(up(low(l), 0, 41, 60), 1), .5)), ("Ударные", PERC, drum(TRI, (0, .5, 1, 1.5), E * .3, E, 2, 54) + drum(BD, (0,), E * .62, E, 2, 74) + drum(CYM, (0,), E * .75, E, 4, 70))], [(0, 126)], None)


king(); fate(); nacht(); queen(); brindisi(); ave(); dies(); napoli(); anitra(); canon(); bald(); blitz(); toccata(); air()
piano("elise", 66, None, .34, 1.5)
turca()
piano("clair", 54, 26 * 4.5, .42, 4.5, [("Арфа", HARP, lambda r, l, E: loud(when(low(l), (E * .5, E)), .5))])
piano("gymno", 76, None, .40, 3.0, [("Гобой", OB, lambda r, l, E: loud(when(legato(top([x for x in r if x[2] > 60]), 3), (E * .45, E)), .55)), ("Арфа", HARP, lambda r, l, E: loud(low(l), .55))])
piano("rag", 82, None, .0001, 2.0, [("Кларнет", CL, lambda r, l, E: loud(when(up(top(r), 0, 55, 84), (E * .25, E * .5), (E * .75, E)), .6)), ("Тромбон", TRB, lambda r, l, E: loud(when(thin(up(low(l), 0, 41, 60), 1), (E * .5, E)), .6)), ("Ударные", PERC, lambda r, l, E: drum(SN, (.5, 1.5), E * .25, E, 2, 44) + drum(BD, (0, 1), E * .25, E, 2, 56))])
