"""НЕ ЗАПУСКАТЬ: прежний вид телефона, перезапишет новый (его делает tools/gen_phone_model.py).
Экспорт телефона из Blender (bpy): корпус, крышка и дисплей + атлас 128x64 из 8 текстур 32x32.
Запуск: python3 tools/phone/export_phone.py (нужен pip-пакет bpy)."""
import bpy, struct, math, mathutils, os
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "retrotech")
from PIL import Image
bpy.ops.wm.open_mainfile(filepath=os.path.join(HERE, "phone.blend"))
sc = bpy.context.scene
TEXS = ["BodyLilac", "BaseInner", "LidInner", "LidOuter", "BtnPink", "BtnCyan", "MetalPearl", "Screen"]
MAT2T = {"Mat_Body_Lilac_32x": "BodyLilac", "Mat_Base_Inner_32x": "BaseInner", "Mat_Lid_Inner_32x": "LidInner", "Mat_Lid_Outer_32x": "LidOuter",
         "Mat_Btn_Pink_32x": "BtnPink", "Mat_Btn_Cyan_32x": "BtnCyan", "Mat_Metal_Pearl_32x": "MetalPearl", "Mat_Screen_32x": "Screen"}
atlas = Image.new("RGBA", (128, 64))
for i, t in enumerate(TEXS):
    atlas.paste(Image.open(os.path.join(HERE, "tex", f"Tex_{t}_32x32.png")).convert("RGBA"), ((i % 4) * 32, (i // 4) * 32))
# атласы расцветок собирает tools/phone/colors.py

def collect(frame):
    sc.frame_set(frame)
    dg = bpy.context.evaluated_depsgraph_get()
    parts = {"Base": [], "Lid": [], "Screen": []}
    for o in bpy.data.objects:
        if o.type != 'MESH' or o.parent is None or o.parent.name != "FlipPhone_Rig": continue
        part = "Screen" if o.name == "Lid_Screen_Display" else o.parent_bone
        ev = o.evaluated_get(dg); me = ev.to_mesh(); M = ev.matrix_world
        uvl = me.uv_layers.active
        t = MAT2T[o.material_slots[0].material.name] if o.material_slots else "BodyLilac"
        ti = TEXS.index(t)
        for poly in me.polygons:
            vs = [(M @ me.vertices[me.loops[li].vertex_index].co, uvl.data[li].uv.copy()) for li in poly.loop_indices]
            n = (M.to_3x3() @ poly.normal).normalized()
            for k in range(1, len(vs) - 1):
                tri = [vs[0], vs[k], vs[k + 1]]
                parts[part].append((tri, n, ti))
        ev.to_mesh_clear()
    return parts

closed = collect(1)
opened = collect(38)
# знак поворота крышки: сравним вершину крышки в кадре 38 с поворотом кадра 1 вокруг оси шарнира
H = mathutils.Vector((0, 0.48, 0.138))
p1 = closed["Lid"][0][0][0][0]; p38 = opened["Lid"][0][0][0][0]
a = bpy.data.objects["FlipPhone_Rig"].pose.bones["Lid"].rotation_euler[0]
for sign in (1, -1):
    R = mathutils.Matrix.Rotation(sign * a, 3, 'X')
    q = R @ (p1 - H) + H
    print("sign", sign, (q - p38).length)
print("angle at 38", a)

CZ = 0.133
def write(path, parts):
    with open(path, "wb") as f:
        f.write(b"RTPH"); f.write(struct.pack("<i", 1))
        for name in ("Base", "Lid", "Screen"):
            tris = parts[name]
            f.write(struct.pack("<i", len(tris)))
            for tri, n, ti in tris:
                for (p, uv) in tri:
                    u = ((ti % 4) * 32 + min(max(uv[0], 0), 1) * 32) / 128.0
                    v = ((ti // 4) * 32 + (1 - min(max(uv[1], 0), 1)) * 32) / 64.0
                    if name == "Screen": u, v = uv[0], uv[1]
                    f.write(struct.pack("<8f", p.x, p.y, p.z - CZ, u, v, n.x, n.y, n.z))
    print("wrote", path, {k: len(v) for k, v in parts.items()})
write(os.path.join(OUT, "models", "phone", "phone.mesh"), closed)
