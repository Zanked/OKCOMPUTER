"""НЕ ЗАПУСКАТЬ: прежний вид фотоаппарата, перезапишет новый (его делает tools/gen_camera_model.py).
Экспорт фотоаппарата-лисички из Blender (pip-пакет bpy) и его расцветок.
Запуск: python3 tools/camera/export_camera.py
Меш (little-endian): "RTCM", int версия, 6 float — прямоугольник заднего экрана (minX, minY, maxX, maxY, z, 0),
int nTris, на треугольник 3 вершины по 8 float (x, y, z, u, v, nx, ny, nz).
Координаты Minecraft: X = −X Blender, Y = Z Blender (вверх), Z = Y Blender (объектив смотрит на −Z); центр рамки — ноль."""
import bpy, struct, os, colorsys
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "retrotech")
bpy.ops.wm.open_mainfile(filepath=os.path.join(HERE, "camera.blend"))
ob = bpy.data.objects["Fox_Camera"]
dg = bpy.context.evaluated_depsgraph_get()
ev = ob.evaluated_get(dg)
me = ev.to_mesh()
M = ev.matrix_world
N3 = M.to_3x3().inverted().transposed()
me.calc_loop_triangles()
uvl = me.uv_layers.active.data
cn = me.corner_normals

def mc(v):
    return (-v[0], v[2], v[1])

tris = []
for t in me.loop_triangles:
    vs = []
    for li in t.loops:
        p = mc(M @ me.vertices[me.loops[li].vertex_index].co)
        n = (N3 @ cn[li].vector).normalized()
        u, v = uvl[li].uv
        vs.append((p, (u, 1 - v), mc(n)))
    tris.append(vs)
xs = [p[0] for t in tris for p, _, _ in t]; ys = [p[1] for t in tris for p, _, _ in t]; zs = [p[2] for t in tris for p, _, _ in t]
c = ((min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2, (min(zs) + max(zs)) / 2)
# задний экран: грани, у которых UV попадает в картинку экрана (на развёртке 256x256: x 81..113, y 223..247)
SU0, SV0, SU1, SV1 = 81 / 256, 223 / 256, 113 / 256, 247 / 256
scr = []
for t in tris:
    if all(SU0 - 0.004 <= uv[0] <= SU1 + 0.004 and SV0 - 0.004 <= uv[1] <= SV1 + 0.004 for _, uv, _ in t) and t[0][2][2] > 0.7:
        scr += [p for p, _, _ in t]
sx0 = min(p[0] for p in scr) - c[0]; sx1 = max(p[0] for p in scr) - c[0]
sy0 = min(p[1] for p in scr) - c[1]; sy1 = max(p[1] for p in scr) - c[1]
sz = max(p[2] for p in scr) - c[2]
os.makedirs(os.path.join(RES, "models", "camera"), exist_ok=True)
with open(os.path.join(RES, "models", "camera", "camera.mesh"), "wb") as f:
    f.write(b"RTCM"); f.write(struct.pack("<i", 1))
    f.write(struct.pack("<6f", sx0, sy0, sx1, sy1, sz, 0))
    f.write(struct.pack("<i", len(tris)))
    for t in tris:
        for p, uv, n in t:
            f.write(struct.pack("<8f", p[0] - c[0], p[1] - c[1], p[2] - c[2], uv[0], uv[1], *n))
print("tris", len(tris), "size", [round(max(a) - min(a), 3) for a in (xs, ys, zs)], "screen", [round(v, 3) for v in (sx0, sy0, sx1, sy1, sz)])

# ------------------------------------------------------------------ расцветки
img = bpy.data.images["fox_camera_albedo_32x"]
w, h = img.size
px = list(img.pixels)
base = Image.new("RGBA", (w, h))
bp = base.load()
for y in range(h):
    for x in range(w):
        i = ((h - 1 - y) * w + x) * 4
        bp[x, y] = tuple(round(min(1, max(0, px[i + k])) * 255) for k in range(4))
# корпус голубой; цвет -> (тон, множитель насыщенности, множитель яркости)
VARIANTS = {"sky": None, "sakura": (0.95, 0.62, 1.07), "honey": (0.13, 0.78, 1.08), "cream": (0.09, 0.32, 1.12)}
def in_screen(x, y):
    return 81 <= x <= 112 and 223 <= y <= 246
for name, spec in VARIANTS.items():
    out = base.copy(); po = out.load()
    if spec:
        hue, sm, vm = spec
        for y in range(h):
            for x in range(w):
                r, g, b, a = bp[x, y]
                hh, ss, vv = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
                if in_screen(x, y) or not (0.47 <= hh <= 0.64) or ss < 0.12 or vv < 0.3: continue
                nr, ng, nb = colorsys.hsv_to_rgb((hue + (hh - 0.55) * 0.5) % 1, min(1, ss * sm), min(1, vv * vm))
                po[x, y] = (round(nr * 255), round(ng * 255), round(nb * 255), a)
    out.save(os.path.join(RES, "textures", "item", f"camera_{name}.png"))
print("camera colors:", ", ".join(VARIANTS))
