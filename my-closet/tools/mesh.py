"""Модели «Гардероба»: чтение и запись meshes/*.bin. Единица в файле — блок, здесь — 1/16 блока."""
import struct, os
import numpy as np

HOME = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'my_closet')
MESHES = os.path.join(HOME, 'meshes', '')
ATLAS = os.path.join(HOME, 'textures', 'block', 'cloth.png')
# где на игроке начало каждой части
BONE = dict(head=(0, 24, 0), body=(0, 24, 0), hips=(0, 24, 0), tail=(0, 24, 0), straps=(0, 24, 0), larm=(5, 22, 0), rarm=(-5, 22, 0), lleg=(1.9, 12, 0), rleg=(-1.9, 12, 0))
BONE['in'] = BONE['head']


def read(path):
    b = open(path, 'rb').read()
    i = 0

    def u(f):
        nonlocal i
        r = struct.unpack_from(f, b, i)
        i += struct.calcsize(f)
        return r

    def a(k, d):
        nonlocal i
        r = np.frombuffer(b, d, k, i)
        i += r.nbytes
        return r
    magic, n, w, h = u('>4i')
    assert magic == 0x4D534831
    out = {}
    for _ in range(n):
        name = a(u('>H')[0], 'u1').tobytes().decode()
        x, y, z, c = u('>3fi')
        out[name] = dict(p=(x, y, z), pos=a(c * 12, '>f4').astype('f4').reshape(c, 4, 3), nor=a(c * 3, '>f4').astype('f4').reshape(c, 3),
                         shade=a(c * 4, 'u1').reshape(c, 4), extra=a(c * 5, 'u1').reshape(c, 5), uv=a(c * 8, '>f4').astype('f4').reshape(c, 4, 2))
    return w, h, out


def write(path, w, h, parts):
    o = [struct.pack('>4i', 0x4D534831, len(parts), w, h)]
    for name, p in parts.items():
        e = name.encode()
        o += [struct.pack('>H', len(e)), e, struct.pack('>3fi', *p['p'], len(p['pos']))]
        o += [p['pos'].astype('>f4').tobytes(), p['nor'].astype('>f4').tobytes(), p['shade'].astype('u1').tobytes(), p['extra'].astype('u1').tobytes(), p['uv'].astype('>f4').tobytes()]
    open(path, 'wb').write(b''.join(o))
