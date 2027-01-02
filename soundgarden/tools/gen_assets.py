#!/usr/bin/env python3
"""Пишет модели (.obj), рисунки, json «Группы» в resources; переводы лежат в lang и правятся руками. Запуск без аргументов."""
import json, os, shutil, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from models import *
from PIL import Image

HOME = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")


def into(where):
    """Куда пишем дальше: в сам мод (main) или в аддон (orchestra)."""
    global RES, A, D
    RES = f"{HOME}/src/{where}/resources"
    A, D = RES + "/assets/soundgarden/", RES + "/data/soundgarden/"


for where in ("orchestra", "main"):
    into(where)
    for d in ("models", "blockstates", "textures/item", "textures/block"):
        shutil.rmtree(A + d, ignore_errors=True)
    shutil.rmtree(RES + "/data", ignore_errors=True)


def lod(name, make, tx, size, **k):
    """Упрощённая копия детали для дальних: тот же атлас, мелочи выброшены."""
    FAR[0] = True
    m = make()
    FAR[0] = False
    assert not m.check(), name
    obj("far_" + name, [(m, size)], **k)
    model("item", "far_" + name, tx)


def js(path, o):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    json.dump(o, open(path, "w"), indent=1, ensure_ascii=False)


def obj(name, meshes, scale=1.0, shift=(0, 0, 0)):
    """Точки: единицы -> блоки. Детали с _lit в имени светятся."""
    v, vt, vn, body = {}, {}, {}, []
    idx = lambda d, k: d.setdefault(k, len(d) + 1)
    cur = None
    for m, size in meshes:
        for part, fs in m.parts:
            mat = "lit" if part.endswith("_lit") else "main"
            if mat != cur:
                body.append("usemtl " + mat)
                cur = mat
            for p, uv in fs:
                n = np.cross(p[1] - p[0], p[2] - p[0])
                n = n / (np.linalg.norm(n) + 1e-12)
                ni = idx(vn, "%.4f %.4f %.4f" % tuple(n + 0.0))
                w = []
                c = np.mean(uv, 0)
                for q, t in zip(p, uv):
                    t = t + np.sign(c - t) * 0.02            # на волосок внутрь, чтобы не зацепить соседа
                    q = q * scale / 16 + shift
                    w.append("%d/%d/%d" % (idx(v, "%.5f %.5f %.5f" % tuple(q + 0.0)), idx(vt, "%.5f %.5f" % (t[0] / size, t[1] / size)), ni))
                body.append("f " + " ".join(w))
    os.makedirs(A + "models/obj", exist_ok=True)
    with open(A + f"models/obj/{name}.obj", "w") as f:
        f.write("mtllib soundgarden.mtl\n" + "".join("v %s\n" % k for k in v) + "".join("vt %s\n" % k for k in vt) + "".join("vn %s\n" % k for k in vn) + "\n".join(body) + "\n")
    print("%-22s %5d граней" % (name, sum(m.count() for m, _ in meshes)))


def tex(path, atlas):
    im = atlas.img.copy()
    f = A + "textures/" + path + ".png"
    os.makedirs(os.path.dirname(f), exist_ok=True)
    Image.fromarray(im.clip(0, 255).round().astype(np.uint8), "RGBA").save(f, optimize=True)


def model(kind, name, tx, display=None, o=None, **extra):
    m = {"loader": "neoforge:obj", "model": f"soundgarden:models/obj/{o or name}.obj", "emissive_ambient": True, "textures": {"main": "soundgarden:" + tx, "particle": "soundgarden:" + tx}}
    if display:
        m["display"] = display
    if kind == "block":
        m["parent"] = "block/block"
    m.update(extra)
    js(A + f"models/{kind}/{name}.json", m)


os.makedirs(A + "models/obj", exist_ok=True)
open(A + "models/obj/soundgarden.mtl", "w").write("newmtl main\nKa 0 0 0\nKd 1 1 1\nmap_Kd #main\n\nnewmtl lit\nKa 1 1 1\nKd 1 1 1\nmap_Kd #main\n")
T = lambda r=(0, 0, 0), t=(0, 0, 0), s=1.0: {"rotation": list(r), "translation": list(t), "scale": [s, s, s]}

# ---------------------------------------------------------------- гитары: середина по длине в центре предмета
STRINGED = [("guitar_comet_cherry", comet, "cherry"), ("guitar_comet_mint", comet, "mint"), ("guitar_comet_honey", comet, "honey"), ("guitar_arrow_graphite", arrow, "graphite"), ("guitar_arrow_sakura", arrow, "sakura"),
            ("bass_whale_sky", whale, "sky"), ("bass_whale_walnut", whale, "walnut")]
MID, GS = 11.5, 0.56
for n, f, c in STRINGED:
    a = Atlas(128)
    m = f(a, c)
    assert not m.check(), n
    obj(n, [(m, 128)], GS, (.5, .5 - MID * GS / 16, .5))
    tex("item/" + n, a)
    model("item", n, "item/" + n, {
        "gui": T((0, 0, -45), (0, 0, 0), .92), "fixed": T((0, 180, 0), (0, 0, 0), .9), "ground": T((90, 0, 0), (0, 1, 0), .6),
        "thirdperson_righthand": T((75, 0, 20), (1, -3.5, -2), .95), "thirdperson_lefthand": T((75, 0, 20), (1, -3.5, -2), .95),
        "firstperson_righthand": T((-10, 20, 25), (-1.5, 1.5, 0), .75), "firstperson_lefthand": T((-10, 20, 25), (-1.5, 1.5, 0), .75), "head": T((0, 0, 0), (0, 12, 0), 1)})

# ---------------------------------------------------------------- установка
HUNG = (("hat", KIT["hat"], 0, 0), ("crash", (-7.0, 23.0, -10.8), 14, 8), ("ride", (8.8, 20.6, -10.2), 14, -10), ("beater", (0, 4.75, -5.95), -8, 0))
b = Atlas(128)
PARTS = {}
for w, *_ in HUNG:
    PARTS[w] = kit_part(b, w)
    assert not PARTS[w].check(), w
    obj("kit_" + w, [(PARTS[w], 128)])
    model("item", "kit_" + w, "item/kit_parts")
    lod("kit_" + w, lambda: kit_part(b, w), "item/kit_parts", 128)
for w in ("china", "splash"):
    q = kit_part(b, w)
    assert not q.check(), w
    obj("kit_" + w, [(q, 128)])
    model("item", "kit_" + w, "item/kit_parts")
    lod("kit_" + w, lambda: kit_part(b, w), "item/kit_parts", 128)
tex("item/kit_parts", b)
for c in ("cherry", "mint", "honey"):
    a = Atlas(256)
    m = kit_base(a, c)
    assert not m.check(), c
    obj("kit_" + c, [(m, 256)])
    tex("item/kit_" + c, a)
    model("item", "kit_" + c, "item/kit_" + c)
    lod("kit_" + c, lambda: kit_base(a, c), "item/kit_" + c, 256)
    # предмет: установка целиком, уже с тарелками
    full = Mesh(a)
    parts2 = []
    for w, (x, y, z), rx, rz in HUNG:
        p = kit_part(a, w)
        with full.at(x, y + .35, z, rx=rx, rz=rz):
            for nm, fs in p.parts:
                full.solid(nm)
                for pts, uv in fs:
                    full.quad(pts, uv)
    tex("item/kit_" + c, a)
    obj("drum_kit_" + c, [(m, 256), (full, 256)], 1, (.5, 0, .5 + 3 / 16))
    model("item", "drum_kit_" + c, "item/kit_" + c, {"gui": T((25, 215, 0), (0, -3.2, 0), .48), "ground": T((0, 0, 0), (0, 2, 0), .3), "fixed": T((0, 0, 0), (0, -4, 0), .5), "head": T((0, 0, 0), (0, 14, 0), .6),
          "thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .28), "thirdperson_lefthand": T((75, 45, 0), (0, 2.5, 0), .28), "firstperson_righthand": T((0, 200, 0), (0, 1, 0), .3), "firstperson_lefthand": T((0, 200, 0), (0, 1, 0), .3)})

BIG_HANG = dict(hat=(0, 0), crash=(14, 9), crash2=(16, -6), ride=(16, -14), china=(20, -16), splash=(18, 0))
for c in ("graphite", "cherry", "sky"):
    a = Atlas(512)
    m = big_base(a, c)
    assert not m.check(), c
    obj("kit_big_" + c, [(m, 512)])
    model("item", "kit_big_" + c, "item/kit_big_" + c)
    lod("kit_big_" + c, lambda: big_base(a, c), "item/kit_big_" + c, 512)
    full = Mesh(a)
    for w, (rx, rz) in BIG_HANG.items():
        x, y, z = BIG[w]
        p = kit_part(a, w.replace("2", ""))
        with full.at(x, y + .35, z, rx=rx, rz=rz):
            for nm, fs in p.parts:
                full.solid(nm)
                for pts, uv in fs:
                    full.quad(pts, uv)
    tex("item/kit_big_" + c, a)
    obj("drum_kit_big_" + c, [(m, 512), (full, 512)], 1, (.5, 0, .5 + 4.25 / 16))
    model("item", "drum_kit_big_" + c, "item/kit_big_" + c, {"gui": T((25, 215, 0), (0, -3, 0), .37), "ground": T((0, 0, 0), (0, 2, 0), .25), "fixed": T((0, 0, 0), (0, -4, 0), .4), "head": T((0, 0, 0), (0, 14, 0), .5),
          "thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .22), "thirdperson_lefthand": T((75, 45, 0), (0, 2.5, 0), .22), "firstperson_righthand": T((0, 200, 0), (0, 1, 0), .24), "firstperson_lefthand": T((0, 200, 0), (0, 1, 0), .24)})

# ---------------------------------------------------------------- палочки
a = Atlas(64)
obj("stick", [(stick(a), 64)])
s2 = sticks(a)
obj("drumsticks", [(s2, 64)], 1.15, (.5, .5, .5))
tex("item/sticks", a)
model("item", "stick", "item/sticks")
model("item", "drumsticks", "item/sticks", {"gui": T((0, 0, 0), (0, 0, 0), 1.05), "ground": T((90, 0, 0), (0, 1, 0), .7), "fixed": T((0, 180, 0), (0, 0, 0), 1), "thirdperson_righthand": T((0, 90, 0), (0, 3, 1), .8), "thirdperson_lefthand": T((0, 90, 0), (0, 3, 1), .8),
      "firstperson_righthand": T((0, 10, 0), (0, 2, 0), .7), "firstperson_lefthand": T((0, 10, 0), (0, 2, 0), .7)})

# ---------------------------------------------------------------- микрофон: в руке — mic, предмет — microphone
a = Atlas(64)
m = microphone(a)
assert not m.check()
obj("mic", [(m, 64)])
obj("microphone", [(m, 64)], 1.35, (.5, .5 - 4.7 * 1.35 / 16, .5))
tex("item/microphone", a)
model("item", "mic", "item/microphone")
model("item", "microphone", "item/microphone", {"gui": T((20, 0, -45), (0, 0, 0), 1.1), "ground": T((90, 0, 0), (0, 1, 0), .6), "fixed": T((0, 180, -45), (0, 0, 0), 1), "thirdperson_righthand": T((-60, 0, 0), (0, 3, 1), .6), "thirdperson_lefthand": T((-60, 0, 0), (0, 3, 1), .6),
      "firstperson_righthand": T((-20, 0, 10), (0, 2, 0), .7), "firstperson_lefthand": T((-20, 0, 10), (0, 2, 0), .7)})

# ---------------------------------------------------------------- усилители и стойка
for c in ("cream", "graphite"):
    for on in (False, True):
        a = Atlas(128)
        m = amp(a, c, on)
        assert not m.check()
        n = f"amp_{c}" + ("_on" if on else "")
        # рисунки включённого и выключенного разные, геометрия — тоже своя
        obj(n, [(m, 128)], 1, (.5, 0, .5))
        tex("block/" + n, a)
        model("block", n, "block/" + n, {"gui": T((25, 35, 0), (0, 0, 0), .66), "thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .375), "thirdperson_lefthand": T((75, 45, 0), (0, 2.5, 0), .375), "firstperson_righthand": T((0, 35, 0), (0, 0, 0), .4), "firstperson_lefthand": T((0, 35, 0), (0, 0, 0), .4), "ground": T((0, 0, 0), (0, 3, 0), .3), "fixed": T((0, 0, 0), (0, 0, 0), .6)}, render_type="minecraft:solid")
    js(A + f"blockstates/amp_{c}.json", {"variants": {f"facing={f},on={str(o).lower()}": {"model": f"soundgarden:block/amp_{c}" + ("_on" if o else ""), "y": y} for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270)) for o in (False, True)}})
    js(A + f"models/item/amp_{c}.json", {"parent": f"soundgarden:block/amp_{c}"})
a = Atlas(64)
m = rack(a)
assert not m.check()
obj("guitar_rack", [(m, 64)], 1, (.5, 0, .5))
tex("block/guitar_rack", a)
model("block", "guitar_rack", "block/guitar_rack", {"gui": T((25, 35, 0), (0, 0, 0), .8), "ground": T((0, 0, 0), (0, 3, 0), .4), "fixed": T((0, 0, 0), (0, 0, 0), .7), "thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .4), "firstperson_righthand": T((0, 35, 0), (0, 0, 0), .45)}, render_type="minecraft:solid")
js(A + "blockstates/guitar_rack.json", {"variants": {f"facing={f}": {"model": "soundgarden:block/guitar_rack", "y": y} for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270))}})
js(A + "models/item/guitar_rack.json", {"parent": "soundgarden:block/guitar_rack"})


# ---------------------------------------------------------------- билет и проходка: плоские, 32 px
def card(rows, pal):
    im = np.zeros((32, 32, 4))
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in pal:
                im[y + (32 - len(rows)) // 2, x + (32 - len(r)) // 2] = [*pal[ch], 255]
    return im


def flat_icon(name, im):
    os.makedirs(A + "textures/item", exist_ok=True)
    Image.fromarray(im.clip(0, 255).astype(np.uint8), "RGBA").save(A + f"textures/item/{name}.png")
    js(A + f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "soundgarden:item/" + name}})


def ticket():
    im = np.zeros((32, 32, 4))
    c, d = paint("honey", 28, 14, 4.6, seed=2), RAMP["honey"]
    im[9:23, 2:30, :3], im[9:23, 2:30, 3] = c, 255
    im[9, 2:30, :3], im[22, 2:30, :3] = d[6], d[2]
    for y in (15, 16):                                        # вырезы по бокам
        im[y, 2:4, 3] = im[y, 28:30, 3] = 0
    im[14, 2:3, 3] = im[17, 2:3, 3] = im[14, 29:30, 3] = im[17, 29:30, 3] = 0
    im[10:22:2, 22, :3] = d[1]
    note = ["..####", "..#..#", "..#..#", "..#..#", "###.##", "###.##", "###.##"]
    note = ["..######", "..######", "..#....#", "..#....#", "..#....#", "###..###", "###..###", "##...##."]
    for y, r in enumerate(note):
        for x, ch in enumerate(r):
            if ch == "#":
                im[12 + y, 8 + x, :3] = RAMP["cherry"][2]
    im[13:19:2, 24:28, :3] = RAMP["cherry"][3]
    return im


def badge():
    im = np.zeros((32, 32, 4))
    def r(x0, y0, x1, y1, c):
        im[y0:y1, x0:x1, :3], im[y0:y1, x0:x1, 3] = c, 255
    for i in range(9):                                        # лента
        for s in (0, 1):
            x = 9 + i // 2 if not s else 21 - i // 2
            r(x, i, x + 2, i + 1, RAMP["cherry"][4 if not s else 3])
    r(13, 8, 19, 10, RAMP["steel"][5]); r(13, 9, 19, 10, RAMP["steel"][3])
    c = paint("graphite", 18, 21, 3.8, seed=3)
    r(7, 10, 25, 31, c)
    r(7, 10, 25, 11, RAMP["graphite"][6]); r(7, 30, 25, 31, RAMP["graphite"][1])
    r(9, 12, 23, 21, RAMP["head"][5])
    face = ["..kkkkkk..", ".kkkkkkkk.", ".kksssskk.", ".kssssssk.", ".sesssses.", ".ssssssss.", "..ssmmss..", "..rrrrrr..", ".rrrrrrrr."]
    pal = dict(k=RAMP["walnut"][2], s=RAMP["maple"][5], e=RAMP["graphite"][1], m=RAMP["cherry"][3], r=RAMP["cherry"][3])
    for y, w in enumerate(face):
        for x, ch in enumerate(w):
            if ch in pal:
                im[12 + y, 11 + x, :3] = pal[ch]
    r(9, 23, 23, 25, RAMP["honey"][4]); r(9, 26, 19, 27, RAMP["graphite"][6]); r(9, 28, 16, 29, RAMP["graphite"][5])
    return im


flat_icon("concert_ticket", ticket())
flat_icon("musician_pass", badge())

# ---------------------------------------------------------------- добыча, рецепты, теги
for n in ("amp_cream", "amp_graphite", "guitar_rack"):
    js(D + f"loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "soundgarden:" + n}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
js(RES + "/data/minecraft/tags/block/mineable/axe.json", {"values": ["soundgarden:amp_cream", "soundgarden:amp_graphite", "soundgarden:guitar_rack"]})


def craft(out, rows, count=1, **k):
    key = {a: ({"tag": v[1:]} if v.startswith("#") else {"item": v if ":" in v else "minecraft:" + v}) for a, v in k.items()}
    js(D + f"recipe/{out}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": rows, "key": key, "result": {"id": "soundgarden:" + out, "count": count}})


W = "#minecraft:planks"
for n, dye, wood_ in (("guitar_comet_cherry", "red_dye", W), ("guitar_comet_mint", "lime_dye", W), ("guitar_comet_honey", "orange_dye", W)):
    craft(n, ["  S", "TS ", "PD "], S="stick", T="string", P=wood_, D=dye)
for n, dye in (("guitar_arrow_graphite", "black_dye"), ("guitar_arrow_sakura", "pink_dye")):
    craft(n, ["  S", "TS ", "DP "], S="stick", T="string", P=W, D=dye)
for n, dye in (("bass_whale_sky", "light_blue_dye"), ("bass_whale_walnut", "brown_dye")):
    craft(n, [" TS", "TS ", "PD "], S="stick", T="string", P=W, D=dye)
for c, dye in (("cherry", "red_dye"), ("mint", "lime_dye"), ("honey", "orange_dye")):
    craft("drum_kit_" + c, ["G G", "LDL", "PIP"], G="gold_ingot", L="leather", D=dye, P=W, I="iron_ingot")
for c, dye in (("graphite", "black_dye"), ("cherry", "red_dye"), ("sky", "light_blue_dye")):
    craft("drum_kit_big_" + c, ["GGG", "LDL", "PIP"], G="gold_ingot", L="leather", D=dye, P=W, I="iron_block")
craft("drumsticks", ["S S", " S "], S="stick")
craft("amp_cream", ["PPP", "WNR", "PPP"], P=W, W="white_wool", N="note_block", R="redstone")
craft("amp_graphite", ["PPP", "WNR", "PPP"], P=W, W="black_wool", N="note_block", R="redstone")
craft("guitar_rack", ["I", "I", "S"], I="iron_nugget", S="stick")
craft("microphone", [" G", "I "], G="gold_nugget", I="iron_ingot")
craft("concert_ticket", ["PD"], 2, P="paper", D="yellow_dye")
craft("musician_pass", ["PDN"], P="paper", D="black_dye", N="note_block")

# ================================================================ версия 1.5: клавиши, педали, сцена, портастудия
from stage_models import *


def ok(m, n):
    assert not m.check(), n
    return m


def merged(a, *parts):
    """Склеить детали в одну модель для предмета: (деталь, сдвиг, наклон)."""
    m = Mesh(a)
    for p, at, kw in parts:
        with m.at(*at, **kw):
            for n, fs in p.parts:
                m.solid(n)
                for pts, uv in fs:
                    m.quad(pts, uv)
    return m


HELD = {"thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .375), "thirdperson_lefthand": T((75, 45, 0), (0, 2.5, 0), .375), "firstperson_righthand": T((0, 35, 0), (0, 0, 0), .4), "firstperson_lefthand": T((0, 35, 0), (0, 0, 0), .4)}
Y4 = (("south", 0), ("west", 90), ("north", 180), ("east", 270))

for c in ("cherry", "mint"):
    a = Atlas(128)
    m = ok(synth(a, c), c)
    obj("synth_" + c, [(m, 128)], 1, (.5, 0, .5))
    tex("item/synth_" + c, a)
    model("item", "synth_" + c, "item/synth_" + c, {"gui": T((28, 205, 0), (0, -1.0, 0), .56), "ground": T((0, 0, 0), (0, 2, 0), .35), "fixed": T((0, 180, 0), (0, -2, 0), .55), "head": T((0, 0, 0), (0, 14, 0), .6),
          "thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .28), "thirdperson_lefthand": T((75, 45, 0), (0, 2.5, 0), .28), "firstperson_righthand": T((0, 200, 0), (0, 1, 0), .3), "firstperson_lefthand": T((0, 200, 0), (0, 1, 0), .3)})

for k in ("echo", "wah", "octave"):
    for on in (False, True):
        a = Atlas(128)
        m = ok(pedal(a, k, on), k)
        n = f"pedal_{k}" + ("_on" if on else "")
        obj(n, [(m, 128)], 1, (.5, 0, .5))
        tex("block/" + n, a)
        model("block", n, "block/" + n, {"gui": T((38, 215, 0), (0, 2.6, 0), 1.25), "ground": T((0, 0, 0), (0, 3, 0), .6), "fixed": T((-90, 0, 0), (0, 0, -6), 1.2), **HELD}, render_type="minecraft:solid")
    js(A + f"blockstates/pedal_{k}.json", {"variants": {f"facing={f},on={str(o).lower()}": {"model": f"soundgarden:block/pedal_{k}" + ("_on" if o else ""), "y": y} for f, y in Y4 for o in (False, True)}})
    js(A + f"models/item/pedal_{k}.json", {"parent": f"soundgarden:block/pedal_{k}_on"})

a = Atlas(128)
base, yoke, head, lens, side_, clamp = (ok(f, "spot") for f in (spot_base(a), spot_yoke(a), spot_head(a), spot_lens(a, True), spot_wall(a), spot_clamp(a)))
full = merged(a, (base, (0, 0, 0), {}), (yoke, (0, 0, 0), {}), (head, (0, 8, 0), {"rx": 18}), (lens, (0, 8, 0), {"rx": 18}))
tex("block/spotlight", a)
obj("spotlight_base", [(base, 128)], 1, (.5, 0, .5))
obj("spotlight_wall", [(side_, 128)], 1, (.5, 0, .5))
model("block", "spotlight_wall", "block/spotlight", render_type="minecraft:solid")
obj("spot_clamp", [(clamp, 128)])
obj("spotlight_item", [(full, 128)], 1, (.5, 0, .5))
obj("spot_yoke", [(yoke, 128)], 1, (0, -.5, 0))
obj("spot_head", [(head, 128)])
obj("spot_lens", [(lens, 128)])
for n in ("spot_yoke", "spot_head", "spot_lens", "spot_clamp"):
    model("item", n, "block/spotlight")
model("block", "spotlight", "block/spotlight", o="spotlight_base", render_type="minecraft:solid")
model("item", "spotlight", "block/spotlight", {"gui": T((20, 215, 0), (0, -.5, 0), .95), "ground": T((0, 0, 0), (0, 3, 0), .45), "fixed": T((0, 180, 0), (0, 0, 0), .8), **HELD}, o="spotlight_item")
js(A + "blockstates/spotlight.json", {"variants": {"hanging=false": {"model": "soundgarden:block/spotlight"}, "hanging=true,wall=false": {"model": "soundgarden:block/spotlight", "x": 180}, **{f"hanging=true,wall=true,facing={f}": {"model": "soundgarden:block/spotlight_wall", "y": y} for f, y in Y4}}})

for n, f, s in (("fog_machine", fogger, 1.0), ("spark_fountain", sparker, 1.15)):
    a = Atlas(128)
    obj(n, [(ok(f(a), n), 128)], 1, (.5, 0, .5))
    tex("block/" + n, a)
    model("block", n, "block/" + n, {"gui": T((28, 215, 0), (0, 2, 0), s), "ground": T((0, 0, 0), (0, 3, 0), .45), "fixed": T((0, 180, 0), (0, 2, 0), .9), **HELD}, render_type="minecraft:solid")
    js(A + f"blockstates/{n}.json", {"variants": {f"facing={f_}": {"model": "soundgarden:block/" + n, "y": y} for f_, y in Y4}})
    js(A + f"models/item/{n}.json", {"parent": "soundgarden:block/" + n})

for n, f, s, dy in (("confetti_cannon", confetti, .9, 0), ("flame_jet", flamer, 1.05, 2), ("led_panel", led, .62, 0), ("light_console", console, .66, -1)):
    a = Atlas(128)
    obj(n, [(ok(f(a), n), 128)], 1, (.5, 0, .5))
    tex("block/" + n, a)
    model("block", n, "block/" + n, {"gui": T((28, 215 if n != "light_console" else 25, 0), (0, dy, 0), s), "ground": T((0, 0, 0), (0, 3, 0), .4), "fixed": T((0, 180, 0), (0, 0, 0), .8), **HELD}, render_type="minecraft:solid")
    js(A + f"blockstates/{n}.json", {"variants": {f"facing={f_}": {"model": "soundgarden:block/" + n, "y": y} for f_, y in Y4}})
    js(A + f"models/item/{n}.json", {"parent": "soundgarden:block/" + n})
a = Atlas(128)
obj("laser", [(ok(laser(a), "laser"), 128)], 1, (.5, 0, .5))
tex("block/laser", a)
model("block", "laser", "block/laser", {"gui": T((28, 215, 0), (0, 3, 0), 1.1), "ground": T((0, 0, 0), (0, 3, 0), .45), "fixed": T((0, 180, 0), (0, 2, 0), .9), **HELD}, render_type="minecraft:solid")
js(A + "blockstates/laser.json", {"variants": {**{f"hanging=false,facing={f}": {"model": "soundgarden:block/laser", "y": y} for f, y in Y4}, **{f"hanging=true,facing={f}": {"model": "soundgarden:block/laser", "x": 180, "y": (y + 180) % 360} for f, y in Y4}}})
js(A + "models/item/laser.json", {"parent": "soundgarden:block/laser"})

a = Atlas(64)
obj("truss", [(ok(truss(a), "truss"), 64)], 1, (.5, 0, .5))
tex("block/truss", a)
model("block", "truss", "block/truss", {"gui": T((25, 35, 0), (0, 0, 0), .68), "ground": T((0, 0, 0), (0, 3, 0), .3), "fixed": T((0, 0, 0), (0, 0, 0), .6), **HELD}, render_type="minecraft:solid")
js(A + "blockstates/truss.json", {"variants": {"axis=y": {"model": "soundgarden:block/truss"}, "axis=z": {"model": "soundgarden:block/truss", "x": 90}, "axis=x": {"model": "soundgarden:block/truss", "x": 90, "y": 90}}})
js(A + "models/item/truss.json", {"parent": "soundgarden:block/truss"})

a = Atlas(128)
obj("studio", [(ok(studio(a), "studio"), 128)], 1, (.5, 0, .5))
tex("block/studio", a)
model("block", "studio", "block/studio", {"gui": T((38, 205, 0), (0, 2.4, 0), .86), "ground": T((0, 0, 0), (0, 3, 0), .4), "fixed": T((-90, 0, 0), (0, 0, -5), .9), **HELD}, render_type="minecraft:solid")
js(A + "blockstates/studio.json", {"variants": {f"facing={f}": {"model": "soundgarden:block/studio", "y": y} for f, y in Y4}})
js(A + "models/item/studio.json", {"parent": "soundgarden:block/studio"})

a = Atlas(32)
obj("phone", [(ok(phone(a), "phone"), 32)])
tex("item/phone", a)
model("item", "phone", "item/phone")


# ---------------------------------------------------------------- частицы: мягкий дым и искра
def puff(seed):
    """Клуб дыма: мягкие комки, к краю сходит на нет — ни ступенек, ни квадратов."""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:64, 0:64] + .5
    d = np.zeros((64, 64))
    for _ in range(14):
        q, s, w = r.uniform(0, 6.28), r.uniform(0, 13), r.uniform(7, 11)
        d += r.uniform(.5, 1) * np.exp(-((x - 32 - np.cos(q) * s) ** 2 + (y - 32 - np.sin(q) * s) ** 2) / (2 * w * w))
    far = np.hypot(x - 32, y - 32) / 31
    d = d / d.max() * np.clip(1 - far ** 2, 0, 1) ** 1.3
    im = np.zeros((64, 64, 4))
    im[..., :3] = (222 + 33 * d)[..., None]
    im[..., 3] = d * 235
    return im


os.makedirs(A + "textures/particle", exist_ok=True)
for i in range(4):
    Image.fromarray(puff(20 + i).clip(0, 255).astype(np.uint8), "RGBA").save(A + f"textures/particle/haze_{i}.png", optimize=True)
s = np.zeros((8, 8, 4))
s[3:5, 1:7] = s[1:7, 3:5] = [255, 255, 255, 120]
s[2:6, 2:6] = [255, 255, 255, 210]
s[3:5, 3:5] = 255
Image.fromarray(s.astype(np.uint8), "RGBA").save(A + "textures/particle/spark.png", optimize=True)
js(A + "particles/haze.json", {"textures": [f"soundgarden:haze_{i}" for i in range(4)]})
for i, (w_, h_) in enumerate(((6, 4), (4, 4), (7, 3))):
    s = np.zeros((8, 8, 4))
    s[(8 - h_) // 2:(8 - h_) // 2 + h_, (8 - w_) // 2:(8 - w_) // 2 + w_] = [255, 255, 255, 255]
    s[(8 - h_) // 2 + h_ - 1, (8 - w_) // 2:(8 - w_) // 2 + w_, :3] = 205
    Image.fromarray(s.astype(np.uint8), "RGBA").save(A + f"textures/particle/paper_{i}.png", optimize=True)
for i in range(3):                                                  # язык пламени: ядро светлее, край рваный
    p_ = puff(60 + i)
    y, x = np.mgrid[0:32, 0:32] + .5
    k = np.clip(1.15 - np.hypot(x - 16, y - 17) / 13, 0, 1)
    p_[..., :3] = (170 + 85 * np.round(k * 4) / 4)[..., None]
    Image.fromarray(p_.clip(0, 255).astype(np.uint8), "RGBA").resize((16, 16), Image.NEAREST).save(A + f"textures/particle/fire_{i}.png", optimize=True)
js(A + "particles/paper.json", {"textures": [f"soundgarden:paper_{i}" for i in range(3)]})
js(A + "particles/fire.json", {"textures": [f"soundgarden:fire_{i}" for i in range(3)]})
js(A + "particles/spark.json", {"textures": ["soundgarden:spark"]})

GEAR = ("pedal_echo", "pedal_wah", "pedal_octave", "spotlight", "fog_machine", "spark_fountain", "truss", "laser", "confetti_cannon", "flame_jet", "led_panel", "light_console")
for n in GEAR:                                                      # у портастудии добыча в коде: она уносит записи с собой
    js(D + f"loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "soundgarden:" + n}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
js(RES + "/data/minecraft/tags/block/mineable/axe.json", {"values": ["soundgarden:amp_cream", "soundgarden:amp_graphite", "soundgarden:guitar_rack", "soundgarden:studio"]})
js(RES + "/data/minecraft/tags/block/mineable/pickaxe.json", {"values": ["soundgarden:" + n for n in GEAR]})
for c, dye in (("cherry", "red_dye"), ("mint", "lime_dye")):
    craft("synth_" + c, ["DND", "QQQ", "S S"], D=dye, N="note_block", Q="quartz", S="stick")
for k, dye in (("echo", "light_blue_dye"), ("wah", "red_dye"), ("octave", "orange_dye")):
    craft("pedal_" + k, ["DR", "II"], D=dye, R="redstone", I="iron_ingot")
craft("spotlight", ["I I", "ILI", " P "], I="iron_ingot", L="redstone_lamp", P="glass_pane")
craft("fog_machine", ["III", "ICI", "IRI"], I="iron_ingot", C="campfire", R="redstone")
craft("spark_fountain", [" F ", "IRI"], I="iron_ingot", F="firework_rocket", R="redstone")
craft("truss", ["BB", "BB"], 4, B="iron_bars")
craft("laser", ["IGI", "IRI"], I="iron_ingot", G="lime_stained_glass_pane", R="redstone_lamp")
craft("confetti_cannon", [" P ", "PGP", "WWW"], P="paper", G="gunpowder", W=W)
craft("flame_jet", ["IFI", "ICI"], I="iron_ingot", F="flint_and_steel", C="coal_block")
craft("led_panel", ["GGG", "RLR", "III"], 6, G="glass_pane", R="redstone", L="glowstone_dust", I="iron_ingot")
craft("light_console", ["RYB", "ILI", "S S"], R="red_dye", Y="yellow_dye", B="blue_dye", I="iron_ingot", L="redstone_lamp", S="stick")
craft("studio", ["SNS", "RPR"], S="string", N="note_block", R="redstone", P=W)

# ================================================================ версия 2.3: колонки
from speaker_models import *

SPEAKERS = [(k, c) for k, cs in (("speaker", ("cream", "graphite", "walnut")), ("subwoofer", ("cream", "graphite")), ("speaker_small", ("cherry", "mint", "walnut"))) for c in cs]
for k, c in SPEAKERS:
    n, R = f"{k}_{c}", 256
    a = Atlas(R)
    hows = ("", "_hung") + (("_wall",) if k != "subwoofer" else ())
    look = {(on, w): ok(speaker(a, k, c, on, w == "_wall", w == "_hung"), n) for on in (False, True) for w in hows}
    part = ok(moving(a, k, c), n)
    tex("block/" + n, a)
    for (on, w), m in look.items():
        q = n + w + ("_on" if on else "")
        obj(q, [(m, R)], 1, (.5, 0, .5))
        s, dy = {"speaker": (.72, 0), "subwoofer": (.64, 0), "speaker_small": (.92, .6)}[k]
        model("block", q, "block/" + n, {"gui": T((22, 215 - 180, 0), (0, dy, 0), s), "ground": T((0, 0, 0), (0, 3, 0), .35), "fixed": T((0, 0, 0), (0, 0, 0), .7), **HELD} if not w and not on else None, render_type="minecraft:solid")
    obj("cone_" + n, [(part, R)])
    model("item", "cone_" + n, "block/" + n)
    js(A + f"blockstates/{n}.json", {"variants": {f"facing={f},lit={str(on).lower()},hanging={str(h).lower()},wall={str(w).lower()}": {"model": f"soundgarden:block/{n}" + ("_wall" if w and "_wall" in hows else "_hung" if h else "") + ("_on" if on else ""), "y": y} for f, y in Y4 for on in (False, True) for h in (False, True) for w in (False, True)}})
    js(A + f"models/item/{n}.json", {"parent": "soundgarden:block/" + n})
    js(D + f"loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "soundgarden:" + n}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
js(RES + "/data/minecraft/tags/block/mineable/axe.json", {"values": ["soundgarden:amp_cream", "soundgarden:amp_graphite", "soundgarden:guitar_rack", "soundgarden:studio"] + [f"soundgarden:{k}_{c}" for k, c in SPEAKERS]})
for c, wool in (("cream", "white_wool"), ("graphite", "black_wool"), ("walnut", "brown_wool")):
    craft("speaker_" + c, ["PWP", "PNP", "PRP"], 2, P=W, W=wool, N="note_block", R="redstone")
for c, wool in (("cream", "white_wool"), ("graphite", "black_wool")):
    craft("subwoofer_" + c, ["PWP", "NIN", "PRP"], P=W, W=wool, N="note_block", I="iron_ingot", R="redstone")
for c, dye in (("cherry", "red_dye"), ("mint", "lime_dye"), ("walnut", "brown_dye")):
    craft("speaker_small_" + c, ["PD", "PN", "PR"], 2, P=W, D=dye, N="note_block", R="redstone")

# ================================================================ версия 2.0: оркестр
from orch_models import *

into("orchestra")
HAND = {  # имя: (модель, масштаб в руках, середина для предмета, масштаб предмета, наклон в окне)
    "violin": (lambda a: fiddle(a, "amber", "mahogany"), .5, 6.5, .56, (0, 0, -45)),
    "cello": (lambda a: fiddle(a, "mahogany", "walnut", 2.0, 4.5, False), .62, 3, .50, (0, -18, -45)),
    "contrabass": (lambda a: fiddle(a, "walnut", "rosewood", 2.3, 3.0, False), 1.0, 4, .50, (0, -18, -45)),
    "flute": (flute, .62, -7.8, .74, (0, 0, -45)), "oboe": (lambda a: reed(a, "oboe"), .6, -9.3, .80, (0, 0, -45)), "clarinet": (lambda a: reed(a, "clarinet"), .62, -10.2, .74, (0, 0, -45)),
    "bassoon": (bassoon, .8, -4.5, .50, (0, 0, -40)), "sax": (sax, .72, -8.5, .76, (0, 62, 0)),
    "trumpet": (trumpet, .62, -1, .86, (18, 64, 0)), "trombone": (None, .72, -.5, .68, (16, 60, 0)), "horn": (horn, .8, -5, 1.05, (8, 24, 0)), "tuba": (tuba, .95, -3.5, .62, (8, 200, 0)),
    "opera_rose": (rose, .62, 1.5, 1.2, (0, 0, -35)), "baton": (baton, .62, 5, 1.05, (0, 0, -45))}
Z0 = {"trumpet": 8, "trombone": 6.5, "sax": -4.5, "horn": 4, "tuba": 4}
for n, (f, held, mid, size, tilt) in HAND.items():
    a = Atlas(R := 256 if n not in ("opera_rose", "baton") else 128)
    if n == "trombone":
        body, slide = ok(trombone(a, "body"), n), ok(trombone(a, "slide"), n)
        m = merged(a, (body, (0, 0, 0), {}), (slide, (0, 0, 0), {}))
        obj("held_trombone", [(body, R)])
        obj("held_slide", [(slide, R)])
        model("item", "held_slide", "item/" + n)
        lod("held_trombone", lambda: trombone(a, "body"), "item/" + n, R)
        lod("held_slide", lambda: trombone(a, "slide"), "item/" + n, R)
    else:
        m = ok(f(a), n)
        obj("held_" + n, [(m, R)])
        if n not in ("opera_rose", "baton"):
            lod("held_" + n, lambda: f(a), "item/" + n, R)
    model("item", "held_" + n, "item/" + n)
    k = size
    obj(n, [(m, R)], k, (.5, .5 - mid * k / 16, .5 - Z0.get(n, 0) * k / 16))
    tex("item/" + n, a)
    model("item", n, "item/" + n, {"gui": T(tilt, (0, 0, 0), .95), "fixed": T((0, 180, tilt[2]), (0, 0, 0), .9), "ground": T((90, 0, 0), (0, 1, 0), .6), "head": T((0, 0, 0), (0, 12, 0), 1),
        "thirdperson_righthand": T((70, 0, 20), (1, -1, -1), .7), "thirdperson_lefthand": T((70, 0, 20), (1, -1, -1), .7), "firstperson_righthand": T((-8, 20, 24), (-1, 1.5, 0), .62), "firstperson_lefthand": T((-8, 20, 24), (-1, 1.5, 0), .62)})
for n, f, s in (("bow", bow, .62), ("mallet", mallet, .7)):
    a = Atlas(64)
    obj("held_" + n, [(ok(f(a), n), 64)])
    tex("item/" + n, a)
    model("item", "held_" + n, "item/" + n)
a = Atlas(128)


def chair():
    m = Mesh(a)
    orch_chair(m)
    return m


obj("chair", [(ok(chair(), "chair"), 128)])
lod("chair", chair, "item/chair", 128)
tex("item/chair", a)
model("item", "chair", "item/chair")

for n, f, size, dy, z in (("grand_piano", grand, .44, -4.5, 0), ("upright_piano", upright, .5, -4.5, 3), ("harp", harp, .5, -6, 2), ("timpani", timpani, .55, -3, 0), ("orchestra_drums", percussion, .5, -4.5, 0)):
    a = Atlas(256)
    m = ok(f(a), n)
    obj("big_" + n, [(m, 256)])
    lod("big_" + n, lambda: f(a), "item/" + n, 256)
    obj(n, [(m, 256)], 1, (.5, 0, .5 - z / 16))
    tex("item/" + n, a)
    model("item", "big_" + n, "item/" + n)
    model("item", n, "item/" + n, {"gui": T((25, 35 if n != "harp" else 70, 0), (0, dy * .9, 0), size), "ground": T((0, 0, 0), (0, 2, 0), .25), "fixed": T((0, 180, 0), (0, -5, 0), .42), "head": T((0, 0, 0), (0, 14, 0), .5),
        "thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .22), "thirdperson_lefthand": T((75, 45, 0), (0, 2.5, 0), .22), "firstperson_righthand": T((0, 200, 0), (0, 1, 0), .22), "firstperson_lefthand": T((0, 200, 0), (0, 1, 0), .22)})

for on in (False, True):
    a = Atlas(128)
    n = "podium" + ("_on" if on else "")
    obj(n, [(ok(podium(a, on), n), 128)], 1, (.5, 0, .5))
    tex("block/" + n, a)
    model("block", n, "block/" + n, {"gui": T((25, 30, 0), (0, -2.2, 0), .7), "ground": T((0, 0, 0), (0, 3, 0), .3), "fixed": T((0, 0, 0), (0, -4, 0), .6), **HELD}, render_type="minecraft:solid")
js(A + "blockstates/podium.json", {"variants": {f"facing={f},on={str(o).lower()}": {"model": "soundgarden:block/podium" + ("_on" if o else ""), "y": y} for f, y in Y4 for o in (False, True)}})
js(A + "models/item/podium.json", {"parent": "soundgarden:block/podium_on"})
js(D + "loot_table/blocks/podium.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "soundgarden:podium"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
js(RES + "/data/minecraft/tags/block/mineable/axe.json", {"values": ["soundgarden:podium"]})


def invite():
    """Приглашение в оркестр: кремовая карточка со скрипичным ключом."""
    im = np.zeros((32, 32, 4))
    im[6:27, 4:28, :3], im[6:27, 4:28, 3] = paint("cream", 24, 21, 4.6, seed=4), 255
    im[6, 4:28, :3], im[26, 4:28, :3] = RAMP["cream"][6], RAMP["cream"][2]
    for y in (10, 13, 16, 19, 22):
        im[y, 6:26, :3] = RAMP["steel"][4]
    clef = ["...##..", "..#..#.", "..#..#.", "..#.#..", "..##...", ".##....", "#.#.##.", "#.##..#", "#..#..#", ".##.##.", "...#...", ".#.#...", "..#...."]
    for y, r in enumerate(clef):
        for x, ch in enumerate(r):
            if ch == "#":
                im[9 + y, 7 + x, :3] = RAMP["graphite"][1]
    for x, y in ((17, 18), (21, 15), (24, 12)):
        im[y:y + 2, x - 1:x + 1, :3] = im[y - 5:y, x, :3] = RAMP["cherry"][2]
    return im


flat_icon("orchestra_pass", invite())
S4 = dict(S="string", P=W)
craft("violin", [" SB", "PS ", "DP "], B="stick", D="orange_dye", **S4)
craft("cello", ["BSB", "PSP", "PDP"], B="stick", D="red_dye", **S4)
craft("contrabass", ["BSB", "PSP", "PPP"], B="stick", **S4)
for n, r, k in (("flute", ["  I", " I ", "N  "], dict(I="iron_ingot", N="gold_nugget")), ("oboe", ["  N", " L ", "L  "], dict(L="#minecraft:logs", N="iron_nugget")), ("clarinet", ["  N", " L ", "L  "], dict(L="coal_block", N="iron_nugget")), ("bassoon", [" NL", " L ", "LN "], dict(L="#minecraft:logs", N="iron_nugget")),
                ("sax", ["NG ", " G ", "GG "], dict(G="gold_ingot", N="coal")), ("trumpet", ["NNN", "GGG"], dict(G="gold_ingot", N="gold_nugget")), ("trombone", ["GGG", "NNG"], dict(G="gold_ingot", N="gold_nugget")), ("horn", ["GG ", "GNG", " GG"], dict(G="gold_ingot", N="gold_nugget")), ("tuba", ["G G", "GNG", "GGG"], dict(G="gold_ingot", N="gold_nugget")),
                ("opera_rose", ["R", "P"], dict(R="poppy", P="paper")), ("baton", ["  S", " S ", "H  "], dict(S="stick", H="honeycomb")), ("grand_piano", ["DSD", "QQQ", "P P"], dict(D="black_dye", S="string", Q="quartz", P=W)), ("upright_piano", ["PSP", "QQQ", "P P"], dict(S="string", Q="quartz", P=W)),
                ("harp", ["GGG", "SSG", "PPG"], dict(G="gold_ingot", S="string", P=W)), ("timpani", ["LLL", "CCC", "I I"], dict(L="leather", C="copper_ingot", I="iron_ingot")), ("orchestra_drums", ["LGL", "PRP", "I I"], dict(L="leather", G="gold_ingot", P=W, R="red_dye", I="iron_ingot")),
                ("podium", ["BBB", " P ", " P "], dict(B="paper", P=W)), ("orchestra_pass", ["PDS"], dict(P="paper", D="black_dye", S="string"))):
    craft(n, r, **k)

# ================================================================ напоследок: всё вписать в ячейки
import fit_icons
for n, o, k in fit_icons.fit():
    print("%-22s в ячейку x%.2f" % (n, k))
