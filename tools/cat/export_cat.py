"""Экспорт кота для игры «Рыжик» на телефоне: детали (треугольники в локальных координатах детали, UV, нормали)
и по кадрам каждой анимации — мировые матрицы деталей и номер выражения лица (face_expr).
Запуск: python3 export_cat.py cat.blend out/cat.bin
Формат (little-endian): "CAT1", int nParts; на деталь: int nTris, nTris*3*(x,y,z,u,v) float, nTris*(nx,ny,nz) float;
int nAnims; на анимацию: short len + utf8 имя, int frames; на кадр: byte expr, nParts*12 float (матрица 3x4 по строкам)."""
import bpy, sys, struct
src, out = sys.argv[-2], sys.argv[-1]
bpy.ops.wm.open_mainfile(filepath=src)
sc = bpy.context.scene
arm = bpy.data.objects['Cat_Armature']
ORDER = ['Cat_Body', 'Cat_Head', 'Cat_Ear_L', 'Cat_Ear_R', 'Cat_Arm_L', 'Cat_Arm_R', 'Cat_Leg_L', 'Cat_Leg_R', 'Cat_TailBase', 'Cat_TailTip']
ANIMS = ['anim_idle', 'anim_pet', 'anim_talk', 'anim_annoyed_face', 'anim_annoyed_tail']
parts = [bpy.data.objects[n] for n in ORDER]
buf = bytearray(b"CAT1")
buf += struct.pack('<i', len(parts))
for o in parts:
    m = o.data
    m.calc_loop_triangles()
    uv = m.uv_layers.active.data
    tris = list(m.loop_triangles)
    buf += struct.pack('<i', len(tris))
    for t in tris:
        for li in t.loops:
            v = m.vertices[m.loops[li].vertex_index].co
            u = uv[li].uv
            buf += struct.pack('<5f', v.x, v.y, v.z, u.x, 1.0 - u.y)
    for t in tris:
        n = t.normal
        buf += struct.pack('<3f', n.x, n.y, n.z)
buf += struct.pack('<i', len(ANIMS))
for an in ANIMS:
    a = bpy.data.actions[an]
    arm.animation_data.action = a
    try:
        arm.animation_data.action_slot = a.slots[0]
    except Exception:
        pass
    f0, f1 = int(a.frame_range[0]), int(a.frame_range[1])
    name = an.replace('anim_', '').encode()
    buf += struct.pack('<h', len(name)) + name
    buf += struct.pack('<i', f1 - f0 + 1)
    for f in range(f0, f1 + 1):
        sc.frame_set(f)
        bpy.context.view_layer.update()
        expr = int(round(float(arm.get('face_expr', 0))))
        buf += struct.pack('<b', expr)
        for o in parts:
            M = o.matrix_world
            for r in range(3):
                buf += struct.pack('<4f', M[r][0], M[r][1], M[r][2], M[r][3])
open(out, 'wb').write(bytes(buf))
print("wrote", out, len(buf))
