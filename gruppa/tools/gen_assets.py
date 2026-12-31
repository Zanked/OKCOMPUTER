#!/usr/bin/env python3
"""Пишет модели (.obj), рисунки, json и переводы «Группы» в resources. Запуск без аргументов."""
import json, os, shutil, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from models import *
from PIL import Image

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources")
A = RES + "/assets/gruppa/"
D = RES + "/data/gruppa/"
for d in ("models", "blockstates", "textures/item", "textures/block", "lang"):
    shutil.rmtree(A + d, ignore_errors=True)
shutil.rmtree(RES + "/data", ignore_errors=True)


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
        f.write("mtllib gruppa.mtl\n" + "".join("v %s\n" % k for k in v) + "".join("vt %s\n" % k for k in vt) + "".join("vn %s\n" % k for k in vn) + "\n".join(body) + "\n")
    print("%-22s %5d граней" % (name, sum(m.count() for m, _ in meshes)))


def tex(path, atlas):
    im = atlas.img.copy()
    f = A + "textures/" + path + ".png"
    os.makedirs(os.path.dirname(f), exist_ok=True)
    Image.fromarray(im.clip(0, 255).round().astype(np.uint8), "RGBA").save(f, optimize=True)


def model(kind, name, tx, display=None, o=None, **extra):
    m = {"loader": "neoforge:obj", "model": f"gruppa:models/obj/{o or name}.obj", "emissive_ambient": True, "textures": {"main": "gruppa:" + tx, "particle": "gruppa:" + tx}}
    if display:
        m["display"] = display
    if kind == "block":
        m["parent"] = "block/block"
    m.update(extra)
    js(A + f"models/{kind}/{name}.json", m)


os.makedirs(A + "models/obj", exist_ok=True)
open(A + "models/obj/gruppa.mtl", "w").write("newmtl main\nKa 0 0 0\nKd 1 1 1\nmap_Kd #main\n\nnewmtl lit\nKa 1 1 1\nKd 1 1 1\nmap_Kd #main\n")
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
HUNG = (("hat", KIT["hat"], 0, 0), ("crash", (-7.0, 23.0, -10.8), 14, 8), ("ride", (8.8, 20.6, -10.2), 14, -10), ("beater", (0, 4.75, -4.4), -8, 0))
b = Atlas(128)
PARTS = {}
for w, *_ in HUNG:
    PARTS[w] = kit_part(b, w)
    assert not PARTS[w].check(), w
    obj("kit_" + w, [(PARTS[w], 128)])
    model("item", "kit_" + w, "item/kit_parts")
for w in ("china", "splash"):
    q = kit_part(b, w)
    assert not q.check(), w
    obj("kit_" + w, [(q, 128)])
    model("item", "kit_" + w, "item/kit_parts")
tex("item/kit_parts", b)
for c in ("cherry", "mint", "honey"):
    a = Atlas(256)
    m = kit_base(a, c)
    assert not m.check(), c
    obj("kit_" + c, [(m, 256)])
    tex("item/kit_" + c, a)
    model("item", "kit_" + c, "item/kit_" + c)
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
    js(A + f"blockstates/amp_{c}.json", {"variants": {f"facing={f},on={str(o).lower()}": {"model": f"gruppa:block/amp_{c}" + ("_on" if o else ""), "y": y} for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270)) for o in (False, True)}})
    js(A + f"models/item/amp_{c}.json", {"parent": f"gruppa:block/amp_{c}"})
a = Atlas(64)
m = rack(a)
assert not m.check()
obj("guitar_rack", [(m, 64)], 1, (.5, 0, .5))
tex("block/guitar_rack", a)
model("block", "guitar_rack", "block/guitar_rack", {"gui": T((25, 35, 0), (0, 0, 0), .8), "ground": T((0, 0, 0), (0, 3, 0), .4), "fixed": T((0, 0, 0), (0, 0, 0), .7), "thirdperson_righthand": T((75, 45, 0), (0, 2.5, 0), .4), "firstperson_righthand": T((0, 35, 0), (0, 0, 0), .45)}, render_type="minecraft:solid")
js(A + "blockstates/guitar_rack.json", {"variants": {f"facing={f}": {"model": "gruppa:block/guitar_rack", "y": y} for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270))}})
js(A + "models/item/guitar_rack.json", {"parent": "gruppa:block/guitar_rack"})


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
    js(A + f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "gruppa:item/" + name}})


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
    js(D + f"loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "gruppa:" + n}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
js(RES + "/data/minecraft/tags/block/mineable/axe.json", {"values": ["gruppa:amp_cream", "gruppa:amp_graphite", "gruppa:guitar_rack"]})


def craft(out, rows, count=1, **k):
    key = {a: ({"tag": v[1:]} if v.startswith("#") else {"item": v if ":" in v else "minecraft:" + v}) for a, v in k.items()}
    js(D + f"recipe/{out}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": rows, "key": key, "result": {"id": "gruppa:" + out, "count": count}})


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
craft("concert_ticket", ["PD"], 2, P="paper", D="yellow_dye")
craft("musician_pass", ["PDN"], P="paper", D="black_dye", N="note_block")

# ---------------------------------------------------------------- слова
RU = {
    "itemGroup.gruppa": "Группа", "item.gruppa.guitar_comet_cherry": "Электрогитара «Комета», вишнёвая", "item.gruppa.guitar_comet_mint": "Электрогитара «Комета», мятная", "item.gruppa.guitar_comet_honey": "Электрогитара «Комета», медовая",
    "item.gruppa.guitar_arrow_graphite": "Электрогитара «Стрела», чёрная", "item.gruppa.guitar_arrow_sakura": "Электрогитара «Стрела», розовая", "item.gruppa.bass_whale_sky": "Бас-гитара «Кит», голубая", "item.gruppa.bass_whale_walnut": "Бас-гитара «Кит», ореховая",
    "item.gruppa.drum_kit_cherry": "Барабанная установка, вишнёвая", "item.gruppa.drum_kit_mint": "Барабанная установка, мятная", "item.gruppa.drum_kit_honey": "Барабанная установка, медовая", "item.gruppa.drumsticks": "Барабанные палочки",
    "block.gruppa.amp_cream": "Усилитель, кремовый", "block.gruppa.amp_graphite": "Усилитель, чёрный", "block.gruppa.guitar_rack": "Стойка для гитары",
    "item.gruppa.concert_ticket": "Билет на концерт", "item.gruppa.musician_pass": "Проходка музыканта", "entity.gruppa.person": "Горожанин", "entity.gruppa.drum_kit": "Барабанная установка",
    "tip.gruppa.guitar": "ПКМ — взять и играть", "tip.gruppa.guitar2": "Дай музыканту — будет играть он", "tip.gruppa.sticks": "Дай музыканту: он сядет за ближайшую установку", "tip.gruppa.kit": "Поставь и сядь: ПКМ", "tip.gruppa.amp": "Лампа включает группу. Ручки: клик или Shift + колесо",
    "tip.gruppa.ticket": "ПКМ по полу — придёт зритель", "tip.gruppa.pass": "ПКМ по полу — придёт музыкант", "tip.gruppa.person": "Пустой рукой — другой вид. Присев, ударить — уйдёт",
    "hint.gruppa.guitar": "1–8 аккорды · ЛКМ вниз · ПКМ вверх · Shift+1–8 соло · Tab настоящий режим · Esc убрать",
    "hint.gruppa.bass": "1–8 ноты · ЛКМ громко · ПКМ коротко · Shift — октавой выше · Tab настоящий режим · Esc убрать",
    "hint.gruppa.real": "Ряды Z A Q 1 — четыре струны, вправо по ладам · колесо — выше по грифу · ПКМ глушить · Tab лёгкий режим · Esc убрать",
    "hint.gruppa.drums": "Пробел бочка · ЛКМ малый · ПКМ хэт · A краш · S открытый хэт · D хэт · F малый · G H J томы · K райд · Shift встать",
    "mode.gruppa.neck": "Гриф: с %s лада", "mode.gruppa.octave": "Соло: %s октава",
    "amp.gruppa.lamp_off": "Лампа: включить — %s", "amp.gruppa.lamp_on": "Лампа: выключить", "amp.gruppa.song": "Песня: %s (%s из %s)", "amp.gruppa.tone": "Звук: %s", "amp.gruppa.key": "Тональность: %s", "amp.gruppa.volume": "Громкость: %s",
    "amp.gruppa.none": "Рядом нет музыкантов с инструментами: поставь их проходкой и дай гитару, бас или палочки",
    "tone.gruppa.0": "чистый", "tone.gruppa.1": "хруст", "tone.gruppa.2": "перегруз",
    "song.gruppa.yard": "Дворовый рок", "song.gruppa.evening": "Тёплый вечер", "song.gruppa.home": "Пора домой", "song.gruppa.funk": "Фанк на районе", "song.gruppa.blues": "Блюз старого двора", "song.gruppa.snow": "Снег до утра",
    "song.gruppa.concert": "весь концерт подряд", "song.gruppa.pc": "музыка с компьютера", "msg.gruppa.no_pc": "Мод RetroTech не найден: музыку с компьютера взять неоткуда", "msg.gruppa.pc_quiet": "Включи музыку на компьютере или телефоне — группа подхватит ритм",
    "msg.gruppa.no_kit": "Рядом нет свободной установки: музыкант ждёт с палочками", "subtitles.gruppa.guitar": "Играет электрогитара", "subtitles.gruppa.bass": "Играет бас", "subtitles.gruppa.drums": "Барабаны", "subtitles.gruppa.crowd": "Аплодисменты", "subtitles.gruppa.amp": "Щёлкает усилитель"}
EN = {
    "itemGroup.gruppa": "The Band", "item.gruppa.guitar_comet_cherry": "Comet Electric Guitar, Cherry", "item.gruppa.guitar_comet_mint": "Comet Electric Guitar, Mint", "item.gruppa.guitar_comet_honey": "Comet Electric Guitar, Honey",
    "item.gruppa.guitar_arrow_graphite": "Arrow Electric Guitar, Black", "item.gruppa.guitar_arrow_sakura": "Arrow Electric Guitar, Pink", "item.gruppa.bass_whale_sky": "Whale Bass Guitar, Sky", "item.gruppa.bass_whale_walnut": "Whale Bass Guitar, Walnut",
    "item.gruppa.drum_kit_cherry": "Drum Kit, Cherry", "item.gruppa.drum_kit_mint": "Drum Kit, Mint", "item.gruppa.drum_kit_honey": "Drum Kit, Honey", "item.gruppa.drumsticks": "Drumsticks",
    "block.gruppa.amp_cream": "Amplifier, Cream", "block.gruppa.amp_graphite": "Amplifier, Black", "block.gruppa.guitar_rack": "Guitar Stand",
    "item.gruppa.concert_ticket": "Concert Ticket", "item.gruppa.musician_pass": "Musician Pass", "entity.gruppa.person": "Townsperson", "entity.gruppa.drum_kit": "Drum Kit",
    "tip.gruppa.guitar": "Right-click to pick up and play", "tip.gruppa.guitar2": "Give it to a musician and they will play", "tip.gruppa.sticks": "Give them to a musician: they take the nearest kit", "tip.gruppa.kit": "Place it and sit down: right-click", "tip.gruppa.amp": "The lamp starts the band. Knobs: click or Shift + wheel",
    "tip.gruppa.ticket": "Right-click the ground: a fan comes", "tip.gruppa.pass": "Right-click the ground: a musician comes", "tip.gruppa.person": "Empty hand: another look. Sneak and hit: they leave",
    "hint.gruppa.guitar": "1–8 chords · LMB down · RMB up · Shift+1–8 solo · Tab real mode · Esc put away",
    "hint.gruppa.bass": "1–8 notes · LMB ring · RMB short · Shift: octave up · Tab real mode · Esc put away",
    "hint.gruppa.real": "Rows Z A Q 1 are four strings, frets go right · wheel: up the neck · RMB mute · Tab easy mode · Esc put away",
    "hint.gruppa.drums": "Space kick · LMB snare · RMB hat · A crash · S open hat · D hat · F snare · G H J toms · K ride · Shift stand up",
    "mode.gruppa.neck": "Neck: from fret %s", "mode.gruppa.octave": "Solo: octave %s",
    "amp.gruppa.lamp_off": "Lamp: start — %s", "amp.gruppa.lamp_on": "Lamp: stop", "amp.gruppa.song": "Song: %s (%s of %s)", "amp.gruppa.tone": "Tone: %s", "amp.gruppa.key": "Key: %s", "amp.gruppa.volume": "Volume: %s",
    "amp.gruppa.none": "No musicians with instruments nearby: place them with a pass and give a guitar, a bass or drumsticks",
    "tone.gruppa.0": "clean", "tone.gruppa.1": "crunch", "tone.gruppa.2": "overdrive",
    "song.gruppa.yard": "Backyard Rock", "song.gruppa.evening": "Warm Evening", "song.gruppa.home": "Time to Go Home", "song.gruppa.funk": "Downtown Funk Walk", "song.gruppa.blues": "Old Yard Blues", "song.gruppa.snow": "Snow Till Morning",
    "song.gruppa.concert": "the whole concert", "song.gruppa.pc": "music from the computer", "msg.gruppa.no_pc": "RetroTech is not installed: no computer music to follow", "msg.gruppa.pc_quiet": "Start music on the computer or phone and the band will follow",
    "msg.gruppa.no_kit": "No free drum kit nearby: the musician waits with the sticks", "subtitles.gruppa.guitar": "Electric guitar plays", "subtitles.gruppa.bass": "Bass plays", "subtitles.gruppa.drums": "Drums", "subtitles.gruppa.crowd": "Applause", "subtitles.gruppa.amp": "Amplifier clicks"}
# песни потяжелее и жанр в скобках у каждой
RU.update({"song.gruppa." + k: v for k, v in {'neighbour': 'Сосед сверху', 'clay': 'Пластилин', 'seconds': 'Сорок секунд', 'curfew': 'Комендантский час', 'stairs': 'Лестничная клетка', 'circuit': 'Короткое замыкание', 'asphalt': 'Мокрый асфальт', 'elevator': 'Ржавый лифт', 'roof': 'Каникулы на крыше', 'train': 'Последняя электричка', 'skate': 'Скейт до ларька'}.items()})
EN.update({"song.gruppa." + k: v for k, v in {'neighbour': 'Upstairs Neighbour', 'clay': 'Plasticine', 'seconds': 'Forty Seconds', 'curfew': 'Past Curfew', 'stairs': 'Stairwell', 'circuit': 'Short Circuit', 'asphalt': 'Wet Asphalt', 'elevator': 'Rusty Elevator', 'roof': 'Rooftop Holidays', 'train': 'Last Local Train', 'skate': 'Skate to the Corner Shop'}.items()})
for k, v in {'yard': 'рок', 'evening': 'баллада', 'home': 'панк', 'funk': 'фанк', 'blues': 'блюз', 'snow': 'поп-рок', 'neighbour': 'фанк-рок', 'clay': 'альт-рок', 'seconds': 'хардкор', 'curfew': 'хардкор', 'stairs': 'пост-хардкор', 'circuit': 'пост-хардкор', 'asphalt': 'гранж', 'elevator': 'трэш-метал', 'roof': 'сёрф', 'train': 'эмо', 'skate': 'ска-панк'}.items():
    RU["song.gruppa." + k] += "" if v in RU["song.gruppa." + k].lower() else ", " + v
for k, v in {'yard': 'rock', 'evening': 'ballad', 'home': 'punk', 'funk': 'funk', 'blues': 'blues', 'snow': 'pop rock', 'neighbour': 'funk rock', 'clay': 'alt rock', 'seconds': 'hardcore', 'curfew': 'hardcore', 'stairs': 'post-hardcore', 'circuit': 'post-hardcore', 'asphalt': 'grunge', 'elevator': 'thrash metal', 'roof': 'surf', 'train': 'emo', 'skate': 'ska punk'}.items():
    EN["song.gruppa." + k] += "" if v in EN["song.gruppa." + k].lower() else ", " + v
RU.update({
    "item.gruppa.drum_kit_big_graphite": "Большая установка, чёрная", "item.gruppa.drum_kit_big_cherry": "Большая установка, вишнёвая", "item.gruppa.drum_kit_big_sky": "Большая установка, голубая", "entity.gruppa.drum_kit_big": "Большая установка",
    "tip.gruppa.kit_big": "Две бочки, четыре тома, чайна и сплэш", "hint.gruppa.guitar": "1–8 аккорды · ЛКМ вниз · ПКМ вверх · Shift+1–8 быстрые ноты · Tab режим соло · Esc убрать",
    "hint.gruppa.bass": "1–8 ноты · ЛКМ громко · ПКМ коротко · Shift — октавой выше · Tab режим соло · Esc убрать",
    "hint.gruppa.solo": "Ряды Z A Q 1 — ноты гаммы, мимо не попасть · держи ноту и Shift, веди мышь — подтяжка · зажми ЛКМ — тремоло · средняя кнопка — визг · колесо — рычаг · ПКМ глушить · Ё сменить гамму · Tab все ноты",
    "hint.gruppa.real": "Ряды Z A Q 1 — четыре струны, вправо по ладам · Shift и мышь — подтяжка · ЛКМ тремоло · колесо — выше по грифу или рычаг · ПКМ глушить · Tab аккорды · Esc убрать",
    "hint.gruppa.drums": "Пробел бочка · ЛКМ малый · ПКМ хэт · A краш · S открытый хэт · D хэт · F малый · R тихий малый · G H J томы · K райд · Tab звук · Shift встать",
    "hint.gruppa.drums_big": "Пробел и V — две бочки, держи пробел — дробь · ЛКМ малый · ПКМ хэт · A W краши · Q чайна · E сплэш · S X хэт · F малый · R тихо · G H N J томы · K L райд · Tab звук · Shift встать",
    "mode.gruppa.scale": "Гамма: %s", "scale.gruppa.penta": "пентатоника", "scale.gruppa.blues": "блюз", "scale.gruppa.natural": "натуральная", "scale.gruppa.harmonic": "гармоническая", "scale.gruppa.phrygian": "фригийская, для метала", "scale.gruppa.crooked": "кривая, для хардкора",
    "mode.gruppa.kit0": "Барабаны: звук сам под песню", "mode.gruppa.kit1": "Барабаны: плотный звук", "mode.gruppa.kit2": "Барабаны: сырой звук"})
EN.update({
    "item.gruppa.drum_kit_big_graphite": "Big Drum Kit, Black", "item.gruppa.drum_kit_big_cherry": "Big Drum Kit, Cherry", "item.gruppa.drum_kit_big_sky": "Big Drum Kit, Sky", "entity.gruppa.drum_kit_big": "Big Drum Kit",
    "tip.gruppa.kit_big": "Two kicks, four toms, a china and a splash", "hint.gruppa.guitar": "1–8 chords · LMB down · RMB up · Shift+1–8 quick notes · Tab solo mode · Esc put away",
    "hint.gruppa.bass": "1–8 notes · LMB ring · RMB short · Shift: octave up · Tab solo mode · Esc put away",
    "hint.gruppa.solo": "Rows Z A Q 1 are scale notes, no wrong ones · hold a note and Shift, move the mouse to bend · hold LMB: tremolo · middle button: squeal · wheel: whammy · RMB mute · ` next scale · Tab all notes",
    "hint.gruppa.real": "Rows Z A Q 1 are four strings, frets go right · Shift and mouse: bend · LMB tremolo · wheel: up the neck or whammy · RMB mute · Tab chords · Esc put away",
    "hint.gruppa.drums": "Space kick · LMB snare · RMB hat · A crash · S open hat · D hat · F snare · R soft snare · G H J toms · K ride · Tab sound · Shift stand up",
    "hint.gruppa.drums_big": "Space and V: two kicks, hold Space to roll · LMB snare · RMB hat · A W crashes · Q china · E splash · S X hat · F snare · R soft · G H N J toms · K L ride · Tab sound · Shift stand up",
    "mode.gruppa.scale": "Scale: %s", "scale.gruppa.penta": "pentatonic", "scale.gruppa.blues": "blues", "scale.gruppa.natural": "natural", "scale.gruppa.harmonic": "harmonic", "scale.gruppa.phrygian": "phrygian, for metal", "scale.gruppa.crooked": "crooked, for hardcore",
    "mode.gruppa.kit0": "Drums: sound follows the song", "mode.gruppa.kit1": "Drums: tight sound", "mode.gruppa.kit2": "Drums: raw sound"})
assert RU.keys() == EN.keys()
js(A + "lang/ru_ru.json", RU)
js(A + "lang/en_us.json", EN)
