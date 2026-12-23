#!/bin/sh
# Компьютер, телефон и фотоаппарат: модели и текстуры всех расцветок. Нужны gcc, Python 3, numpy, scipy и Pillow.
# models.py — сами модели (comp3, phone3, cam3) и палитра PC; export.py — запись в мод; остальное — общая кухня с тенями.
cd "$(dirname "$0")" && for f in vt lp lp2 aux; do gcc -O3 -march=native -ffast-math -fopenmp -shared -fPIC $f.c -o $f.so -lm || exit 1; done
python3 export.py "$(cd ../.. && pwd)"; rm -f *.so
