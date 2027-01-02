package com.neonandwood.studio;

/** Битовая маска размером с холст вывески. Без зависимостей от игры. */
public final class Mask {
    public final int w, h;
    public final boolean[] a;

    public Mask(int w, int h) {
        this.w = w;
        this.h = h;
        this.a = new boolean[w * h];
    }

    public boolean get(int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h && a[y * w + x];
    }

    public void set(int x, int y) {
        if (x >= 0 && y >= 0 && x < w && y < h) a[y * w + x] = true;
    }

    /** Маска, расширенная на r пикселей (без углов — мягче). */
    public Mask grow(int r) {
        Mask m = this;
        for (int i = 0; i < r; i++) {
            Mask n = new Mask(w, h);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                n.a[y * w + x] = m.get(x, y) || m.get(x - 1, y) || m.get(x + 1, y) || m.get(x, y - 1) || m.get(x, y + 1);
            m = n;
        }
        return m;
    }

    /** Маска, сжатая на r пикселей. */
    public Mask shrink(int r) {
        Mask m = this;
        for (int i = 0; i < r; i++) {
            Mask n = new Mask(w, h);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                n.a[y * w + x] = m.get(x, y) && m.get(x - 1, y) && m.get(x + 1, y) && m.get(x, y - 1) && m.get(x, y + 1);
            m = n;
        }
        return m;
    }

    public Mask minus(Mask o) {
        Mask n = new Mask(w, h);
        for (int i = 0; i < a.length; i++) n.a[i] = a[i] && !o.a[i];
        return n;
    }

    public int count() {
        int c = 0;
        for (boolean b : a) if (b) c++;
        return c;
    }
}
