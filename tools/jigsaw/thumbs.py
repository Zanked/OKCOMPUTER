#!/usr/bin/env python3
"""Лист миниатюр «Пазлов»: 6 x 6 для компьютера (74x49), ниже 9 x 4 для телефона (52x35)."""
import os, sys
from PIL import Image
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/retrotech')
ids = [l.split('|')[0] for l in open(R + '/jigsaw/pics.txt', encoding='utf-8') if l.strip() and l[0] != '#']
im = Image.new('RGBA', (512, 512))
for i, n in enumerate(ids):
    p = Image.open(f'{R}/jigsaw/{n}.png').convert('RGB')
    im.paste(p.resize((74, 49), Image.LANCZOS, reducing_gap=3), (i % 6 * 75, i // 6 * 50))
    im.paste(p.resize((52, 35), Image.LANCZOS, reducing_gap=3), (i % 9 * 53, 300 + i // 9 * 36))
im.quantize(255, method=2).save(R + '/textures/gui/os/jigsaw.png')
print(len(ids), os.path.getsize(R + '/textures/gui/os/jigsaw.png'))
