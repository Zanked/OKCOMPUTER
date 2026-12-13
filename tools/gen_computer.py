"""RetroTech — 80s desktop computer (monitor on a flat system unit + full keyboard + cosy decor).
Own geometry, 64px/block textures (4px per model unit), auto-packed into 64x64 sheets.

usage: python3 tools/gen_computer.py <project-root>
"""
import os, sys, json, math, random
HERE = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(HERE, "v6_lib.py")).read())        # Tex, shade, PAL, motifs, emblems, diecut ...

STYLE = "style_soft32"      # art style file in tools/ (sets D = px per model unit, VARIANTS, painters)

# =====================================================================================
# GEOMETRY  (viewer coords: u = left->right seen from the front, d = depth from the front,
#            y = up; model faces north, so x = 16 - u, z = d)
# =====================================================================================
ALL = ("north", "south", "east", "west", "up", "down")
SIDES = ("north", "south", "east", "west")
G = []
def B(name, u0, u1, y0, y1, d0, d1, faces, rot=None):
    """faces: dict face -> paint kind. Faces not listed are not emitted (hidden)."""
    e = {"name": name, "from": [16 - u1, y0, d0], "to": [16 - u0, y1, d1], "faces": faces}
    if rot:
        e["rotation"] = {"angle": rot[1], "axis": rot[0],
                         "origin": [(32 - u0 - u1) / 2, (y0 + y1) / 2, (d0 + d1) / 2]}
    G.append(e)
# viewer-left side of a box is the model's east face, viewer-right is west
def LR(kind): return {"east": kind, "west": kind}

# ---- system unit (flat desktop case) ----
B("case", 2, 14, 0, 3.5, 4, 14,
  {"north": "case_margin", "south": "case_back", "up": "case_top", "down": "case_bottom", **LR("case_side")})
B("case_panel", 2.25, 13.75, 0.25, 3.25, 3.75, 4,          # front panel (south side touches the case: hidden)
  {"north": "case_front", "up": "lip", "down": "lip", **LR("lip")})
B("case_knob", 11.75, 12.75, 1.25, 2.25, 3.5, 3.75,         # round knob next to the floppy drive
  {"north": "knob", "up": "knob_side", "down": "knob_side", **LR("knob_side")})
# ---- monitor ----
B("swivel", 5, 11, 3.5, 4, 5.5, 11, {"north": "swivel", "south": "swivel", **LR("swivel")})
B("bezel", 2.5, 13.5, 4, 13, 5, 9,                          # north face is behind the frame + glass: hidden
  {"south": "bezel_back", "up": "bezel_top", "down": "bezel_bottom", **LR("bezel_side")})
B("frame_top", 2.5, 13.5, 12, 13, 4.5, 5, {"north": "fr_top", "down": "lip_in", "up": "lip", **LR("lip")})
B("frame_bottom", 2.5, 13.5, 4, 6, 4.5, 5, {"north": "fr_bottom", "up": "lip_in_lit", "down": "lip", **LR("lip")})
B("frame_left", 2.5, 3.5, 6, 12, 4.5, 5, {"north": "fr_left", "west": "lip_in", "east": "lip"})
B("frame_right", 12.5, 13.5, 6, 12, 4.5, 5, {"north": "fr_right", "east": "lip_in", "west": "lip"})
B("glass", 3.5, 12.5, 6, 12, 5, 5, {"north": "glass"})
B("crt", 3.5, 12.5, 4.5, 12, 9, 12.5, {"south": "crt_back", "up": "crt_top", "down": "crt_bottom", **LR("crt_side")})
B("crt_neck", 4.5, 11.5, 5.5, 11, 12.5, 14, {"south": "crt_rear", "up": "crt2_top", "down": "crt_bottom", **LR("crt2_side")})
B("power_led", 12.25, 12.75, 4.75, 5.25, 4.25, 4.5, {"north": "led"})
# ---- keyboard: base, raised back ridge, four stepped key rows ----
B("kb_base", 1, 12, 0, 0.75, 0.25, 3.25, {"north": "kb_front", "south": "kb_front", "up": "kb_top", "down": "kb_bottom", **LR("kb_end")})
B("kb_ridge", 1, 12, 0.75, 1.5, 2.5, 3.25, {"north": "kb_ridge_front", "south": "kb_front", "up": "kb_ridge_top", **LR("kb_end")})
for i, (d0, top) in enumerate(((1.75, 1.5), (1.0, 1.25), (0.25, 1.0))):   # back -> front, each step lower
    B(f"kb_row_{i}", 1.5, 11.5, 0.75, top, d0, d0 + 0.75, {"north": "keycap_side", "up": f"keys{i}", **LR("keycap_end")})

# ---- mouse on a small pad right of the keyboard; cable runs back into the front panel ----
B("mouse_pad", 12.25, 14.75, 0, 0.25, 0.25, 3.25, {"north": "pad_edge", "south": "pad_edge", **LR("pad_edge"), "up": "pad_top", "down": "pad_bottom"})
B("mouse", 12.75, 13.75, 0.25, 1.0, 0.75, 2.75, {"north": "mouse_front", "south": "mouse_side", **LR("mouse_side"), "up": "mouse_top"})
B("mouse_cable", 13.125, 13.375, 0.25, 0.5, 2.75, 3.75, {"up": "cable", **LR("cable")})

# faces resting on the floor get cullface=down
for e in G:
    if "down" in e["faces"] and e["from"][1] == 0: e.setdefault("cull", {})["down"] = "down"

# =====================================================================================
# PAINTERS: defined by the art-style file (density, palette, painters, monitor-front layout)
# =====================================================================================
exec(open(os.path.join(HERE, STYLE + ".py")).read())

# =====================================================================================
# LAYOUT: dedupe faces by (kind, w, h) and shelf-pack into 64x64 sheets
# =====================================================================================
def face_dims(e, f):
    (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
    W, H, Dd = (x1 - x0) * D, (y1 - y0) * D, (z1 - z0) * D
    return {"north": (W, H), "south": (W, H), "east": (Dd, H), "west": (Dd, H), "up": (W, Dd), "down": (W, Dd)}[f]

slots = set()
for e in G:
    for f, k in e["faces"].items():
        w, h = face_dims(e, f)
        if k in FRAME: k, w, h = "mon_front", MON_W, MON_H
        if k in STRETCH: w, h = STRETCH[k]
        slots.add((k, max(1, math.ceil(w - 1e-6)), max(1, math.ceil(h - 1e-6))))
slots = sorted(slots, key=lambda s: (-s[2], -s[1], s[0]))
def pack(order):
    """skyline bottom-left packing into SxS sheets"""
    sheets, pos = [], {}
    for (k, w, h) in order:
        for si, sky in enumerate(sheets + [[0] * S]):
            best = None
            for x in range(0, S - w + 1):
                y = max(sky[x:x + w])
                if y + h <= S and (best is None or (y, x) < best): best = (y, x)
            if best:
                y, x = best
                if si == len(sheets): sheets.append(sky)
                for i in range(x, x + w): sheets[si][i] = y + h
                pos[(k, w, h)] = (si, x, y); break
    return sheets, pos
cands = [sorted(slots, key=key) for key in (lambda s_: (-s_[2], -s_[1], s_[0]), lambda s_: (-s_[1], -s_[2], s_[0]),
                                             lambda s_: (-s_[1] * s_[2], s_[0]), lambda s_: (-max(s_[1], s_[2]), s_[0]))]
sheets, pos = min((pack(o) for o in cands), key=lambda r: (len(r[0]), max(max(sk) for sk in r[0])))

U = 16 / S   # uv units per sheet pixel
def uv_for(e, f):
    """faces thinner than a pixel get a fractional UV inside their 1px slot (sampled, never stretched)"""
    k = e["faces"][f]; w, h = face_dims(e, f)
    if k in FRAME:
        si, x, y = pos[("mon_front", MON_W, MON_H)]
        fx, fy, fw, fh = FRAME[k]
        assert abs(fw - w) < 1e-6 and abs(fh - h) < 1e-6, (k, w, h, fw, fh)
        return si, [(x + fx) * U, (y + fy) * U, (x + fx + fw) * U, (y + fy + fh) * U]
    if k in STRETCH:
        sw, sh = STRETCH[k]; si, x, y = pos[(k, sw, sh)]
        return si, [x * U, y * U, (x + sw) * U, (y + sh) * U]
    cw, ch = max(1, math.ceil(w - 1e-6)), max(1, math.ceil(h - 1e-6))
    si, x, y = pos[(k, cw, ch)]
    w, h = max(w, 0.5), max(h, 0.5)
    return si, [x * U, y * U, (x + w) * U, (y + h) * U]

# =====================================================================================
# SANITY CHECKS: no two visible faces may be coplanar and overlapping (z-fighting)
# =====================================================================================
def quads():
    out = []
    for e in G:
        if "rotation" in e: continue
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        for f in e["faces"]:
            if f in ("north", "south"): out.append((e["name"], f, "z", z0 if f == "north" else z1, (x0, x1), (y0, y1)))
            if f in ("east", "west"):   out.append((e["name"], f, "x", x1 if f == "east" else x0, (z0, z1), (y0, y1)))
            if f in ("up", "down"):     out.append((e["name"], f, "y", y1 if f == "up" else y0, (x0, x1), (z0, z1)))
    return out
Q = quads(); bad = []
for i in range(len(Q)):
    for j in range(i + 1, len(Q)):
        a, b = Q[i], Q[j]
        if a[2] == b[2] and abs(a[3] - b[3]) < 1e-6:
            ov = lambda p, q: min(p[1], q[1]) - max(p[0], q[0]) > 1e-6
            if ov(a[4], b[4]) and ov(a[5], b[5]): bad.append((a[:2], b[:2]))
assert not bad, f"coplanar overlapping faces: {bad}"

# =====================================================================================
# OUTPUT
# =====================================================================================
OUTDIR = sys.argv[1]
A_ = f"{OUTDIR}/src/main/resources/assets/{MOD}"
TX = f"{A_}/textures/block"
for d in ("textures/block", "models/block", "models/item", "blockstates"):
    os.makedirs(f"{A_}/{d}", exist_ok=True)
    for f_ in os.listdir(f"{A_}/{d}"):
        if f_.startswith("computer_"): os.remove(f"{A_}/{d}/{f_}")

for var, V in VARIANTS.items():
    set_theme(V)
    seed = sum(map(ord, var))
    texs = [Tex(seed + i * 13) for i in range(len(sheets))]
    for t_ in texs: t_.rect(0, 0, S, S, shade(V["base"], 0.9))
    for (k, w, h), (si, x, y) in pos.items():
        if k == "mon_front": paint_monitor_front(texs[si], x, y, V)
        else: PAINT[k](texs[si], x, y, w, h, V)
    for si, t_ in enumerate(texs): t_.save(f"{TX}/computer_{var}_{si}.png")

    els = []
    for e in G:
        fs = {}
        for f in e["faces"]:
            si, uv = uv_for(e, f)
            face = {"uv": uv, "texture": f"#s{si}"}
            if e.get("cull", {}).get(f): face["cullface"] = e["cull"][f]
            fs[f] = face
        el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": fs}
        if "rotation" in e: el["rotation"] = e["rotation"]
        els.append(el)
    tex = {"particle": f"{MOD}:block/computer_{var}_0"}
    for si in range(len(sheets)): tex[f"s{si}"] = f"{MOD}:block/computer_{var}_{si}"
    model = {"parent": "minecraft:block/block", "render_type": "minecraft:solid", "ambientocclusion": False,
             "textures": tex, "elements": els,
             "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -0.5, 0], "scale": [0.6, 0.6, 0.6]},
                         "fixed": {"rotation": [0, 180, 0], "scale": [0.6, 0.6, 0.6]},
                         "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
                         "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
                         "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]}}}
    json.dump(model, open(f"{A_}/models/block/computer_{var}.json", "w"), indent=1)
    json.dump({"parent": f"{MOD}:block/computer_{var}"}, open(f"{A_}/models/item/computer_{var}.json", "w"), indent=2)
    v = {}
    for i, f in enumerate(("north", "east", "south", "west")):
        for lv in ("false", "true"):                   # the lit screen is drawn by a block entity renderer
            d_ = {"model": f"{MOD}:block/computer_{var}"}
            if i: d_["y"] = 90 * i
            v[f"facing={f},lit={lv}"] = d_
    json.dump({"variants": v}, open(f"{A_}/blockstates/computer_{var}.json", "w"), indent=2)

def union(prefixes):
    es = [e for e in G if any(e["name"].startswith(p) for p in prefixes)]
    return [min(e["from"][0] for e in es), min(e["from"][1] for e in es), min(e["from"][2] for e in es),
            max(e["to"][0] for e in es), max(e["to"][1] for e in es), max(e["to"][2] for e in es)]
print("texture area", sum(w * h for (k, w, h) in slots), "px of", 4096, "per sheet")
print("sheets", len(sheets), "elements", len(G), "quads", sum(len(e["faces"]) for e in G))
for n, p in (("unit+monitor", ["case", "swivel", "bezel", "frame", "glass", "crt", "power"]), ("keyboard", ["kb"]), ("mouse", ["mouse"])):
    print(n, union(p))
